package io.github.atharvashelkeatwork.nullroute

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards manifest settings that keep MainActivity stable across rotation and
 * verifies the UPI/banking compatibility invariants.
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
    fun `application enables hardware acceleration`() {
        assertTrue(
            manifest.contains("android:hardwareAccelerated=\"true\""),
        )
    }

    @Test
    fun `manifest declares no accessibility service`() {
        assertFalse(manifest.contains("AccessibilityService"))
        assertFalse(manifest.contains("BIND_ACCESSIBILITY_SERVICE"))
    }

    @Test
    fun `manifest does not request notification permission`() {
        assertFalse(manifest.contains("POST_NOTIFICATIONS"))
    }

    @Test
    fun `manifest uses adaptive launcher icons`() {
        assertTrue(manifest.contains("android:icon=\"@mipmap/ic_launcher\""))
        assertTrue(manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""))
    }

    @Test
    fun `boot receiver listens for BOOT_COMPLETED`() {
        val receiver = Regex("<receiver[^>]*\\.VpnBootReceiver[^>]*>.*?</receiver>", RegexOption.DOT_MATCHES_ALL)
            .find(manifest)?.value
            ?: error("VpnBootReceiver declaration missing")
        assertTrue(receiver.contains("android.intent.action.BOOT_COMPLETED"))
        assertTrue(receiver.contains("android.intent.action.MY_PACKAGE_REPLACED"))
        assertTrue(receiver.contains("android.intent.action.QUICKBOOT_POWERON"))
        assertTrue(receiver.contains("android:exported=\"true\""))
        assertTrue(manifest.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
    }

    @Test
    fun `VPN service declares boot-safe foreground service types and permissions`() {
        val service = Regex("<service[^>]*\\.NullRouteVpnService[^>]*>.*?</service>", RegexOption.DOT_MATCHES_ALL)
            .find(manifest)?.value
            ?: error("NullRouteVpnService declaration missing")
        assertTrue(service.contains("android:foregroundServiceType=\"systemExempted|specialUse\""))
        assertTrue(service.contains("PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED"))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_SPECIAL_USE"))
    }

    @Test
    fun `launcher icons contain no legacy bitmap mipmaps`() {
        val res = listOf(File("src/main/res"), File("app/src/main/res"))
            .firstOrNull(File::isDirectory)
            ?: error("Android res directory not found (cwd=${File("").absolutePath})")
        val bitmapMipmaps = res.walkTopDown()
            .filter(File::isFile)
            .filter { it.parentFile?.name?.startsWith("mipmap") == true }
            .filter { it.extension.lowercase() in setOf("png", "webp", "jpg", "jpeg") }
            .toList()

        assertTrue(
            "Legacy bitmap launcher icons conflict with adaptive icons: $bitmapMipmaps",
            bitmapMipmaps.isEmpty(),
        )
    }
}
