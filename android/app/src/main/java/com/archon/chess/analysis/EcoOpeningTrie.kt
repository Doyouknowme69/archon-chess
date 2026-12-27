package com.archon.chess.analysis

data class EcoEntry(
    val eco: String,
    val name: String,
    val movesUci: List<String>
)

data class ExplorerMove(
    val uci: String,
    val lineCount: Int,
    val sampleOpening: String,
    val sampleEco: String
)

/**
 * Compact move-sequence Trie for bundled offline ECO Opening Book (`assets/eco_openings.json`,
 * 3,800+ CC0 named lines). Uses a zero-dependency JSON parser so JVM unit tests need no Android SDK.
 */
class EcoOpeningTrie {
    private class Node {
        var entry: EcoEntry? = null
        var lineCount: Int = 0
        val children = HashMap<String, Node>(4)
    }

    private val root = Node()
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
        fun dfs(node: Node) {
            if (matches.size >= maxResults) return
            val e = node.entry
            if (e != null && (e.name.lowercase().contains(q) || e.eco.lowercase().contains(q))) {
                matches.add(e)
            }
            for (child in node.children.values) {
                dfs(child)
                if (matches.size >= maxResults) return
            }
        }
        dfs(root)
        return matches
    }

    private fun findFirstEntry(start: Node): EcoEntry? {
        start.entry?.let { return it }
        for (child in start.children.values) {
            findFirstEntry(child)?.let { return it }
        }
        return null
    }

    companion object {
        private val OBJ_ENTRY_REGEX = Regex(
            "\"e\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*,\\s*\"n\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*,\\s*\"u\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\""
        )

        fun fromCompactJson(jsonText: String): EcoOpeningTrie {
            val trie = EcoOpeningTrie()
            for (m in OBJ_ENTRY_REGEX.findAll(jsonText)) {
                val eco = unescapeJson(m.groupValues[1])
                val name = unescapeJson(m.groupValues[2])
                val moves = unescapeJson(m.groupValues[3]).split(' ').filter { it.isNotBlank() }
                if (moves.isNotEmpty()) {
                    trie.insert(EcoEntry(eco, name, moves))
                }
            }
            return trie
        }

        private fun unescapeJson(s: String): String = s
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
    }
}
