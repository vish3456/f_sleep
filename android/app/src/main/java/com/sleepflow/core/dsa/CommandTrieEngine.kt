package com.sleepflow.core.dsa

import kotlin.math.abs
import kotlin.math.min

/**
 * Pure-Kotlin DSA engine providing:
 * 1. Weighted Prefix Trie for instant O(L) story/command autocomplete.
 * 2. Bounded Wagner-Fischer Levenshtein Edit Distance for typo-tolerant fuzzy matching.
 * 3. Hand-rolled O(1) LRU Cache (HashMap + doubly-linked list) for recent evening prompts.
 */
data class TrieSuggestion(
    val text: String,
    val subtitle: String,
    val category: String = "general_knowledge",
    val weight: Float = 1.0f,
    val isVoiceCommand: Boolean = false,
)

private class TrieNode {
    val children: MutableMap<Char, TrieNode> = HashMap()
    val terminalItems: MutableList<TrieSuggestion> = mutableListOf()
}

class WeightedPrefixTrie {
    private val root = TrieNode()
    private val uniqueItems = LinkedHashMap<String, TrieSuggestion>()
    private val tokenIndex = HashMap<String, MutableList<TrieSuggestion>>()

    fun insert(suggestion: TrieSuggestion) {
        val cleaned = suggestion.text.trim()
        if (cleaned.isEmpty()) return
        val normalized = cleaned.lowercase()
        uniqueItems[normalized] = suggestion

        insertKey(normalized, suggestion)
        normalized
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }
            .forEach { token ->
                insertKey(token, suggestion)
                tokenIndex.getOrPut(token) { mutableListOf() }.add(suggestion)
            }
    }

    private fun insertKey(key: String, suggestion: TrieSuggestion) {
        var node = root
        for (ch in key) {
            node = node.children.getOrPut(ch) { TrieNode() }
        }
        if (node.terminalItems.none { it.text.equals(suggestion.text, ignoreCase = true) }) {
            node.terminalItems.add(suggestion)
        }
    }

    fun search(rawQuery: String, limit: Int = 5): List<TrieSuggestion> {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty() || limit <= 0) return emptyList()

        val scored = LinkedHashMap<String, Pair<Float, TrieSuggestion>>()

        // 1. Exact Trie prefix traversal (O(L + k))
        var node: TrieNode? = root
        for (ch in query) {
            node = node?.children?.get(ch)
            if (node == null) break
        }
        if (node != null) {
            val collected = mutableListOf<TrieSuggestion>()
            collectSubtree(node, collected, maxCollect = 40)
            for (item in collected) {
                val key = item.text.lowercase()
                val exactBoost = if (key.startsWith(query)) 3.0f else 1.8f
                val score = item.weight + exactBoost
                val prev = scored[key]?.first ?: Float.NEGATIVE_INFINITY
                if (score > prev) scored[key] = score to item
            }
        }

        // 2. Bounded Wagner-Fischer Levenshtein fallback for typo tolerance
        val tokens = query.split(Regex("\\s+")).filter { it.length >= 3 }
        if (scored.size < limit) {
            val candidateTokens = if (tokens.isEmpty()) listOf(query) else tokens
            for (qToken in candidateTokens) {
                val maxDist = if (qToken.length <= 4) 1 else 2
                for ((indexedToken, items) in tokenIndex) {
                    if (abs(indexedToken.length - qToken.length) > maxDist) continue
                    val dist = levenshteinDistance(qToken, indexedToken, maxDist)
                    if (dist <= maxDist) {
                        val similarityBonus = (maxDist - dist + 1) * 0.7f
                        for (item in items) {
                            val key = item.text.lowercase()
                            val score = item.weight + similarityBonus
                            val prev = scored[key]?.first ?: Float.NEGATIVE_INFINITY
                            if (score > prev) scored[key] = score to item
                        }
                    }
                }
                for ((fullKey, item) in uniqueItems) {
                    if (fullKey.contains(qToken)) {
                        val score = item.weight + 1.2f
                        val prev = scored[fullKey]?.first ?: Float.NEGATIVE_INFINITY
                        if (score > prev) scored[fullKey] = score to item
                    }
                }
            }
        }

        return scored.values
            .sortedWith(compareByDescending<Pair<Float, TrieSuggestion>> { it.first }.thenBy { it.second.text })
            .take(limit)
            .map { it.second }
    }

    private fun collectSubtree(node: TrieNode, out: MutableList<TrieSuggestion>, maxCollect: Int) {
        if (out.size >= maxCollect) return
        out.addAll(node.terminalItems)
        for (child in node.children.values) {
            if (out.size >= maxCollect) return
            collectSubtree(child, out, maxCollect)
        }
    }

    fun size(): Int = uniqueItems.size

    companion object {
        /**
         * Space-optimized Wagner-Fischer Levenshtein distance with early exit threshold.
         */
        fun levenshteinDistance(a: String, b: String, maxDistance: Int = Int.MAX_VALUE): Int {
            if (a == b) return 0
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            if (abs(a.length - b.length) > maxDistance) return maxDistance + 1

            var prev = IntArray(b.length + 1) { it }
            var curr = IntArray(b.length + 1)

            for (i in 1..a.length) {
                curr[0] = i
                var rowMin = curr[0]
                val ca = a[i - 1]
                for (j in 1..b.length) {
                    val cost = if (ca == b[j - 1]) 0 else 1
                    curr[j] = min(
                        min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost,
                    )
                    if (curr[j] < rowMin) rowMin = curr[j]
                }
                if (rowMin > maxDistance) return maxDistance + 1
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return prev[b.length]
        }

        fun defaultSleepFlowTrie(): WeightedPrefixTrie {
            val trie = WeightedPrefixTrie()
            val seeds = listOf(
                TrieSuggestion("Quiet lighthouse in Scotland", "Ocean mist & warm lamp", "mystery", 1.8f),
                TrieSuggestion("Deep space Voyager drift", "Astronomy & silent stars", "space_and_astronomy", 2.0f),
                TrieSuggestion("Ancient observatory under moonlight", "History meets starlight", "history", 1.7f),
                TrieSuggestion("Rainy cabin in misty pines", "Forest rain & hearth calm", "nature_and_wildlife", 1.9f),
                TrieSuggestion("Slow train through snowy mountains", "Rhythmic cozy journey", "fiction_and_storytelling", 1.85f),
                TrieSuggestion("Japanese lantern village at dusk", "Gentle evening folklore", "mythology", 1.75f),
                TrieSuggestion("Calm ocean tide meditation", "Slow breathing & waves", "nature_and_wildlife", 1.65f),
                TrieSuggestion("Stoic reflections for a quiet mind", "Release today's noise", "philosophy", 1.6f),
                TrieSuggestion("Gentle science of aurora lights", "Solar wind & sky colors", "science_and_technology", 1.7f),
                TrieSuggestion("Forgotten library of Alexandria", "Quiet scrolls & history", "history", 1.65f),
                TrieSuggestion("Starlight myths of ancient India", "Peaceful celestial lore", "mythology", 1.75f),
                TrieSuggestion("Soft rainy mystery on the river", "Cozy low-stakes intrigue", "mystery", 1.7f),
                TrieSuggestion("How deep sea creatures glow softly", "Calm bioluminescence", "nature_and_wildlife", 1.55f),
                TrieSuggestion("Mindful drift into stillness", "Psychology of letting go", "psychology", 1.6f),
                TrieSuggestion("Night sky over Himalayas", "Crisp stars & mountain wind", "space_and_astronomy", 1.8f),
                TrieSuggestion("Chandni raat ki shant kahani", "Hindi · Moonlit calm story", "fiction_and_storytelling", 1.6f),
                TrieSuggestion("Antariksh ki khamosh yatra", "Hindi · Quiet space journey", "space_and_astronomy", 1.55f),
                TrieSuggestion("Barish mein pahadi gaon", "Hindi · Rainy mountain village", "nature_and_wildlife", 1.5f),
                // Voice command suggestions
                TrieSuggestion("Make it calmer", "Voice · Deep Sleep voice & slower", "command", 1.9f, isVoiceCommand = true),
                TrieSuggestion("Make it shorter", "Voice · Reduce sleep timer", "command", 1.7f, isVoiceCommand = true),
                TrieSuggestion("Play the next story", "Voice · Skip to next calm pick", "command", 1.8f, isVoiceCommand = true),
                TrieSuggestion("Tell me something about space", "Voice · Astronomy story", "command", 1.85f, isVoiceCommand = true),
                TrieSuggestion("Tell me a mystery story", "Voice · Cozy night mystery", "command", 1.8f, isVoiceCommand = true),
                TrieSuggestion("Switch to Hindi", "Voice · Narration in हिन्दी", "command", 1.75f, isVoiceCommand = true),
                TrieSuggestion("Stop everything", "Voice · End session calmly", "command", 1.65f, isVoiceCommand = true),
                TrieSuggestion("Repeat that", "Voice · Replay current chapter", "command", 1.5f, isVoiceCommand = true),
            )
            seeds.forEach(trie::insert)
            return trie
        }
    }
}

/**
 * Hand-implemented O(1) LRU Cache using HashMap + Doubly-Linked List.
 */
class LruPromptCache<K, V>(private val capacity: Int = 8) {
    init {
        require(capacity > 0) { "LRU capacity must be positive." }
    }

    private class Node<K, V>(
        val key: K,
        var value: V,
        var prev: Node<K, V>? = null,
        var next: Node<K, V>? = null,
    )

    private val map = HashMap<K, Node<K, V>>()
    private var head: Node<K, V>? = null // Most recently used
    private var tail: Node<K, V>? = null // Least recently used

    fun get(key: K): V? {
        val node = map[key] ?: return null
        moveToFront(node)
        return node.value
    }

    fun put(key: K, value: V) {
        val existing = map[key]
        if (existing != null) {
            existing.value = value
            moveToFront(existing)
            return
        }
        val created = Node(key, value)
        map[key] = created
        insertFront(created)
        if (map.size > capacity) {
            evictTail()
        }
    }

    fun entriesMostRecentFirst(): List<Pair<K, V>> {
        val result = mutableListOf<Pair<K, V>>()
        var cur = head
        while (cur != null) {
            result.add(cur.key to cur.value)
            cur = cur.next
        }
        return result
    }

    fun size(): Int = map.size

    fun clear() {
        map.clear()
        head = null
        tail = null
    }

    private fun moveToFront(node: Node<K, V>) {
        if (node === head) return
        unlink(node)
        insertFront(node)
    }

    private fun insertFront(node: Node<K, V>) {
        node.prev = null
        node.next = head
        head?.prev = node
        head = node
        if (tail == null) tail = node
    }

    private fun unlink(node: Node<K, V>) {
        val p = node.prev
        val n = node.next
        if (p != null) p.next = n else head = n
        if (n != null) n.prev = p else tail = p
        node.prev = null
        node.next = null
    }

    private fun evictTail() {
        val lru = tail ?: return
        unlink(lru)
        map.remove(lru.key)
    }
}
