package com.adshield.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the manifest settings that keep the YouTube tab alive:
 * rotation must not recreate MainActivity while a video is playing.
 */
class MainActivityManifestTest {

    private val manifest: String by lazy {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        val file = candidates.firstOrNull(File::isFile)
            ?: error("AndroidManifest.xml not found (cwd=${File("").absolutePath})")
        file.readText()
    }

    @Test
    fun `MainActivity declares every config change needed for rotation`() {
        val activity = Regex("<activity[^>]*\\.MainActivity[^>]*>")
            .find(manifest)?.value
            ?: error("MainActivity declaration missing")
        val configChanges = Regex("android:configChanges=\"([^\"]+)\"")
            .find(activity)?.groupValues?.get(1)
            ?: error("android:configChanges missing on MainActivity")
        val declared = configChanges.split('|').toSet()

        for (required in listOf(
            "orientation",
            "screenSize",
            "smallestScreenSize",
            "screenLayout",
            "keyboardHidden",
        )) {
            assertTrue("MainActivity must handle $required", required in declared)
        }
    }

    @Test
    fun `application enables hardware acceleration for the WebView`() {
        assertTrue(
            manifest.contains("android:hardwareAccelerated=\"true\""),
        )
    }
}
