package com.sleepflow.core.dsa

/**
 * Pure-Kotlin Directed Acyclic Graph (DAG) tracking interactive bedtime story branching.
 * Enforces acyclicity via DFS reachability check before adding any edge.
 */
data class DreamNode(
    val id: String,
    val title: String,
    val category: String,
    val prompt: String,
    val depth: Int = 0,
)

data class DreamForkOption(
    val label: String,
    val subtitle: String,
    val topicPrompt: String,
    val categoryHint: String,
    val moodTag: String,
)

class DreamJourneyDag {
    private val nodes = LinkedHashMap<String, DreamNode>()
    private val outgoing = HashMap<String, MutableList<String>>()
    private val parentOf = HashMap<String, String>()
    private var rootId: String? = null
    private var activeId: String? = null

    fun addRoot(node: DreamNode): Boolean {
        nodes.clear()
        outgoing.clear()
        parentOf.clear()
        nodes[node.id] = node.copy(depth = 0)
        outgoing[node.id] = mutableListOf()
        rootId = node.id
        activeId = node.id
        return true
    }

    /**
     * Adds directed edge parentId -> childNode.
     * Rejects self-loops or any edge that would introduce a cycle in the DAG.
     */
    fun branchFrom(parentId: String, childNode: DreamNode): Boolean {
        val parent = nodes[parentId] ?: return false
        if (parentId == childNode.id) return false
        if (nodes.containsKey(childNode.id) && isReachable(from = childNode.id, target = parentId)) {
            return false
        }
        val storedChild = if (nodes.containsKey(childNode.id)) {
            nodes[childNode.id]!!
        } else {
            childNode.copy(depth = parent.depth + 1).also {
                nodes[it.id] = it
                outgoing[it.id] = mutableListOf()
            }
        }
        val children = outgoing.getOrPut(parentId) { mutableListOf() }
        if (!children.contains(storedChild.id)) {
            children.add(storedChild.id)
        }
        parentOf[storedChild.id] = parentId
        activeId = storedChild.id
        return true
    }

    fun activeNodeId(): String? = activeId

    fun currentPath(): List<DreamNode> {
        val start = activeId ?: return emptyList()
        val path = mutableListOf<DreamNode>()
        var cursor: String? = start
        val visited = HashSet<String>()
        while (cursor != null && visited.add(cursor)) {
            nodes[cursor]?.let { path.add(it) }
            cursor = parentOf[cursor]
        }
        path.reverse()
        return path
    }

    fun nodeCount(): Int = nodes.size

    fun edgeCount(): Int = outgoing.values.sumOf { it.size }

    private fun isReachable(from: String, target: String): Boolean {
        if (from == target) return true
        val visited = HashSet<String>()
        val stack = ArrayDeque<String>()
        stack.addLast(from)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            if (!visited.add(cur)) continue
            if (cur == target) return true
            outgoing[cur]?.forEach { next -> stack.addLast(next) }
        }
        return false
    }

    companion object {
        /**
         * Generates 3 vivid, calm, sleep-safe story forks contextualized to the current chapter.
         */
        fun generateCalmForksFor(
            title: String,
            category: String,
            currentChunkText: String,
        ): List<DreamForkOption> {
            val cleanTitle = title.trim().ifBlank { "this quiet world" }
            val cat = category.lowercase()
            return when {
                cat.contains("space") || cat.contains("science") -> listOf(
                    DreamForkOption(
                        label = "Drift past Saturn's rings",
                        subtitle = "Weightless ice crystals & slow amber glow",
                        topicPrompt = "Continuing gently from '$cleanTitle', float peacefully alongside Saturn's glowing icy rings in hushed stillness",
                        categoryHint = "space_and_astronomy",
                        moodTag = "Cosmic",
                    ),
                    DreamForkOption(
                        label = "Step into an ancient observatory",
                        subtitle = "Stone arches, brass telescopes & warm lamp",
                        topicPrompt = "Continuing from '$cleanTitle', descend into a quiet hillside stone observatory mapping sleepy constellations",
                        categoryHint = "history",
                        moodTag = "Heritage",
                    ),
                    DreamForkOption(
                        label = "Hear a starlight myth",
                        subtitle = "Soft celestial legend told beside embers",
                        topicPrompt = "Inspired by '$cleanTitle', tell a soothing ancient myth about why the quietest stars watch over sleep",
                        categoryHint = "mythology",
                        moodTag = "Dreamy",
                    ),
                )

                cat.contains("nature") -> listOf(
                    DreamForkOption(
                        label = "Shelter in a rainy cedar cabin",
                        subtitle = "Soft raindrops on timber & glowing hearth",
                        topicPrompt = "Continuing from '$cleanTitle', step warmly inside a wooden forest cabin listening to steady midnight rain",
                        categoryHint = "fiction_and_storytelling",
                        moodTag = "Cozy",
                    ),
                    DreamForkOption(
                        label = "Follow the moonlit tide",
                        subtitle = "Silver ripples across a calm night shore",
                        topicPrompt = "Continuing from '$cleanTitle', walk slowly beside a hushed moonlit ocean with gentle rhythmic waves",
                        categoryHint = "nature_and_wildlife",
                        moodTag = "Serene",
                    ),
                    DreamForkOption(
                        label = "Rest beneath ancient pines",
                        subtitle = "Deep quiet breath & distant night breeze",
                        topicPrompt = "Continuing from '$cleanTitle', pause beneath tall misty pine trees as the forest winds settle to silence",
                        categoryHint = "psychology",
                        moodTag = "Stillness",
                    ),
                )

                cat.contains("mystery") || cat.contains("fiction") -> listOf(
                    DreamForkOption(
                        label = "Follow the lantern-lit canal",
                        subtitle = "Warm reflections gliding through fog",
                        topicPrompt = "Continuing gently from '$cleanTitle', drift down a quiet misty canal lined with soft golden lanterns",
                        categoryHint = "mystery",
                        moodTag = "Lantern",
                    ),
                    DreamForkOption(
                        label = "Open the dusty map room",
                        subtitle = "Old sea charts, tea & gentle curiosity",
                        topicPrompt = "Continuing from '$cleanTitle', discover a peaceful map room filled with forgotten star charts and soft rain",
                        categoryHint = "history",
                        moodTag = "Archive",
                    ),
                    DreamForkOption(
                        label = "Board the midnight coastal train",
                        subtitle = "Steady rails lulling the landscape to sleep",
                        topicPrompt = "Continuing from '$cleanTitle', settle into a cozy sleeper carriage gliding slowly along a starlit coast",
                        categoryHint = "fiction_and_storytelling",
                        moodTag = "Journey",
                    ),
                )

                else -> {
                    val hintSnippet = currentChunkText.trim().split(Regex("\\s+")).take(5).joinToString(" ")
                    listOf(
                        DreamForkOption(
                            label = "Follow the quieter horizon",
                            subtitle = "Slower pace with gentle night imagery",
                            topicPrompt = "Drift deeper from '$cleanTitle' ($hintSnippet) into a soft moonlit landscape with hushed calm narration",
                            categoryHint = "nature_and_wildlife",
                            moodTag = "Calm",
                        ),
                        DreamForkOption(
                            label = "Explore a connected star myth",
                            subtitle = "Timeless lore under velvet skies",
                            topicPrompt = "Shift softly from '$cleanTitle' into an ancient soothing legend about constellations and peaceful rest",
                            categoryHint = "mythology",
                            moodTag = "Mythic",
                        ),
                        DreamForkOption(
                            label = "Turn toward gentle wonder",
                            subtitle = "Soft astronomy & quiet reflections",
                            topicPrompt = "Weave '$cleanTitle' gently toward the quiet beauty of deep space and slow cosmic motion",
                            categoryHint = "space_and_astronomy",
                            moodTag = "Wonder",
                        ),
                    )
                }
            }
        }
    }
}
