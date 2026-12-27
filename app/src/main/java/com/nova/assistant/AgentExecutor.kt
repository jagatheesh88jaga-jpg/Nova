package com.nova.assistant

import android.content.Intent

class AgentExecutor {

    private val phone = PhoneControlEngine()

    data class ExecutionResult(
        val success: Boolean,
        val message: String
    )

    fun execute(plan: AgentPlan): ExecutionResult {

        if (plan.steps.isEmpty()) {
            return ExecutionResult(
                false,
                "செய்ய வேண்டிய action கிடைக்கவில்லை."
            )
        }

        val messages = mutableListOf<String>()

        for (step in plan.steps) {

            val result = when (step.type) {

                AgentStepType.INSPECT_SCREEN -> {
                    phone.readScreen()
                }

                AgentStepType.ANALYZE_SCREEN -> {
                    val screen = phone.readScreen()

                    if (screen.success) {
                        PhoneControlEngine.ActionResult(
                            true,
                            "Screen content கிடைத்தது."
                        )
                    } else {
                        screen
                    }
                }

                AgentStepType.OPEN_APP -> {
                    openApp(step.target)
                }

                AgentStepType.TAP -> {
                    val target = step.target

                    if (target.isNullOrBlank()) {
                        PhoneControlEngine.ActionResult(
                            false,
                            "எதை tap செய்ய வேண்டும் என்று தெரியவில்லை."
                        )
                    } else {
                        phone.tap(target)
                    }
                }

                AgentStepType.TYPE -> {
                    val value = step.value

                    if (value.isNullOrBlank()) {
                        PhoneControlEngine.ActionResult(
                            false,
                            "Type செய்ய வேண்டிய text கிடைக்கவில்லை."
                        )
                    } else {
                        phone.type(value)
                    }
                }

                AgentStepType.SWIPE -> {
                    if (step.value.equals("up", ignoreCase = true)) {
                        phone.scrollBackward()
                    } else {
                        phone.scrollForward()
                    }
                }

                AgentStepType.GO_BACK -> {
                    phone.back()
                }

                AgentStepType.MODIFY -> {
                    PhoneControlEngine.ActionResult(
                        false,
                        "Photo modification engine இன்னும் connect செய்யப்படவில்லை."
                    )
                }

                AgentStepType.VERIFY -> {
                    val screen = phone.readScreen()

                    if (screen.success) {
                        PhoneControlEngine.ActionResult(
                            true,
                            "Action முடிந்ததா verify செய்ய screen மீண்டும் படித்தேன்."
                        )
                    } else {
                        screen
                    }
                }

                AgentStepType.REPORT -> {
                    PhoneControlEngine.ActionResult(
                        true,
                        "Action முடிந்தது."
                    )
                }

                AgentStepType.ASK_USER -> {
                    PhoneControlEngine.ActionResult(
                        true,
                        "இதை செய்ய இன்னும் கொஞ்சம் தகவல் வேண்டும்."
                    )
                }

                AgentStepType.CONFIRM -> {
                    PhoneControlEngine.ActionResult(
                        false,
                        step.value ?: "User confirmation தேவை."
                    )
                }
            }

            messages += result.message

            if (!result.success) {
                return ExecutionResult(
                    false,
                    messages.joinToString(" → ")
                )
            }
        }

        return ExecutionResult(
            true,
            messages.joinToString(" → ")
        )
    }

    private fun openApp(
        appName: String?
    ): PhoneControlEngine.ActionResult {

        if (appName.isNullOrBlank()) {
            return PhoneControlEngine.ActionResult(
                false,
                "எந்த app-ஐ திறக்க வேண்டும் என்று தெரியவில்லை."
            )
        }

        val service =
            MyAccessibilityService.instance
                ?: return PhoneControlEngine.ActionResult(
                    false,
                    "NOVA Accessibility ON இல்லை."
                )

        val manager = service.packageManager

        val entry = AppAliases.byName(appName)

        entry?.packages?.forEach { packageName ->

            val intent =
                manager.getLaunchIntentForPackage(packageName)

            if (intent != null) {

                val success = service.launch(intent)

                return PhoneControlEngine.ActionResult(
                    success,
                    if (success) {
                        "$appName open செய்தேன்."
                    } else {
                        "$appName open செய்ய முடியவில்லை."
                    }
                )
            }
        }

        val wanted =
            (entry?.aliases ?: listOf(appName))
                .map {
                    TamilNormalizer
                        .clean(it)
                        .replace(" ", "")
                }

        val launcher =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)

        @Suppress("DEPRECATION")
        val installed =
            manager.queryIntentActivities(
                launcher,
                0
            )

        for (info in installed) {

            val label =
                TamilNormalizer
                    .clean(
                        info.loadLabel(manager).toString()
                    )
                    .replace(" ", "")

            if (
                wanted.any { wantedName ->
                    label == wantedName ||
                        (
                            wantedName.length >= 4 &&
                                label.startsWith(wantedName)
                            )
                }
            ) {

                val intent =
                    manager.getLaunchIntentForPackage(
                        info.activityInfo.packageName
                    )

                if (intent != null) {

                    val success =
                        service.launch(intent)

                    return PhoneControlEngine.ActionResult(
                        success,
                        if (success) {
                            "$appName open செய்தேன்."
                        } else {
                            "$appName open செய்ய முடியவில்லை."
                        }
                    )
                }
            }
        }

        return PhoneControlEngine.ActionResult(
            false,
            "$appName phone-ல் கிடைக்கவில்லை."
        )
    }
}
