package com.example.vrjumpjump.p7a3c9e1b.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight procedural PCM sound engine for VR Jump Jump.
 * Synthesizes crisp charge ticks, jump swooshes, combo-ascending chimes, and fall tones
 * on a dedicated single-thread executor without requiring bundled audio files.
 */
class JumpSoundEngine {

    @Volatile var isMuted: Boolean = false

    private val sampleRate = 22050
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JumpSoundEngine").apply { isDaemon = true }
    }
    @Volatile private var released = false

    /** Short rising pulse while holding charge. */
    fun playChargeTick(chargeRatio: Float) {
        if (isMuted || released) return
        val freq = 260f + chargeRatio.coerceIn(0f, 1f) * 520f
        playToneAsync(startFreq = freq, endFreq = freq * 1.06f, durationMs = 55, volume = 0.28f)
    }

    /** Upward whoosh when launching into the air. */
    fun playJump() {
        if (isMuted || released) return
        playToneAsync(startFreq = 320f, endFreq = 680f, durationMs = 110, volume = 0.35f)
    }

    /** Warm landing thud/marimba tap. */
    fun playLandNormal() {
        if (isMuted || released) return
        playToneAsync(startFreq = 440f, endFreq = 392f, durationMs = 95, volume = 0.40f)
    }

    /** Ascending musical scale chime for Perfect Center combos! */
    fun playLandPerfect(combo: Int) {
        if (isMuted || released) return
        val scaleSemitones = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12, 14, 16)
        val semi = scaleSemitones[(combo - 1).coerceIn(0, scaleSemitones.lastIndex)]
        val baseFreq = (523.25 * Math.pow(2.0, semi / 12.0)).toFloat() // C5 major scale
        playChordAsync(freq1 = baseFreq, freq2 = baseFreq * 1.5f, durationMs = 210, volume = 0.42f)
    }

    /** Downward slide when falling off a platform. */
    fun playFall() {
        if (isMuted || released) return
        playToneAsync(startFreq = 380f, endFreq = 120f, durationMs = 340, volume = 0.38f)
    }

    /** Sparkling high chime when collecting a mid-air star. */
    fun playStarCollect() {
        if (isMuted || released) return
        playChordAsync(freq1 = 1046.5f, freq2 = 1318.5f, durationMs = 150, volume = 0.38f)
    }

    /** Bouncy rising boing when hitting a Spring Pad. */
    fun playSpringBounce() {
        if (isMuted || released) return
        playToneAsync(startFreq = 260f, endFreq = 920f, durationMs = 180, volume = 0.42f)
    }

    /** Triumphant fanfare chord when igniting FEVER x2 mode. */
    fun playFeverActivate() {
        if (isMuted || released) return
        playChordAsync(freq1 = 659.25f, freq2 = 987.77f, durationMs = 280, volume = 0.45f)
    }

    /** Urgent short warning tick while standing on a fragile collapsing block. */
    fun playFragileTick() {
        if (isMuted || released) return
        playToneAsync(startFreq = 880f, endFreq = 760f, durationMs = 45, volume = 0.25f)
    }

    private fun playToneAsync(startFreq: Float, endFreq: Float, durationMs: Int, volume: Float) {
        executor.execute {
            if (released || isMuted) return@execute
            val samples = (sampleRate * durationMs) / 1000
            val pcm = ShortArray(samples)
            var phase = 0.0
            for (i in 0 until samples) {
                val t = i.toFloat() / samples
                val freq = startFreq + (endFreq - startFreq) * t
                val env = (1f - t) * exp(-3.2f * t)
                phase += 2.0 * PI * freq / sampleRate
                val s = sin(phase) * env * volume
                pcm[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            writePcm(pcm)
        }
    }

    private fun playChordAsync(freq1: Float, freq2: Float, durationMs: Int, volume: Float) {
        executor.execute {
            if (released || isMuted) return@execute
            val samples = (sampleRate * durationMs) / 1000
            val pcm = ShortArray(samples)
            for (i in 0 until samples) {
                val t = i.toFloat() / samples
                val env = exp(-4.0f * t)
                val s1 = sin(2.0 * PI * freq1 * i / sampleRate)
                val s2 = sin(2.0 * PI * freq2 * i / sampleRate) * 0.55
                val s = (s1 + s2) * 0.65 * env * volume
                pcm[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            writePcm(pcm)
        }
    }

    private fun writePcm(pcm: ShortArray) {
        runCatching {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufferBytes = maxOf(minBuf, pcm.size * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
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
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(((pcm.size * 1000L) / sampleRate) + 20L)
            track.stop()
            track.release()
        }
    }

    fun release() {
        released = true
        executor.shutdownNow()
    }
}
