package io.github.atharvashelkeatwork.nullroute.filter

import java.io.File

/** Reads bundled assets from the module's source tree during JVM unit tests. */
internal object TestAssets {
    fun read(name: String): String {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name"),
        )
        val file = candidates.firstOrNull(File::isFile)
            ?: error("Asset '$name' not found (cwd=${File("").absolutePath})")
        return file.readText()
    }
}
