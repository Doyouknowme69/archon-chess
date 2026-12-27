package com.archon.chess.openings

import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import java.io.File

/**
 * Loads the 78 hand-annotated curated opening courses from
 * `android/app/src/main/assets/curated_openings.json` using a zero-dependency
 * Kotlin parser so Kotlin compilation stays ultra-fast and JVM unit tests
 * need no Android SDK mocks.
 */
object OpeningCourseRepository {

    @Volatile
    private var loadedCourses: List<OpeningCourse>? = null

    @Volatile
    private var diskProbeDone: Boolean = false

    val courses: List<OpeningCourse>
        get() = loadedCourses ?: if (diskProbeDone) emptyList() else loadFallbackFromDisk()

    val totalLineCount: Int
        get() = courses.sumOf { it.lines.size }

    fun loadFromJson(jsonText: String): List<OpeningCourse> {
        val parsed = runCatching { parseCuratedJson(jsonText) }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) {
            loadedCourses = parsed
            diskProbeDone = true
        }
        return courses
    }

    /** Used by JVM unit tests when Android `AssetManager` is unavailable. */
    private fun loadFallbackFromDisk(): List<OpeningCourse> {
        diskProbeDone = true
        val candidates = listOf(
            File("src/main/assets/curated_openings.json"),
            File("app/src/main/assets/curated_openings.json"),
            File("android/app/src/main/assets/curated_openings.json")
        )
        val file = candidates.firstOrNull { it.exists() } ?: return emptyList()
        val parsed = runCatching { parseCuratedJson(file.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
        loadedCourses = parsed
        return parsed
    }

    fun masteredCourseCount(masteredLineIds: Set<String>): Int =
        courses.count { course -> course.lines.all { it.id in masteredLineIds } }

    fun filterCourses(side: Color, category: OpeningCategory?): List<OpeningCourse> =
        courses.filter { it.side == side && (category == null || it.category == category) }

    fun filterCourses(side: Color, filter: OpeningFilterOption): List<OpeningCourse> =
        courses.filter { c ->
            c.side == side && when (filter) {
                OpeningFilterOption.ALL -> true
                OpeningFilterOption.OPENINGS -> c.category == OpeningCategory.OPENING
                OpeningFilterOption.GAMBITS -> c.category == OpeningCategory.GAMBIT
                OpeningFilterOption.TRAPS -> c.category == OpeningCategory.TRAP
                OpeningFilterOption.VIRAL -> c.isViral
            }
        }

    fun featuredGambit(side: Color): OpeningCourse? =
        if (side == Color.WHITE) {
            courses.firstOrNull { it.id == "alien_gambit" } ?: courses.firstOrNull()
        } else {
            courses.firstOrNull { it.id == "stafford_gambit" } ?: courses.firstOrNull()
        }

    fun keyPreviewPosition(course: OpeningCourse): Pair<ChessPosition, String?> {
        val line = course.lines.firstOrNull() ?: return ChessPosition.startpos() to null
        var pos = ChessPosition.startpos()
        var lastUci: String? = null
        for (step in line.steps) {
            val mv = pos.parseUci(step.uci) ?: break
            pos = pos.makeMoveCopy(mv)
            lastUci = step.uci
        }
        return pos to lastUci
    }

    // Minimal zero-dependency recursive JSON parser for `curated_openings.json`.
    internal fun parseCuratedJson(json: String): List<OpeningCourse> {
        val root = JsonReader(json).readValue() as? List<*> ?: return emptyList()
        val out = ArrayList<OpeningCourse>(root.size)
        for (item in root) {
            val map = item as? Map<*, *> ?: continue
            val id = map["id"] as? String ?: continue
            val title = map["t"] as? String ?: continue
            val eco = map["e"] as? String ?: ""
            val side = if ((map["side"] as? String) == "b") Color.BLACK else Color.WHITE
            val cat = when (map["c"] as? String) {
                "GAMBIT" -> OpeningCategory.GAMBIT
                "TRAP" -> OpeningCategory.TRAP
                else -> OpeningCategory.OPENING
            }
            val diff = map["d"] as? String ?: "Club"
            val tag = map["tag"] as? String ?: ""
            val axStr = (map["ax"] as? String)?.removePrefix("0x")?.removePrefix("0X") ?: "FFE6B85C"
            val accentHex = axStr.toLongOrNull(16) ?: 0xFFE6B85CL
            val viral = (map["v"] as? Boolean) ?: false

            val rawLines = map["lines"] as? List<*> ?: emptyList<Any>()
            val lines = ArrayList<OpeningLine>(rawLines.size)
            for (l in rawLines) {
                val lm = l as? Map<*, *> ?: continue
                val lid = lm["id"] as? String ?: continue
                val lt = lm["t"] as? String ?: "Main Line"
                val ls = lm["s"] as? String ?: ""
                val lp = lm["p"] as? String ?: ""
                val rawSteps = lm["steps"] as? List<*> ?: emptyList<Any>()
                val steps = ArrayList<OpeningStep>(rawSteps.size)
                for (st in rawSteps) {
                    val sm = st as? Map<*, *> ?: continue
                    val u = sm["u"] as? String ?: continue
                    val n = sm["n"] as? String ?: ""
                    steps.add(OpeningStep(u, n))
                }
                if (steps.isNotEmpty()) lines.add(OpeningLine(lid, lt, ls, steps, lp))
            }
            if (lines.isNotEmpty()) {
                out.add(OpeningCourse(id, title, eco, side, cat, diff, tag, accentHex, lines, viral))
            }
        }
        return out
    }

    private class JsonReader(private val src: String) {
        private var pos = 0

        fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // '{'
            skipWs()
            if (pos < src.length && src[pos] == '}') { pos++; return map }
            while (pos < src.length) {
                skipWs()
                val key = readString()
                skipWs()
                if (pos < src.length && src[pos] == ':') pos++
                map[key] = readValue()
                skipWs()
                when (src.getOrNull(pos)) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> return map
                }
            }
            return map
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // '['
            skipWs()
            if (pos < src.length && src[pos] == ']') { pos++; return list }
            while (pos < src.length) {
                list.add(readValue())
                skipWs()
                when (src.getOrNull(pos)) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> return list
                }
            }
            return list
        }

        private fun readString(): String {
            val sb = StringBuilder()
            pos++ // opening '"'
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') break
                if (c == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val code = src.substring(pos, pos + 4).toIntOrNull(16)
                                if (code != null) sb.append(code.toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Double {
            val start = pos
            while (pos < src.length && src[pos] in "-+0123456789.eE") pos++
            return src.substring(start, pos).toDoubleOrNull() ?: 0.0
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
