package com.example
import android.app.*
import android.content.*
import android.media.*
import android.os.*
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import java.util.Locale

class EarGuardService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val CHANNEL_ID = "EarGuardChannel"
        const val ALERT_CHANNEL_ID = "EarGuardAlertChannel_v2"
        const val NOTIFICATION_ID = 101
        const val ALERT_NOTIFICATION_ID = 102
        const val ACTION_AWAKE = "ACTION_EARGUARD_AWAKE"
        const val ACTION_PERFORM_CHECK = "ACTION_EARGUARD_CHECK"
        const val ACTION_STATE_CHANGED = "ACTION_EARGUARD_STATE_CHANGED"

        const val PREFS_NAME = "EarGuardPrefs"
        const val KEY_TIMER_MINUTES = "selected_timer_minutes"

        const val GRACE_PERIOD_MS = 20_000L           // 20 seconds before pausing music
        const val SHUTDOWN_GRACE_MS = 2 * 60 * 1000L  // 2 minutes before full shutdown

        @Volatile
        var isRunning: Boolean = false
    }

    private lateinit var audioManager: AudioManager
    private lateinit var powerManager: PowerManager
    private lateinit var alarmManager: AlarmManager
    private lateinit var tts: TextToSpeech
    private val handler = Handler(Looper.getMainLooper())

    private var duckFocusRequest: AudioFocusRequest? = null
    private var isWaitingForResponse = false
    private var selectedMinutes = 5

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT && isWaitingForResponse) {
                handleUserAwake()
            }
        }
    }

    private val stopMusicRunnable = Runnable { stopMusic() }
    private val shutdownServiceRunnable = Runnable { shutdownService() }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        tts = TextToSpeech(this, this)
        createNotificationChannels()
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_AWAKE -> {
                handleUserAwake()
                return START_STICKY
            }
            ACTION_PERFORM_CHECK -> {
                performCheck()
                return START_STICKY
            }
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        selectedMinutes = intent?.getIntExtra(KEY_TIMER_MINUTES, prefs.getInt(KEY_TIMER_MINUTES, 5))
            ?: prefs.getInt(KEY_TIMER_MINUTES, 5)

        isRunning = true
        notifyStateChanged()

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("EarGuard Active ($selectedMinutes min)")
            .setContentText("Monitoring earphone playback every $selectedMinutes minutes.")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)
        scheduleNextCheck()
        return START_STICKY
    }

    private fun notifyStateChanged() {
        sendBroadcast(Intent(ACTION_STATE_CHANGED).setPackage(packageName))
    }

    private fun getCheckPendingIntent(): PendingIntent {
        val checkIntent = Intent(this, EarGuardService::class.java).apply {
            action = ACTION_PERFORM_CHECK
        }
        return PendingIntent.getService(
            this, 1, checkIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleNextCheck() {
        cancelScheduledCheck()
        val pendingIntent = getCheckPendingIntent()
        val intervalMs = selectedMinutes * 60 * 1000L
        val triggerTime = SystemClock.elapsedRealtime() + intervalMs

        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerTime,
                pendingIntent
            )
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }

    private fun cancelScheduledCheck() {
        alarmManager.cancel(getCheckPendingIntent())
    }

    private fun performCheck() {
        val earphonesIn = areEarphonesConnected()
        val musicPlaying = audioManager.isMusicActive
        val screenOff = !powerManager.isInteractive

        if (earphonesIn && musicPlaying && screenOff) {
            triggerVoiceWarning()
        } else {
            scheduleNextCheck()
        }
    }

    private fun areEarphonesConnected(): Boolean {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return devices.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreen() {
        try {
            val screenLock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "EarGuard:ScreenWake"
            )
            screenLock.acquire(25_000L)
        } catch (_: Exception) {
            // Ignored if screen wake is restricted
        }
    }

    private fun showAlertNotification(title: String, text: String) {
        val awakeIntent = Intent(this, EarGuardService::class.java).apply { action = ACTION_AWAKE }
        val awakePendingIntent = PendingIntent.getService(
            this, 0, awakeIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertNotification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "I am awake", awakePendingIntent)
            .setOngoing(true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ALERT_NOTIFICATION_ID, alertNotification)
    }

    private fun triggerVoiceWarning() {
        isWaitingForResponse = true

        wakeScreen()

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        duckFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .build()
        audioManager.requestAudioFocus(duckFocusRequest!!)

        tts.speak(
            "Hey dude, you might be asleep. Turning the music down.",
            TextToSpeech.QUEUE_FLUSH,
            null,
            "EarGuardAlert"
        )

        showAlertNotification(
            title = "Are you still awake?",
            text = "Stopping music in 20 seconds..."
        )

        handler.postDelayed(stopMusicRunnable, GRACE_PERIOD_MS)
    }

    private fun handleUserAwake() {
        isWaitingForResponse = false
        tts.stop()
        cancelScheduledCheck()
        handler.removeCallbacks(stopMusicRunnable)
        handler.removeCallbacks(shutdownServiceRunnable)
        duckFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ALERT_NOTIFICATION_ID)

        scheduleNextCheck()
    }

    private fun stopMusic() {
        duckFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }

        val downEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE)
        val upEvent = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE)
        audioManager.dispatchMediaKeyEvent(downEvent)
        audioManager.dispatchMediaKeyEvent(upEvent)

        showAlertNotification(
            title = "Music Stopped",
            text = "Tap 'I am awake' within 2 minutes to restart $selectedMinutes min timer."
        )

        handler.postDelayed(shutdownServiceRunnable, SHUTDOWN_GRACE_MS)
    }

    private fun shutdownService() {
        isWaitingForResponse = false
        isRunning = false
        cancelScheduledCheck()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ALERT_NOTIFICATION_ID)
        notifyStateChanged()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
        }
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "EarGuard Background", NotificationManager.IMPORTANCE_LOW)
        )

        val alertChannel = NotificationChannel(
            ALERT_CHANNEL_ID,
            "EarGuard Awake Alert",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(alertChannel)
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        cancelScheduledCheck()
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(unlockReceiver)
        tts.shutdown()
        notifyStateChanged()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}