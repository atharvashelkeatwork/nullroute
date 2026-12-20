package io.github.atharvashelkeatwork.nullroute.ui

/**
 * User-selectable appearance.
 *
 * [SYSTEM] follows the Android dark/light setting and is the default. The
 * dashboard pill cycles SYSTEM -> DARK -> LIGHT -> SYSTEM with a single tap.
 */
enum class ThemeMode(val label: String) {
    SYSTEM("AUTO"),
    DARK("DARK"),
    LIGHT("LIGHT"),
    ;

    fun next(): ThemeMode = entries[(ordinal + 1) % entries.size]

    companion object {
        /** Decodes a persisted value, falling back to [SYSTEM] for missing/garbage data. */
        fun fromStorage(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}
