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
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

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

    fun back() =
        performGlobalAction(GLOBAL_ACTION_BACK)

    fun home() =
        performGlobalAction(GLOBAL_ACTION_HOME)

    fun recents() =
        performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun screenshot(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)

    /**
     * Read visible text from the current screen.
     */
    fun getScreenText(): String {
        val root = rootInActiveWindow ?: return ""

        val result = StringBuilder()
        collectText(root, result)

        return result
            .toString()
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(12000)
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

            try {
                collectText(child, result)
            } finally {
                child.recycle()
            }
        }
    }

    /**
     * Open another app from the background.
     */
    fun launch(intent: Intent): Boolean = try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        Log.w("NOVA", "Launch failed: ${e.javaClass.simpleName}")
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
