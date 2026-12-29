package com.nova.assistant

import java.text.Normalizer

/** Meaning carried by a word, independent of language or script. */
enum class Concept {
    OPEN, WATCH, GO, CLOSE, BACK, HOME, RECENT, APPS, SCREENSHOT, TAKE, SETTINGS,
    WIFI, BLUETOOTH, NOTIFICATION, VOLUME, UP, DOWN, MUTE, UNMUTE,
    NEGATE, PRONOUN, AGAIN, WAKE, SENSITIVE, FILLER
}

data class Token(val text: String, val concepts: Set<Concept>)

object TamilNormalizer {

    private fun words(list: String): Set<String> =
        list.split(' ').filter { it.isNotBlank() }.map { nfc(it) }.toSet()

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    /** Whole-word matches. */
    private val exact: Map<Concept, Set<String>> = mapOf(
        Concept.OPEN to words("open opan oben start launch ஓபன் ஓப்பன் ஒபன் ஸ்டார்ட் போடு போடுங்க போட்டு podu poodu pottu"),
        Concept.WATCH to words("watch see show want வேணும் venum பாரு காட்டு காட்டுங்க kaattu kattu"),
        Concept.GO to words("go goto போ போங்க போங்கள் போய் போகலாம் போலாம் போகணும் po ponga poi pogalam polam"),
        Concept.CLOSE to words("close exit க்ளோஸ் குளோஸ் கிளோஸ் மூடு மூடுங்க மூடி நிறுத்து moodu"),
        Concept.BACK to words("back previous பேக் பின்னாடி பின்னால் பின்னே பின்ன பின்னுக்கு திரும்ப திரும்பி முந்தைய pinnadi pinnaadi pinaadi thirumba thirumbi"),
        Concept.HOME to words("home ஹோம்"),
        Concept.RECENT to words("recent recents ரீசன்ட் ரீசென்ட் ரீசெண்ட் சமீபத்திய"),
        Concept.APPS to words("app apps ஆப் ஆப்ஸ்"),
        Concept.SCREENSHOT to words("screenshot screenshots ஸ்கிரீன்ஷாட் ஸ்க்ரீன்ஷாட் ஸ்கிரின்ஷாட்"),
        Concept.TAKE to words("take capture எடு எடுங்க எடுக்க edu edunga பிடி"),
        Concept.WIFI to words("wifi வைஃபை வைபை வைஃபி"),
        Concept.VOLUME to words("volume sound வால்யூம் சவுண்ட் சத்தம் சத்தத்தை sattham satham"),
        Concept.UP to words("up increase raise louder அதிகம் அதிகமா அதிகமாக்கு கூட்டு கூட்டுங்க ஏத்து ஏத்துங்க ஏற்று athigam adhigam koottu kootu yethu"),
        Concept.DOWN to words("down decrease reduce lower quieter கம்மி கம்மியா kammi korai kurai"),
        Concept.MUTE to words("mute silent silence மியூட் ம்யூட் சைலன்ட் சைலண்ட் அமைதி"),
        Concept.UNMUTE to words("unmute அன்மியூட் அன்ம்யூட்"),
        Concept.NEGATE to words("dont not never no வேண்டாம் வேணாம் கூடாது vendam venam venaam"),
        Concept.PRONOUN to words("that it this அத அதை அதைய இத இதை adha adhai idha idhai"),
        Concept.AGAIN to words("again மறுபடி மறுபடியும் திரும்பவும் marupadi thirumbavum"),
        Concept.WAKE to words("nova noah நோவா நோவ நோவோ நோவாவ்"),
        Concept.SENSITIVE to words("delete uninstall password otp pay payment send transfer format reset அழி அழிச்சு டெலீட் பாஸ்வேர்ட் பணம் அனுப்பு"),
        Concept.FILLER to words(
            "please plz ப்ளீஸ் கொஞ்சம் konjam பண்ணு பண்ணுங்க பண்ணி பண்ணலாம் பண்ணிடு pannu pannunga panni " +
            "செய் செய்யுங்க விடு விடுங்க vidu கொண்டு வா வை to the a an my me i can you hey ok okay now " +
            "க்கு kku ku ஐ ல லே இல் டா டி ப்பா சரி இப்போ எனக்கு நான் ஒரு என்னோட on off ஆன் ஆஃப்"
        )
    )

    /** Prefix matches, so that Tamil verb and case endings are accepted. */
    private val stems: Map<Concept, Set<String>> = mapOf(
        Concept.OPEN to words("ஓபன் ஓப்பன் open திற"),
        Concept.WATCH to words("பார்க்க பாக்க paarka parka paaka pakka"),
        Concept.HOME to words("முகப்பு mugappu"),
        Concept.SETTINGS to words("setting செட்டிங் அமைப்பு"),
        Concept.BLUETOOTH to words("bluetooth ப்ளூடூத் புளூடூத் ப்ளூடுத்"),
        Concept.NOTIFICATION to words("notification நோட்டிபிகேஷன் நோட்டிஃபிகேஷன் அறிவிப்பு"),
        Concept.DOWN to words("குறை குறைச் கம்மி")
    )

    private val negativeEndings = listOf("ாத", "ாதே", "ாதடா", "ாதிங்க", "ாதீங்க", "ாதீர்கள்").map { nfc(it) }

    /** Words the recognizer often splits in two. */
    private val joins = listOf(
        Regex("screen\\s+shot") to "screenshot",
        Regex(nfc("ஸ்கிரீன்\\s+ஷாட்")) to nfc("ஸ்கிரீன்ஷாட்"),
        Regex(nfc("ஸ்க்ரீன்\\s+ஷாட்")) to nfc("ஸ்க்ரீன்ஷாட்"),
        Regex("\\bwi\\s+fi\\b") to "wifi",
        Regex("\\bblue\\s+tooth\\b") to "bluetooth",
        Regex("\\bun\\s+mute\\b") to "unmute"
    )

    fun clean(raw: String): String {
        var s = nfc(raw.take(300)).lowercase()
        s = s.replace(Regex("[\\u200B-\\u200D\\uFEFF'’]"), "")
        s = s.replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ")
        // "settingsக்கு" -> "settings க்கு"
        s = s.replace(Regex("(?<=[a-z0-9])(?=[\\u0B80-\\u0BFF])|(?<=[\\u0B80-\\u0BFF])(?=[a-z0-9])"), " ")
        s = s.trim().replace(Regex("\\s+"), " ")
        for ((pattern, replacement) in joins) s = s.replace(pattern, replacement)
        return s
    }

    fun tokenize(raw: String): List<Token> =
        clean(raw).split(' ').filter { it.isNotEmpty() }.map { Token(it, conceptsOf(it)) }

    private fun conceptsOf(word: String): Set<Concept> {
        val found = mutableSetOf<Concept>()
        exact.forEach { (concept, set) -> if (word in set) found += concept }
        stems.forEach { (concept, set) -> if (set.any { word.startsWith(it) }) found += concept }
        if (negativeEndings.any { word.endsWith(it) }) found += Concept.NEGATE
        return found
    }
}
