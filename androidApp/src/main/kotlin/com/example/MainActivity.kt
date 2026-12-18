package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private var selectedMinutes = 5

    private lateinit var statusBadge: TextView
    private lateinit var timerSummaryText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private lateinit var timerDockHint: TextView

    private lateinit var btn5Min: Button
    private lateinit var btn8Min: Button
    private lateinit var btn13Min: Button

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == EarGuardService.ACTION_STATE_CHANGED) {
                refreshUI()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Seamless edge-to-edge dark system bars
        window.statusBarColor = Color.parseColor("#070B19")
        window.navigationBarColor = Color.parseColor("#0A263D")

        val prefs = getSharedPreferences(EarGuardService.PREFS_NAME, Context.MODE_PRIVATE)
        selectedMinutes = prefs.getInt(EarGuardService.KEY_TIMER_MINUTES, 5)

        // Root Midnight-Aurora Gradient Backdrop
        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#070B19"), // Deep Space Midnight
                    Color.parseColor("#17123B"), // Cosmic Indigo
                    Color.parseColor("#0A263D")  // Deep Aurora Teal
                )
            )
            setPadding(dp(20), dp(36), dp(20), dp(24))
        }

        // --- TOP BRANDING HEADER ---
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val appTitle = TextView(this).apply {
            text = "EARGUARD"
            textSize = 28f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            letterSpacing = 0.14f
            setTextColor(Color.parseColor("#F4F7FF"))
            gravity = Gravity.CENTER
        }

        val appSubtitle = TextView(this).apply {
            text = "Smart Sleep Audio Protection"
            textSize = 13f
            setTextColor(Color.parseColor("#8FA3C8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }

        topHeader.addView(appTitle)
        topHeader.addView(appSubtitle)

        // --- CENTER GLASS CONTROL CARD ---
        val centerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(26), dp(22), dp(26))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(26).toFloat()
                setColor(Color.parseColor("#141C36"))
                setStroke(dp(1), Color.parseColor("#33487A"))
            }
            elevation = dp(10).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        statusBadge = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
            setPadding(dp(16), dp(8), dp(16), dp(8))
            gravity = Gravity.CENTER
        }

        timerSummaryText = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.parseColor("#C7D4F0"))
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(22))
        }

        startButton = Button(this).apply {
            text = "START EARGUARD"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.05f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply { bottomMargin = dp(12) }

            setOnClickListener {
                requestPermissionsIfNeeded()
                val intent = Intent(this@MainActivity, EarGuardService::class.java).apply {
                    putExtra(EarGuardService.KEY_TIMER_MINUTES, selectedMinutes)
                }
                ContextCompat.startForegroundService(this@MainActivity, intent)
                EarGuardService.isRunning = true
                refreshUI()
            }
        }

        stopButton = Button(this).apply {
            text = "STOP EARGUARD"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.05f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply { bottomMargin = dp(12) }

            setOnClickListener {
                stopService(Intent(this@MainActivity, EarGuardService::class.java))
                EarGuardService.isRunning = false
                refreshUI()
            }
        }

        val batteryButton = Button(this).apply {
            text = "Allow Background Battery"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(Color.parseColor("#D6C7FF"))
            background = createPillDrawable(
                startColor = Color.parseColor("#251D4A"),
                endColor = Color.parseColor("#1D264F"),
                strokeColor = Color.parseColor("#7C4DFF"),
                radiusDp = 16
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            )

            setOnClickListener {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }

        centerCard.addView(statusBadge)
        centerCard.addView(timerSummaryText)
        centerCard.addView(startButton)
        centerCard.addView(stopButton)
        centerCard.addView(batteryButton)

        // --- SOUTH (BOTTOM) TIMER SELECTOR DOCK ---
        val southDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#10172E"))
                setStroke(dp(1), Color.parseColor("#2A3B66"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }

        timerDockHint = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        }

        val timerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        btn5Min = createTimerPill("5 MIN", 5, rightMarginDp = 8)
        btn8Min = createTimerPill("8 MIN", 8, rightMarginDp = 8)
        btn13Min = createTimerPill("13 MIN", 13, rightMarginDp = 0)

        timerRow.addView(btn5Min)
        timerRow.addView(btn8Min)
        timerRow.addView(btn13Min)

        southDock.addView(timerDockHint)
        southDock.addView(timerRow)

        root.addView(topHeader)
        root.addView(centerCard)
        root.addView(southDock)
        setContentView(root)

        refreshUI()
    }

    private fun createTimerPill(label: String, minutes: Int, rightMarginDp: Int): Button {
        return Button(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, dp(50), 1f).apply {
                marginEnd = dp(rightMarginDp)
            }
            setOnClickListener {
                if (!EarGuardService.isRunning) {
                    selectedMinutes = minutes
                    getSharedPreferences(EarGuardService.PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putInt(EarGuardService.KEY_TIMER_MINUTES, minutes)
                        .apply()
                    refreshUI()
                }
            }
        }
    }

    private fun refreshUI() {
        val running = EarGuardService.isRunning

        if (running) {
            statusBadge.text = "●  EARGUARD ACTIVE"
            statusBadge.setTextColor(Color.parseColor("#00F5A0"))
            statusBadge.background = createPillDrawable(
                startColor = Color.parseColor("#0C3B32"),
                endColor = Color.parseColor("#0C3B32"),
                strokeColor = Color.parseColor("#00E676"),
                radiusDp = 50
            )
            timerSummaryText.text = "Checking every $selectedMinutes min when screen is off"

            startButton.isEnabled = false
            startButton.alpha = 0.45f
            startButton.setTextColor(Color.parseColor("#A5D6C7"))
            startButton.background = createPillDrawable(
                startColor = Color.parseColor("#163D34"),
                endColor = Color.parseColor("#163D34"),
                strokeColor = Color.parseColor("#266355"),
                radiusDp = 18
            )

            stopButton.isEnabled = true
            stopButton.alpha = 1.0f
            stopButton.setTextColor(Color.WHITE)
            stopButton.background = createPillDrawable(
                startColor = Color.parseColor("#FF5252"),
                endColor = Color.parseColor("#D50000"),
                strokeColor = Color.parseColor("#FF8A80"),
                radiusDp = 18
            )

            timerDockHint.text = "TIMER LOCKED  •  STOP TO CHANGE"
            timerDockHint.setTextColor(Color.parseColor("#FFAB40"))
        } else {
            statusBadge.text = "●  STANDBY"
            statusBadge.setTextColor(Color.parseColor("#90CAF9"))
            statusBadge.background = createPillDrawable(
                startColor = Color.parseColor("#1A2747"),
                endColor = Color.parseColor("#1A2747"),
                strokeColor = Color.parseColor("#42A5F5"),
                radiusDp = 50
            )
            timerSummaryText.text = "Ready with $selectedMinutes-minute check interval"

            startButton.isEnabled = true
            startButton.alpha = 1.0f
            startButton.setTextColor(Color.parseColor("#041F17"))
            startButton.background = createPillDrawable(
                startColor = Color.parseColor("#00F5A0"),
                endColor = Color.parseColor("#00D9F5"),
                strokeColor = Color.parseColor("#80FFEA"),
                radiusDp = 18
            )

            stopButton.isEnabled = false
            stopButton.alpha = 0.45f
            stopButton.setTextColor(Color.parseColor("#B0A8B9"))
            stopButton.background = createPillDrawable(
                startColor = Color.parseColor("#3B1C24"),
                endColor = Color.parseColor("#3B1C24"),
                strokeColor = Color.parseColor("#5C2B37"),
                radiusDp = 18
            )

            timerDockHint.text = "SELECT CHECK INTERVAL"
            timerDockHint.setTextColor(Color.parseColor("#8FA3C8"))
        }

        styleTimerPill(btn5Min, minutes = 5, accentStart = "#00E5FF", accentEnd = "#0091EA", running = running)
        styleTimerPill(btn8Min, minutes = 8, accentStart = "#E040FB", accentEnd = "#AA00FF", running = running)
        styleTimerPill(btn13Min, minutes = 13, accentStart = "#FFCA28", accentEnd = "#FF6F00", running = running)
    }

    private fun styleTimerPill(
        button: Button,
        minutes: Int,
        accentStart: String,
        accentEnd: String,
        running: Boolean
    ) {
        val isSelected = selectedMinutes == minutes
        button.isEnabled = !running
        button.alpha = if (running && !isSelected) 0.35f else if (running) 0.75f else 1.0f

        if (isSelected) {
            button.setTextColor(Color.parseColor("#060B19"))
            button.background = createPillDrawable(
                startColor = Color.parseColor(accentStart),
                endColor = Color.parseColor(accentEnd),
                strokeColor = Color.WHITE,
                radiusDp = 14
            )
        } else {
            button.setTextColor(Color.parseColor("#B8C7E6"))
            button.background = createPillDrawable(
                startColor = Color.parseColor("#182240"),
                endColor = Color.parseColor("#131B33"),
                strokeColor = Color.parseColor("#2E3F6E"),
                radiusDp = 14
            )
        }
    }

    private fun createPillDrawable(
        startColor: Int,
        endColor: Int,
        strokeColor: Int,
        radiusDp: Int
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(startColor, endColor)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun requestPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            stateReceiver,
            IntentFilter(EarGuardService.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onResume() {
        super.onResume()
        refreshUI()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(stateReceiver)
    }
}