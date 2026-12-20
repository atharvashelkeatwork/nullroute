package io.github.atharvashelkeatwork.nullroute.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppListFilterTest {

    private val apps = listOf(
        InstalledApp("com.bank.app", "Example Bank", isSystemApp = false),
        InstalledApp("com.example.chat", "Chat", isSystemApp = false),
        InstalledApp("com.android.settings", "Settings", isSystemApp = true),
    )

    @Test
    fun `blank query returns every app`() {
        assertEquals(apps, AppListFilter.filter(apps, ""))
        assertEquals(apps, AppListFilter.filter(apps, "   "))
    }

    @Test
    fun `matches labels case-insensitively`() {
        val result = AppListFilter.filter(apps, "bank")

        assertEquals(listOf("com.bank.app"), result.map { it.packageName })
    }

    @Test
    fun `matches package names`() {
        val result = AppListFilter.filter(apps, "ANDROID.SETTINGS")

        assertEquals(listOf("com.android.settings"), result.map { it.packageName })
    }

    @Test
    fun `query is trimmed`() {
        assertEquals(1, AppListFilter.filter(apps, "  chat  ").size)
    }

    @Test
    fun `no match returns an empty list`() {
        assertTrue(AppListFilter.filter(apps, "does-not-exist").isEmpty())
    }
}
