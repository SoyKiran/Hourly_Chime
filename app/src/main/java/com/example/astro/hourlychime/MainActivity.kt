package com.example.astro.hourlychime

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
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
            setBackgroundColor(0xFF000000.toInt())
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 36, 24, 36)
        }

        val titleView = TextView(this).apply {
            text = "HOURLY CHIME"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 15f
            gravity = Gravity.CENTER
        }

        batteryText = TextView(this).apply {
            setTextColor(0xFFAAAAAA.toInt())
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 4)
        }

        statusText = TextView(this).apply {
            setTextColor(0xFF4CD964.toInt())
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        }

        @Suppress("UseSwitchCompatOrMaterialXml")
        enableSwitch = Switch(this).apply {
            text = "Active  "
            setTextColor(0xFFFFFFFF.toInt())
            isChecked = ChimeScheduler.isUserEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                ChimeScheduler.setUserEnabled(this@MainActivity, checked)
                refreshUi(ChimeScheduler.getBatteryPercent(this@MainActivity))
            }
        }

        hoursBtn = Button(this).apply {
            textSize = 12f
            setOnClickListener { showHoursDialog() }
        }

        val testBtn = Button(this).apply {
            text = "Test Chime"
            textSize = 12f
            setOnClickListener {
                ChimeScheduler.playSineChime(this@MainActivity)
            }
        }

        root.addView(titleView)
        root.addView(batteryText)
        root.addView(statusText)
        root.addView(enableSwitch)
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
        var tempStart = ChimeScheduler.getStartHour(this)
        var tempEnd = ChimeScheduler.getEndHour(this)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 16, 24, 8)
        }

        val startLabel = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            gravity = Gravity.CENTER
        }
        val endLabel = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 0)
        }

        fun updateLabels() {
            startLabel.text = String.format(Locale.US, "Start: %02d:00", tempStart)
            endLabel.text = String.format(Locale.US, "End:   %02d:00", tempEnd)
        }
        updateLabels()

        val startRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(Button(this@MainActivity).apply {
                text = "-"
                setOnClickListener {
                    tempStart = (tempStart + 23) % 24
                    updateLabels()
                }
            })
            addView(Button(this@MainActivity).apply {
                text = "+"
                setOnClickListener {
                    tempStart = (tempStart + 1) % 24
                    updateLabels()
                }
            })
        }

        val endRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(Button(this@MainActivity).apply {
                text = "-"
                setOnClickListener {
                    tempEnd = (tempEnd + 23) % 24
                    updateLabels()
                }
            })
            addView(Button(this@MainActivity).apply {
                text = "+"
                setOnClickListener {
                    tempEnd = (tempEnd + 1) % 24
                    updateLabels()
                }
            })
        }

        container.addView(startLabel)
        container.addView(startRow)
        container.addView(endLabel)
        container.addView(endRow)

        AlertDialog.Builder(this)
            .setTitle("Active Hours")
            .setView(container)
            .setPositiveButton("OK") { _, _ ->
                ChimeScheduler.setActiveHours(this, tempStart, tempEnd)
                refreshUi(ChimeScheduler.getBatteryPercent(this))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun refreshUi(batteryPct: Int) {
        val start = ChimeScheduler.getStartHour(this)
        val end = ChimeScheduler.getEndHour(this)
        hoursBtn.text = String.format(Locale.US, "Hours: %02d:00 - %02d:00", start, end)

        batteryText.text = "Battery: $batteryPct%"
        val enabled = ChimeScheduler.isUserEnabled(this)
        enableSwitch.isChecked = enabled

        when {
            !enabled -> {
                statusText.text = "Off"
                statusText.setTextColor(0xFFFF453A.toInt())
            }
            batteryPct < 10 -> {
                statusText.text = "Paused (<10%)"
                statusText.setTextColor(0xFFFF9F0A.toInt())
            }
            !ChimeScheduler.isWithinActiveHours(this) -> {
                statusText.text = "Quiet Hours"
                statusText.setTextColor(0xFF64D2FF.toInt())
            }
            else -> {
                statusText.text = "Armed (Next :00)"
                statusText.setTextColor(0xFF4CD964.toInt())
            }
        }
    }
}