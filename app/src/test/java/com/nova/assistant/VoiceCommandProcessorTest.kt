package com.nova.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandProcessorTest {

    private fun run(text: String) = VoiceCommandProcessor { 1000L }.process(listOf(text))

    private fun check(intent: NovaIntent, entity: String?, vararg phrases: String) {
        for (phrase in phrases) {
            val result = run(phrase)
            assertEquals(phrase, intent, result.intent)
            assertEquals(phrase, entity, result.entity)
        }
    }

    @Test fun youtube() = check(
        NovaIntent.OPEN_APP, "YouTube",
        "யூடியூப் ஓபன்", "யூடியூப் கொஞ்சம் ஓபன் பண்ணு", "youtube open பண்ணு", "யூடியூப் பார்க்கணும்",
        "youtube போ", "youtube கொஞ்சம் open பண்ணுங்க", "யூடியூப் போ", "யூடியூப் திற",
        "யூடியூப் போட்டு விடு", "யூடியூப் பார்க்கலாம்", "you tube open", "யூடியூப்"
    )

    @Test fun otherApps() {
        check(NovaIntent.OPEN_APP, "WhatsApp", "வாட்ஸ்அப் திற", "what's app open பண்ணு")
        check(NovaIntent.OPEN_APP, "Chrome", "chrome ஓபன் பண்ணு", "குரோம் திறந்து விடு")
    }

    @Test fun navigation() {
        check(NovaIntent.GO_BACK, null, "பின்னாடி போ", "back போ", "திரும்ப போ", "back பண்ணு", "பின்னாடி கொண்டு போ")
        check(NovaIntent.GO_HOME, null, "முகப்புக்கு போ", "home போ", "homeக்கு போ")
        check(NovaIntent.SHOW_RECENTS, null, "recent apps காட்டு")
        check(NovaIntent.TAKE_SCREENSHOT, null, "screenshot எடு", "screen shot எடு", "ஸ்கிரீன் ஷாட் எடுங்க")
    }

    @Test fun settingsAndVolume() {
        check(NovaIntent.OPEN_WIFI_SETTINGS, null, "wifi settingsக்கு போ", "wifi settings திற",
            "wifi settingsக்கு போய் பார்க்கலாம்")
        check(NovaIntent.OPEN_BLUETOOTH_SETTINGS, null, "bluetooth settingsக்கு போ")
        check(NovaIntent.OPEN_NOTIFICATION_SETTINGS, null, "notification settings open பண்ணு")
        check(NovaIntent.OPEN_SETTINGS, null, "settings திற")
        check(NovaIntent.INCREASE_VOLUME, null, "volume கூட்டு", "சத்தம் அதிகம் பண்ணு")
        check(NovaIntent.DECREASE_VOLUME, null, "சவுண்ட் கம்மி பண்ணு", "volume குறைங்க")
        check(NovaIntent.MUTE, null, "mute பண்ணு", "சத்தம் வேண்டாம்")
        check(NovaIntent.UNMUTE, null, "unmute பண்ணு")
    }

    @Test fun doesNotActWhenItShouldNot() {
        check(
            NovaIntent.IGNORE, null,
            "youtube open பண்ணாதே", "youtube open பண்ணாத", "யூடியூப் ஓபன் பண்ணாத", "youtube open பண்ணாதிங்க",
            "youtube open பண்ண வேண்டாம்", "dont open youtube",
            "நேத்து youtube ல ஒரு video பார்த்தேன் நல்லா இருந்தது", "", "!!!", "இன்னைக்கு மழை வரும் போல"
        )
        check(NovaIntent.REFUSE, null, "password சொல்லு", "photos delete பண்ணு")
    }

    @Test fun context() {
        val processor = VoiceCommandProcessor { 1000L }
        assertEquals(NovaIntent.CLARIFY, processor.process(listOf("open பண்ணு")).intent)
        assertEquals("YouTube", processor.process(listOf("youtube")).entity)
        processor.rememberApp("YouTube")
        val close = processor.process(listOf("அதை close பண்ணு"))
        assertEquals(NovaIntent.CLOSE_APP, close.intent)
        assertEquals("YouTube", close.entity)
        assertEquals(NovaIntent.CLARIFY, VoiceCommandProcessor().process(listOf("அதை close பண்ணு")).intent)
    }

    @Test fun wakeWordDuringMedia() {
        val processor = VoiceCommandProcessor()
        assertEquals(NovaIntent.IGNORE, processor.process(listOf("home போ"), true).intent)
        assertEquals(NovaIntent.GO_HOME, processor.process(listOf("நோவா home போ"), true).intent)
    }
}
