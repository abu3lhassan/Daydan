package com.abu3lhassan.daydan

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Fails when an old ShareAdd name, the template package, or an old palette colour is left in the sources. */
class BrandSweepTest {

    private val checkPalette = true

    private val nameTokens = listOf("shareadd", "com.example")
    private val oldHexes = listOf(
        "07080D", "151823", "00E5C0", "19E0C6", "9D7CFF", "B695FF", "B69CFF", "5B35D5", "7C4DFF", "9F82FF", "00CDB8"
    )
    // the legacy backup reader must still name the old format
    private val allowed = setOf("LegacyFormats.kt", "BrandSweepTest.kt")

    @Test
    fun noLegacyBrandLeftInSources() {
        val roots = listOf("src/main", "src/test", "src/androidTest").map { File(it) }.filter { it.exists() }
        assertTrue("run from the app module directory", roots.isNotEmpty())
        val tokens = nameTokens + if (checkPalette) oldHexes else emptyList()
        val hits = mutableListOf<String>()
        roots.flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml", "kts") }.toList() }
            .filter { it.name !in allowed }
            .forEach { file ->
                file.readLines().forEachIndexed { i, line ->
                    tokens.filter { line.contains(it, ignoreCase = true) }.forEach { hits += "${file.path}:${i + 1}: $it" }
                }
            }
        File("build.gradle.kts").takeIf { it.exists() }?.readLines()?.forEachIndexed { i, line ->
            tokens.filter { line.contains(it, ignoreCase = true) }.forEach { hits += "build.gradle.kts:${i + 1}: $it" }
        }
        assertTrue("old brand left:\n" + hits.joinToString("\n"), hits.isEmpty())
    }
}
