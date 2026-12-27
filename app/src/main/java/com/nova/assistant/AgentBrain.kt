package com.nova.assistant

enum class AgentStepType {
    INSPECT_SCREEN,
    ANALYZE_SCREEN,
    OPEN_APP,
    TAP,
    SWIPE,
    TYPE,
    GO_BACK,
    MODIFY,
    VERIFY,
    REPORT,
    ASK_USER,
    CONFIRM
}

data class AgentStep(
    val type: AgentStepType,
    val description: String
)

data class AgentPlan(
    val goal: String,
    val steps: List<AgentStep>
)

class AgentBrain {

    private var lastPlan: AgentPlan? = null

    fun plan(
        userText: String,
        foregroundPackage: String?,
        screenAvailable: Boolean,
        screenText: String? = null
    ): AgentPlan {

        val text = userText.trim()

        if (isContinuation(text) && lastPlan != null) {
            val previous = lastPlan!!

            val continued = AgentPlan(
                goal = "$text — previous task continue",
                steps = previous.steps
            )

            lastPlan = continued
            return continued
        }

        val steps = mutableListOf<AgentStep>()

        if (isScreenQuestion(text)) {

            steps += AgentStep(
                AgentStepType.INSPECT_SCREEN,
                "Current screen content inspect செய்ய வேண்டும்"
            )

            if (!screenText.isNullOrBlank()) {
                steps += AgentStep(
                    AgentStepType.ANALYZE_SCREEN,
                    "கிடைத்த screen text-ஐ analyze செய்ய வேண்டும்"
                )
            } else {
                steps += AgentStep(
                    AgentStepType.ANALYZE_SCREEN,
                    "Screen content கிடைத்த பிறகு analyze செய்ய வேண்டும்"
                )
            }

            steps += AgentStep(
                AgentStepType.REPORT,
                "புரிந்த result-ஐ தமிழில் user-க்கு சொல்ல வேண்டும்"
            )

        } else if (isPhotoTask(text)) {

            steps += AgentStep(
                AgentStepType.INSPECT_SCREEN,
                "Current photo/editor screen inspect செய்ய வேண்டும்"
            )

            steps += AgentStep(
                AgentStepType.ANALYZE_SCREEN,
                "Photo மற்றும் editor context analyze செய்ய வேண்டும்"
            )

            if (isSuggestionRequest(text)) {

                steps += AgentStep(
                    AgentStepType.REPORT,
                    "Photo-வை மேம்படுத்தக்கூடிய changes suggest செய்ய வேண்டும்"
                )

            } else {

                steps += AgentStep(
                    AgentStepType.MODIFY,
                    "User கேட்ட photo modification செய்ய வேண்டும்"
                )

                steps += AgentStep(
                    AgentStepType.VERIFY,
                    "Modification சரியாக நடந்ததா verify செய்ய வேண்டும்"
                )

                steps += AgentStep(
                    AgentStepType.REPORT,
                    "Final result-ஐ user-க்கு report செய்ய வேண்டும்"
                )
            }

        } else if (isSensitiveTask(text)) {

            steps += AgentStep(
                AgentStepType.CONFIRM,
                "Sensitive action என்பதால் user confirmation தேவை"
            )

        } else if (isOpenRequest(text)) {

            steps += AgentStep(
                AgentStepType.OPEN_APP,
                "${extractAppName(text)} app-ஐ open செய்ய வேண்டும்"
            )

            steps += AgentStep(
                AgentStepType.VERIFY,
                "App சரியாக open ஆனதா verify செய்ய வேண்டும்"
            )

        } else {

            steps += AgentStep(
                AgentStepType.INSPECT_SCREEN,
                "Current context inspect செய்ய வேண்டும்"
            )

            if (!screenText.isNullOrBlank()) {
                steps += AgentStep(
                    AgentStepType.ANALYZE_SCREEN,
                    "Current screen text-ஐ analyze செய்ய வேண்டும்"
                )
            }

            steps += AgentStep(
                AgentStepType.ASK_USER,
                "தேவைப்பட்டால் clarification கேட்க வேண்டும்"
            )
        }

        val result = AgentPlan(
            goal = text,
            steps = steps
        )

        lastPlan = result
        return result
    }

    private fun isContinuation(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("அதை பண்ணு") ||
                t.contains("அதை செய்") ||
                t.contains("பண்ணு") ||
                t.contains("செய்") ||
                t.contains("do it") ||
                t.contains("continue") ||
                t.contains("அடுத்தது")
    }

    private fun isScreenQuestion(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("இங்க என்ன") ||
                t.contains("இது என்ன") ||
                t.contains("என்ன topic") ||
                t.contains("எதை பற்றி") ||
                t.contains("என்ன இருக்கு") ||
                t.contains("screen") ||
                t.contains("what is this") ||
                t.contains("what is on screen")
    }

    private fun isPhotoTask(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("photo") ||
                t.contains("போட்டோ") ||
                t.contains("image") ||
                t.contains("படம்") ||
                t.contains("poster") ||
                t.contains("edit") ||
                t.contains("மாற்று") ||
                t.contains("மாற்றம்")
    }

    private fun isSuggestionRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("என்ன மாற்றலாம்") ||
                t.contains("என்ன செய்யலாம்") ||
                t.contains("எப்படி நல்லா") ||
                t.contains("suggest") ||
                t.contains("idea") ||
                t.contains("ideas")
    }

    private fun isSensitiveTask(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("otp") ||
                t.contains("password") ||
                t.contains("பாஸ்வேர்ட்") ||
                t.contains("payment") ||
                t.contains("பணம் அனுப்பு") ||
                t.contains("buy") ||
                t.contains("purchase") ||
                t.contains("delete") ||
                t.contains("remove")
    }

    private fun isOpenRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("open") ||
                t.contains("திற") ||
                t.contains("ஓபன்") ||
                t.contains("launch")
    }

    private fun extractAppName(text: String): String {
        val t = text.lowercase()

        return when {
            t.contains("youtube") -> "YouTube"
            t.contains("chrome") -> "Chrome"
            t.contains("whatsapp") -> "WhatsApp"
            t.contains("instagram") -> "Instagram"
            t.contains("gallery") -> "Gallery"
            t.contains("photos") -> "Google Photos"
            else -> "கேட்கப்பட்ட app"
        }
    }
}
