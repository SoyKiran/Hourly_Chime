package com.example.astro.hourlychime

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object ChimeScheduler {
    private const val PREFS_NAME = "astro_hourly_chime_prefs"
    private const val KEY_ENABLED = "chime_enabled"
    private const val KEY_START_HOUR = "start_hour"
    private const val KEY_END_HOUR = "end_hour"
    private const val ALARM_REQ_CODE = 1001

    private var activeTrack: AudioTrack? = null

    fun isUserEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setUserEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        if (enabled) {
            evaluateAndSync(context)
        } else {
            cancelAlarm(context)
        }
    }

    fun getStartHour(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_START_HOUR, 8)
            .coerceIn(0, 23)

    fun getEndHour(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_END_HOUR, 23)
            .coerceIn(0, 23)

    fun setActiveHours(context: Context, startHour: Int, endHour: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_START_HOUR, startHour.coerceIn(0, 23))
            .putInt(KEY_END_HOUR, endHour.coerceIn(0, 23))
            .apply()
        evaluateAndSync(context)
    }

    fun isWithinActiveHours(context: Context, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
        val start = getStartHour(context)
        val end = getEndHour(context)
        return if (start <= end) {
            hourOfDay in start..end
        } else {
            hourOfDay >= start || hourOfDay <= end
        }
    }

    fun getChimeRepeatCount(hourOfDay: Int): Int = when (hourOfDay) {
        0 -> 3  // 00:00 -> 3 kere
        12 -> 2 // 12:00 -> 2 kere
        else -> 1
    }

    fun getBatteryPercent(context: Context): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else 100
    }

    fun evaluateAndSync(context: Context, knownBatteryPct: Int? = null) {
        val appContext = context.applicationContext
        if (!isUserEnabled(appContext)) {
            cancelAlarm(appContext)
            return
        }
        val pct = knownBatteryPct ?: getBatteryPercent(appContext)
        if (pct < 10) {
            cancelAlarm(appContext)
        } else {
            scheduleNextHour(appContext)
        }
    }

    fun scheduleNextHour(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val nextHour = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val pi = PendingIntent.getBroadcast(
            appContext,
            ALARM_REQ_CODE,
            Intent(appContext, ChimeAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextHour.timeInMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextHour.timeInMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextHour.timeInMillis, pi)
        }
    }

    fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            ALARM_REQ_CODE,
            Intent(context.applicationContext, ChimeAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
    }

    fun playSineChime(context: Context, repeatCount: Int = 1) {
        val appContext = context.applicationContext
        val count = repeatCount.coerceAtLeast(1)
        val durationSec = 2.25
        val gapBetweenChimesMs = 350L

        synchronized(this) {
            try {
                activeTrack?.pause()
                activeTrack?.flush()
                activeTrack?.release()
            } catch (_: Exception) {
            } finally {
                activeTrack = null
            }
        }

        Thread {
            val sampleRate = 44100
            val totalSamples = (sampleRate * durationSec).toInt()
            val pcm = ShortArray(totalSamples)

            // Daha tiz "çınnnnn" ve 2.8 sn doğal sönümleme
            val f1 = 4981.00
            val f2 = 10284.00

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val attack = (t / 0.0012).coerceIn(0.0, 1.0)
                val bodyDecay = exp(-3.80 * t)
                val overtoneDecay = exp(-4.0 * t)

                val wave = sin(2.0 * PI * f1 * t) * bodyDecay * 0.65 +
                        sin(2.0 * PI * f2 * t) * overtoneDecay * 0.35
                val sample = (wave * attack * 0.80).coerceIn(-1.0, 1.0)
                pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val bufferSize = maxOf(
                pcm.size * 2,
                AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            )

            for (rep in 0 until count) {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                synchronized(this) {
                    activeTrack = track
                }

                try {
                    track.write(pcm, 0, pcm.size)
                    track.play()

                    val deadlineMs = System.currentTimeMillis() + (durationSec * 1000L).toLong() + 150L
                    while (System.currentTimeMillis() < deadlineMs) {
                        val isSameTrack = synchronized(this) { activeTrack === track }
                        if (!isSameTrack) break
                        if (track.playbackHeadPosition >= totalSamples) break
                        Thread.sleep(50L)
                    }

                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                } catch (_: Exception) {
                    break
                } finally {
                    try {
                        track.release()
                    } catch (_: Exception) {
                    }
                    synchronized(this) {
                        if (activeTrack === track) {
                            activeTrack = null
                        }
                    }
                }

                val stillCurrent = synchronized(this) { activeTrack == null }
                if (!stillCurrent) break

                if (rep < count - 1) {
                    try {
                        Thread.sleep(gapBetweenChimesMs)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }.start()

        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        vibrator?.let {
            val singlePulse = longArrayOf(0, 100, 80, 100)
            val fullPattern = if (count <= 1) {
                singlePulse
            } else {
                val pauseMs = (durationSec * 1000L).toLong() + gapBetweenChimesMs - 280L
                val list = ArrayList<Long>()
                for (rep in 0 until count) {
                    if (rep == 0) {
                        list.add(0L)
                    } else {
                        list.add(pauseMs.coerceAtLeast(150L))
                    }
                    list.add(100L)
                    list.add(80L)
                    list.add(100L)
                }
                list.toLongArray()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                it.vibrate(VibrationEffect.createWaveform(fullPattern, -1), vAttrs)
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(fullPattern, -1)
            }
        }
    }
}

class ChimeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ChimeScheduler.isUserEnabled(context)) return
        val pct = ChimeScheduler.getBatteryPercent(context)
        if (pct < 10) {
            ChimeScheduler.evaluateAndSync(context, pct)
            return
        }
        val hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isSpecialHour = hourOfDay == 0 || hourOfDay == 12
        if (isSpecialHour || ChimeScheduler.isWithinActiveHours(context, hourOfDay)) {
            val repeatCount = ChimeScheduler.getChimeRepeatCount(hourOfDay)
            ChimeScheduler.playSineChime(context, repeatCount)
        }
        ChimeScheduler.scheduleNextHour(context)
    }
}

class BootAndPowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                ChimeScheduler.evaluateAndSync(context)
            }
            Intent.ACTION_BATTERY_CHANGED -> {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) {
                    val pct = (level * 100) / scale
                    ChimeScheduler.evaluateAndSync(context, pct)
                }
            }
        }
    }
}
/*
    // YEDEK TINI: C8 (4186.01 Hz) + C9 (8372.02 Hz), 2.8 sn, decay -1.75 / -4.2
    fun playSineChime_c8_28s(context: Context) {
        val appContext = context.applicationContext
        Thread {
            val sampleRate = 44100
            val durationSec = 2.8
            val totalSamples = (sampleRate * durationSec).toInt()
            val pcm = ShortArray(totalSamples)

            // Daha tiz "çınnnnn" ve 2.8 sn doğal sönümleme
            val f1 = 4186.01 // C8
            val f2 = 8372.02 // C9 (ince üst harmonik)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val attack = (t / 0.0012).coerceIn(0.0, 1.0)
                val bodyDecay = exp(-1.75 * t)
                val overtoneDecay = exp(-4.2 * t)

                val wave = sin(2.0 * PI * f1 * t) * bodyDecay * 0.80 +
                    sin(2.0 * PI * f2 * t) * overtoneDecay * 0.20
                val sample = (wave * attack * 0.42).coerceIn(-1.0, 1.0)
                pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val bufferSize = maxOf(
                pcm.size * 2,
                AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            )

            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            try {
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((durationSec * 1000L).toLong() + 100L)
                track.stop()
            } catch (_: Exception) {
            } finally {
                track.release()
            }
        }.start()

        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        vibrator?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pattern = longArrayOf(0, 100, 80, 100)
                val vAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                it.vibrate(VibrationEffect.createWaveform(pattern, -1), vAttrs)
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(longArrayOf(0, 100, 80, 100), -1)
            }
        }
    }
    */