package com.kelvincb.cepillarte.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val SAMPLE_RATE = 22_050

/** Una nota: frecuencia en Hz, duración y retraso en segundos, forma de onda y volumen. */
private data class Note(val frequency: Double, val duration: Double, val delay: Double = 0.0, val square: Boolean = false, val volume: Double = 0.3)

/** Sonidos generados en código, como en la versión web: pitidos, música retro y la alarma. */
class Sounds(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var music: AudioTrack? = null
    private var alarm: AudioTrack? = null
    private val oneShots = mutableListOf<AudioTrack>()

    /** Pitido al cambiar de fase o de tanda. */
    fun beep() = playOnce(listOf(Note(880.0, 0.35, volume = 0.45)))

    /** Melodía corta al terminar la rutina. */
    fun completion() = playOnce(
        listOf(523.0, 659.0, 784.0, 1047.0).mapIndexed { i, f -> Note(f, if (i == 3) 0.4 else 0.15, i * 0.15, square = true, volume = 0.25) },
    )

    /** Música retro de fondo en bucle, la misma melodía de la versión web. */
    fun startMusic() {
        if (music != null) return
        val melody = listOf(523, 659, 784, 1047, 784, 659, 523, 659, 784, 1047, 784, 659, 587, 740, 880, 1175, 880, 740, 523, 659, 784, 1047, 784, 659)
        val notes = melody.mapIndexed { i, f -> Note(f.toDouble(), 0.17, i * 0.18, square = true, volume = 0.12) }
        music = loop(render(notes, totalSeconds = 4.3), AudioAttributes.USAGE_MEDIA)
    }

    fun stopMusic() {
        music?.let(::release)
        music = null
    }

    /** Alarma fuerte en bucle por el canal de alarma, a todo volumen. */
    fun startAlarm() {
        if (alarm != null) return
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
        }
        val notes = (0 until 4).map { i -> Note(if (i % 2 == 0) 1900.0 else 1400.0, 0.2, i * 0.25, square = true, volume = 0.9) }
        alarm = loop(render(notes, totalSeconds = 1.0), AudioAttributes.USAGE_ALARM)
    }

    fun stopAlarm() {
        alarm?.let(::release)
        alarm = null
    }

    val alarmSounding: Boolean get() = alarm != null

    fun releaseAll() {
        stopMusic()
        stopAlarm()
        oneShots.toList().forEach(::release)
        oneShots.clear()
    }

    private fun playOnce(notes: List<Note>) {
        val total = notes.maxOf { it.delay + it.duration } + 0.05
        val samples = render(notes, total)
        val track = build(samples, AudioAttributes.USAGE_MEDIA) ?: return
        track.write(samples, 0, samples.size)
        track.setNotificationMarkerPosition(samples.size)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(t: AudioTrack) {
                oneShots.remove(t)
                release(t)
            }

            override fun onPeriodicNotification(t: AudioTrack) = Unit
        })
        oneShots += track
        track.play()
    }

    private fun loop(samples: ShortArray, usage: Int): AudioTrack? {
        val track = build(samples, usage) ?: return null
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, samples.size, -1)
        track.play()
        return track
    }

    private fun build(samples: ShortArray, usage: Int): AudioTrack? = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(if (usage == AudioAttributes.USAGE_ALARM) AudioAttributes.CONTENT_TYPE_SONIFICATION else AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
    }.getOrNull()

    private fun release(track: AudioTrack) {
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    private fun render(notes: List<Note>, totalSeconds: Double): ShortArray {
        val out = DoubleArray((totalSeconds * SAMPLE_RATE).toInt())
        for (note in notes) {
            val start = (note.delay * SAMPLE_RATE).toInt()
            val length = (note.duration * SAMPLE_RATE).toInt()
            for (i in 0 until length) {
                val index = start + i
                if (index >= out.size) break
                val t = i.toDouble() / SAMPLE_RATE
                val wave = sin(2 * PI * note.frequency * t)
                val shaped = if (note.square) (if (wave >= 0) 1.0 else -1.0) else wave
                // Se apaga poco a poco, como el exponentialRamp de la versión web.
                val envelope = exp(-4.6 * t / note.duration)
                out[index] += shaped * note.volume * envelope
            }
        }
        return ShortArray(out.size) { (out[it].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort() }
    }
}
