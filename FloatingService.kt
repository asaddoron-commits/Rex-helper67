package com.rexhelper.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: TextView
    private lateinit var panelView: LinearLayout
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams
    private lateinit var resultsLayout: LinearLayout
    private var isPanelOpen = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

        bubbleView = TextView(this).apply {
            text = "REX"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#CC1E1E2E"))
                setStroke(3, Color.parseColor("#89B4FA"))
            }
        }

        val sizePx = (52 * resources.displayMetrics.density).toInt()
        bubbleParams = WindowManager.LayoutParams(
            sizePx, sizePx, overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 300
        }

        setupBubbleDrag()
        windowManager.addView(bubbleView, bubbleParams)

        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                cornerRadius = 32f
                setColor(Color.parseColor("#EE181825"))
                setStroke(2, Color.parseColor("#89B4FA"))
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val searchBox = EditText(this).apply {
            hint = "Поиск (тачка, дом, бан)..."
            setHintTextColor(Color.parseColor("#9399B2"))
            setTextColor(Color.WHITE)
            isSingleLine = true
            setPadding(20, 16, 20, 16)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor("#313244"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#F38BA8"))
            textSize = 20f
            setPadding(24, 8, 8, 8)
            setOnClickListener { togglePanel() }
        }

        header.addView(searchBox)
        header.addView(closeBtn)
        panelView.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (280 * resources.displayMetrics.density).toInt()
            ).apply { topMargin = 16 }
        }
        resultsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(resultsLayout)
        panelView.addView(scroll)

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateResults(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        panelParams = WindowManager.LayoutParams(
            (310 * resources.displayMetrics.density).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        updateResults("")
    }

    private fun updateResults(query: String) {
        resultsLayout.removeAllViews()
        val items = AdminCommands.search(query)
        for (item in items) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(16, 18, 16, 18)
                background = GradientDrawable().apply {
                    cornerRadius = 14f
                    setColor(Color.parseColor("#24273A"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 8 }
            }

            val cmdText = TextView(this).apply {
                text = item.cmd
                setTextColor(Color.parseColor("#89B4FA"))
                textSize = 14f
                setPadding(0, 0, 16, 0)
            }

            val descText = TextView(this).apply {
                text = "— ${item.desc}"
                setTextColor(Color.parseColor("#CDD6F4"))
                textSize = 13f
            }

            row.addView(cmdText)
            row.addView(descText)

            row.setOnClickListener {
                togglePanel()
                val ok = AutoInsertService.instance?.insertCommand(item.cmd) ?: false
                if (!ok) {
                    Toast.makeText(
                        this,
                        "Включи 'REX Admin Helper' в Спец. возможностях и открой чат!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            resultsLayout.addView(row)
        }
    }

    private fun togglePanel() {
        if (isPanelOpen) {
            windowManager.removeView(panelView)
            bubbleView.visibility = View.VISIBLE
            isPanelOpen = false
        } else {
            bubbleView.visibility = View.GONE
            windowManager.addView(panelView, panelParams)
            isPanelOpen = true
        }
    }

    private fun setupBubbleDrag() {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubbleView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = bubbleParams.x
                    startY = bubbleParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true
                    bubbleParams.x = startX + dx
                    bubbleParams.y = startY + dy
                    windowManager.updateViewLayout(bubbleView, bubbleParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }
    }

    private fun startForegroundNotification() {
        val channelId = "rex_helper_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "REX Admin Helper",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            val notification = Notification.Builder(this, channelId)
                .setContentTitle("REX Admin Helper активен")
                .setContentText("Нажми на кнопку REX поверх игры")
                .setSmallIcon(android.R.drawable.ic_menu_search)
                .build()
            startForeground(1, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isPanelOpen) windowManager.removeView(panelView)
        if (::bubbleView.isInitialized) windowManager.removeView(bubbleView)
    }
}
