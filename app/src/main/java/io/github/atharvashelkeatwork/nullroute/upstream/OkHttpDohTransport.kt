package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * [DohTransport] backed by OkHttp.
 *
 * The query is POSTed as `application/dns-message` exactly as RFC 8484
 * describes. Every socket OkHttp opens is protected from the VPN by the
 * caller (the tun service added in M4) so upstream traffic never loops back into
 * the TUN interface.
 */
class OkHttpDohTransport(
    private val client: OkHttpClient = defaultClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DohTransport {

    override suspend fun post(url: String, dnsQuery: ByteArray): ByteArray =
        withContext(ioDispatcher) {
            val request = Request.Builder()
                .url(url)
                .header(ACCEPT_HEADER, DNS_MESSAGE)
                .post(dnsQuery.toRequestBody(DNS_MESSAGE_MEDIA_TYPE))
                .build()

            val call = client.newCall(request)
            // Coroutine cancellation (withTimeout in UpstreamDnsClient) must
            // actually abort the blocking OkHttp call, otherwise timed-out
            // calls keep occupying IO threads and burn the retry budget.
            val cancellationHandler = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause is kotlinx.coroutines.CancellationException) call.cancel()
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("DoH request to $url failed: HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("DoH response from $url had no body")
                    readBounded(body)
                }
            } finally {
                cancellationHandler?.dispose()
            }
        }

    private fun readBounded(body: okhttp3.ResponseBody): ByteArray {
        if (body.contentLength() > MAX_DOH_RESPONSE_BYTES) {
            throw IOException("DoH response exceeds $MAX_DOH_RESPONSE_BYTES bytes")
        }
        body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream(1024)
            val buffer = ByteArray(1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_DOH_RESPONSE_BYTES) {
                    throw IOException("DoH response exceeds $MAX_DOH_RESPONSE_BYTES bytes")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    companion object {
        /** DNS responses are a few KB; anything past this is not a DNS answer. */
        const val MAX_DOH_RESPONSE_BYTES = 64 * 1024

        const val DNS_MESSAGE = "application/dns-message"
        const val ACCEPT_HEADER = "Accept"
        private val DNS_MESSAGE_MEDIA_TYPE = DNS_MESSAGE.toMediaType()

        /**
         * Client whose connect/read/write and overall call timeout are all
         * bounded by [timeoutMillis] (the anti-brick invariant caps this at
         * 2500 ms).
         */
        fun defaultClient(timeoutMillis: Long = UpstreamDnsClient.DEFAULT_TIMEOUT_MS): OkHttpClient {
            val bounded = timeoutMillis.coerceIn(1L, UpstreamDnsClient.MAX_TIMEOUT_MS)
            return OkHttpClient.Builder()
                .connectTimeout(bounded, TimeUnit.MILLISECONDS)
                .readTimeout(bounded, TimeUnit.MILLISECONDS)
                .writeTimeout(bounded, TimeUnit.MILLISECONDS)
                .callTimeout(bounded, TimeUnit.MILLISECONDS)
                // No silent retry inside one call: UpstreamDnsClient already
                // falls back to secondary DoH/UDP within the same 2500 ms
                // anti-brick budget, and an in-call retry would waste it all
                // re-trying a dead resolver.
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
