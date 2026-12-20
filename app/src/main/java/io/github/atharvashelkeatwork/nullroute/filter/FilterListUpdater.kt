package io.github.atharvashelkeatwork.nullroute.filter

import kotlinx.coroutines.CancellationException

/** Fetches a list body; production uses OkHttp, tests use a lambda. */
fun interface FilterListDownloader {
    suspend fun download(url: String): String
}

/**
 * Downloads and installs remote lists.
 *
 * A list is only "updated" when the whole chain succeeds: download, parse and
 * atomic install. Any failure leaves the previous active list untouched and is
 * reported back to the caller instead of thrown.
 */
class FilterListUpdater(
    private val store: FilterListStore,
    private val downloader: FilterListDownloader,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    data class UpdateResult(
        val source: FilterListSource,
        val success: Boolean,
        val ruleCount: Int = 0,
        val timestampMillis: Long = 0L,
        val message: String = "",
    )

    suspend fun update(source: FilterListSource): UpdateResult {
        val text = try {
            downloader.download(source.url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return UpdateResult(source, false, message = "Download failed: ${e.message}")
        }

        val install = store.install(source.id, text)
        return if (install.installed) {
            UpdateResult(
                source = source,
                success = true,
                ruleCount = install.ruleCount,
                timestampMillis = clock(),
                message = install.message,
            )
        } else {
            UpdateResult(source, false, message = install.message)
        }
    }

    suspend fun updateAll(sources: List<FilterListSource>): List<UpdateResult> =
        sources.map { update(it) }
}
