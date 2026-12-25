package com.nova.assistant

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.Log

/** reply is null when the action should happen silently. */
data class Outcome(val success: Boolean, val reply: String? = null)

class ActionExecutor(private val context: Context) {

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun execute(command: NovaCommand): Outcome = try {
        run(command)
    } catch (e: Exception) {
        Log.w("NOVA", "Action ${command.intent} failed: ${e.javaClass.simpleName}")
        Outcome(false, "அதை செய்ய முடியல.")
    }

    private fun run(command: NovaCommand): Outcome = when (command.intent) {
        NovaIntent.OPEN_APP -> openApp(command.entity.orEmpty())
        NovaIntent.CLOSE_APP -> closeApp(command.entity.orEmpty())
        NovaIntent.GO_BACK -> device { it.back() }
        NovaIntent.GO_HOME -> device { it.home() }
        NovaIntent.SHOW_RECENTS -> device { it.recents() }
        NovaIntent.TAKE_SCREENSHOT -> device { it.screenshot() }
        NovaIntent.OPEN_SETTINGS -> settings(Settings.ACTION_SETTINGS)
        NovaIntent.OPEN_WIFI_SETTINGS -> settings(Settings.ACTION_WIFI_SETTINGS)
        NovaIntent.OPEN_BLUETOOTH_SETTINGS -> settings(Settings.ACTION_BLUETOOTH_SETTINGS)
        NovaIntent.OPEN_NOTIFICATION_SETTINGS -> settings(
            if (Build.VERSION.SDK_INT >= 33) Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
            else "android.settings.NOTIFICATION_SETTINGS"
        )
        NovaIntent.INCREASE_VOLUME -> volume(AudioManager.ADJUST_RAISE)
        NovaIntent.DECREASE_VOLUME -> volume(AudioManager.ADJUST_LOWER)
        NovaIntent.MUTE -> volume(AudioManager.ADJUST_MUTE)
        NovaIntent.UNMUTE -> volume(AudioManager.ADJUST_UNMUTE)
        NovaIntent.CLARIFY -> Outcome(true, command.parameters["question"])
        NovaIntent.REFUSE -> Outcome(false, "பாதுகாப்புக்காக அதை நான் செய்ய மாட்டேன்.")
        NovaIntent.IGNORE -> Outcome(false)
    }

    private fun volume(direction: Int): Outcome {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return Outcome(true)
    }

    private fun device(action: (MyAccessibilityService) -> Boolean): Outcome {
        val service = MyAccessibilityService.instance ?: return needsAccessibility()
        return if (action(service)) Outcome(true) else Outcome(false, "இந்த phone-ல அது முடியல.")
    }

    private fun needsAccessibility() = Outcome(false, "NOVA Accessibility-ஐ ON பண்ணுங்க.")

    private fun settings(action: String): Outcome {
        val service = MyAccessibilityService.instance ?: return needsAccessibility()
        val opened = service.launch(Intent(action)) || service.launch(Intent(Settings.ACTION_SETTINGS))
        return Outcome(opened, if (opened) "சரி." else "Settings திறக்க முடியல.")
    }

    private fun openApp(name: String): Outcome {
        val intent = resolve(name)
            ?: return Outcome(
                false,
                if (AppAliases.byName(name) != null) "NOVA: $name install ஆகல." else "அந்த app கிடைக்கல."
            )
        val service = MyAccessibilityService.instance ?: return needsAccessibility()
        val opened = service.launch(intent)
        return Outcome(opened, if (opened) "சரி." else "$name திறக்க முடியல.")
    }

    /** Android has no API for closing another app, so NOVA leaves it by going Home. */
    private fun closeApp(name: String): Outcome {
        val service = MyAccessibilityService.instance ?: return needsAccessibility()
        val target = resolve(name)?.let { it.`package` ?: it.component?.packageName }
        if (target == null || target != MyAccessibilityService.foregroundPackage) {
            return Outcome(false, "அந்த app இப்போ திரையில இல்ல.")
        }
        return Outcome(service.home(), "App-ஐ முழுசா மூட முடியாது. Home-க்கு போறேன்.")
    }

    /** Known packages first, then the names of installed apps. */
    private fun resolve(name: String): Intent? {
        val manager = context.packageManager
        val entry = AppAliases.byName(name)
        entry?.packages?.forEach { id -> manager.getLaunchIntentForPackage(id)?.let { return it } }

        val wanted = (entry?.aliases ?: listOf(name)).map { TamilNormalizer.clean(it).replace(" ", "") }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val installed = manager.queryIntentActivities(launcher, 0).map {
            TamilNormalizer.clean(it.loadLabel(manager).toString()).replace(" ", "") to it.activityInfo.packageName
        }
        val hit = installed.firstOrNull { it.first in wanted }
            ?: installed.filter { (label, _) -> wanted.any { it.length >= 4 && label.startsWith(it) } }
                .singleOrNull()
        return hit?.let { manager.getLaunchIntentForPackage(it.second) }
    }
}
