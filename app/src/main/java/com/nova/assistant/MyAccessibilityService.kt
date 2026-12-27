package com.nova.assistant

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class MyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val name = event.packageName?.toString() ?: return

        if (name != "com.android.systemui") {
            foregroundPackage = name
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun back(): Boolean =
        performGlobalAction(GLOBAL_ACTION_BACK)

    fun home(): Boolean =
        performGlobalAction(GLOBAL_ACTION_HOME)

    fun recents(): Boolean =
        performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun screenshot(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)

    /**
     * Read visible accessibility text from the current screen.
     */
    fun getScreenText(): String {
        val root = rootInActiveWindow ?: return ""

        val result = StringBuilder()
        collectNodeText(root, result)

        return result
            .toString()
            .replace(Regex("\\n+"), "\n")
            .trim()
            .take(12000)
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo?,
        result: StringBuilder
    ) {
        if (node == null) return

        val text = node.text?.toString()?.trim()
        val description = node.contentDescription?.toString()?.trim()

        if (!text.isNullOrBlank()) {
            appendUnique(result, text)
        }

        if (!description.isNullOrBlank()) {
            appendUnique(result, description)
        }

        for (i in 0 until node.childCount) {
            if (result.length >= 12000) break

            try {
                collectNodeText(node.getChild(i), result)
            } catch (e: Exception) {
                Log.w(
                    "NOVA",
                    "Node read failed: ${e.javaClass.simpleName}"
                )
            }
        }
    }

    private fun appendUnique(
        result: StringBuilder,
        value: String
    ) {
        if (value.isBlank()) return

        val existing = result.toString()

        if (!existing.contains(value)) {
            if (result.isNotEmpty()) {
                result.append('\n')
            }

            result.append(value)
        }
    }

    /**
     * A bound accessibility service is allowed to open screens
     * from the background.
     */
    fun launch(intent: Intent): Boolean = try {
        startActivity(
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (e: Exception) {
        Log.w(
            "NOVA",
            "Launch failed: ${e.javaClass.simpleName}"
        )
        false
    }

    companion object {

        @Volatile
        var instance: MyAccessibilityService? = null
            private set

        @Volatile
        var foregroundPackage: String? = null
            private set
    }
}
