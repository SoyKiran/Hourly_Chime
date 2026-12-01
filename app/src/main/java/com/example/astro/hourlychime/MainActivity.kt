package com.example.astro.hourlychime

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var batteryText: TextView
    private lateinit var hoursBtn: Button
    private lateinit var enableSwitch: Switch

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
                ChimeScheduler.evaluateAndSync(context, pct)
                refreshUi(pct)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isVerticalScrollBarEnabled = false
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(34), dp(24), dp(42))
        }

        val titleView = TextView(this).apply {
            text = "HOURLY CHIME"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
        }

        batteryText = TextView(this).apply {
            setTextColor(0xFF9E9EA4.toInt())
            textSize = 11.5f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }

        statusText = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(12), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(12)
            }
        }

        // Active Switch Kartı
        val switchCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBackground(0xFF1C1C1E.toInt(), dp(22))
            setPadding(dp(16), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val activeLabel = TextView(this).apply {
            text = "Active"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        @Suppress("UseSwitchCompatOrMaterialXml")
        enableSwitch = Switch(this).apply {
            isChecked = ChimeScheduler.isUserEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                ChimeScheduler.setUserEnabled(this@MainActivity, checked)
                refreshUi(ChimeScheduler.getBatteryPercent(this@MainActivity))
            }
        }

        switchCard.addView(activeLabel)
        switchCard.addView(enableSwitch)

        // Çalışma Saatleri Butonu
        hoursBtn = Button(this).apply {
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            background = pillBackground(0xFF2C2C2E.toInt(), dp(22))
            setPadding(dp(14), dp(11), dp(14), dp(11))
            minimumHeight = 0
            minHeight = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener { showHoursDialog() }
        }

        // Test Chime Butonu
        val testBtn = Button(this).apply {
            text = "Test Chime"
            isAllCaps = false
            setTextColor(Color.BLACK)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            background = pillBackground(0xFF4CD964.toInt(), dp(22))
            setPadding(dp(14), dp(11), dp(14), dp(11))
            minimumHeight = 0
            minHeight = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                ChimeScheduler.playSineChime(this@MainActivity)
            }
        }

        root.addView(titleView)
        root.addView(batteryText)
        root.addView(statusText)
        root.addView(switchCard)
        root.addView(hoursBtn)
        root.addView(testBtn)
        scroll.addView(root)
        setContentView(scroll)

        ChimeScheduler.evaluateAndSync(this)
        refreshUi(ChimeScheduler.getBatteryPercent(this))
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val pct = ChimeScheduler.getBatteryPercent(this)
        ChimeScheduler.evaluateAndSync(this, pct)
        refreshUi(pct)
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(batteryReceiver)
    }

    private fun showHoursDialog() {
        val currentStart = ChimeScheduler.getStartHour(this)
        val currentEnd = ChimeScheduler.getEndHour(this)
        val hourLabels = Array(24) { h -> String.format(Locale.US, "%02d:00", h) }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(8))
        }

        fun buildHourColumn(title: String, initialHour: Int): Pair<LinearLayout, NumberPicker> {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
            }

            val label = TextView(this).apply {
                text = title
                setTextColor(0xFFAAAAAA.toInt())
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(4))
            }

            val picker = NumberPicker(this).apply {
                minValue = 0
                maxValue = 23
                displayedValues = hourLabels
                value = initialHour
                wrapSelectorWheel = true
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            }

            col.addView(label)
            col.addView(picker)
            return col to picker
        }

        val (startCol, startPicker) = buildHourColumn("START", currentStart)
        val (endCol, endPicker) = buildHourColumn("END", currentEnd)

        container.addView(startCol)
        container.addView(endCol)

        AlertDialog.Builder(this)
            .setTitle("Active Hours")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                ChimeScheduler.setActiveHours(this, startPicker.value, endPicker.value)
                refreshUi(ChimeScheduler.getBatteryPercent(this))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun refreshUi(batteryPct: Int) {
        val start = ChimeScheduler.getStartHour(this)
        val end = ChimeScheduler.getEndHour(this)
        hoursBtn.text = String.format(Locale.US, "Hours: %02d:00 – %02d:00", start, end)

        batteryText.text = "Battery: $batteryPct%"
        val enabled = ChimeScheduler.isUserEnabled(this)
        enableSwitch.isChecked = enabled

        when {
            !enabled -> {
                statusText.text = "Off"
                statusText.setTextColor(0xFFFF453A.toInt())
                statusText.background = pillBackground(0x33FF453A, dp(12))
            }
            batteryPct < 10 -> {
                statusText.text = "Paused (<10%)"
                statusText.setTextColor(0xFFFF9F0A.toInt())
                statusText.background = pillBackground(0x33FF9F0A, dp(12))
            }
            !ChimeScheduler.isWithinActiveHours(this) -> {
                statusText.text = "Quiet Hours"
                statusText.setTextColor(0xFF64D2FF.toInt())
                statusText.background = pillBackground(0x3364D2FF, dp(12))
            }
            else -> {
                statusText.text = "Armed (Next :00)"
                statusText.setTextColor(0xFF4CD964.toInt())
                statusText.background = pillBackground(0x334CD964, dp(12))
            }
        }
    }

    private fun pillBackground(color: Int, radiusPx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(color)
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}