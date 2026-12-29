package com.nova.assistant.perception

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
    val isEmpty get() = right <= left || bottom <= top
}

/** Platform-free copy of one accessibility node, so the screen logic can be unit tested. */
data class RawNode(
    val text: String? = null,
    val description: String? = null,
    val className: String? = null,
    val viewId: String? = null,
    val bounds: Bounds = Bounds(0, 0, 0, 0),
    val visible: Boolean = true,
    val enabled: Boolean = true,
    val clickable: Boolean = false,
    val longClickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val password: Boolean = false,
    val children: List<RawNode> = emptyList()
)

/** One element the agent can refer to by id. Ids are valid only for the screen they came from. */
data class UiNode(
    val id: String,
    val label: String,
    val role: String,
    val viewId: String?,
    val bounds: Bounds,
    val enabled: Boolean,
    val clickable: Boolean,
    val longClickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean?,
    val password: Boolean
)

data class ScreenState(
    val packageName: String,
    val nodes: List<UiNode>,
    val hasPasswordField: Boolean
)
