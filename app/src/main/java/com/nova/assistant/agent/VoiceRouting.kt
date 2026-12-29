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

    /**
     * A goal for the agent starts from the wake word and says more than a fixed command can handle.
     * Background speech without "நோவா" is never sent to the cloud.
     */
    fun isGoal(text: String): Boolean {
        val tokens = TamilNormalizer.tokenize(text)
        if (tokens.none { Concept.WAKE in it.concepts }) return false
        if (tokens.any { Concept.NEGATE in it.concepts }) return false
        val app = AppAliases.find(tokens.map { it.text })
        return tokens.withIndex().any { (i, t) ->
            t.concepts.isEmpty() && (app == null || i !in app.tokenRange)
        }
    }
}
