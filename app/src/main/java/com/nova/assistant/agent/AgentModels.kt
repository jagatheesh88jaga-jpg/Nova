package com.nova.assistant.agent

import com.nova.assistant.perception.ScreenState

enum class ActionType {
    OPEN_APP, TAP, LONG_PRESS, TYPE_TEXT, CLEAR_TEXT, SUBMIT, SCROLL, SWIPE,
    BACK, HOME, RECENTS, WAIT, SCREENSHOT, READ_SCREEN, ASK_USER, REPORT
}

data class AgentStep(
    val action: ActionType,
    val target: String? = null,
    val value: String? = null,
    val expectedResult: String = "",
    val timeoutMs: Long = 5000,
    val maxRetries: Int = 2,
    val needsConfirmation: Boolean = false
)

/** The planner's answer for one turn. step is null when it has nothing to do. */
data class Decision(val message: String, val step: AgentStep?)

data class PlanRequest(
    val goal: String,
    val screen: ScreenState,
    val screenshot: ByteArray?,
    val history: List<String>,
    val installedApps: List<String>
)

interface Planner {
    suspend fun next(request: PlanRequest): Decision
}
