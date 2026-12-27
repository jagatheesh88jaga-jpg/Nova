package com.nova.assistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.Toast
import java.util.Locale

class VoiceService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val processor = VoiceCommandProcessor()
    private val brain = AgentBrain()
    private val agentExecutor = AgentExecutor()
    private lateinit var executor: ActionExecutor
    private lateinit var audio: AudioManager

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var started = false
    private var paused = false
    private var screenOn = true
    private var speaking = false
    private var wakeRequired = false
    private var failures = 0
    private var status = ""

    private val listenTask = Runnable { listen() }
    private val watchdog = Runnable { resetRecognizer(1000) }
    private val speechDone = Runnable { speaking = false; schedule(300) }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            screenOn = intent?.action != Intent.ACTION_SCREEN_OFF
            if (screenOn) {
                schedule(500)
                update(if (paused) PAUSED else LISTENING)
            } else {
                stopListening()
                update("Screen off — mic நிறுத்தப்பட்டது")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        executor = ActionExecutor(this)
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        screenOn = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "NOVA status", NotificationManager.IMPORTANCE_LOW)
        )

        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        })

        tts = TextToSpeech(this) { result ->
            val engine = tts
            if (result == TextToSpeech.SUCCESS && engine != null) {
                if (engine.isLanguageAvailable(Locale("ta", "IN")) >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = Locale("ta", "IN")
                }

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        handler.post(speechDone)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        handler.post(speechDone)
                    }
                })

                ttsReady = true
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!started && !enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_PAUSE -> {
                paused = true
                stopListening()
                update(PAUSED)
            }

            else -> {
                paused = false
                failures = 0
                update(LISTENING)
                schedule(300)
            }
        }

        return START_NOT_STICKY
    }

    private fun enterForeground(): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return false
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(
                this,
                "Speech recognition app இல்ல. Google app-ஐ enable பண்ணுங்க.",
                Toast.LENGTH_LONG
            ).show()
        }

        return try {
            status = LISTENING

            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(
                    ID,
                    notification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(ID, notification())
            }

            started = true
            true
        } catch (e: Exception) {
            Log.e(
                "NOVA",
                "Cannot start foreground service: ${e.javaClass.simpleName}"
            )
            false
        }
    }

    private fun schedule(delayMs: Long) {
        handler.removeCallbacks(listenTask)

        if (started && !paused && screenOn) {
            handler.postDelayed(listenTask, delayMs)
        }
    }

    private fun listen() {
        if (paused || !screenOn || speaking) return

        if (audio.mode != AudioManager.MODE_NORMAL) {
            return schedule(3000)
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            update("Speech recognition கிடைக்கல")
            return schedule(60_000)
        }

        try {
            wakeRequired = audio.isMusicActive

            val engine = recognizer
                ?: SpeechRecognizer.createSpeechRecognizer(this).also {
                    it.setRecognitionListener(listener)
                    recognizer = it
                }

            val request = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    "ta-IN"
                )
                putExtra(
                    RecognizerIntent.EXTRA_MAX_RESULTS,
                    4
                )
                putExtra(
                    RecognizerIntent.EXTRA_CALLING_PACKAGE,
                    packageName
                )
            }

            engine.startListening(request)

            handler.removeCallbacks(watchdog)
            handler.postDelayed(watchdog, 30_000)

        } catch (e: Exception) {
            Log.w(
                "NOVA",
                "Listen failed: ${e.javaClass.simpleName}"
            )
            resetRecognizer(5000)
        }
    }

    private fun stopListening() {
        handler.removeCallbacks(listenTask)
        handler.removeCallbacks(watchdog)

        try {
            recognizer?.destroy()
        } catch (e: Exception) {
            Log.w(
                "NOVA",
                "Recognizer cleanup: ${e.javaClass.simpleName}"
            )
        }

        recognizer = null
    }

    private fun resetRecognizer(delayMs: Long) {
        stopListening()
        schedule(delayMs)
    }

    private val listener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) = Unit

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) = Unit

        override fun onEvent(
            eventType: Int,
            params: Bundle?
        ) = Unit

        override fun onResults(results: Bundle?) {
            handler.removeCallbacks(watchdog)
            failures = 0
            update(LISTENING)

            val heard =
                results
                    ?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )
                    .orEmpty()

            handle(heard)
        }

        override fun onError(error: Int) {
            handler.removeCallbacks(watchdog)

            when (error) {

                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    failures = minOf(failures + 1, 6)
                    schedule(500L * failures)
                }

                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER -> {
                    failures = minOf(failures + 1, 6)
                    update("Network பிரச்சனை — மறுபடி முயற்சிக்கிறேன்")

                    resetRecognizer(
                        minOf(
                            60_000L,
                            2000L shl failures
                        )
                    )
                }

                SpeechRecognizer.ERROR_AUDIO -> {
                    update("Microphone கிடைக்கல")
                    resetRecognizer(5000)
                }

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    update("Mic permission இல்ல — NOVA-வை திறங்க")
                    stopListening()
                }

                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    update("Google-ல Tamil voice-ஐ install பண்ணுங்க")
                    resetRecognizer(60_000)
                }

                SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> {
                    resetRecognizer(15_000)
                }

                else -> {
                    resetRecognizer(1500)
                }
            }
        }
    }

    private fun handle(heard: List<String>) {
        if (heard.isEmpty()) {
            return schedule(500)
        }
        val userText = heard.firstOrNull().orEmpty()
val foregroundApp = MyAccessibilityService.foregroundPackage

val plan = brain.plan(
    userText = userText,
    foregroundPackage = foregroundApp,
    screenAvailable = false
)

Log.d(
    "NOVA",
    "AgentBrain plan created: ${plan.steps.size} steps"
)
val execution = agentExecutor.executePlan(plan)

Log.d(
    "NOVA",
    "AgentExecutor result: ${execution.message}"
)

say(execution.message)

        val command = processor.process(
            heard,
            wakeRequired
        )

        Log.d(
            "NOVA",
            "intent=${command.intent} confidence=${command.confidence}"
        )

        if (command.intent == NovaIntent.IGNORE) {
            return schedule(300)
        }

        val outcome = executor.execute(command)

        val app = command.entity

        if (
            outcome.success &&
            app != null &&
            command.intent == NovaIntent.OPEN_APP
        ) {
            processor.rememberApp(app)
        }

        val reply = outcome.reply

        if (reply == null) {
            schedule(700)
        } else {
            say(reply)
        }
    }

    private fun say(text: String) {
        val engine = tts

        if (engine != null && ttsReady) {
            speaking = true
            stopListening()

            if (
                engine.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "nova"
                ) == TextToSpeech.SUCCESS
            ) {
                handler.removeCallbacks(speechDone)
                handler.postDelayed(speechDone, 6000)
                return
            }

            speaking = false
        }

        Toast.makeText(
            this,
            text,
            Toast.LENGTH_SHORT
        ).show()

        schedule(1000)
    }

    private fun update(text: String) {
        if (!started || status == text) return

        status = text

        getSystemService(
            NotificationManager::class.java
        ).notify(
            ID,
            notification()
        )
    }

    private fun action(
        label: String,
        command: String,
        code: Int
    ): Notification.Action {

        val pending = PendingIntent.getService(
            this,
            code,
            Intent(
                this,
                VoiceService::class.java
            ).setAction(command),
            PendingIntent.FLAG_IMMUTABLE or
                PendingIntent.FLAG_UPDATE_CURRENT
        )

        return Notification.Action.Builder(
            null,
            label,
            pending
        ).build()
    }

    private fun notification(): Notification =
        Notification.Builder(
            this,
            CHANNEL
        )
            .setSmallIcon(R.drawable.ic_nova)
            .setContentTitle("NOVA")
            .setContentText(status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                if (paused) {
                    action("Resume", ACTION_RESUME, 1)
                } else {
                    action("Pause", ACTION_PAUSE, 2)
                }
            )
            .addAction(
                action("Stop", ACTION_STOP, 3)
            )
            .build()

    override fun onDestroy() {
        started = false
        stopListening()
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(screenReceiver)
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "nova_status"
        private const val ID = 1

        private const val LISTENING =
            "NOVA கேட்டுக்கொண்டிருக்கிறது"

        private const val PAUSED =
            "NOVA pause-ல இருக்கு"

        const val ACTION_PAUSE =
            "com.nova.assistant.PAUSE"

        const val ACTION_RESUME =
            "com.nova.assistant.RESUME"

        const val ACTION_STOP =
            "com.nova.assistant.STOP"
    }
}
