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

        if (
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            captureScreenText()
        }
    }

    private fun captureScreenText() {
        try {
            val root = rootInActiveWindow ?: return
            val builder = StringBuilder()

            collectText(root, builder)

            screenText = builder
                .toString()
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(12000)

            Log.d("NOVA", "Screen text length=${screenText?.length}")
        } catch (e: Exception) {
            Log.w("NOVA", "Screen read failed: ${e.javaClass.simpleName}")
        }
    }

    private fun collectText(
        node: AccessibilityNodeInfo?,
        builder: StringBuilder
    ) {
        if (node == null) return

        node.text?.toString()?.let {
            if (it.isNotBlank()) {
                builder.append(it).append(" ")
            }
        }

        node.contentDescription?.toString()?.let {
            if (it.isNotBlank()) {
                builder.append(it).append(" ")
            }
        }

        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), builder)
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

    fun back() = performGlobalAction(GLOBAL_ACTION_BACK)

    fun home() = performGlobalAction(GLOBAL_ACTION_HOME)

    fun recents() = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun screenshot(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)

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

        @Volatile
        var screenText: String? = null
            private set
    }
}
