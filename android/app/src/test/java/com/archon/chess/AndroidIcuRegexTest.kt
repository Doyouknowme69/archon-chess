package com.archon.chess

import java.io.File
import java.util.regex.Pattern
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards against Android ICU regex incompatibilities (`PatternSyntaxException`)
 * that desktop HotSpot JVM tests silently accept.
 */
class AndroidIcuRegexTest {

    @Test
    fun allMainSourceRegexesEscapeLiteralBracesAndBracketsForAndroidIcu() {
        val srcCandidates = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
            File("android/app/src/main/java")
        )
        val srcRoot = srcCandidates.firstOrNull { it.isDirectory }
        assertTrue("src/main/java directory must exist", srcRoot != null)

        val violations = ArrayList<String>()
        var checked = 0

        srcRoot!!.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText(Charsets.UTF_8)
                for (rawPattern in extractKotlinRegexLiterals(text)) {
                    val pattern = rawPattern.replace(INTERP_REGEX, "key")
                    checked++
                    try {
                        Pattern.compile(pattern)
                    } catch (e: Exception) {
                        violations.add("${file.name}: compile failed for '$pattern': ${e.message}")
                        continue
                    }
                    findIcuIssues(pattern)?.let { issue ->
                        violations.add("${file.name}: $issue in '$pattern'")
                    }
                }
            }

        assertTrue("Expected >= 25 regex literals scanned, found $checked", checked >= 25)
        assertTrue("Android ICU regex violations:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    private companion object {
        val INTERP_REGEX = Regex("\\$[A-Za-z_][A-Za-z0-9_]*")
    }

    private fun extractKotlinRegexLiterals(source: String): List<String> {
        val out = ArrayList<String>()
        var idx = 0
        val marker = "Regex(\""
        while (idx < source.length) {
            val start = source.indexOf(marker, idx)
            if (start == -1) break
            var i = start + marker.length
            val sb = StringBuilder()
            while (i < source.length) {
                val ch = source[i]
                if (ch == '\\' && i + 1 < source.length) {
                    val next = source[i + 1]
                    when (next) {
                        '\\' -> sb.append('\\')
                        '"' -> sb.append('"')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '$' -> sb.append('$')
                        else -> sb.append('\\').append(next)
                    }
                    i += 2
                } else if (ch == '"') {
                    i++
                    break
                } else {
                    sb.append(ch)
                    i++
                }
            }
            out.add(sb.toString())
            idx = i
        }
        return out
    }

    private fun findIcuIssues(pattern: String): String? {
        var inCharClass = false
        var i = 0
        val quantifier = Regex("^\\{\\d+(?:,\\d*)?\\}")
        while (i < pattern.length) {
            val ch = pattern[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (inCharClass) {
                when (ch) {
                    ']' -> inCharClass = false
                    '[', '{', '}' -> return "unescaped '$ch' inside character class at index $i"
                }
                i++
                continue
            }
            when (ch) {
                '[' -> inCharClass = true
                ']' -> return "unescaped ']' outside character class at index $i"
                '{' -> {
                    val m = quantifier.find(pattern.substring(i))
                    if (m != null) {
                        i += m.value.length
                        continue
                    }
                    return "unescaped '{' outside quantifier at index $i"
                }
                '}' -> return "unescaped '}' outside quantifier at index $i"
            }
            i++
        }
        return null
    }
}
