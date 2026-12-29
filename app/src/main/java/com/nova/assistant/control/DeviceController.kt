package com.nova.assistant.control

import com.nova.assistant.perception.ScreenState

enum class Direction { UP, DOWN, LEFT, RIGHT }

/**
 * Everything the agent can do on the phone. Element ids come from the latest [readScreen].
 * A true result means Android accepted the action, not that the goal was reached: always read again.
 */
interface DeviceController {
    fun readScreen(): ScreenState?
    fun openApp(name: String): Boolean
    suspend fun tap(id: String): Boolean
    suspend fun longPress(id: String): Boolean
    fun typeText(id: String, text: String): Boolean
    fun clearText(id: String): Boolean
    /** The keyboard's enter or search key. Android 11 and newer. */
    fun submit(id: String): Boolean
    fun select(id: String): Boolean
    fun copy(id: String): Boolean
    fun paste(id: String): Boolean
    fun scroll(id: String, forward: Boolean): Boolean
    suspend fun swipe(direction: Direction): Boolean
    fun back(): Boolean
    fun home(): Boolean
    fun recents(): Boolean
    /** JPEG bytes, or null when unsupported, blocked by Android, or a password field is showing. */
    suspend fun screenshot(): ByteArray?
}
