package io.github.atharvashelkeatwork.nullroute.vpn

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.atharvashelkeatwork.nullroute.MainActivity
import io.github.atharvashelkeatwork.nullroute.R
import io.github.atharvashelkeatwork.nullroute.filter.DomainFilterEngine
import io.github.atharvashelkeatwork.nullroute.filter.FilterListManager
import io.github.atharvashelkeatwork.nullroute.filter.FilterRuleProvider
import io.github.atharvashelkeatwork.nullroute.log.QueryLogOutcome
import io.github.atharvashelkeatwork.nullroute.log.QueryLogRepository
import io.github.atharvashelkeatwork.nullroute.upstream.CaptivePortalMonitor
import io.github.atharvashelkeatwork.nullroute.upstream.ConnectivityWatchdog
import io.github.atharvashelkeatwork.nullroute.upstream.DnsResponseCache
import io.github.atharvashelkeatwork.nullroute.upstream.OkHttpDohTransport
import io.github.atharvashelkeatwork.nullroute.upstream.SocketProtector
import io.github.atharvashelkeatwork.nullroute.upstream.UpstreamDnsClient
import io.github.atharvashelkeatwork.nullroute.upstream.WatchdogState
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient

/**
 * DNS-only local VPN.
 *
 * The TUN interface only owns host routes to the dummy resolvers
 * [VpnTunConfig.IPV4_DNS] / [VpnTunConfig.IPV6_DNS]; every other packet uses
 * the regular network. Incoming DNS queries are filtered locally or resolved
 * through [UpstreamDnsClient], whose sockets are protected from the VPN.
 *
 * Failure handling follows the anti-brick rules: a query never deadlocks, a
 * failed upstream produces SERVFAIL, and after five consecutive failures the
 * watchdog trips fail-open, which tears the TUN down so the system DNS takes
 * over again. Protection resumes when the network is validated or the user
 * taps Resume.
 */
class NullRouteVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val statusHolder = VpnStatusRepository.holder
    private val running = AtomicBoolean(false)
    private val starting = AtomicBoolean(false)
    private val initialised = AtomicBoolean(false)
    private val writeLock = Any()
    private val inFlight = Semaphore(MAX_IN_FLIGHT_QUERIES)

    private lateinit var preferences: VpnPreferences

    private var watchdog: ConnectivityWatchdog? = null
    private var watchdogJob: Job? = null
    private var captivePortalMonitor: CaptivePortalMonitor? = null
    private var upstreamCache: DnsResponseCache? = null
    private var okHttpClient: OkHttpClient? = null
    private var upstreamClient: UpstreamDnsClient? = null
    private var engine: DnsTunEngine? = null
    private var connectivityManager: ConnectivityManager? = null

    private var tun: ParcelFileDescriptor? = null
    private var tunInput: FileInputStream? = null
    private var tunOutput: FileOutputStream? = null
    private var readerThread: Thread? = null

    private var networkCallbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onNetworkChanged()

        override fun onLost(network: Network) = onNetworkChanged()

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updatePrivateDnsState(network)
            val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val captive = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
            if (validated && !captive) {
                val status = statusHolder.status.value
                if (status.paused &&
                    status.pauseReason == PauseReason.UPSTREAM_FAILURE &&
                    !preferences.pausedByUser
                ) {
                    resumeProtection()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = VpnPreferences(this)
        createNotificationChannel()
        statusHolder.onStopped()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startForegroundNotification()) return START_NOT_STICKY

        when (intent?.action) {
            ACTION_STOP -> {
                preferences.pausedByUser = false
                stopProtection()
                return START_NOT_STICKY
            }

            ACTION_PAUSE -> {
                preferences.pausedByUser = true
                pauseProtection(PauseReason.USER)
            }

            ACTION_RESUME -> resumeProtection()
            ACTION_RESTART -> restartPipeline()
            else -> ensureStarted()
        }
        return START_STICKY
    }

    // --- lifecycle ---------------------------------------------------------

    private fun ensureStarted() {
        if (running.get()) return
        if (preferences.pausedByUser) {
            statusHolder.onPaused(PauseReason.USER)
            updateNotification()
            return
        }
        if (!starting.compareAndSet(false, true)) return

        scope.launch {
            try {
                initialize()
                establishTun()
                // First VPN start with only the bundled fallback list: pull the
                // high-coverage remote lists in the background. The engine keeps
                // using the bundled rules until the next pipeline rebuild.
                runCatching {
                    FilterListManager(applicationContext).ensureInitialSync()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not start protection", e)
                statusHolder.onStopped()
                preferences.protectionRunning = false
                updateNotification()
            } finally {
                starting.set(false)
            }
        }
    }

    private fun initialize() {
        if (initialised.get()) return

        val filterEngine = DomainFilterEngine(FilterRuleProvider(this).build())
        statusHolder.onRuleCount(filterEngine.ruleCount)

        val watchdog = ConnectivityWatchdog()
        this.watchdog = watchdog

        val cache = DnsResponseCache()
        upstreamCache = cache

        val client = OkHttpDohTransport.defaultClient()
            .newBuilder()
            .socketFactory(ProtectingSocketFactory { socket -> protect(socket) })
            .build()
        okHttpClient = client

        val protector = SocketProtector { socket: DatagramSocket -> protect(socket) }
        val upstream = UpstreamDnsClient.forPreset(
            preset = preferences.dohPreset,
            transport = OkHttpDohTransport(client),
            protector = protector,
            watchdog = watchdog,
            cache = cache,
        )
        upstreamClient = upstream

        engine = DnsTunEngine(
            DnsQueryProcessor(
                filterEngine = filterEngine,
                blockedResponseMode = preferences.blockedResponseMode,
                bypassFiltering = {
                    val state = watchdog.state.value
                    state.filteringPaused || state.failOpen
                },
            ),
        )

        val connectivityManager = getSystemService(ConnectivityManager::class.java)
        this.connectivityManager = connectivityManager
        if (connectivityManager != null) {
            CaptivePortalMonitor(connectivityManager, watchdog).also {
                captivePortalMonitor = it
                it.start()
            }
            registerNetworkCallbacks(connectivityManager)
        }

        scope.launch {
            watchdog.state.collect { state -> onWatchdogState(state) }
        }.also { watchdogJob = it }

        initialised.set(true)
    }

    private fun establishTun() {
        if (running.get()) return

        val builder = Builder()
            .setSession(VpnTunConfig.SESSION_NAME)
            .setMtu(VpnTunConfig.MTU)
            .setBlocking(true)
            .addDisallowedApplication(packageName)

        for (address in VpnTunConfig.LOCAL_ADDRESSES) {
            builder.addAddress(address.address, address.prefixLength)
        }
        for (server in VpnTunConfig.DNS_SERVERS) {
            builder.addDnsServer(server)
        }
        for (route in VpnTunConfig.ROUTES) {
            builder.addRoute(route.address, route.prefixLength)
        }
        for (packageToBypass in preferences.bypassPackages) {
            if (packageToBypass == packageName) continue
            try {
                builder.addDisallowedApplication(packageToBypass)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "Bypassed package is not installed: $packageToBypass")
            }
        }

        val descriptor = try {
            builder.establish()
        } catch (e: Exception) {
            Log.e(TAG, "establish() failed", e)
            null
        }
        if (descriptor == null) {
            // Consent was revoked or another VPN is active; the UI can request
            // permission again. No TUN means normal internet keeps working.
            Log.w(TAG, "VPN was not established (missing consent or another VPN)")
            stopProtection()
            return
        }

        tun = descriptor
        tunInput = FileInputStream(descriptor.fileDescriptor)
        tunOutput = FileOutputStream(descriptor.fileDescriptor)
        running.set(true)
        statusHolder.onStarted()
        preferences.protectionRunning = true
        try {
            setUnderlyingNetworks(null)
        } catch (e: Exception) {
            Log.w(TAG, "setUnderlyingNetworks failed", e)
        }
        startReaderThread()
        updateNotification()

        // A pause or fail-open may have arrived while establish() was running.
        if (preferences.pausedByUser) {
            pauseProtection(PauseReason.USER)
        } else if (watchdog?.state?.value?.failOpen == true) {
            pauseProtection(PauseReason.UPSTREAM_FAILURE)
        }
    }

    private fun startReaderThread() {
        val input = tunInput ?: return
        val thread = Thread({
            try {
                val buffer = ByteArray(VpnTunConfig.MAX_PACKET_SIZE)
                while (running.get()) {
                    val length = try {
                        input.read(buffer)
                    } catch (e: IOException) {
                        break
                    }
                    if (length <= 0) continue
                    val packet = buffer.copyOf(length)
                    scope.launch {
                        try {
                            inFlight.withPermit { handlePacket(packet) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Dropping packet after handler failure", e)
                        }
                    }
                }
            } finally {
                // If the reader dies while protection is supposed to be on,
                // tear the TUN down so the system DNS takes over (fail open)
                // instead of blackholing every lookup.
                if (running.get()) {
                    Log.w(TAG, "TUN reader stopped unexpectedly; failing open")
                    scope.launch { pauseProtection(PauseReason.UPSTREAM_FAILURE) }
                }
            }
        }, "nullroute-tun-reader").apply {
            isDaemon = true
            start()
        }
        readerThread = thread
    }

    private suspend fun handlePacket(packet: ByteArray) {
        val engine = engine ?: return
        val upstream = upstreamClient ?: return
        val result = engine.handle(packet, resolve = upstream::resolve)

        for (outcome in result.outcomes) {
            when (outcome) {
                is QueryOutcome.Blocked -> {
                    statusHolder.recordBlocked()
                    QueryLogRepository.store.record(
                        outcome.domain,
                        QueryLogOutcome.BLOCKED,
                        outcome.decision.reason.name,
                    )
                }

                is QueryOutcome.Allowed -> {
                    statusHolder.recordAllowed()
                    QueryLogRepository.store.record(
                        outcome.domain,
                        QueryLogOutcome.ALLOWED,
                        outcome.source,
                    )
                }

                is QueryOutcome.Failed -> {
                    statusHolder.recordFailed()
                    QueryLogRepository.store.record(
                        outcome.domain,
                        QueryLogOutcome.FAILED,
                        outcome.attemptedSources.joinToString(","),
                    )
                }
            }
        }
        for (response in result.packets) {
            writePacket(response)
        }
    }

    private fun writePacket(packet: ByteArray) {
        synchronized(writeLock) {
            val output = tunOutput ?: return
            try {
                output.write(packet)
            } catch (e: IOException) {
                if (running.get()) Log.w(TAG, "Could not write to the TUN", e)
            }
        }
    }

    private fun pauseProtection(reason: PauseReason) {
        closeTun()
        statusHolder.onPaused(reason)
        preferences.protectionRunning = false
        updateNotification()
    }

    /** Rebuilds the DNS pipeline (rules, upstream preset, bypass list) and re-establishes the TUN. */
    private fun restartPipeline() {
        closeTun()
        teardownPipeline()
        ensureStarted()
    }

    private fun teardownPipeline() {
        watchdogJob?.cancel()
        watchdogJob = null
        captivePortalMonitor?.stop()
        captivePortalMonitor = null
        watchdog = null
        upstreamCache = null
        okHttpClient = null
        upstreamClient = null
        engine = null
        initialised.set(false)
    }

    private fun resumeProtection() {
        preferences.pausedByUser = false
        statusHolder.onResumed()
        ensureStarted()
    }

    private fun stopProtection() {
        closeTun()
        statusHolder.onStopped()
        preferences.protectionRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeTun() {
        running.set(false)
        readerThread?.interrupt()
        readerThread = null
        try {
            tunInput?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Closing TUN input failed", e)
        }
        try {
            tunOutput?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Closing TUN output failed", e)
        }
        try {
            tun?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Closing TUN descriptor failed", e)
        }
        tunInput = null
        tunOutput = null
        tun = null
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by the system")
        preferences.pausedByUser = false
        preferences.protectionRunning = false
        statusHolder.onStopped()
        closeTun()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        closeTun()
        teardownPipeline()
        scope.cancel()
        unregisterNetworkCallbacks()
        preferences.protectionRunning = false
        statusHolder.onStopped()
        super.onDestroy()
    }

    // --- watchdog / network ------------------------------------------------

    private fun onWatchdogState(state: WatchdogState) {
        statusHolder.onWatchdogState(state)
        if (state.failOpen && running.get()) {
            pauseProtection(PauseReason.UPSTREAM_FAILURE)
        } else {
            updateNotification()
        }
    }

    private fun onNetworkChanged() {
        scope.launch {
            upstreamCache?.clear()
            okHttpClient?.connectionPool?.evictAll()
            if (running.get()) {
                try {
                    setUnderlyingNetworks(null)
                } catch (e: Exception) {
                    Log.w(TAG, "setUnderlyingNetworks failed after handoff", e)
                }
            }
        }
    }

    private fun registerNetworkCallbacks(connectivityManager: ConnectivityManager) {
        if (networkCallbackRegistered) return
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Could not register the network callback", e)
        }
        updatePrivateDnsState(null)
    }

    private fun unregisterNetworkCallbacks() {
        if (!networkCallbackRegistered) return
        val manager = connectivityManager ?: return
        try {
            manager.unregisterNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Could not unregister the network callback", e)
        }
        networkCallbackRegistered = false
    }

    private fun updatePrivateDnsState(network: Network?) {
        val manager = connectivityManager
            ?: getSystemService(ConnectivityManager::class.java)
            ?: return
        statusHolder.onPrivateDnsState(PrivateDnsDetector.isActive(manager, network))
    }

    // --- notification ------------------------------------------------------

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundNotification(): Boolean {
        return try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not enter the foreground", e)
            stopSelf()
            false
        }
    }

    // startForeground() is the system-required path and works without the
    // notification runtime permission; this refresh is best-effort and stays
    // silent when the user has not granted notification access.
    @SuppressLint("NotificationPermission")
    private fun updateNotification() {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled()) return
            manager.notify(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            Log.w(TAG, "Could not update the notification", e)
        }
    }

    private fun buildNotification(): Notification {
        val status = statusHolder.status.value
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NullRouteVpnService::class.java)
                .setAction(if (status.paused) ACTION_RESUME else ACTION_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nullroute)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(notificationText(status))
            .setContentIntent(contentIntent)
            .addAction(
                R.drawable.ic_nullroute,
                getString(if (status.paused) R.string.action_resume else R.string.action_pause),
                toggleIntent,
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun notificationText(status: VpnStatus): String = when {
        status.paused && status.pauseReason == PauseReason.UPSTREAM_FAILURE ->
            getString(R.string.notification_upstream_failure)

        status.paused -> getString(R.string.notification_paused)
        status.captivePortalActive -> getString(R.string.notification_captive_portal)
        status.privateDnsActive -> getString(R.string.notification_private_dns)
        else -> getString(R.string.notification_protecting, status.blockedQueries)
    }

    companion object {
        private const val TAG = "NullRouteVpnService"

        const val ACTION_START = "io.github.atharvashelkeatwork.nullroute.action.START"
        const val ACTION_STOP = "io.github.atharvashelkeatwork.nullroute.action.STOP"
        const val ACTION_PAUSE = "io.github.atharvashelkeatwork.nullroute.action.PAUSE"
        const val ACTION_RESUME = "io.github.atharvashelkeatwork.nullroute.action.RESUME"
        const val ACTION_RESTART = "io.github.atharvashelkeatwork.nullroute.action.RESTART"

        const val CHANNEL_ID = "nullroute_vpn"
        const val NOTIFICATION_ID = 1001

        private const val MAX_IN_FLIGHT_QUERIES = 64
    }
}
