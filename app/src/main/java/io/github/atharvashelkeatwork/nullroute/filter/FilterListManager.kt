package io.github.atharvashelkeatwork.nullroute.filter

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Progress of the background filter-list sync, observed by the UI. */
data class FilterSyncState(
    val syncing: Boolean = false,
    val ruleCount: Int = 0,
    val message: String? = null,
)

/**
 * Wires the download-backed list feature together on Android: preferences,
 * atomic storage, HTTP fetching and the record of successful installs.
 *
 * Updates are serialized process-wide so the first-launch sync, the VPN start
 * sync and a manual "Update now" can never write the same list concurrently.
 */
class FilterListManager(
    context: Context,
    private val catalog: List<FilterListSource> = FilterListCatalog.ALL,
) {

    private val appContext = context.applicationContext
    val preferences = FilterListPreferences(appContext)
    val store = FilterListStore(filterListDirectory(appContext))

    private val client = OkHttpClient()

    private val bundledRuleCount: Int by lazy {
        runCatching {
            appContext.assets.open(BUNDLED_LIST).bufferedReader().use { reader ->
                val parsed = FilterRuleParser.parse(reader.lineSequence())
                parsed.blocked.size + parsed.exceptions.size
            }
        }.getOrDefault(0)
    }

    private val _syncState = MutableStateFlow(
        FilterSyncState(ruleCount = installedRuleCount()),
    )
    val syncState: StateFlow<FilterSyncState> = _syncState.asStateFlow()

    fun sources(): List<FilterListSource> = catalog

    fun setEnabled(id: String, enabled: Boolean) {
        preferences.setEnabled(id, enabled)
        _syncState.update { it.copy(ruleCount = installedRuleCount()) }
    }

    /** True when every enabled list already has rules on disk. */
    fun hasDownloadedLists(): Boolean =
        preferences.enabledIds.all { store.contains(it) }

    /**
     * Exact number of rules currently active: every successfully installed
     * remote list plus the bundled fallback list.
     */
    fun installedRuleCount(): Int {
        val downloaded = preferences.enabledIds.sumOf { preferences.ruleCount(it) }
        return downloaded + bundledRuleCount
    }

    /**
     * Downloads the enabled lists when only the bundled fallback is present.
     * Called on first app launch and first VPN start; safe to call repeatedly.
     */
    suspend fun ensureInitialSync() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val missing = preferences.enabledIds.filterNot(store::contains).toSet()
            if (missing.isEmpty()) return@withLock
            _syncState.update {
                it.copy(syncing = true, message = "Downloading filter lists…")
            }
            try {
                val results = updateLocked(missing)
                val installed = results.count { it.success }
                val rules = results.filter { it.success }.sumOf { it.ruleCount }
                _syncState.update {
                    FilterSyncState(
                        syncing = false,
                        ruleCount = installedRuleCount(),
                        message = if (installed > 0) {
                            "Synced $installed list(s), $rules rules"
                        } else {
                            "Filter sync failed; bundled rules stay active"
                        },
                    )
                }
            } finally {
                _syncState.update { it.copy(syncing = false) }
            }
        }
    }

    /**
     * Updates every enabled list. Results are recorded only on success, so the
     * UI keeps showing the old list's metadata after a failed refresh.
     */
    suspend fun update(
        enabledIds: Set<String> = preferences.enabledIds,
    ): List<FilterListUpdater.UpdateResult> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            _syncState.update { it.copy(syncing = true, message = null) }
            try {
                updateLocked(enabledIds).also { results ->
                    _syncState.update {
                        FilterSyncState(
                            syncing = false,
                            ruleCount = installedRuleCount(),
                            message = syncMessage(results),
                        )
                    }
                }
            } finally {
                _syncState.update { it.copy(syncing = false) }
            }
        }
    }

    private suspend fun updateLocked(
        enabledIds: Set<String>,
    ): List<FilterListUpdater.UpdateResult> {
        val sources = catalog.filter { it.id in enabledIds }
        if (sources.isEmpty()) return emptyList()

        val updater = FilterListUpdater(
            store = store,
            downloader = FilterListDownloader { url -> download(url) },
        )
        val results = updater.updateAll(sources)
        for (result in results) {
            if (result.success) {
                preferences.recordInstall(
                    result.source.id,
                    result.timestampMillis,
                    result.ruleCount,
                )
            }
        }
        return results
    }

    private fun syncMessage(results: List<FilterListUpdater.UpdateResult>): String? {
        if (results.isEmpty()) return "Enable a list first"
        val failures = results.count { !it.success }
        return if (failures == 0) {
            val rules = results.sumOf { it.ruleCount }
            "Updated ${results.size} list(s), $rules rules"
        } else {
            "$failures of ${results.size} list(s) failed; previous rules stay active"
        }
    }

    private suspend fun download(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty response body")
            if (body.contentLength() > MAX_LIST_BYTES) throw IOException("List is too large")
            val text = body.string()
            if (text.length > MAX_LIST_BYTES) throw IOException("List is too large")
            text
        }
    }

    companion object {
        private const val USER_AGENT = "nullroute/1.0 (Android)"
        private const val MAX_LIST_BYTES = 50L * 1024 * 1024
        private const val BUNDLED_LIST = "default_blocklist.txt"

        /** Serializes list installs across every manager instance in the process. */
        private val syncMutex = Mutex()

        fun filterListDirectory(context: Context): File =
            File(context.applicationContext.filesDir, "filter_lists")
    }
}
