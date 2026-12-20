package io.github.atharvashelkeatwork.nullroute.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryLogStoreTest {

    private var now = 1_000L

    private fun store(maxEntries: Int = 500) = QueryLogStore(maxEntries) { now }

    @Test
    fun `newest entries come first`() {
        val store = store()
        store.record("ads.example.com", QueryLogOutcome.BLOCKED)
        now = 2_000
        store.record("safe.example.com", QueryLogOutcome.ALLOWED)

        val entries = store.entries.value
        assertEquals(listOf("safe.example.com", "ads.example.com"), entries.map { it.domain })
    }

    @Test
    fun `records outcome detail and timestamp`() {
        val store = store()
        store.record("ads.example.com", QueryLogOutcome.BLOCKED, "BLOCKLIST")

        val entry = store.entries.value.single()
        assertEquals(QueryLogOutcome.BLOCKED, entry.outcome)
        assertEquals("BLOCKLIST", entry.detail)
        assertEquals(now, entry.timestampMillis)
        assertTrue(entry.id > 0)
    }

    @Test
    fun `ids keep increasing`() {
        val store = store()
        store.record("a.example.com", QueryLogOutcome.ALLOWED)
        store.record("b.example.com", QueryLogOutcome.ALLOWED)

        val ids = store.entries.value.map { it.id }
        assertEquals(2, ids.distinct().size)
        assertTrue(ids.max() > ids.min())
    }

    @Test
    fun `domain is normalized to lowercase`() {
        val store = store()
        store.record("Ads.Example.COM", QueryLogOutcome.BLOCKED)

        assertEquals("ads.example.com", store.entries.value.single().domain)
    }

    @Test
    fun `buffer is capped at maxEntries`() {
        val store = store(maxEntries = 3)
        repeat(6) { index -> store.record("host$index.example.com", QueryLogOutcome.ALLOWED) }

        val entries = store.entries.value
        assertEquals(3, entries.size)
        assertEquals("host5.example.com", entries.first().domain)
        assertEquals("host3.example.com", entries.last().domain)
    }

    @Test
    fun `clear empties the log`() {
        val store = store()
        store.record("ads.example.com", QueryLogOutcome.BLOCKED)
        store.clear()

        assertTrue(store.entries.value.isEmpty())
    }

    @Test
    fun `filter searches domains case-insensitively`() {
        val store = store()
        store.record("ads.example.com", QueryLogOutcome.BLOCKED)
        store.record("tracker.example.net", QueryLogOutcome.BLOCKED)
        store.record("safe.example.com", QueryLogOutcome.ALLOWED)

        val result = QueryLogStore.filter(store.entries.value, "EXAMPLE")

        assertEquals(3, result.size)
        assertEquals(1, QueryLogStore.filter(store.entries.value, "ads.").size)
    }

    @Test
    fun `filter narrows by outcome`() {
        val store = store()
        store.record("ads.example.com", QueryLogOutcome.BLOCKED)
        store.record("safe.example.com", QueryLogOutcome.ALLOWED)
        store.record("down.example.com", QueryLogOutcome.FAILED)

        val blocked = QueryLogStore.filter(store.entries.value, "", QueryLogOutcome.BLOCKED)
        assertEquals(listOf("ads.example.com"), blocked.map { it.domain })
        assertEquals(3, QueryLogStore.filter(store.entries.value, "").size)
    }

    @Test
    fun `blank query matches everything`() {
        val store = store()
        store.record("ads.example.com", QueryLogOutcome.BLOCKED)

        assertEquals(1, QueryLogStore.filter(store.entries.value, "   ").size)
    }
}
