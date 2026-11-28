package com.example.data.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Plays a guaranteed-audible Find My alarm chime on misplaced devices:
 * - Saves the user's current STREAM_ALARM volume
 * - Boosts STREAM_ALARM to 85% of maximum volume while ringing (bypasses normal media mute)
 * - Pulses rhythmic haptic vibration
 * - Restores the exact original STREAM_ALARM volume immediately on stop() or 15s auto-timeout
 */
class DeviceSoundFinder(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private val _ringingDeviceId = MutableStateFlow<String?>(null)
    val ringingDeviceId: StateFlow<String?> = _ringingDeviceId.asStateFlow()

    private var activeRingtone: Ringtone? = null
    private var savedAlarmVolume: Int? = null
    private var autoStopRunnable: Runnable? = null

    fun playFinderChime(deviceId: String) {
        stop()
        try {
            audioManager?.let { am ->
                val currentVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
                savedAlarmVolume = currentVol
                val boostedVol = (maxVol * 0.85f).roundToInt().coerceIn(1, maxVol)
                if (boostedVol > currentVol) {
                    runCatching {
                        am.setStreamVolume(AudioManager.STREAM_ALARM, boostedVol, 0)
                    }
                }
            }

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            val ringtone = RingtoneManager.getRingtone(appContext, uri)
            if (ringtone != null) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = true
                }
                ringtone.play()
                activeRingtone = ringtone
            }

            startVibrationPulse()
            _ringingDeviceId.value = deviceId

            val stopTask = Runnable { stop() }
            autoStopRunnable = stopTask
            handler.postDelayed(stopTask, AUTO_STOP_MS)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to play finder alarm chime: ${e.message}")
            restoreAlarmVolume()
            _ringingDeviceId.value = null
        }
    }

    fun stop() {
        autoStopRunnable?.let { handler.removeCallbacks(it) }
        autoStopRunnable = null

        runCatching {
            activeRingtone?.stop()
        }
        activeRingtone = null

        stopVibration()
        restoreAlarmVolume()
        _ringingDeviceId.value = null
    }

    private fun restoreAlarmVolume() {
        val original = savedAlarmVolume ?: return
        savedAlarmVolume = null
        runCatching {
            audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, original, 0)
        }
    }

    private fun getVibrator(): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun startVibrationPulse() {
        runCatching {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = longArrayOf(0L, 420L, 260L, 420L, 600L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        }
    }

    private fun stopVibration() {
        runCatching {
            getVibrator()?.cancel()
        }
    }

    private companion object {
        const val TAG = "DeviceSoundFinder"
        const val AUTO_STOP_MS = 15_000L
    }
}
