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
import com.nova.assistant.agent.AgentLoop
import com.nova.assistant.agent.VoiceRouting
import com.nova.assistant.cloud.CloudPlanner
import com.nova.assistant.control.AccessibilityDeviceController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class VoiceService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val processor = VoiceCommandProcessor()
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var task: Job? = null
    private var approval: CompletableDeferred<Boolean>? = null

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
                cancelTask()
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
                cancelTask()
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
        // The recognizer may get "Nova" right only in a later guess.
        val said = heard.firstOrNull { VoiceRouting.isGoal(it, wakeRequired) } ?: heard.first()
        // Shows what was understood, so a misheard command is easy to spot.
        if (!wakeRequired || VoiceRouting.isGoal(said, wakeRequired)) {
            Toast.makeText(this, "கேட்டது: $said", Toast.LENGTH_SHORT).show()
        }
        if (task?.isActive == true) {
            // While the agent works, only "stop" and an answer to its question are heard.
            when {
                heard.any(VoiceRouting::isStop) -> {
                    cancelTask()
                    say("நிறுத்திட்டேன்.")
                }
                approval != null -> {
                    // Other speech, such as a video playing, is neither yes nor no.
                    if (VoiceRouting.isApproval(said)) approval?.complete(true)
                    else if (VoiceRouting.isRefusal(said)) approval?.complete(false)
                    schedule(300)
                }
                else -> schedule(300)
            }
            return
        }
        if (VoiceRouting.isGoal(said, wakeRequired)) return startTask(said)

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

    private fun startTask(goal: String) {
        val service = MyAccessibilityService.instance
            ?: return say("NOVA Accessibility-ஐ ON பண்ணுங்க.")
        val token = NovaPrefs.token(this)
            ?: return say("NOVA setup-ல server token போடுங்க.")
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .map { it.loadLabel(packageManager).toString() }
            .distinct()
            .take(200)
        val loop = AgentLoop(
            AccessibilityDeviceController(service),
            CloudPlanner(token),
            apps,
            confirm = ::askApproval,
            log = { Log.d("NOVA", it) }
        )
        update("வேலை செய்யுது — நிறுத்த \"ஸ்டாப்\" சொல்லுங்க")
        Toast.makeText(this, "Agent யோசிக்கிறது…", Toast.LENGTH_SHORT).show()
        task = scope.launch {
            val result = loop.run(goal)
            task = null
            update(LISTENING)
            say(result.message)
        }
        schedule(300)
    }

    private suspend fun askApproval(question: String): Boolean {
        val answer = CompletableDeferred<Boolean>()
        approval = answer
        // The question must not contain the approval words, or the microphone could hear NOVA approve itself.
        say(question)
        return try {
            withTimeoutOrNull(30_000) { answer.await() } == true
        } finally {
            approval = null
        }
    }

    private fun cancelTask() {
        task?.cancel()
        task = null
        approval = null
        update(if (paused) PAUSED else LISTENING)
    }

    private fun say(text: String) {
        // Shown as well as spoken, so it can be read and screenshotted.
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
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
                handler.postDelayed(speechDone, 6000L + text.length * 150L)
                return
            }

            speaking = false
        }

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
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Setup",
                    PendingIntent.getActivity(
                        this,
                        4,
                        Intent(this, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_SETUP, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                ).build()
            )
            .build()

    override fun onDestroy() {
        started = false
        scope.cancel()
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
