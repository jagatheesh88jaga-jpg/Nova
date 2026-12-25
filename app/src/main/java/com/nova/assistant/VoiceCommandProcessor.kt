package com.nova.assistant

enum class NovaIntent {
    OPEN_APP, CLOSE_APP, GO_BACK, GO_HOME, SHOW_RECENTS, TAKE_SCREENSHOT, OPEN_SETTINGS,
    OPEN_WIFI_SETTINGS, OPEN_BLUETOOTH_SETTINGS, OPEN_NOTIFICATION_SETTINGS,
    INCREASE_VOLUME, DECREASE_VOLUME, MUTE, UNMUTE, CLARIFY, REFUSE, IGNORE
}

data class NovaCommand(
    val intent: NovaIntent,
    val entity: String? = null,
    val parameters: Map<String, String> = emptyMap(),
    val confidence: Float = 0f
)

/** Speech -> normalization -> concepts -> entity -> context -> confidence -> intent. */
class VoiceCommandProcessor(private val clock: () -> Long = System::currentTimeMillis) {

    private var lastApp: String? = null
    private var lastAppAt = 0L
    private var pending: String? = null
    private var pendingAt = 0L

    fun rememberApp(name: String) {
        lastApp = name
        lastAppAt = clock()
    }

    /** The recognizer returns several guesses. Use the first one that is clearly a command. */
    fun process(alternatives: List<String>, requireWakeWord: Boolean = false): NovaCommand {
        var fallback: NovaCommand? = null
        for ((position, text) in alternatives.take(4).withIndex()) {
            val command = analyze(text, requireWakeWord)
            // Never let a weaker guess override "don't do that" or a refusal.
            if (position == 0 && (command.parameters["negated"] == "true" || command.intent == NovaIntent.REFUSE)) {
                return commit(command)
            }
            if (command.intent != NovaIntent.IGNORE && command.intent != NovaIntent.CLARIFY &&
                command.intent != NovaIntent.REFUSE
            ) return commit(command)
            if (position == 0) fallback = command
        }
        return commit(fallback ?: NovaCommand(NovaIntent.IGNORE))
    }

    private fun commit(command: NovaCommand): NovaCommand {
        if (command.intent == NovaIntent.CLARIFY) {
            pending = command.parameters["pending"]
            pendingAt = clock()
        } else if (command.intent != NovaIntent.IGNORE) {
            pending = null
        }
        return command
    }

    private fun analyze(text: String, requireWakeWord: Boolean): NovaCommand {
        val tokens = TamilNormalizer.tokenize(text)
        if (tokens.isEmpty()) return NovaCommand(NovaIntent.IGNORE)

        val all = tokens.flatMap { it.concepts }.toSet()
        fun has(c: Concept) = c in all

        val waiting = pending?.takeIf { clock() - pendingAt < PENDING_MS }
        val recent = lastApp?.takeIf { clock() - lastAppAt < CONTEXT_MS }
        val woke = has(Concept.WAKE)
        if (requireWakeWord && !woke && waiting == null) return NovaCommand(NovaIntent.IGNORE)

        val app = AppAliases.find(tokens.map { it.text })
        val unknown = tokens.filterIndexed { i, t -> t.concepts.isEmpty() && (app == null || i !in app.tokenRange) }
        val penalty = 0.12f * unknown.size

        fun result(intent: NovaIntent, base: Float, entity: String? = null): NovaCommand {
            val confidence = (base - penalty + if (woke) 0.1f else 0f).coerceIn(0f, 1f)
            return if (confidence >= THRESHOLD) NovaCommand(intent, entity, confidence = confidence)
            else NovaCommand(NovaIntent.IGNORE, confidence = confidence)
        }
        fun ask(question: String, kind: String) =
            NovaCommand(NovaIntent.CLARIFY, parameters = mapOf("question" to question, "pending" to kind), confidence = 0.5f)

        val volumeContext = has(Concept.VOLUME) || waiting == "volume"

        // "சத்தம் வேண்டாம்" means mute; every other negation means do nothing.
        if (has(Concept.NEGATE)) {
            return if (volumeContext && !has(Concept.MUTE) && tokens.none { it.text == "dont" }) {
                result(NovaIntent.MUTE, 0.85f)
            } else {
                NovaCommand(NovaIntent.IGNORE, parameters = mapOf("negated" to "true"))
            }
        }

        if (has(Concept.SENSITIVE)) {
            return if (woke || tokens.size <= 5) NovaCommand(NovaIntent.REFUSE, confidence = 0.9f)
            else NovaCommand(NovaIntent.IGNORE)
        }

        if (has(Concept.SCREENSHOT)) return result(NovaIntent.TAKE_SCREENSHOT, 0.95f)
        if (has(Concept.UNMUTE)) return result(NovaIntent.UNMUTE, 0.95f)
        if (has(Concept.MUTE)) return result(NovaIntent.MUTE, 0.92f)
        if (volumeContext) {
            if (has(Concept.UP)) return result(NovaIntent.INCREASE_VOLUME, 0.95f)
            if (has(Concept.DOWN)) return result(NovaIntent.DECREASE_VOLUME, 0.95f)
            if (has(Concept.VOLUME) && unknown.isEmpty()) return ask("சத்தம் கூட்டணுமா, குறைக்கணுமா?", "volume")
        }
        if (has(Concept.VOLUME) && unknown.isNotEmpty()) return NovaCommand(NovaIntent.IGNORE)

        val verb = has(Concept.OPEN) || has(Concept.GO) || has(Concept.WATCH)
        val panel = if (verb || has(Concept.SETTINGS)) 0.95f else 0.75f
        if (has(Concept.WIFI)) return result(NovaIntent.OPEN_WIFI_SETTINGS, panel)
        if (has(Concept.BLUETOOTH)) return result(NovaIntent.OPEN_BLUETOOTH_SETTINGS, panel)
        if (has(Concept.NOTIFICATION)) return result(NovaIntent.OPEN_NOTIFICATION_SETTINGS, panel)
        if (has(Concept.SETTINGS)) return result(NovaIntent.OPEN_SETTINGS, if (verb) 0.95f else 0.75f)

        if (app != null) {
            return if (has(Concept.CLOSE)) result(NovaIntent.CLOSE_APP, 0.92f, app.name)
            else result(NovaIntent.OPEN_APP, if (verb || waiting == "app") 0.96f else 0.75f, app.name)
        }

        if (has(Concept.CLOSE) && unknown.isEmpty()) {
            return if (recent != null) result(NovaIntent.CLOSE_APP, 0.85f, recent)
            else ask("எந்த app-ஐ மூடணும்?", "close")
        }
        if ((has(Concept.PRONOUN) || has(Concept.AGAIN)) && has(Concept.OPEN) && unknown.isEmpty()) {
            return if (recent != null) result(NovaIntent.OPEN_APP, 0.85f, recent)
            else ask("எந்த app-ஐ திறக்கணும்?", "app")
        }

        if (has(Concept.RECENT)) return result(NovaIntent.SHOW_RECENTS, 0.92f)
        if (has(Concept.HOME)) return result(NovaIntent.GO_HOME, if (verb) 0.96f else 0.8f)
        if (has(Concept.BACK)) return result(NovaIntent.GO_BACK, if (verb) 0.96f else 0.8f)

        // A name that is not in the alias table: let the installed-app list decide.
        val named = unknown.joinToString(" ") { it.text }
        if (unknown.size in 1..2 && (has(Concept.OPEN) || waiting == "app")) {
            return NovaCommand(NovaIntent.OPEN_APP, named, confidence = 0.65f)
        }
        if (unknown.isEmpty() && has(Concept.OPEN)) return ask("எந்த app-ஐ திறக்கணும்?", "app")
        return NovaCommand(NovaIntent.IGNORE)
    }

    private companion object {
        const val THRESHOLD = 0.6f
        const val PENDING_MS = 30_000L
        const val CONTEXT_MS = 5 * 60_000L
    }
}
