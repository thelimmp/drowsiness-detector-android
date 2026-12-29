package com.example.somnolencia

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AlarmPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var toneThread: Thread? = null

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    @Volatile private var playing = false

    /**
     * Inicia la alarma inmediatamente a VOLUMEN MAXIMO y sin incremento gradual.
     */
    fun start() {
        if (playing) return
        playing = true

        // 1. Ajustar volumen del sistema al maximo para ALARME
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
        } catch (_: Exception) {
            // Fallback si MediaPlayer falla
        }

        // 2. Tono de alerta agudo e inmediato usando ToneGenerator (no depende de ramp-up)
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            toneThread = Thread {
                while (playing) {
                    try {
                        toneGenerator?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 350)
                        Thread.sleep(450)
                    } catch (_: Exception) {
                        break
                    }
                }
            }.apply { start() }
        } catch (_: Exception) {
        }

        // 3. Vibración fuerte en patrón continuo
        try {
            val pattern = longArrayOf(0, 500, 200, 500, 200)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (_: Exception) {
        }
    }

    fun stop() {
        playing = false
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {
        }

        try {
            toneThread?.interrupt()
            toneThread = null
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {
        }

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }
}
