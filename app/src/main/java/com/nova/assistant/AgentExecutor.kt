package com.nova.assistant

class AgentExecutor {

    data class ExecutionResult(
        val success: Boolean,
        val message: String
    )

    fun executePlan(plan: AgentPlan): ExecutionResult {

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
                    messages += "Screen-ஐ inspect செய்ய வேண்டும்"
                }

                AgentStepType.ANALYZE_SCREEN -> {
                    messages += "Screen content-ஐ analyze செய்ய வேண்டும்"
                }

                AgentStepType.OPEN_APP -> {
                    messages += "App-ஐ open செய்ய வேண்டும்"
                }

                AgentStepType.TAP -> {
                    messages += "Screen-ல் தேவையான இடத்தை tap செய்ய வேண்டும்"
                }

                AgentStepType.SWIPE -> {
                    messages += "Screen-ல் swipe செய்ய வேண்டும்"
                }

                AgentStepType.TYPE -> {
                    messages += "Text type செய்ய வேண்டும்"
                }

                AgentStepType.GO_BACK -> {
                    val service = MyAccessibilityService.instance

                    if (service == null) {
                        return ExecutionResult(
                            success = false,
                            message = "NOVA Accessibility ON இல்லை."
                        )
                    }

                    val ok = service.back()

                    if (ok) {
                        messages += "Back செய்துவிட்டேன்"
                    } else {
                        return ExecutionResult(
                            success = false,
                            message = "Back செய்ய முடியவில்லை."
                        )
                    }
                }

                AgentStepType.MODIFY -> {
                    messages += "Content/photo-வை modify செய்ய வேண்டும்"
                }

                AgentStepType.VERIFY -> {
                    messages += "செய்த action-ஐ verify செய்ய வேண்டும்"
                }

                AgentStepType.REPORT -> {
                    messages += "Result-ஐ user-க்கு report செய்ய வேண்டும்"
                }

                AgentStepType.ASK_USER -> {
                    messages += "User-கிட்ட clarification கேட்க வேண்டும்"
                }

                AgentStepType.CONFIRM -> {
                    messages += "User confirmation தேவை"
                }
            }
        }

        return ExecutionResult(
            success = true,
            message = messages.joinToString(" → ")
        )
    }
}
