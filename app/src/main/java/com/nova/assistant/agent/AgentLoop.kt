package com.nova.assistant.agent

import com.nova.assistant.control.DeviceController
import com.nova.assistant.control.Direction
import com.nova.assistant.perception.ScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

data class AgentResult(val success: Boolean, val message: String)

/** observe -> decide -> check safety -> act -> observe, until done, stuck, or out of steps. */
class AgentLoop(
    private val device: DeviceController,
    private val planner: Planner,
    private val installedApps: List<String>,
    private val confirm: suspend (String) -> Boolean,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val log: (String) -> Unit = {}
) {

    suspend fun run(goal: String): AgentResult {
        val history = mutableListOf<String>()
        var lastFailed: AgentStep? = null
        var failures = 0

        repeat(MAX_STEPS) {
            val screen = device.readScreen()
                ?: return AgentResult(false, "Screen படிக்க முடியல.")
            if (Privacy.mustHandOver(screen)) {
                return AgentResult(false, "இது password அல்லது OTP screen. நீங்களே type பண்ணுங்க.")
            }
            val picture = if (Privacy.hasSecretText(screen)) null else device.screenshot()
            val decision = try {
                planner.next(PlanRequest(goal, Privacy.redact(screen), picture, history.toList(), installedApps))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Planner failed: ${e.message}")
                return AgentResult(false, e.message ?: "Cloud-ஐ தொடர்பு கொள்ள முடியல.")
            }

            val step = decision.step ?: return AgentResult(false, decision.message)
            if (step.action == ActionType.REPORT) return AgentResult(true, decision.message)
            if (step.action == ActionType.ASK_USER) return AgentResult(false, decision.message)

            // Screenshot capture and the planner take time, so look again before acting on an id.
            val current = device.readScreen() ?: return AgentResult(false, "Screen படிக்க முடியல.")
            if (step.target != null && step.action != ActionType.OPEN_APP && !sameTarget(screen, current, step.target)) {
                history += "${step.action}: screen changed before acting, nothing done"
                return@repeat
            }

            if (RiskPolicy.needsConfirmation(step, current)) {
                val label = current.nodes.firstOrNull { it.id == step.target }?.label.orEmpty()
                if (!confirm("${step.action.name.replace('_', ' ')} $label. இதை நான் பண்ணட்டுமா?")) {
                    return AgentResult(false, "சரி, அதை பண்ணல.")
                }
                val after = device.readScreen()
                if (after == null || step.target != null && !sameTarget(current, after, step.target)) {
                    return AgentResult(false, "Screen மாறிடுச்சு, அதனால பண்ணல.")
                }
            }

            val accepted = execute(step)
            val changed = settle(current, step.timeoutMs)
            log("${step.action} accepted=$accepted changed=$changed")
            history += "${step.action} target=${describe(current, step)} value=${step.value.orEmpty()} " +
                "accepted=$accepted screen_changed=$changed expected=${step.expectedResult}"

            val failed = !accepted || (!changed && step.action !in QUIET)
            if (failed) {
                failures = if (step == lastFailed) failures + 1 else 1
                lastFailed = step
                if (failures > step.maxRetries.coerceIn(0, 3)) {
                    return AgentResult(false, "பலமுறை முயற்சி பண்ணியும் முடியல.")
                }
            } else {
                failures = 0
                lastFailed = null
            }
        }
        return AgentResult(false, "$MAX_STEPS steps ஆகியும் வேலை முடியல, அதனால நிறுத்திட்டேன்.")
    }

    private fun sameTarget(before: ScreenState, now: ScreenState, id: String): Boolean {
        val old = before.nodes.firstOrNull { it.id == id } ?: return false
        val new = now.nodes.firstOrNull { it.id == id } ?: return false
        return before.packageName == now.packageName && old.label == new.label &&
            old.role == new.role && old.viewId == new.viewId
    }

    private fun describe(screen: ScreenState, step: AgentStep) =
        screen.nodes.firstOrNull { it.id == step.target }?.label?.take(60) ?: step.target.orEmpty()

    private suspend fun execute(step: AgentStep): Boolean {
        val target = step.target.orEmpty()
        val value = step.value.orEmpty()
        return when (step.action) {
            ActionType.OPEN_APP -> device.openApp(target.ifEmpty { value })
            ActionType.TAP -> device.tap(target)
            ActionType.LONG_PRESS -> device.longPress(target)
            ActionType.TYPE_TEXT -> device.typeText(target, value)
            ActionType.CLEAR_TEXT -> device.clearText(target)
            ActionType.SUBMIT -> device.submit(target)
            ActionType.SCROLL -> device.scroll(target, !value.equals("backward", true))
            ActionType.SWIPE -> Direction.values().firstOrNull { it.name.equals(value, true) }
                ?.let { device.swipe(it) } ?: false
            ActionType.BACK -> device.back()
            ActionType.HOME -> device.home()
            ActionType.RECENTS -> device.recents()
            ActionType.WAIT -> {
                pause(step.timeoutMs.coerceIn(500, 10_000))
                true
            }
            ActionType.SCREENSHOT, ActionType.READ_SCREEN, ActionType.ASK_USER, ActionType.REPORT -> true
        }
    }

    /** Waits until the screen has changed and stopped moving. Returns whether it changed. */
    private suspend fun settle(before: ScreenState, timeoutMs: Long): Boolean {
        var previous = before
        var waited = 0L
        val limit = timeoutMs.coerceIn(1200, 10_000)
        while (waited < limit) {
            pause(POLL_MS)
            waited += POLL_MS
            val now = device.readScreen() ?: continue
            if (now != before && now == previous) return true
            if (now == before && waited >= 1200) return false
            previous = now
        }
        return previous != before
    }

    private companion object {
        const val MAX_STEPS = 15
        const val POLL_MS = 400L
        val QUIET = setOf(ActionType.WAIT, ActionType.READ_SCREEN, ActionType.SCREENSHOT)
    }
}
