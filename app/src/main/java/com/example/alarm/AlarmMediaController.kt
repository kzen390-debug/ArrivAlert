package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.model.AlarmPreferences
import com.example.data.model.VibrationPattern
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AlarmMediaController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var rampJob: Job? = null
    private var previewTimeoutJob: Job? = null
    private var isPlaying = false

    private val _isPreviewPlaying = MutableStateFlow(false)
    val isPreviewPlaying: StateFlow<Boolean> = _isPreviewPlaying.asStateFlow()

    fun startAlarm(prefs: AlarmPreferences) {
        stopAlarm()
        isPlaying = true
        _isPreviewPlaying.value = false
        startAudio(prefs)
        if (prefs.vibrationPattern != VibrationPattern.OFF) {
            startVibration(prefs.vibrationPattern, repeat = true)
        }
    }

    fun togglePreview(prefs: AlarmPreferences) {
        if (_isPreviewPlaying.value) {
            stopPreview()
            return
        }
        stopAlarm()
        isPlaying = true
        _isPreviewPlaying.value = true
        startAudio(prefs)
        if (prefs.vibrationPattern != VibrationPattern.OFF) {
            startVibration(prefs.vibrationPattern, repeat = true)
        }
        previewTimeoutJob = scope.launch {
            delay(5_000L)
            stopPreview()
        }
    }

    fun stopPreview() {
        if (!_isPreviewPlaying.value) return
        stopAlarm()
    }

    fun playVibrationSample(pattern: VibrationPattern) {
        if (_isPreviewPlaying.value || isPlaying) return
        stopVibration()
        if (pattern != VibrationPattern.OFF) {
            startVibration(pattern, repeat = false)
        }
    }

    fun stopAlarm() {
        isPlaying = false
        _isPreviewPlaying.value = false
        previewTimeoutJob?.cancel()
        previewTimeoutJob = null
        rampJob?.cancel()
        rampJob = null

        runCatching {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
        }
        mediaPlayer = null
        stopVibration()
    }

    private fun startAudio(prefs: AlarmPreferences) {
        val preferredUri = prefs.ringtoneUri?.let { Uri.parse(it) }
        val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        val headphoneConnected = prefs.headphoneAware && isHeadphoneConnected()
        val maxVolume = if (headphoneConnected) 0.55f else 1.0f
        val startVolume = if (prefs.gradualVolumeRamp) 0.12f else maxVolume

        val started = if (preferredUri != null) {
            tryStartMediaPlayer(preferredUri, startVolume) ||
                tryStartMediaPlayer(fallbackUri, startVolume)
        } else {
            tryStartMediaPlayer(fallbackUri, startVolume)
        }

        if (started && prefs.gradualVolumeRamp) {
            rampJob = scope.launch {
                val steps = 20
                for (step in 1..steps) {
                    if (!isActive || !isPlaying) break
                    delay(500L)
                    val progress = step / steps.toFloat()
                    val volume = startVolume + (maxVolume - startVolume) * progress
                    runCatching {
                        mediaPlayer?.setVolume(volume, volume)
                    }
                }
            }
        }
    }

    private fun tryStartMediaPlayer(uri: Uri?, initialVolume: Float): Boolean {
        if (uri == null) return false
        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                setVolume(initialVolume, initialVolume)
                prepare()
                start()
            }
            mediaPlayer = player
            true
        }.getOrElse {
            false
        }
    }

    private fun isHeadphoneConnected(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.any { device ->
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    device.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    private fun startVibration(pattern: VibrationPattern, repeat: Boolean) {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator() || pattern.timings.isEmpty()) return

        val repeatIndex = if (repeat) 0 else -1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(
                    pattern.timings,
                    pattern.amplitudes,
                    repeatIndex
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern.timings, repeatIndex)
        }
    }

    private fun stopVibration() {
        runCatching { getVibrator()?.cancel() }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
