package com.example.monitor

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class AlarmAudioManager(private val context: Context) {

    private var alarmJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)

    fun startAlarm(
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        volumePercent: Int,
        sirenMode: Boolean = true
    ) {
        if (alarmJob?.isActive == true) return
        alarmJob = scope.launch {
            while (isActive) {
                if (vibrationEnabled) {
                    triggerUrgentVibration(sirenMode)
                }
                if (soundEnabled) {
                    val gain = volumePercent.coerceIn(10, 100) / 100f
                    if (sirenMode) {
                        playSweepingSiren(gain)
                    } else {
                        playDualChime(gain)
                    }
                }
                delay(if (sirenMode) 180L else 950L)
            }
        }
    }

    fun playTestSiren(volumePercent: Int, vibrationEnabled: Boolean) {
        scope.launch {
            if (vibrationEnabled) {
                triggerUrgentVibration(true)
            }
            playSweepingSiren(volumePercent.coerceIn(10, 100) / 100f)
        }
    }

    fun stopAlarm() {
        alarmJob?.cancel()
        alarmJob = null
        cancelVibration()
    }

    private fun playSweepingSiren(volumeGain: Float) {
        val sampleRate = 22050
        val durationSec = 0.72
        val totalSamples = (sampleRate * durationSec).toInt()
        val buffer = ShortArray(totalSamples)

        var phase = 0.0
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / totalSamples
            // Smooth oscillating safety siren between 720 Hz and 1220 Hz
            val sweep = 0.5 - 0.5 * kotlin.math.cos(2.0 * PI * t)
            val freq = 720.0 + sweep * 500.0
            phase += 2.0 * PI * freq / sampleRate
            val env = envelope(i, totalSamples)
            // Fundamental + slight 2nd harmonic for clear audibility on phone speakers
            val wave = (sin(phase) * 0.8 + sin(phase * 2.0) * 0.2) * env * volumeGain
            buffer[i] = (wave * Short.MAX_VALUE * 0.85).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        playPcmBuffer(sampleRate, buffer, waitMs = 740L)
    }

    private fun playDualChime(volumeGain: Float) {
        val sampleRate = 22050
        val noteDurationSamples = (sampleRate * 0.16).toInt()
        val gapSamples = (sampleRate * 0.06).toInt()
        val totalSamples = noteDurationSamples * 2 + gapSamples
        val buffer = ShortArray(totalSamples)

        for (i in 0 until noteDurationSamples) {
            val env = envelope(i, noteDurationSamples)
            val sample = sin(2.0 * PI * 660.0 * i / sampleRate) * env * volumeGain
            buffer[i] = (sample * Short.MAX_VALUE * 0.65).toInt().toShort()
        }
        val secondStart = noteDurationSamples + gapSamples
        for (i in 0 until noteDurationSamples) {
            val env = envelope(i, noteDurationSamples)
            val sample = sin(2.0 * PI * 880.0 * i / sampleRate) * env * volumeGain
            buffer[secondStart + i] = (sample * Short.MAX_VALUE * 0.70).toInt().toShort()
        }

        playPcmBuffer(sampleRate, buffer, waitMs = 450L)
    }

    private fun playPcmBuffer(sampleRate: Int, buffer: ShortArray, waitMs: Long) {
        val minBufSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(buffer.size * 2)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBufSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return

        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep(waitMs)
        } catch (_: Throwable) {
            // Ignore audio interrupted exceptions
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
        }
    }

    private fun envelope(index: Int, total: Int): Double {
        val attack = (total * 0.08).coerceAtLeast(1.0)
        val release = (total * 0.12).coerceAtLeast(1.0)
        return when {
            index < attack -> index / attack
            index > total - release -> (total - index) / release
            else -> 1.0
        }.coerceIn(0.0, 1.0)
    }

    private fun triggerUrgentVibration(sirenMode: Boolean) {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (sirenMode) {
                val pattern = longArrayOf(0, 320, 110, 320)
                val amplitudes = intArrayOf(0, 255, 0, 255)
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(260L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(if (sirenMode) longArrayOf(0, 320, 110, 320) else longArrayOf(0, 260), -1)
        }
    }

    private fun cancelVibration() {
        runCatching { getVibrator()?.cancel() }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
