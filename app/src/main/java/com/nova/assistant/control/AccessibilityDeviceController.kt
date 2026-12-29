package com.nova.assistant.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import com.nova.assistant.ActionExecutor
import com.nova.assistant.MyAccessibilityService
import com.nova.assistant.NovaCommand
import com.nova.assistant.NovaIntent
import com.nova.assistant.perception.ScreenReader
import com.nova.assistant.perception.ScreenSnapshot
import com.nova.assistant.perception.ScreenState
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

class AccessibilityDeviceController(private val service: MyAccessibilityService) : DeviceController {

    private val reader = ScreenReader(service)
    private val apps = ActionExecutor(service)
    private var snapshot: ScreenSnapshot? = null

    override fun readScreen(): ScreenState? {
        snapshot = reader.read()
        return snapshot?.state
    }

    override fun openApp(name: String) =
        apps.execute(NovaCommand(NovaIntent.OPEN_APP, name)).success

    override suspend fun tap(id: String) = press(id, AccessibilityNodeInfo.ACTION_CLICK, 60L)

    override suspend fun longPress(id: String) = press(
        id, AccessibilityNodeInfo.ACTION_LONG_CLICK, ViewConfiguration.getLongPressTimeout() + 200L
    )

    /** Asks the element first, and touches its centre when it does not respond. */
    private suspend fun press(id: String, action: Int, durationMs: Long): Boolean {
        val node = node(id) ?: return false
        if (node.performAction(action)) return true
        val bounds = snapshot?.state?.nodes?.firstOrNull { it.id == id }?.bounds ?: return false
        val path = Path().apply { moveTo(bounds.centerX.toFloat(), bounds.centerY.toFloat()) }
        return gesture(path, durationMs)
    }

    override fun typeText(id: String, text: String): Boolean {
        val node = node(id)?.takeIf { it.isEditable && !it.isPassword } ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    override fun clearText(id: String) = typeText(id, "")

    override fun submit(id: String): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val enter = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
        return node(id)?.takeIf { !it.isPassword }?.performAction(enter) == true
    }

    override fun select(id: String) = node(id)?.performAction(AccessibilityNodeInfo.ACTION_SELECT) == true

    override fun copy(id: String) =
        node(id)?.takeIf { !it.isPassword }?.performAction(AccessibilityNodeInfo.ACTION_COPY) == true

    override fun paste(id: String) =
        node(id)?.takeIf { !it.isPassword }?.performAction(AccessibilityNodeInfo.ACTION_PASTE) == true

    override fun scroll(id: String, forward: Boolean) = node(id)?.performAction(
        if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
    ) == true

    override suspend fun swipe(direction: Direction): Boolean {
        val metrics = service.resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val y = metrics.heightPixels / 2f
        val dx = metrics.widthPixels * 0.3f
        val dy = metrics.heightPixels * 0.25f
        val path = Path()
        when (direction) {
            Direction.UP -> { path.moveTo(x, y + dy); path.lineTo(x, y - dy) }
            Direction.DOWN -> { path.moveTo(x, y - dy); path.lineTo(x, y + dy) }
            Direction.LEFT -> { path.moveTo(x + dx, y); path.lineTo(x - dx, y) }
            Direction.RIGHT -> { path.moveTo(x - dx, y); path.lineTo(x + dx, y) }
        }
        return gesture(path, 300L)
    }

    override fun back() = service.back()

    override fun home() = service.home()

    override fun recents() = service.recents()

    override suspend fun screenshot(): ByteArray? {
        if (Build.VERSION.SDK_INT < 30) return null
        // Fail closed: no picture when the screen cannot be checked for a password field.
        if (readScreen()?.hasPasswordField != false) return null
        return suspendCancellableCoroutine { continuation ->
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val buffer = result.hardwareBuffer
                        val jpeg = try {
                            Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.let(::compress)
                        } finally {
                            buffer.close()
                        }
                        continuation.resume(jpeg)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.w("NOVA", "Screenshot failed: $errorCode")
                        continuation.resume(null)
                    }
                }
            )
        }
    }

    private fun compress(source: Bitmap): ByteArray {
        val bitmap = source.copy(Bitmap.Config.ARGB_8888, false)
        val scale = minOf(1f, 1280f / maxOf(bitmap.width, bitmap.height))
        val small = Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true
        )
        return ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
    }

    private fun node(id: String): AccessibilityNodeInfo? =
        snapshot?.handle(id)?.takeIf { it.refresh() && it.isEnabled }

    private suspend fun gesture(path: Path, durationMs: Long): Boolean =
        suspendCancellableCoroutine { continuation ->
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                .build()
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(description: GestureDescription?) = continuation.resume(true)
                override fun onCancelled(description: GestureDescription?) = continuation.resume(false)
            }
            if (!service.dispatchGesture(gesture, callback, null)) continuation.resume(false)
        }
}
