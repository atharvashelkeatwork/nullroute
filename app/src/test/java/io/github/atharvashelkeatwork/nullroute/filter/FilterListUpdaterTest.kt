package io.github.atharvashelkeatwork.nullroute.filter

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FilterListUpdaterTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val source = FilterListCatalog.OISD
    private val goodList = buildString {
        for (index in 1..12) appendLine("0.0.0.0 ads$index.example.com")
    }

    private fun store() = FilterListStore(temporaryFolder.newFolder("lists"))

    private fun updater(
        store: FilterListStore,
        downloader: FilterListDownloader,
        clock: () -> Long = { 42_000L },
    ) = FilterListUpdater(store, downloader, clock)

    @Test
    fun `successful download installs and stamps the update`() = runBlocking {
        val store = store()
        val result = updater(store, { goodList }).update(source)

        assertTrue(result.success)
        assertEquals(12, result.ruleCount)
        assertEquals(42_000L, result.timestampMillis)
        assertEquals(goodList, store.read(source.id))
    }

    @Test
    fun `download failure keeps the previous list`() = runBlocking {
        val store = store()
        updater(store, { goodList }).update(source)

        val result = updater(store, { throw java.io.IOException("offline") }).update(source)

        assertFalse(result.success)
        assertTrue(result.message.contains("offline"))
        assertEquals(goodList, store.read(source.id))
    }

    @Test
    fun `invalid content is rejected and keeps the previous list`() = runBlocking {
        val store = store()
        updater(store, { goodList }).update(source)

        val result = updater(store, { "<html>captive portal</html>" }).update(source)

        assertFalse(result.success)
        assertEquals(goodList, store.read(source.id))
    }

    @Test
    fun `clock is only consulted on success`() = runBlocking {
        var calls = 0
        val updater = updater(store(), { throw java.io.IOException("down") }) { calls++; 1L }

        updater.update(source)

        assertEquals(0, calls)
    }

    @Test
    fun `updateAll reports every source and keeps going after a failure`() = runBlocking {
        val store = store()
        val sources = listOf(FilterListCatalog.STEVEN_BLACK, FilterListCatalog.OISD)
        val updater = updater(store, { url ->
            if (url == FilterListCatalog.STEVEN_BLACK.url) throw java.io.IOException("nope") else goodList
        })

        val results = updater.updateAll(sources)

        assertEquals(2, results.size)
        assertFalse(results[0].success)
        assertTrue(results[1].success)
        assertNull(store.read(FilterListCatalog.STEVEN_BLACK.id))
        assertTrue(store.read(FilterListCatalog.OISD.id) != null)
    }

    @Test
    fun `cancellation is propagated instead of being reported as a failure`() = runBlocking {
        val updater = updater(store(), { throw CancellationException("cancelled") })

        var thrown: CancellationException? = null
        try {
            updater.update(source)
        } catch (e: CancellationException) {
            thrown = e
        }

        assertEquals("cancelled", thrown?.message)
    }

    @Test
    fun `install failure is surfaced with the store message`() = runBlocking {
        val directory = temporaryFolder.newFolder("lists")
        File(directory, "oisd.txt").mkdirs()
        val store = FilterListStore(directory)

        val result = updater(store, { goodList }).update(source)

        assertFalse(result.success)
        assertTrue(result.message.isNotEmpty())
    }
}
