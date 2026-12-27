package com.nova.assistant

class AgentExecutor {

    data class ExecutionResult(
        val success: Boolean,
        val message: String
    )

    fun execute(plan: AgentPlan): ExecutionResult {

        if (plan.steps.isEmpty()) {
            return ExecutionResult(
                success = false,
                message = "செய்ய வேண்டிய action கிடைக்கவில்லை."
            )
        }

        val messages = mutableListOf<String>()

        for (step in plan.steps) {

            when (step.type) {

                AgentStepType.INSPECT_SCREEN -> {
                    val screenText =
                        MyAccessibilityService.instance
                            ?.getScreenText()
                            .orEmpty()

                    if (screenText.isEmpty()) {
                        messages += "Screen-ல் படிக்கக்கூடிய text கிடைக்கவில்லை."
                    } else {
                        messages +=
                            "Screen text கிடைத்தது: ${screenText.take(1000)}"
                    }
                }

                AgentStepType.ANALYZE_SCREEN -> {
                    val screenText =
                        MyAccessibilityService.instance
                            ?.getScreenText()
                            .orEmpty()

                    if (screenText.isEmpty()) {
                        messages += "Screen content analyze செய்ய text கிடைக்கவில்லை."
                    } else {
                        messages +=
                            "Screen content analyze செய்ய தயாராக உள்ளது."
                    }
                }

                AgentStepType.OPEN_APP -> {
                    messages += "App open செய்ய வேண்டும்."
                }

                AgentStepType.TAP -> {
                    messages += "Screen-ல் தேவையான இடத்தை tap செய்ய வேண்டும்."
                }

                AgentStepType.SWIPE -> {
                    messages += "Screen-ல் swipe செய்ய வேண்டும்."
                }

                AgentStepType.TYPE -> {
                    messages += "Text type செய்ய வேண்டும்."
                }

                AgentStepType.GO_BACK -> {
                    val result =
                        MyAccessibilityService.instance?.back() ?: false

                    messages +=
                        if (result) {
                            "Back action செய்தேன்."
                        } else {
                            "Back action செய்ய முடியவில்லை."
                        }
                }

                AgentStepType.MODIFY -> {
                    messages += "Content/photo modify செய்ய வேண்டும்."
                }

                AgentStepType.VERIFY -> {
                    val screenText =
                        MyAccessibilityService.instance
                            ?.getScreenText()
                            .orEmpty()

                    messages +=
                        if (screenText.isNotEmpty()) {
                            "Action முடிந்ததா verify செய்ய screen மீண்டும் படிக்கலாம்."
                        } else {
                            "Verify செய்ய screen text கிடைக்கவில்லை."
                        }
                }

                AgentStepType.REPORT -> {
                    messages += "Result-ஐ user-க்கு report செய்ய வேண்டும்."
                }

                AgentStepType.ASK_USER -> {
                    messages += "User-ிடம் clarification கேட்க வேண்டும்."
                }

                AgentStepType.CONFIRM -> {
                    messages += "User confirmation தேவை."
                }
            }
        }

        return ExecutionResult(
            success = true,
            message = messages.joinToString(" → ")
        )
    }
}
