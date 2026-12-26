package com.nova.assistant

/**
 * NOVA Agent Brain
 *
 * Understand -> Plan -> Act -> Verify
 *
 * இது Android UI-ஐ நேரடியாக control செய்யாது.
 * முதலில் task-ஐ structured plan-ஆக மாற்றும்.
 * அடுத்த phase-ல் இந்த plan ActionExecutor + Screen Vision-க்கு connect ஆகும்.
 */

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
    val description: String,
    val data: Map<String, String> = emptyMap()
)

data class AgentPlan(
    val goal: String,
    val steps: List<AgentStep>,
    val needsConfirmation: Boolean = false,
    val confidence: Float = 0f
)

class AgentBrain {

    private var lastGoal: String? = null
    private var lastPlan: AgentPlan? = null

    fun plan(
        userText: String,
        foregroundPackage: String? = null,
        screenAvailable: Boolean = false
    ): AgentPlan {

        val text = userText
            .trim()
            .lowercase()

        if (text.isBlank()) {
            return remember(
                AgentPlan(
                    goal = "பயனர் கோரிக்கை இல்லை",
                    steps = listOf(
                        AgentStep(
                            AgentStepType.ASK_USER,
                            "என்ன செய்ய வேண்டும் என்று கேட்கவும்."
                        )
                    ),
                    confidence = 0.1f
                )
            )
        }

        /*
         * 1. Context continuation
         *
         * "அதை பண்ணு", "அதையே செய்", "சரி செய்"
         * போன்றவை previous task-ஐ continue செய்யும்.
         */
        if (isContinuation(text)) {
            val previous = lastPlan

            if (previous != null) {
                return remember(
                    previous.copy(
                        steps = previous.steps + AgentStep(
                            AgentStepType.VERIFY,
                            "முந்தைய task-ன் தற்போதைய screen state-ஐ மீண்டும் சரிபார்க்கவும்."
                        )
                    )
                )
            }

            return remember(
                AgentPlan(
                    goal = "முந்தைய context தேவை",
                    steps = listOf(
                        AgentStep(
                            AgentStepType.ASK_USER,
                            "எதை செய்ய வேண்டும் என்று தெளிவாக கேட்கவும்."
                        )
                    ),
                    confidence = 0.35f
                )
            )
        }

        /*
         * 2. Screen understanding
         *
         * "இங்க என்ன இருக்கு?"
         * "இந்த page பற்றி சொல்லு"
         * "என்ன topic?"
         */
        if (isScreenQuestion(text)) {

            val steps = mutableListOf<AgentStep>()

            if (!screenAvailable) {
                steps += AgentStep(
                    AgentStepType.INSPECT_SCREEN,
                    "தற்போதைய screen-ஐ capture செய்து AI vision-க்கு அனுப்பவும்."
                )
            }

            steps += AgentStep(
                AgentStepType.ANALYZE_SCREEN,
                "Screen-ல் உள்ள text, images, buttons மற்றும் முக்கியமான context-ஐ analyse செய்யவும்."
            )

            steps += AgentStep(
                AgentStepType.REPORT,
                "பயனர் கேட்ட விஷயத்தை தமிழில் சுருக்கமாக விளக்கவும்."
            )

            return remember(
                AgentPlan(
                    goal = "தற்போதைய screen-ஐ புரிந்துகொண்டு பதில் அளிக்கவும்",
                    steps = steps,
                    confidence = 0.92f
                )
            )
        }

        /*
         * 3. Photo / image editing request
         */
        if (isPhotoTask(text)) {

            val steps = mutableListOf<AgentStep>()

            if (!screenAvailable) {
                steps += AgentStep(
                    AgentStepType.INSPECT_SCREEN,
                    "தற்போதைய photo/editor screen-ஐ capture செய்யவும்."
                )
            }

            steps += AgentStep(
                AgentStepType.ANALYZE_SCREEN,
                "Photo மற்றும் editing app state-ஐ analyse செய்யவும்."
            )

            if (isSuggestionRequest(text)) {
                steps += AgentStep(
                    AgentStepType.REPORT,
                    "Photo-வில் செய்யக்கூடிய பயனுள்ள மாற்றங்களை பரிந்துரைக்கவும்."
                )
            } else {
                steps += AgentStep(
                    AgentStepType.MODIFY,
                    "பயனர் கேட்ட மாற்றத்தை editing app-ல் செய்ய திட்டமிடவும்."
                )

                steps += AgentStep(
                    AgentStepType.VERIFY,
                    "மாற்றம் உண்மையில் நடந்ததா என்பதை screen-ஐ மீண்டும் analyse செய்து சரிபார்க்கவும்."
                )

                steps += AgentStep(
                    AgentStepType.REPORT,
                    "முடிவு மற்றும் ஏதேனும் தோல்வியை தமிழில் தெரிவிக்கவும்."
                )
            }

            return remember(
                AgentPlan(
                    goal = "Photo editing task",
                    steps = steps,
                    confidence = 0.9f
                )
            )
        }

        /*
         * 4. Destructive / sensitive operations
         *
         * Delete, payment, OTP, password போன்றவற்றை
         * நேரடியாக execute செய்யாமல் confirmation தேவை.
         */
        if (isSensitiveTask(text)) {
            return remember(
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(
                            AgentStepType.ASK_USER,
                            "இந்த செயல் sensitive/destructive என்பதால் முதலில் தெளிவான confirmation கேட்கவும்."
                        )
                    ),
                    needsConfirmation = true,
                    confidence = 0.95f
                )
            )
        }

        /*
         * 5. App opening
         */
        if (isOpenRequest(text)) {
            val appName = extractAppName(text)

            if (appName != null) {
                return remember(
                    AgentPlan(
                        goal = "$appName திறக்கவும்",
                        steps = listOf(
                            AgentStep(
                                AgentStepType.OPEN_APP,
                                "$appName app-ஐ திறக்கவும்.",
                                mapOf("app" to appName)
                            ),
                            AgentStep(
                                AgentStepType.VERIFY,
                                "App சரியாக திறந்ததா என்பதை சரிபார்க்கவும்."
                            )
                        ),
                        confidence = 0.95f
                    )
                )
            }
        }

        /*
         * 6. General task
         *
         * Unknown request-ஐ blindly execute செய்யாமல்,
         * முதலில் context + screen inspect செய்யும்.
         */
        return remember(
            AgentPlan(
                goal = text,
                steps = listOf(
                    AgentStep(
                        AgentStepType.INSPECT_SCREEN,
                        "தற்போதைய app மற்றும் screen context-ஐ கண்டறியவும்."
                    ),
                    AgentStep(
                        AgentStepType.ANALYZE_SCREEN,
                        "பயனர் request-க்கு screen context பொருந்துகிறதா analyse செய்யவும்."
                    ),
                    AgentStep(
                        AgentStepType.ASK_USER,
                        "தேவையான information கிடைக்கவில்லை என்றால் clarification கேட்கவும்."
                    )
                ),
                confidence = 0.55f
            )
        )
    }

    private fun remember(plan: AgentPlan): AgentPlan {
        lastGoal = plan.goal
        lastPlan = plan
        return plan
    }

    private fun isContinuation(text: String): Boolean {
        val words = listOf(
            "அதை பண்ணு",
            "அதையே பண்ணு",
            "அதையே செய்",
            "செய்",
            "பண்ணு",
            "continue",
            "do it",
            "do that",
            "அதை செய்"
        )

        return words.any { text.contains(it) }
    }

    private fun isScreenQuestion(text: String): Boolean {
        val words = listOf(
            "இங்க என்ன",
            "இங்கே என்ன",
            "இந்த page",
            "இந்த பக்கம்",
            "இந்த screen",
            "என்ன topic",
            "எதை பற்றி",
            "என்ன இருக்கு",
            "என்ன நடக்குது",
            "what is this",
            "what's this",
            "what is happening"
        )

        return words.any { text.contains(it) }
    }

    private fun isPhotoTask(text: String): Boolean {
        val words = listOf(
            "photo",
            "போட்டோ",
            "படம்",
            "image",
            "போட்டோவை",
            "photoவை",
            "edit",
            "எடிட்",
            "poster",
            "போஸ்டர்"
        )

        return words.any { text.contains(it) }
    }

    private fun isSuggestionRequest(text: String): Boolean {
        val words = listOf(
            "என்ன மாற்றலாம்",
            "என்ன மாற்றம்",
            "என்ன செய்யலாம்",
            "suggest",
            "suggestion",
            "improve",
            "better",
            "மாற்றலாம்"
        )

        return words.any { text.contains(it) }
    }

    private fun isSensitiveTask(text: String): Boolean {
        val words = listOf(
            "otp",
            "password",
            "பாஸ்வேர்ட்",
            "payment",
            "pay",
            "பணம் அனுப்பு",
            "delete",
            "டெலிட்",
            "அழி",
            "purchase",
            "buy",
            "வாங்கு"
        )

        return words.any { text.contains(it) }
    }

    private fun isOpenRequest(text: String): Boolean {
        val words = listOf(
            "open",
            "ஓபன்",
            "திற",
            "திறக்க",
            "launch",
            "start"
        )

        return words.any { text.contains(it) }
    }

    private fun extractAppName(text: String): String? {

        val apps = mapOf(
            "youtube" to "YouTube",
            "யூட்யூப்" to "YouTube",
            "chrome" to "Chrome",
            "குரோம்" to "Chrome",
            "whatsapp" to "WhatsApp",
            "வாட்ஸ்அப்" to "WhatsApp",
            "instagram" to "Instagram",
            "இன்ஸ்டாகிராம்" to "Instagram",
            "gallery" to "Gallery",
            "கேலரி" to "Gallery",
            "settings" to "Settings",
            "செட்டிங்ஸ்" to "Settings"
        )

        return apps.entries
            .firstOrNull { text.contains(it.key) }
            ?.value
    }
}
