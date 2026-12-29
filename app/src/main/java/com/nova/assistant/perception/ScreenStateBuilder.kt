package com.nova.assistant.perception

/** Turns a node tree into the short list of elements that matter. Password contents are never copied. */
object ScreenStateBuilder {

    const val MAX_NODES = 300
    private const val MAX_LABEL = 200
    private const val MAX_DEPTH = 40

    /** [onNode] receives the path (child indexes from the root) of every node that got an id. */
    fun build(
        packageName: String,
        root: RawNode,
        onNode: (String, List<Int>) -> Unit = { _, _ -> }
    ): ScreenState {
        val nodes = mutableListOf<UiNode>()
        var hasPassword = false

        fun visit(node: RawNode, path: List<Int>, insideLabelled: Boolean) {
            if (path.size > MAX_DEPTH) return
            if (node.password) hasPassword = true
            val own = ownLabel(node)
            val actionable = node.clickable || node.longClickable || node.editable ||
                node.scrollable || node.checkable || node.password
            val label = own ?: if (node.clickable && !node.password) childLabel(node) else null
            val keep = node.visible && !node.bounds.isEmpty &&
                (actionable || (label != null && !insideLabelled))

            if (keep && nodes.size < MAX_NODES) {
                val id = "n${nodes.size + 1}"
                nodes += UiNode(
                    id = id,
                    label = label.orEmpty().take(MAX_LABEL),
                    role = node.className?.substringAfterLast('.') ?: "View",
                    viewId = node.viewId?.substringAfterLast('/'),
                    bounds = node.bounds,
                    enabled = node.enabled,
                    clickable = node.clickable,
                    longClickable = node.longClickable,
                    editable = node.editable,
                    scrollable = node.scrollable,
                    checked = if (node.checkable) node.checked else null,
                    password = node.password
                )
                onNode(id, path)
            }
            // Text already used as a parent's label is not listed a second time.
            val covered = insideLabelled || (keep && own == null && label != null)
            node.children.forEachIndexed { i, child -> visit(child, path + i, covered) }
        }

        visit(root, emptyList(), false)
        return ScreenState(packageName, nodes, hasPassword)
    }

    private fun ownLabel(node: RawNode): String? {
        if (node.password) return null
        return listOfNotNull(node.text, node.description)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
    }

    private fun childLabel(node: RawNode): String? {
        val parts = mutableListOf<String>()
        fun collect(child: RawNode, depth: Int) {
            if (depth > 6 || parts.size >= 5 || !child.visible || child.clickable || child.password) return
            val own = ownLabel(child)
            if (own != null) parts += own
            child.children.forEach { collect(it, depth + 1) }
        }
        node.children.forEach { collect(it, 0) }
        return parts.distinct().joinToString(", ").ifEmpty { null }
    }
}
