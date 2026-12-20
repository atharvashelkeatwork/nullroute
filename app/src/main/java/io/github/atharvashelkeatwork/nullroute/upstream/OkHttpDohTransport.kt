package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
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

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("DoH request to $url failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("DoH response from $url had no body")
                body.bytes()
            }
        }

    companion object {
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
                .retryOnConnectionFailure(true)
                .build()
        }
    }
}
