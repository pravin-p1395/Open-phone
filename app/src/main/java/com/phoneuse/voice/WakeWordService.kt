package com.phoneuse.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.phoneuse.R
import com.phoneuse.app.AppGraph
import com.phoneuse.app.SettingsStore
import com.phoneuse.assist.AssistSession
import com.phoneuse.assist.SubmitResult
import com.phoneuse.i18n.Lang
import com.phoneuse.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * "Hey <name>": listens for the assistant's name with the phone's speech recognizer (the language chosen under
 * Settings > Speak by voice, Hindi by default). "Hey Praveen open YouTube" runs the task straight away; "Hey Praveen"
 * alone beeps and then listens for the task. The task is sent the same way the side-button assistant sends it.
 *
 * It is a foreground service with a notification, because Android only lets an app listen in the background that
 * way. It waits while the app itself is open (the chat mic needs the recognizer) and while a task is running.
 */
class WakeWordService : Service() {
    private enum class Mode { WAKE, COMMAND }

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: VoiceRecognizer? = null
    private var mode = Mode.WAKE
    private var name = SettingsStore.DEFAULT_WAKE_NAME
    private var tag = "hi-IN"
    private var failures = 0
    private var ready = false
    private var quietUntil = 0L
    private var tone: ToneGenerator? = null
    private val restart = Runnable { listenForName() }
    private val startCommand = Runnable { listenForCommand() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                runCatching { AppGraph.settings.setWakeEnabled(false) }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        // A foreground service must show its notification within seconds of being started.
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                stopSelf()
                return@launch
            }
            val settings = AppGraph.settings
            name = settings.wakeName.first()
            tag = speechLanguageTag(settings.voiceLanguage.first(), Locale.getDefault())
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
            if (!ready) {
                ready = true
                if (!setUpRecognizer()) return@launch
            }
            restartSoon(0)
        }
        return START_STICKY
    }

    private fun setUpRecognizer(): Boolean {
        val r = VoiceRecognizer(
            context = this,
            onText = ::onHeard,
            onPartial = {},
            onInterrupted = ::onHeard,
            onAudioActivity = {},
        )
        if (r.engine == VoiceEngine.Dialog) {
            toast(tr("Voice input isn't available on this device", "이 기기에서 음성 입력을 쓸 수 없어요"))
            scope.launch {
                runCatching { AppGraph.settings.setWakeEnabled(false) }
                stopSelf()
            }
            return false
        }
        recognizer = r
        scope.launch {
            r.state.collect { s ->
                if (s.phase == VoicePhase.ERROR) {
                    val error = s.error
                    r.clearError()
                    onFailed(error)
                }
            }
        }
        return true
    }

    /** Listens for the name. Waits while the app is open (it needs the recognizer) or a task is running. */
    private fun listenForName() {
        val r = recognizer ?: return
        if (AppGraph.uiVisible.value || AppGraph.runner.running.value || SystemClock.uptimeMillis() < quietUntil) {
            restartSoon(2_000)
            return
        }
        mode = Mode.WAKE
        r.start(tag, waitSeconds = 10, pauseSeconds = VoiceRecognizer.SERVICE_PAUSE)
    }

    private fun listenForCommand() {
        val r = recognizer ?: return
        mode = Mode.COMMAND
        r.start(tag, waitSeconds = 7, pauseSeconds = VoiceRecognizer.SERVICE_PAUSE)
    }

    private fun onHeard(text: String) {
        if (text.isBlank()) return
        failures = 0
        when (mode) {
            Mode.WAKE -> {
                val match = WakeWord.match(text, name)
                when {
                    match == null -> restartSoon(200)
                    match.rest.isBlank() -> {
                        // Name only: a short beep, then the task. The delay keeps the beep out of the recording.
                        beep()
                        mode = Mode.COMMAND
                        main.removeCallbacks(restart)
                        main.postDelayed(startCommand, 450)
                    }
                    else -> submit(match.rest)
                }
            }
            Mode.COMMAND -> submit(text)
        }
    }

    private fun onFailed(error: VoiceError?) {
        val listening = recognizer?.state?.value?.listening == true
        when (error) {
            VoiceError.PERMISSION -> stopSelf()
            VoiceError.NO_MATCH, null -> {
                failures = 0
                if (!listening) restartSoon(250)
            }
            else -> {
                failures++
                if (failures >= MAX_FAILURES) {
                    toast(tr("Wake word stopped: voice recognition isn't working", "호출어를 멈췄어요: 음성 인식이 동작하지 않아요"))
                    scope.launch {
                        runCatching { AppGraph.settings.setWakeEnabled(false) }
                        stopSelf()
                    }
                } else if (!listening) {
                    restartSoon(minOf(30_000L, 1_000L shl minOf(failures, 5)))
                }
            }
        }
    }

    private fun submit(command: String) {
        val text = command.trim()
        mode = Mode.WAKE
        quietUntil = SystemClock.uptimeMillis() + 3_000
        val result = AssistSession.sender.submit(text, null) {}
        if (result is SubmitResult.Blocked) toast("${result.reason}: $text")
        restartSoon(3_200)
    }

    private fun restartSoon(delayMs: Long) {
        main.removeCallbacks(restart)
        main.postDelayed(restart, delayMs)
    }

    private fun beep() {
        runCatching {
            tone?.release()
            tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80).also { it.startTone(ToneGenerator.TONE_PROP_ACK, 200) }
        }
    }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    private fun goForeground(): Boolean = try {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Wake word", "호출어"), NotificationManager.IMPORTANCE_LOW),
        )
        startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        true
    } catch (e: Exception) {
        Log.w(TAG, "could not start in the foreground", e)
        false
    }

    private fun notification(): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (Lang.hindi) "“हे $name” सुन रहा है" else tr("Listening for “Hey $name”", "“Hey $name” 호출을 듣는 중")
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_phoneuse)
            .setContentTitle(title)
            .setContentText(tr("Say it, then what to do", "부르고 나서 할 일을 말해 주세요"))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null as Icon?, tr("Stop", "중지"), stop).build())
            .build()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        tone?.release()
        tone = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WakeWordService"
        private const val CHANNEL = "wake_word"
        private const val NOTIFICATION_ID = 4107
        private const val MAX_FAILURES = 8
        const val ACTION_STOP = "com.phoneuse.wake.STOP"

        /** Starts (or reloads) the service. Needs the microphone permission, and the app on screen on Android 14+. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, WakeWordService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "could not start", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }

        /** Brings the service back when it is switched on in Settings; called whenever the app opens. */
        fun restoreIfEnabled(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.Main).launch {
                val on = runCatching { AppGraph.settings.wakeEnabled.first() }.getOrDefault(false)
                if (on && app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start(app)
            }
        }
    }
}
