package com.personalmonitor.healthtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 本地闸门：主源码里绝不能出现 Room 的 destructive fallback。
 *
 * 为什么不用真名写字面量：CI 的 `grep -rn ... app/src` 会把测试文件本身也算进去，
 * 直接写出来会让守卫「自己举报自己」。这里用字符串拼接，扫描目标仍是同一个词。
 */
class DestructiveMigrationForbiddenTest {
    private val forbidden = "fallbackToDestructive" + "Migration"

    @Test
    fun `主源码中不存在 destructive fallback`() {
        val sources = locateMainSources()
        val scannedFiles =
            sources
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .toList()
        assertTrue("应扫描到主源码文件，实际=${scannedFiles.size}", scannedFiles.size >= 30)

        val offenders =
            scannedFiles
                .filter { it.readText().contains(forbidden) }
                .map { it.relativeTo(sources).invariantSeparatorsPath }
                .sorted()

        assertEquals(
            "禁止使用 destructive fallback（升级会清库）：$offenders",
            emptyList<String>(),
            offenders,
        )
    }

    private fun locateMainSources(): File {
        val workingDirectory = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val candidates =
            listOf(
                File(workingDirectory, "src/main/java"),
                File(workingDirectory, "app/src/main/java"),
            )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("找不到主源码目录，user.dir=$workingDirectory")
    }
}
