package com.nova.assistant.agent

import com.nova.assistant.AppAliases
import com.nova.assistant.Concept
import com.nova.assistant.TamilNormalizer

/** Decides what a sentence means for the agent, without any cloud call. */
object VoiceRouting {

    private val stopWords = setOf("stop", "cancel", "ஸ்டாப்", "நில்லு", "நில்", "நிறுத்து", "நிறுத்துங்க")
    private val approvals = listOf("செய்யலாம்", "பண்ணலாம்", "go ahead").map { TamilNormalizer.clean(it) }

    fun isStop(text: String) = TamilNormalizer.tokenize(text).any { it.text in stopWords }

    fun isRefusal(text: String) =
        isStop(text) || TamilNormalizer.tokenize(text).any { Concept.NEGATE in it.concepts }

    fun isApproval(text: String): Boolean {
        if (isRefusal(text)) return false
        val clean = TamilNormalizer.clean(text)
        return approvals.any { clean.contains(it) }
    }

    /** Words that chain one action to the next: "open X and then ...". */
    private val chains = listOf("பண்ணி", "பண்ணிட்டு", "போய்", "போயி", "போயிட்டு", "திறந்து")
        .map { TamilNormalizer.clean(it) }.toSet()

    /**
     * A goal says more than a fixed command can handle. It starts from the wake word, or, while nothing
     * is playing, asks to open something (any app) and chains a further action. Other speech stays on the phone.
     */
    fun isGoal(text: String, mediaPlaying: Boolean = false): Boolean {
        val tokens = TamilNormalizer.tokenize(text)
        if (tokens.any { Concept.NEGATE in it.concepts }) return false
        val app = AppAliases.find(tokens.map { it.text })
        val more = tokens.withIndex().any { (i, t) ->
            t.concepts.isEmpty() && t.text !in chains && (app == null || i !in app.tokenRange)
        }
        if (!more) return false
        if (tokens.any { Concept.WAKE in it.concepts }) return true
        // "X open பண்ணி ..." is a command even when NOVA has never heard of X.
        val names = app != null ||
            tokens.any { Concept.SETTINGS in it.concepts || Concept.OPEN in it.concepts }
        return !mediaPlaying && names && tokens.any { it.text in chains }
    }
}
