package com.nova.assistant

import java.text.Normalizer

data class AppEntry(
    val name: String,
    val aliases: List<String>,
    val packages: List<String>
)

data class AppMatch(val name: String, val tokenRange: IntRange)

/** To support another app, add one AppEntry line below. */
object AppAliases {

    val apps: List<AppEntry> = listOf(
        AppEntry("YouTube", listOf("youtube", "youtube app", "யூடியூப்", "யூடியுப்", "யூடியுப", "யூடியூபு", "யூட்யூப்"),
            listOf("com.google.android.youtube", "app.revanced.android.youtube")),
        AppEntry("WhatsApp", listOf("whatsapp", "whatsapp app", "வாட்ஸ்அப்", "வாட்சப்", "வாட்ஸப்", "வாட்ஸ்ஆப்", "வாட்ஸாப்"),
            listOf("com.whatsapp", "com.whatsapp.w4b")),
        AppEntry("Chrome", listOf("chrome", "google chrome", "குரோம்", "க்ரோம்", "கூகுள் குரோம்"),
            listOf("com.android.chrome", "com.chrome.beta")),
        AppEntry("Instagram", listOf("instagram", "insta", "இன்ஸ்டாகிராம்", "இன்ஸ்டா"), listOf("com.instagram.android")),
        AppEntry("Facebook", listOf("facebook", "பேஸ்புக்", "ஃபேஸ்புக்"), listOf("com.facebook.katana", "com.facebook.lite")),
        AppEntry("Telegram", listOf("telegram", "டெலிகிராம்", "டெலக்ராம்"), listOf("org.telegram.messenger")),
        AppEntry("Gmail", listOf("gmail", "ஜிமெயில்"), listOf("com.google.android.gm")),
        AppEntry("Maps", listOf("maps", "google maps", "மேப்ஸ்", "மேப்"), listOf("com.google.android.apps.maps")),
        AppEntry("Play Store", listOf("play store", "பிளே ஸ்டோர்", "ப்ளே ஸ்டோர்"), listOf("com.android.vending")),
        AppEntry("Spotify", listOf("spotify", "ஸ்பாட்டிஃபை"), listOf("com.spotify.music")),
        AppEntry("Camera", listOf("camera", "கேமரா", "கேமிரா"),
            listOf("com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.android.camera")),
        AppEntry("Photos", listOf("photos", "gallery", "கேலரி", "போட்டோஸ்"),
            listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery")),
        AppEntry("Calculator", listOf("calculator", "கால்குலேட்டர்"),
            listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.miui.calculator")),
        AppEntry("Clock", listOf("clock", "கடிகாரம்"),
            listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock")),
        AppEntry("Phone", listOf("dialer", "phone app", "டயலர்"),
            listOf("com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer")),
        AppEntry("Messages", listOf("messages", "sms", "மெசேஜ்"),
            listOf("com.google.android.apps.messaging", "com.samsung.android.messaging")),
        AppEntry("Contacts", listOf("contacts", "காண்டாக்ட்ஸ்"),
            listOf("com.google.android.contacts", "com.samsung.android.app.contacts"))
    )

    private val tamilSuffixes = listOf("", "ை", "ு", "ல", "ில்", "க்கு", "ுக்கு", "ப்க்கு", "ப்பை", "ப்ல", "ஐ")
        .map { nfc(it) }

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    private val index: List<Pair<String, AppEntry>> =
        apps.flatMap { app -> app.aliases.map { nfc(it).replace(" ", "") to app } }

    fun byName(name: String): AppEntry? = apps.firstOrNull { it.name == name }

    /** Longest match wins. Spaces are ignored, so "you tube" matches "youtube". */
    fun find(tokens: List<String>): AppMatch? {
        for (size in minOf(3, tokens.size) downTo 1) {
            for (start in 0..tokens.size - size) {
                val joined = tokens.subList(start, start + size).joinToString("")
                val hit = index.firstOrNull { (alias, _) -> matches(joined, alias) }
                if (hit != null) return AppMatch(hit.second.name, start until start + size)
            }
        }
        return null
    }

    private fun matches(heard: String, alias: String): Boolean {
        if (heard == alias) return true
        val isTamil = alias.first() in '\u0B80'..'\u0BFF'
        if (isTamil && heard.startsWith(alias) && heard.removePrefix(alias) in tamilSuffixes) return true
        // One-letter recognition mistakes, long words only.
        return alias.length >= 6 && heard.length >= 6 && oneEditApart(heard, alias)
    }

    private fun oneEditApart(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        return when {
            a.length == b.length -> i >= a.length || a.substring(i + 1) == b.substring(i + 1)
            a.length > b.length -> a.substring(i + 1) == b.substring(i)
            else -> a.substring(i) == b.substring(i + 1)
        }
    }
}
