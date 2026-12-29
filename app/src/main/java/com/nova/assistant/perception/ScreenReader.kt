package com.nova.assistant.perception

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** The screen as it was read, plus the live node behind each id. */
class ScreenSnapshot(val state: ScreenState, private val handles: Map<String, AccessibilityNodeInfo>) {
    fun handle(id: String): AccessibilityNodeInfo? = handles[id]
}

class ScreenReader(private val service: AccessibilityService) {

    private var visited = 0

    /** Returns null when Android gives no active window. */
    fun read(): ScreenSnapshot? {
        val root = service.rootInActiveWindow ?: return null
        visited = 0
        val infos = HashMap<List<Int>, AccessibilityNodeInfo>()
        val raw = copy(root, emptyList(), infos)
        val handles = HashMap<String, AccessibilityNodeInfo>()
        val state = ScreenStateBuilder.build(root.packageName?.toString().orEmpty(), raw) { id, path ->
            infos[path]?.let { handles[id] = it }
        }
        // A tree that was cut off may hide a password field, so treat it as sensitive.
        val checked = if (visited >= LIMIT) state.copy(hasPasswordField = true) else state
        return ScreenSnapshot(checked, handles)
    }

    private fun copy(
        info: AccessibilityNodeInfo,
        path: List<Int>,
        infos: MutableMap<List<Int>, AccessibilityNodeInfo>
    ): RawNode {
        visited++
        infos[path] = info
        val rect = Rect().also { info.getBoundsInScreen(it) }
        val children = mutableListOf<RawNode>()
        if (path.size < 40) {
            for (i in 0 until info.childCount) {
                if (visited >= LIMIT) break
                val child = info.getChild(i) ?: continue
                children += copy(child, path + children.size, infos)
            }
        }
        val secret = info.isPassword
        return RawNode(
            text = if (secret) null else info.text?.toString(),
            description = if (secret) null else info.contentDescription?.toString(),
            className = info.className?.toString(),
            viewId = info.viewIdResourceName,
            bounds = Bounds(rect.left, rect.top, rect.right, rect.bottom),
            visible = info.isVisibleToUser,
            enabled = info.isEnabled,
            clickable = info.isClickable,
            longClickable = info.isLongClickable,
            editable = info.isEditable,
            scrollable = info.isScrollable,
            checkable = info.isCheckable,
            checked = info.isChecked,
            password = secret,
            children = children
        )
    }

    private companion object {
        const val LIMIT = 1500
    }
}
