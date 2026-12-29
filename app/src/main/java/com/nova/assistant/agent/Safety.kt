package com.nova.assistant.agent

import com.nova.assistant.perception.ScreenState

/** Decided on the phone, so a wrong or manipulated model answer cannot skip confirmation. */
object RiskPolicy {

    private val english = Regex(
        "\\b(delete|remove|erase|trash|discard|pay|buy|purchase|order|checkout|send|transfer|" +
            "uninstall|reset|format|logout|log out|sign out|subscribe|deactivate|password|confirm)\\b"
    )
    private val tamil = listOf("அழி", "நீக்கு", "டெலீட்", "பணம்", "அனுப்பு", "வாங்கு", "செலுத்து")

    fun needsConfirmation(step: AgentStep, screen: ScreenState): Boolean {
        if (step.needsConfirmation) return true
        if (step.action !in setOf(ActionType.TAP, ActionType.LONG_PRESS, ActionType.SUBMIT)) return false
        val node = screen.nodes.firstOrNull { it.id == step.target } ?: return false
        // Pressing enter in a chat box sends the message.
        val box = "${node.label} ${node.viewId.orEmpty()}".lowercase().replace('_', ' ')
        if (step.action == ActionType.SUBMIT && (box.contains("message") || box.contains("chat"))) return true
        return english.containsMatchIn(box) || tamil.any { box.contains(it) }
    }
}

/** Keeps one-time codes and secrets away from the cloud. */
object Privacy {

    private val secretWords = Regex(
        "\\b(otp|one[- ]time|verification code|security code|passcode|cvv|upi pin|enter pin)\\b"
    )
    private val digits = Regex("\\d(?:[ -]?\\d){2,}")

    private fun mentionsSecret(text: String) = secretWords.containsMatchIn(text.lowercase())

    /** True when NOVA must hand over to the user instead of reading further. */
    fun mustHandOver(screen: ScreenState) =
        screen.hasPasswordField || screen.nodes.any { it.editable && mentionsSecret("${it.label} ${it.viewId.orEmpty()}") }

    fun hasSecretText(screen: ScreenState) = screen.nodes.any { mentionsSecret(it.label) }

    fun redact(screen: ScreenState): ScreenState {
        if (!hasSecretText(screen)) return screen
        return screen.copy(nodes = screen.nodes.map { it.copy(label = it.label.replace(digits, "***")) })
    }
}
