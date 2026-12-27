package com.nova.assistant

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

class PhoneControlEngine {

    data class ActionResult(
        val success: Boolean,
        val message: String
    )

    fun readScreen(): ActionResult {
        val service = MyAccessibilityService.instance
            ?: return ActionResult(false, "Accessibility service ON இல்லை.")

        val root = service.rootInActiveWindow
            ?: return ActionResult(false, "Active screen கிடைக்கவில்லை.")

        val text = StringBuilder()
        collectText(root, text)

        val result = text
            .toString()
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(12000)

        return if (result.isNotEmpty()) {
            ActionResult(true, result)
        } else {
            ActionResult(false, "Screen-ல் readable text கிடைக்கவில்லை.")
        }
    }

    fun tap(text: String): ActionResult {
        val node = findNode(text)
            ?: return ActionResult(false, "\"$text\" கிடைக்கவில்லை.")

        val target = findClickableParent(node) ?: node

        val success = target.performAction(
            AccessibilityNodeInfo.ACTION_CLICK
        )

        return ActionResult(
            success,
            if (success) {
                "\"$text\" tap செய்தேன்."
            } else {
                "\"$text\" tap செய்ய முடியவில்லை."
            }
        )
    }

    fun type(text: String): ActionResult {
        val service = MyAccessibilityService.instance
            ?: return ActionResult(false, "Accessibility service ON இல்லை.")

        val root = service.rootInActiveWindow
            ?: return ActionResult(false, "Active screen கிடைக்கவில்லை.")

        val editable = findEditableNode(root)
            ?: return ActionResult(false, "Text field கிடைக்கவில்லை.")

        editable.performAction(
            AccessibilityNodeInfo.ACTION_FOCUS
        )

        val arguments = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                text
            )
        }

        val success = editable.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            arguments
        )

        return ActionResult(
            success,
            if (success) {
                "Text type செய்தேன்."
            } else {
                "Text type செய்ய முடியவில்லை."
            }
        )
    }

    fun scrollForward(): ActionResult {
        val service = MyAccessibilityService.instance
            ?: return ActionResult(false, "Accessibility service ON இல்லை.")

        val root = service.rootInActiveWindow
            ?: return ActionResult(false, "Active screen கிடைக்கவில்லை.")

        val success = performScroll(
            root,
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        )

        return ActionResult(
            success,
            if (success) "Scroll down செய்தேன்."
            else "Scroll செய்ய முடியவில்லை."
        )
    }

    fun scrollBackward(): ActionResult {
        val service = MyAccessibilityService.instance
            ?: return ActionResult(false, "Accessibility service ON இல்லை.")

        val root = service.rootInActiveWindow
            ?: return ActionResult(false, "Active screen கிடைக்கவில்லை.")

        val success = performScroll(
            root,
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )

        return ActionResult(
            success,
            if (success) "Scroll up செய்தேன்."
            else "Scroll செய்ய முடியவில்லை."
        )
    }

    fun back(): ActionResult {
        val service = MyAccessibilityService.instance
            ?: return ActionResult(false, "Accessibility service ON இல்லை.")

        return ActionResult(
            service.back(),
            "Back action செய்தேன்."
        )
    }

    fun home(): ActionResult {
        val service = MyAccessibilityService.instance
            ?: return ActionResult(false, "Accessibility service ON இல்லை.")

        return ActionResult(
            service.home(),
            "Home action செய்தேன்."
        )
    }

    private fun findNode(
        targetText: String
    ): AccessibilityNodeInfo? {

        val service = MyAccessibilityService.instance
            ?: return null

        val root = service.rootInActiveWindow
            ?: return null

        return findNodeRecursive(
            root,
            targetText.trim()
        )
    }

    private fun findNodeRecursive(
        node: AccessibilityNodeInfo,
        targetText: String
    ): AccessibilityNodeInfo? {

        val nodeText = node.text?.toString()?.trim().orEmpty()
        val description =
            node.contentDescription?.toString()?.trim().orEmpty()

        if (
            nodeText.equals(targetText, ignoreCase = true) ||
            description.equals(targetText, ignoreCase = true) ||
            nodeText.contains(targetText, ignoreCase = true) ||
            description.contains(targetText, ignoreCase = true)
        ) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue

            val result = findNodeRecursive(
                child,
                targetText
            )

            if (result != null) {
                return result
            }

            child.recycle()
        }

        return null
    }

    private fun findClickableParent(
        node: AccessibilityNodeInfo
    ): AccessibilityNodeInfo? {

        var current: AccessibilityNodeInfo? = node

        repeat(8) {
            val item = current ?: return null

            if (item.isClickable) {
                return item
            }

            current = item.parent
        }

        return null
    }

    private fun findEditableNode(
        node: AccessibilityNodeInfo
    ): AccessibilityNodeInfo? {

        if (node.isEditable) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue

            val result = findEditableNode(child)

            if (result != null) {
                return result
            }

            child.recycle()
        }

        return null
    }

    private fun performScroll(
        node: AccessibilityNodeInfo,
        action: Int
    ): Boolean {

        if (node.isScrollable) {
            if (node.performAction(action)) {
                return true
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue

            if (performScroll(child, action)) {
                return true
            }

            child.recycle()
        }

        return false
    }

    private fun collectText(
        node: AccessibilityNodeInfo,
        result: StringBuilder
    ) {
        node.text?.toString()?.trim()?.let {
            if (it.isNotEmpty()) {
                result.append(it).append(" ")
            }
        }

        node.contentDescription?.toString()?.trim()?.let {
            if (it.isNotEmpty()) {
                result.append(it).append(" ")
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue

            collectText(
                child,
                result
            )

            child.recycle()
        }
    }
}
