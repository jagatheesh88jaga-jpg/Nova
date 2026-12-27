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
                    val text = MyAccessibilityService.screenText

                    if (text.isNullOrBlank()) {
                        messages += "Screen content கிடைக்கவில்லை."
                    } else {
                        messages += "Screen content கிடைத்தது."
                    }
                }

                AgentStepType.ANALYZE_SCREEN -> {
                    val text = MyAccessibilityService.screenText

                    if (text.isNullOrBlank()) {
                        messages += "Screen-ஐ analyze செய்ய content கிடைக்கவில்லை."
                    } else {
                        messages += "Screen content analyze செய்ய தயாராக உள்ளது."
                        messages += "Screen: ${text.take(3000)}"
                    }
                }

                AgentStepType.OPEN_APP -> {
                    messages += "App-ஐ open செய்ய வேண்டும்."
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
                    val success =
                        MyAccessibilityService.instance?.back() == true

                    messages += if (success) {
                        "Back செய்துவிட்டேன்."
                    } else {
                        "Back செய்ய முடியவில்லை."
                    }
                }

                AgentStepType.MODIFY -> {
                    messages += "Content/photo-வை modify செய்ய வேண்டும்."
                }

                AgentStepType.VERIFY -> {
                    val text = MyAccessibilityService.screenText

                    messages += if (text.isNullOrBlank()) {
                        "Action முடிந்ததா verify செய்ய screen content கிடைக்கவில்லை."
                    } else {
                        "Action பிறகு screen-ஐ verify செய்ய content கிடைத்துள்ளது."
                    }
                }

                AgentStepType.REPORT -> {
                    messages += "Result-ஐ user-க்கு report செய்ய வேண்டும்."
                }

                AgentStepType.ASK_USER -> {
                    messages += "User-கிட்ட clarification கேட்க வேண்டும்."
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
