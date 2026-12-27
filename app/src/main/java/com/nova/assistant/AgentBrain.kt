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
    val target: String? = null,
    val value: String? = null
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

        if (isContinuation(text)) {
            return lastPlan?.let { previous ->
                AgentPlan(
                    goal = previous.goal,
                    steps = previous.steps
                )
            } ?: AgentPlan(
                goal = text,
                steps = listOf(
                    AgentStep(AgentStepType.INSPECT_SCREEN),
                    AgentStep(AgentStepType.ANALYZE_SCREEN),
                    AgentStep(AgentStepType.ASK_USER)
                )
            )
        }

        val plan = when {
            isSensitiveTask(text) -> {
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(AgentStepType.INSPECT_SCREEN),
                        AgentStep(
                            AgentStepType.CONFIRM,
                            value = "இந்த action sensitive. User confirmation தேவை."
                        )
                    )
                )
            }

            isScreenQuestion(text) -> {
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(AgentStepType.INSPECT_SCREEN),
                        AgentStep(AgentStepType.ANALYZE_SCREEN),
                        AgentStep(AgentStepType.REPORT)
                    )
                )
            }

            isOpenRequest(text) -> {
                val app = extractAppName(text)

                AgentPlan(
                    goal = text,
                    steps = if (app != null) {
                        listOf(
                            AgentStep(
                                AgentStepType.OPEN_APP,
                                target = app
                            ),
                            AgentStep(AgentStepType.VERIFY),
                            AgentStep(AgentStepType.REPORT)
                        )
                    } else {
                        listOf(
                            AgentStep(AgentStepType.ASK_USER)
                        )
                    }
                )
            }

            isTapRequest(text) -> {
                val target = extractAfter(
                    text,
                    listOf(
                        "tap",
                        "click",
                        "press",
                        "தட்டு",
                        "கிளிக்",
                        "அழுத்து"
                    )
                )

                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(
                            AgentStepType.TAP,
                            target = target
                        ),
                        AgentStep(AgentStepType.VERIFY),
                        AgentStep(AgentStepType.REPORT)
                    )
                )
            }

            isTypeRequest(text) -> {
                val value = extractAfter(
                    text,
                    listOf(
                        "type",
                        "enter",
                        "search",
                        "டைப்",
                        "என்டர்",
                        "தேடு",
                        "search பண்ணு"
                    )
                )

                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(
                            AgentStepType.TYPE,
                            value = value
                        ),
                        AgentStep(AgentStepType.VERIFY),
                        AgentStep(AgentStepType.REPORT)
                    )
                )
            }

            isScrollRequest(text) -> {
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(
                            AgentStepType.SWIPE,
                            value = if (isUp(text)) "up" else "down"
                        ),
                        AgentStep(AgentStepType.VERIFY),
                        AgentStep(AgentStepType.REPORT)
                    )
                )
            }

            isBackRequest(text) -> {
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(AgentStepType.GO_BACK),
                        AgentStep(AgentStepType.VERIFY),
                        AgentStep(AgentStepType.REPORT)
                    )
                )
            }

            isPhotoTask(text) -> {
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(AgentStepType.INSPECT_SCREEN),
                        AgentStep(AgentStepType.ANALYZE_SCREEN),
                        AgentStep(
                            AgentStepType.MODIFY,
                            value = text
                        ),
                        AgentStep(AgentStepType.VERIFY),
                        AgentStep(AgentStepType.REPORT)
                    )
                )
            }

            else -> {
                AgentPlan(
                    goal = text,
                    steps = listOf(
                        AgentStep(AgentStepType.INSPECT_SCREEN),
                        AgentStep(AgentStepType.ANALYZE_SCREEN),
                        AgentStep(AgentStepType.ASK_USER)
                    )
                )
            }
        }

        lastPlan = plan
        return plan
    }

    private fun isContinuation(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("அதை பண்ணு") ||
            t.contains("அதை செய்") ||
            t.contains("அதை செய்ய") ||
            t.contains("do it") ||
            t.contains("do that") ||
            t.contains("go ahead") ||
            t == "செய்" ||
            t == "பண்ணு"
    }

    private fun isScreenQuestion(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("என்ன topic") ||
            t.contains("எதை பற்றி") ||
            t.contains("என்ன இருக்கு") ||
            t.contains("என்ன காட்டுது") ||
            t.contains("what is this") ||
            t.contains("what is this about") ||
            t.contains("இந்த screen") ||
            t.contains("இந்த பக்கத்தில்")
    }

    private fun isPhotoTask(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("photo") ||
            t.contains("போட்டோ") ||
            t.contains("image") ||
            t.contains("படம்") ||
            t.contains("poster") ||
            t.contains("edit")
    }

    private fun isSensitiveTask(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("otp") ||
            t.contains("password") ||
            t.contains("cvv") ||
            t.contains("payment") ||
            t.contains("pay") ||
            t.contains("purchase") ||
            t.contains("buy") ||
            t.contains("order") ||
            t.contains("delete") ||
            t.contains("otp") ||
            t.contains("பணம்") ||
            t.contains("வாங்கு") ||
            t.contains("ஆர்டர்") ||
            t.contains("டெலிட்")
    }

    private fun isOpenRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("open") ||
            t.contains("launch") ||
            t.contains("ஓபன்") ||
            t.contains("திற") ||
            t.contains("போ")
    }

    private fun isTapRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("tap") ||
            t.contains("click") ||
            t.contains("press") ||
            t.contains("தட்டு") ||
            t.contains("கிளிக்") ||
            t.contains("அழுத்து")
    }

    private fun isTypeRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("type") ||
            t.contains("enter") ||
            t.contains("search") ||
            t.contains("டைப்") ||
            t.contains("என்டர்") ||
            t.contains("தேடு")
    }

    private fun isScrollRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("scroll") ||
            t.contains("ஸ்க்ரோல்") ||
            t.contains("கீழே போ") ||
            t.contains("மேலே போ")
    }

    private fun isUp(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("up") ||
            t.contains("மேலே")
    }

    private fun isBackRequest(text: String): Boolean {
        val t = text.lowercase()

        return t.contains("back") ||
            t.contains("பின்னாடி") ||
            t.contains("திரும்ப")
    }

    private fun extractAppName(text: String): String? {
        val t = text.lowercase()

        val apps = listOf(
            "youtube",
            "யூடியூப்",
            "chrome",
            "குரோம்",
            "whatsapp",
            "வாட்ஸ்அப்",
            "instagram",
            "இன்ஸ்டாகிராம்",
            "facebook",
            "ஃபேஸ்புக்"
        )

        return apps.firstOrNull { t.contains(it) }
    }

    private fun extractAfter(
        text: String,
        keywords: List<String>
    ): String? {

        val lower = text.lowercase()

        for (keyword in keywords) {
            val index = lower.indexOf(keyword.lowercase())

            if (index >= 0) {
                val value = text
                    .substring(index + keyword.length)
                    .trim()

                if (value.isNotEmpty()) {
                    return value
                }
            }
        }

        return null
    }
}
