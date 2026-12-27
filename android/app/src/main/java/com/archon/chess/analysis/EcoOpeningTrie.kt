package com.archon.chess.analysis

import androidx.compose.runtime.Immutable
import com.archon.chess.engine.Color

enum class EcoCategory(val code: String, val label: String) {
    OPENING("O", "Opening"),
    GAMBIT("G", "Gambit"),
    TRAP("T", "Trap"),
    DEFENSE("D", "Defense"),
    ATTACK("A", "Attack");

    companion object {
        fun fromCode(code: String): EcoCategory =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OPENING
    }
}

@Immutable
data class EcoEntry(
    val eco: String,
    val name: String,
    val movesUci: List<String>,
    val side: Color = Color.WHITE,
    val category: EcoCategory = EcoCategory.OPENING
)

data class ExplorerMove(
    val uci: String,
    val lineCount: Int,
    val sampleOpening: String,
    val sampleEco: String
)

/**
 * Compact move-sequence Trie & searchable catalog for the bundled CC0 World Opening
 * Encyclopedia (`assets/eco_openings.json`, 3,865 named lines).
 * Pure Kotlin zero-dependency parser so JVM unit tests run with no Android SDK mocks.
 */
class EcoOpeningTrie {
    private class Node {
        var entry: EcoEntry? = null
        var lineCount: Int = 0
        val children = HashMap<String, Node>(4)
    }

    private val root = Node()
    private val allEntries = ArrayList<EcoEntry>(4000)

    val entries: List<EcoEntry> get() = allEntries
    var entryCount: Int = 0
        private set

    fun insert(entry: EcoEntry) {
        var node = root
        node.lineCount++
        for (uci in entry.movesUci) {
            node = node.children.getOrPut(uci) { Node() }
            node.lineCount++
        }
        node.entry = entry
        allEntries.add(entry)
        entryCount++
    }

    /** Returns the deepest matching named ECO opening along [movesUci], or null if out of book. */
    fun findOpening(movesUci: List<String>): EcoEntry? {
        var node = root
        var best: EcoEntry? = null
        for (uci in movesUci) {
            node = node.children[uci] ?: break
            if (node.entry != null) best = node.entry
        }
        return best
    }

    /** Returns the exact ply count (prefix length) covered by the ECO opening tree. */
    fun bookDepth(movesUci: List<String>): Int {
        var node = root
        var depth = 0
        for (uci in movesUci) {
            node = node.children[uci] ?: break
            depth++
        }
        return depth
    }

    /** Returns true if the move sequence ending at [movesUci] exists in the opening book. */
    fun isBookPosition(movesUci: List<String>): Boolean {
        if (movesUci.isEmpty()) return true
        var node = root
        for (uci in movesUci) {
            node = node.children[uci] ?: return false
        }
        return true
    }

    /** Lists popular book continuations from [movesUci] for the offline Opening Explorer. */
    fun continuations(movesUci: List<String>, maxResults: Int = 10): List<ExplorerMove> {
        var node = root
        for (uci in movesUci) {
            node = node.children[uci] ?: return emptyList()
        }
        return node.children.entries
            .sortedByDescending { it.value.lineCount }
            .take(maxResults)
            .map { (uci, child) ->
                val sample = findFirstEntry(child)
                ExplorerMove(
                    uci = uci,
                    lineCount = child.lineCount,
                    sampleOpening = sample?.name ?: "",
                    sampleEco = sample?.eco ?: ""
                )
            }
    }

    /** Instant offline search across all bundled 3,865 ECO opening names & ECO codes. */
    fun searchByQuery(query: String, maxResults: Int = 20): List<EcoEntry> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val matches = ArrayList<EcoEntry>(maxResults)
        for (e in allEntries) {
            if (e.name.lowercase().contains(q) || e.eco.lowercase().contains(q)) {
                matches.add(e)
                if (matches.size >= maxResults) break
            }
        }
        return matches
    }

    /**
     * Full World Encyclopedia filter for 60 FPS LazyColumn browsing (no cap on browse results).
     */
    fun filterEncyclopedia(
        query: String = "",
        side: Color? = null,
        category: EcoCategory? = null,
        ecoVolume: Char? = null
    ): List<EcoEntry> {
        val q = query.trim().lowercase()
        val vol = ecoVolume?.uppercaseChar()
        return allEntries.filter { e ->
            (side == null || e.side == side) &&
                (category == null || e.category == category) &&
                (vol == null || e.eco.firstOrNull()?.uppercaseChar() == vol) &&
                (q.isEmpty() || e.name.lowercase().contains(q) || e.eco.lowercase().contains(q))
        }
    }

    /**
     * Finds the deepest named Encyclopedia sub-variation continuing from [prefixUci]
     * (extending short 4-5 ply entries up to [maxPlies] automatically).
     */
    fun findDeepestExtension(prefixUci: List<String>, maxPlies: Int = 18): EcoEntry? {
        if (prefixUci.isEmpty()) return null
        var node = root
        for (uci in prefixUci) {
            node = node.children[uci] ?: return null
        }
        var best: EcoEntry? = node.entry
        val stack = ArrayDeque<Node>()
        for (child in node.children.values) stack.addLast(child)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            val e = cur.entry
            if (e != null && e.movesUci.size > (best?.movesUci?.size ?: 0) && e.movesUci.size <= maxPlies) {
                best = e
            }
            for (c in cur.children.values) stack.addLast(c)
        }
        return best?.takeIf { it.movesUci.size > prefixUci.size }
    }

    /**
     * Lists popular next-move branch entries continuing from [prefixUci] (or siblings
     * if [prefixUci] is already a leaf), sorted by subtree popularity.
     */
    fun findNextBranches(prefixUci: List<String>, maxBranches: Int = 6): List<EcoEntry> {
        var node = root
        for (uci in prefixUci) {
            node = node.children[uci] ?: return emptyList()
        }
        val targetNode = if (node.children.isNotEmpty()) {
            node
        } else if (prefixUci.size >= 2) {
            var parent = root
            for (uci in prefixUci.dropLast(1)) {
                parent = parent.children[uci] ?: return emptyList()
            }
            parent
        } else {
            return emptyList()
        }
        return targetNode.children.values
            .sortedByDescending { it.lineCount }
            .mapNotNull { findFirstEntry(it) }
            .distinctBy { it.movesUci.take(prefixUci.size + 1) }
            .take(maxBranches)
    }

    private fun findFirstEntry(start: Node): EcoEntry? {
        start.entry?.let { return it }
        for (child in start.children.values) {
            findFirstEntry(child)?.let { return it }
        }
        return null
    }

    companion object {
        private val OBJ_REGEX = Regex("\\{([^\\{\\}]*)\\}")
        private val KEY_E = Regex("\"e\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        private val KEY_N = Regex("\"n\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        private val KEY_U = Regex("\"u\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        private val KEY_S = Regex("\"s\"\\s*:\\s*\"([wbWB])\"")
        private val KEY_C = Regex("\"c\"\\s*:\\s*\"([A-Za-z]+)\"")

        fun fromCompactJson(jsonText: String): EcoOpeningTrie {
            val trie = EcoOpeningTrie()
            for (obj in OBJ_REGEX.findAll(jsonText)) {
                val body = obj.groupValues[1]
                val eco = KEY_E.find(body)?.groupValues?.get(1)?.let(::unescapeJson) ?: continue
                val name = KEY_N.find(body)?.groupValues?.get(1)?.let(::unescapeJson) ?: continue
                val movesRaw = KEY_U.find(body)?.groupValues?.get(1)?.let(::unescapeJson) ?: continue
                val moves = movesRaw.split(' ').filter { it.isNotBlank() }
                if (moves.isEmpty()) continue
                val side = when (KEY_S.find(body)?.groupValues?.get(1)?.lowercase()) {
                    "b" -> Color.BLACK
                    "w" -> Color.WHITE
                    else -> if (moves.size % 2 == 1) Color.WHITE else Color.BLACK
                }
                val cat = KEY_C.find(body)?.groupValues?.get(1)?.let { EcoCategory.fromCode(it) }
                    ?: deriveFallbackCategory(name)
                trie.insert(EcoEntry(eco, name, moves, side, cat))
            }
            return trie
        }

        private fun deriveFallbackCategory(name: String): EcoCategory {
            val nl = name.lowercase()
            return when {
                "trap" in nl || "mate" in nl -> EcoCategory.TRAP
                "gambit" in nl -> EcoCategory.GAMBIT
                "defense" in nl || "defence" in nl -> EcoCategory.DEFENSE
                "attack" in nl -> EcoCategory.ATTACK
                else -> EcoCategory.OPENING
            }
        }

        private fun unescapeJson(s: String): String = s
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
    }
}
