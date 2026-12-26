package com.roomtimer.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Synthesizes a loud, clear dual-tone electronic alert directly on Android's ALARM stream
 * (AudioAttributes.USAGE_ALARM) using AudioTrack PCM streaming.
 *
 * - Alarm mode plays continuously for at least 15 seconds (exceeding the 6-second minimum)
 *   and can be stopped immediately when all expired rooms are acknowledged or muted.
 * - Preview mode plays a short sample (~1.8s) for testing alarm volume.
 */
class AlarmSoundPlayer(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val alarmAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val lock = Any()
    private val shouldPlay = AtomicBoolean(false)
    private val playUntilElapsedRealtime = AtomicLong(0L)

    @Volatile
    private var playbackThread: Thread? = null

    @Volatile
    private var currentTrack: AudioTrack? = null

    @Volatile
    private var activeMode: PlaybackMode = PlaybackMode.NONE

    private val _isAlarmPlaying = MutableStateFlow(false)
    val isAlarmPlaying: StateFlow<Boolean> = _isAlarmPlaying.asStateFlow()

    private val _isPreviewPlaying = MutableStateFlow(false)
    val isPreviewPlaying: StateFlow<Boolean> = _isPreviewPlaying.asStateFlow()

    private val cyclePcm: ShortArray by lazy { synthesizeDualToneCycle() }

    private enum class PlaybackMode {
        NONE,
        ALARM,
        PREVIEW
    }

    /**
     * Starts (or extends) continuous dual-tone alarm playback for at least [durationMillis] (default 15s, >= 6s).
     */
    fun startAlarm(durationMillis: Long = DEFAULT_ALARM_DURATION_MS, onFinished: (() -> Unit)? = null) {
        val safeDuration = durationMillis.coerceAtLeast(MIN_ALARM_DURATION_MS)
        val targetEnd = SystemClock.elapsedRealtime() + safeDuration

        synchronized(lock) {
            if (activeMode == PlaybackMode.ALARM && shouldPlay.get() && playbackThread?.isAlive == true) {
                // Extend existing alarm playback without interruption
                val currentEnd = playUntilElapsedRealtime.get()
                if (targetEnd > currentEnd) {
                    playUntilElapsedRealtime.set(targetEnd)
                }
                return
            }

            stopInternalLocked()
            activeMode = PlaybackMode.ALARM
            _isAlarmPlaying.value = true
            _isPreviewPlaying.value = false
            playUntilElapsedRealtime.set(targetEnd)
            shouldPlay.set(true)
            launchPlaybackThreadLocked(onFinished)
        }
    }

    /**
     * Toggles a short preview of the exact USAGE_ALARM dual-tone chime.
     */
    fun togglePreview() {
        synchronized(lock) {
            if (activeMode == PlaybackMode.PREVIEW && shouldPlay.get()) {
                stopInternalLocked()
                return
            }
            // If an actual alarm is already ringing, don't cut it short with preview
            if (activeMode == PlaybackMode.ALARM && shouldPlay.get()) {
                return
            }

            stopInternalLocked()
            activeMode = PlaybackMode.PREVIEW
            _isPreviewPlaying.value = true
            _isAlarmPlaying.value = false
            playUntilElapsedRealtime.set(SystemClock.elapsedRealtime() + PREVIEW_DURATION_MS)
            shouldPlay.set(true)
            launchPlaybackThreadLocked(onFinished = null)
        }
    }

    /**
     * Immediately stops alarm playback (called when all expired rooms are reset or muted).
     */
    fun stopAlarm() {
        synchronized(lock) {
            if (activeMode == PlaybackMode.ALARM) {
                stopInternalLocked()
            }
        }
    }

    /**
     * Immediately stops any active playback (alarm or preview).
     */
    fun stopAll() {
        synchronized(lock) {
            stopInternalLocked()
        }
    }

    private fun stopInternalLocked() {
        shouldPlay.set(false)
        playUntilElapsedRealtime.set(0L)
        try {
            currentTrack?.pause()
            currentTrack?.flush()
            currentTrack?.stop()
        } catch (_: Throwable) {
            // AudioTrack might already be stopped or uninitialized
        }
        playbackThread?.interrupt()
        playbackThread = null
        activeMode = PlaybackMode.NONE
        _isAlarmPlaying.value = false
        _isPreviewPlaying.value = false
    }

    private fun launchPlaybackThreadLocked(onFinished: (() -> Unit)?) {
        val thread = Thread {
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(alarmAttributes)
                .setOnAudioFocusChangeListener { /* Alarm keeps playing regardless of transient ducking */ }
                .build()

            var track: AudioTrack? = null
            try {
                audioManager.requestAudioFocus(focusRequest)

                val minBufferBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(CHUNK_SAMPLES * 2)

                track = AudioTrack.Builder()
                    .setAudioAttributes(alarmAttributes)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufferBytes * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                currentTrack = track
                track.play()

                val pcm = cyclePcm
                var offset = 0

                while (shouldPlay.get() && SystemClock.elapsedRealtime() < playUntilElapsedRealtime.get()) {
                    val remainingInCycle = pcm.size - offset
                    val chunkSize = min(CHUNK_SAMPLES, remainingInCycle)
                    val written = track.write(pcm, offset, chunkSize)
                    if (written < 0) break
                    offset += chunkSize
                    if (offset >= pcm.size) {
                        offset = 0
                    }
                }
            } catch (_: InterruptedException) {
                // Cleanly interrupted by stop()
            } catch (_: Throwable) {
                // Prevent audio device error from crashing service or UI
            } finally {
                try {
                    track?.pause()
                    track?.flush()
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
                try {
                    audioManager.abandonAudioFocusRequest(focusRequest)
                } catch (_: Throwable) {
                }

                synchronized(lock) {
                    if (currentTrack === track) {
                        currentTrack = null
                    }
                    if (playbackThread === Thread.currentThread()) {
                        playbackThread = null
                        activeMode = PlaybackMode.NONE
                        _isAlarmPlaying.value = false
                        _isPreviewPlaying.value = false
                    }
                }
                onFinished?.invoke()
            }
        }.apply {
            name = "RoomTimerAlarmAudioThread"
            priority = Thread.MAX_PRIORITY
            isDaemon = true
        }
        playbackThread = thread
        thread.start()
    }

    /**
     * Synthesizes a 600ms dual-tone electronic alert cycle:
     * - 180ms high-clarity Tone 1 (1174.66 Hz D6 + harmonics)
     * - 40ms short gap
     * - 180ms high-clarity Tone 2 (1567.98 Hz G6 + harmonics)
     * - 200ms rhythmic pause
     * Smooth 8ms fade-in/out envelopes eliminate audio clicks while maintaining strong loudness.
     */
    private fun synthesizeDualToneCycle(): ShortArray {
        val tone1Samples = (SAMPLE_RATE * 0.180).toInt()
        val gap1Samples = (SAMPLE_RATE * 0.040).toInt()
        val tone2Samples = (SAMPLE_RATE * 0.180).toInt()
        val pauseSamples = (SAMPLE_RATE * 0.200).toInt()
        val totalSamples = tone1Samples + gap1Samples + tone2Samples + pauseSamples

        val buffer = ShortArray(totalSamples)
        fillElectronicTone(
            target = buffer,
            startIndex = 0,
            length = tone1Samples,
            frequencyHz = 1174.66
        )
        fillElectronicTone(
            target = buffer,
            startIndex = tone1Samples + gap1Samples,
            length = tone2Samples,
            frequencyHz = 1567.98
        )
        return buffer
    }

    private fun fillElectronicTone(
        target: ShortArray,
        startIndex: Int,
        length: Int,
        frequencyHz: Double
    ) {
        val fadeSamples = (SAMPLE_RATE * 0.008).toInt().coerceAtLeast(1)
        val maxAmplitude = 30_500.0 // Loud, high headroom without hard clipping

        for (i in 0 until length) {
            val t = i.toDouble() / SAMPLE_RATE
            // Fundamental + 2nd & 3rd harmonics for bright, piercing electronic buzzer clarity on mobile speakers
            val wave = 0.68 * sin(2.0 * PI * frequencyHz * t) +
                0.22 * sin(2.0 * PI * (frequencyHz * 2.0) * t) +
                0.10 * sin(2.0 * PI * (frequencyHz * 3.0) * t)

            val envelope = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > length - fadeSamples -> (length - i).toDouble() / fadeSamples
                else -> 1.0
            }.coerceIn(0.0, 1.0)

            val sample = (wave * envelope * maxAmplitude)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            target[startIndex + i] = sample.toShort()
        }
    }

    companion object {
        private const val SAMPLE_RATE = 44_100
        private const val CHUNK_SAMPLES = 2_205 // ~50ms chunks for instant stop response
        const val MIN_ALARM_DURATION_MS = 6_500L
        const val DEFAULT_ALARM_DURATION_MS = 15_000L
        private const val PREVIEW_DURATION_MS = 1_800L
    }
}
