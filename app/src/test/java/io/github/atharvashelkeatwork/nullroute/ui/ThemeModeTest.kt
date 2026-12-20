package io.github.atharvashelkeatwork.nullroute.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {

    @Test
    fun `missing or unknown storage falls back to system`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("MAGENTA"))
    }

    @Test
    fun `every mode round trips through its persisted name`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, ThemeMode.fromStorage(mode.name))
        }
    }

    @Test
    fun `pill cycles system dark light and back to system`() {
        assertEquals(ThemeMode.DARK, ThemeMode.SYSTEM.next())
        assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.next())
        assertEquals(ThemeMode.SYSTEM, ThemeMode.LIGHT.next())
    }

    @Test
    fun `labels match the design pill copy`() {
        assertEquals("AUTO", ThemeMode.SYSTEM.label)
        assertEquals("DARK", ThemeMode.DARK.label)
        assertEquals("LIGHT", ThemeMode.LIGHT.label)
    }
}
