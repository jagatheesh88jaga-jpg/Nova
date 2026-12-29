package com.nova.assistant.agent

import com.nova.assistant.cloud.DecisionParser
import com.nova.assistant.control.DeviceController
import com.nova.assistant.control.Direction
import com.nova.assistant.perception.Bounds
import com.nova.assistant.perception.ScreenState
import com.nova.assistant.perception.UiNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun node(label: String, editable: Boolean = false) = UiNode(
    "n1", label, "Button", null, Bounds(0, 0, 10, 10), true, true, false, editable, false, null, false
)

private class FakeDevice(var label: String, val password: Boolean = false, val reacts: Boolean = true) : DeviceController {
    val taps = mutableListOf<String>()
    override fun readScreen() = ScreenState("app", listOf(node(label)), password)
    override fun openApp(name: String) = true
    override suspend fun tap(id: String): Boolean {
        taps += id
        if (reacts) label += "."
        return true
    }
    override suspend fun longPress(id: String) = true
    override fun typeText(id: String, text: String) = true
    override fun clearText(id: String) = true
    override fun submit(id: String) = true
    override fun select(id: String) = true
    override fun copy(id: String) = true
    override fun paste(id: String) = true
    override fun scroll(id: String, forward: Boolean) = true
    override suspend fun swipe(direction: Direction) = true
    override fun back() = true
    override fun home() = true
    override fun recents() = true
    override suspend fun screenshot(): ByteArray? = null
}

private class Script(vararg steps: AgentStep) : Planner {
    private val queue = steps.toMutableList()
    var calls = 0
    override suspend fun next(request: PlanRequest): Decision {
        calls++
        return Decision("ok", if (queue.size > 1) queue.removeAt(0) else queue.first())
    }
}

class AgentLoopTest {

    private val tap = AgentStep(ActionType.TAP, "n1")
    private val report = AgentStep(ActionType.REPORT)

    private fun run(device: FakeDevice, planner: Planner, approve: Boolean = false) = runBlocking {
        AgentLoop(device, planner, emptyList(), { approve }, pause = {}).run("goal")
    }

    @Test fun actsThenReports() {
        val device = FakeDevice("Display")
        assertTrue(run(device, Script(tap, report)).success)
        assertEquals(1, device.taps.size)
    }

    @Test fun riskyTapNeedsApproval() {
        val refused = FakeDevice("Delete")
        assertFalse(run(refused, Script(tap, report)).success)
        assertTrue(refused.taps.isEmpty())
        val allowed = FakeDevice("Delete")
        assertTrue(run(allowed, Script(tap, report), approve = true).success)
        assertEquals(1, allowed.taps.size)
    }

    @Test fun passwordScreenNeverReachesThePlanner() {
        val planner = Script(tap)
        assertFalse(run(FakeDevice("Login", password = true), planner).success)
        assertEquals(0, planner.calls)
    }

    @Test fun givesUpWhenNothingChanges() {
        val device = FakeDevice("Display", reacts = false)
        assertFalse(run(device, Script(tap)).success)
        assertEquals(3, device.taps.size)
    }

    @Test fun oneTimeCodesAreMasked() {
        val screen = ScreenState("sms", listOf(node("Your OTP is 482913")), false)
        assertEquals("Your OTP is ***", Privacy.redact(screen).nodes.single().label)
    }

    @Test fun routing() {
        assertTrue(VoiceRouting.isGoal("நோவா settings ல dark mode on பண்ணு"))
        assertFalse(VoiceRouting.isGoal("settings ல dark mode on பண்ணு"))
        assertFalse(VoiceRouting.isGoal("நோவா youtube open பண்ணு"))
        assertTrue(VoiceRouting.isStop("stop nova"))
        val heard = "யூடியூப் ஓபன் பண்ணி சர்ச் ஆப்ஷன் ஓபன் பண்ணு"
        assertTrue(VoiceRouting.isGoal(heard))
        assertFalse(VoiceRouting.isGoal(heard, mediaPlaying = true))
        assertFalse(VoiceRouting.isGoal("யூடியூப் ஓபன் பண்ணு"))
        assertTrue(VoiceRouting.isGoal("ஸ்னாப் சீட் ஓபன் பண்ணி ஒரு போட்டோ செலக்ட் பண்ணி எடிட் பண்ணு"))
        assertTrue(VoiceRouting.isApproval("ஆம் செய்யலாம்"))
        assertFalse(VoiceRouting.isApproval("வேண்டாம்"))
    }

    @Test fun parserRejectsUnknownActions() {
        val good = """{"plan":{"message":"m","steps":[{"action":"TAP","target":"n1","value":null}]}}"""
        assertEquals(AgentStep(ActionType.TAP, "n1"), DecisionParser.parse(good).step)
        assertTrue(runCatching { DecisionParser.parse(good.replace("TAP", "FORMAT_PHONE")) }.isFailure)
    }
}
