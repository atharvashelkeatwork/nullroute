package io.github.atharvashelkeatwork.nullroute.filter

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FilterListStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val hostsList = buildString {
        for (index in 1..20) appendLine("0.0.0.0 ads$index.example.com")
    }

    private fun store(minRules: Int = FilterListStore.MIN_RULES) =
        FilterListStore(temporaryFolder.newFolder("lists"), minRules)

    @Test
    fun `install writes the active list and reports the rule count`() {
        val store = store()

        val result = store.install("oisd", hostsList)

        assertTrue(result.installed)
        assertEquals(20, result.ruleCount)
        assertEquals(hostsList, store.read("oisd"))
    }

    @Test
    fun `install counts adguard exceptions too`() {
        val store = store()
        val text = buildString {
            for (index in 1..10) appendLine("||ads$index.example.com^")
            appendLine("@@||safe.example.com^")
        }

        val result = store.install("mixed", text)

        assertTrue(result.installed)
        assertEquals(11, result.ruleCount)
    }

    @Test
    fun `rejected list keeps the previous active file`() {
        val store = store()
        store.install("oisd", hostsList)

        val result = store.install("oisd", "not a filter list\njust an error page\n")

        assertFalse(result.installed)
        assertTrue(result.message.contains("keeping the previous list"))
        assertEquals(hostsList, store.read("oisd"))
    }

    @Test
    fun `invalid id is rejected without touching disk`() {
        val store = store()

        val result = store.install("bad/id", hostsList)

        assertFalse(result.installed)
        assertNull(store.read("bad/id"))
    }

    @Test
    fun `a later install atomically replaces the previous list`() {
        val store = store()
        store.install("oisd", hostsList)
        val replacement = buildString {
            for (index in 1..30) appendLine("0.0.0.0 tracker$index.example.net")
        }

        val result = store.install("oisd", replacement)

        assertTrue(result.installed)
        assertEquals(30, result.ruleCount)
        assertEquals(replacement, store.read("oisd"))
    }

    @Test
    fun `readAll skips ids that were never installed`() {
        val store = store()
        store.install("b-list", hostsList)
        store.install("a-list", hostsList.replace("ads", "adz"))

        val all = store.readAll(setOf("a-list", "b-list", "missing"))

        assertEquals(2, all.size)
        assertEquals(hostsList.replace("ads", "adz"), all[0])
        assertEquals(hostsList, all[1])
    }

    @Test
    fun `remove deletes the active list`() {
        val store = store()
        store.install("oisd", hostsList)

        assertTrue(store.remove("oisd"))
        assertNull(store.read("oisd"))
        assertFalse(store.remove("oisd"))
    }

    @Test
    fun `write failure leaves no temp file behind`() {
        val directory = temporaryFolder.newFolder("lists")
        val store = FilterListStore(directory)
        // The target path is a directory, so the atomic move must fail.
        File(directory, "oisd.txt").mkdirs()

        val result = store.install("oisd", hostsList)

        assertFalse(result.installed)
        assertFalse(File(directory, "oisd.txt.tmp").exists())
    }

    @Test
    fun `short lists below the minimum are rejected`() {
        val store = store(minRules = 5)

        assertFalse(store.install("small", "0.0.0.0 a.example.com\n").installed)
        assertTrue(store.install("small", hostsList).installed)
    }
}
