package com.adshield.app.filter

import android.content.Context
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Wires the download-backed list feature together on Android: preferences,
 * atomic storage, HTTP fetching and the record of successful installs.
 */
class FilterListManager(
    context: Context,
    private val catalog: List<FilterListSource> = FilterListCatalog.ALL,
) {

    private val appContext = context.applicationContext
    val preferences = FilterListPreferences(appContext)
    val store = FilterListStore(filterListDirectory(appContext))

    private val client = OkHttpClient()

    fun sources(): List<FilterListSource> = catalog

    fun setEnabled(id: String, enabled: Boolean) = preferences.setEnabled(id, enabled)

    /**
     * Updates every enabled list. Results are recorded only on success, so the
     * UI keeps showing the old list's metadata after a failed refresh.
     */
    suspend fun update(enabledIds: Set<String> = preferences.enabledIds): List<FilterListUpdater.UpdateResult> =
        withContext(Dispatchers.IO) {
            val sources = catalog.filter { it.id in enabledIds }
            if (sources.isEmpty()) return@withContext emptyList()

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
            results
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
            body.string()
        }
    }

    companion object {
        private const val USER_AGENT = "AdShield/1.0 (Android)"
        private const val MAX_LIST_BYTES = 50L * 1024 * 1024

        fun filterListDirectory(context: Context): File =
            File(context.applicationContext.filesDir, "filter_lists")
    }
}
