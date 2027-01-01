package com.sleepflow.core.dsa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandTrieEngineTest {

    @Test
    fun `trie returns exact prefix matches ranked by weight`() {
        val trie = WeightedPrefixTrie.defaultSleepFlowTrie()
        val results = trie.search("rain", limit = 4)
        assertTrue(results.isNotEmpty())
        assertTrue(results.any { it.text.contains("Rainy", ignoreCase = true) })
    }

    @Test
    fun `wagner fischer levenshtein tolerates typos on fuzzy search`() {
        val dist = WeightedPrefixTrie.levenshteinDistance("lighthouse", "lighthose", maxDistance = 2)
        assertEquals(1, dist)

        val trie = WeightedPrefixTrie.defaultSleepFlowTrie()
        val fuzzy = trie.search("lighthose", limit = 3)
        assertTrue(fuzzy.any { it.text.contains("lighthouse", ignoreCase = true) })
    }

    @Test
    fun `lru cache promotes accessed entries and evicts least recently used`() {
        val cache = LruPromptCache<String, String>(capacity = 3)
        cache.put("a", "Alpha")
        cache.put("b", "Beta")
        cache.put("c", "Gamma")
        // Promote "a" to MRU
        assertEquals("Alpha", cache.get("a"))
        // Adding "d" should evict "b"
        cache.put("d", "Delta")

        assertEquals(3, cache.size())
        assertNull(cache.get("b"))
        assertEquals(listOf("d", "a", "c"), cache.entriesMostRecentFirst().map { it.first })
    }
}
