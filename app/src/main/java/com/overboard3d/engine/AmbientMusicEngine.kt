package com.overboard3d.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin procedural ambient naval music synthesizer.
 * Designed to be non-fatiguing over long play sessions:
 * - Soft low-pass filtered ocean swell (slow ~9s LFO)
 * - Warm sine/2nd-harmonic chord pads in D Dorian (8s per chord, smooth crossfade)
 * - Sparse, gentle plucked harp/marimba notes with rests and organic variation
 * - No harsh square/saw waves and no short repetitive loops
 */
class AmbientSynth(
    val sampleRate: Int = 22050,
    seed: Int = 777
) {
    private val rng = Random(seed)
    private var sampleIndex = 0L

    // Low-pass filter state for ocean breeze/waves
    private var lp1 = 0.0
    private var lp2 = 0.0

    // Chord progression in D Dorian (frequencies in Hz: root, fifth, ninth/seventh)
    // Dm9 -> Cmaj9 -> Bbmaj7 -> Asus4 -> Dm9 -> Fmaj7 -> G6 -> Asus4
    private val chords = arrayOf(
        doubleArrayOf(146.83, 220.00, 261.63, 329.63), // Dm9 (D3, A3, C4, E4)
        doubleArrayOf(130.81, 196.00, 246.94, 293.66), // Cmaj9 (C3, G3, B3, D4)
        doubleArrayOf(116.54, 174.61, 220.00, 293.66), // Bbmaj7 (Bb2, F3, A3, D4)
        doubleArrayOf(110.00, 164.81, 220.00, 293.66), // Asus4 (A2, E3, A3, D4)
        doubleArrayOf(146.83, 220.00, 261.63, 329.63), // Dm9
        doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7 (F3, A3, C4, E4)
        doubleArrayOf(196.00, 246.94, 293.66, 329.63), // G6 (G3, B3, D4, E4)
        doubleArrayOf(110.00, 164.81, 220.00, 261.63)  // Am7 (A2, E3, A3, C4)
    )

    // Pentatonic / Dorian high notes for sparse gentle plucks
    private val melodyScale = doubleArrayOf(
        293.66, // D4
        329.63, // E4
        349.23, // F4
        392.00, // G4
        440.00, // A4
        523.25, // C5
        587.33  // D5
    )

    private val padPhases = DoubleArray(4)
    private var pluckFreq = 440.0
    private var pluckPhase = 0.0
    private var pluckEnv = 0.0
    private var samplesUntilNextPluck = sampleRate * 2

    private val chordDurationSec = 8.0
    private val twoPiOverSr = (2.0 * PI) / sampleRate

    /** Fills [out] with 16-bit mono PCM samples. */
    fun fillBuffer(out: ShortArray) {
        val chordLenSamples = (chordDurationSec * sampleRate).toLong()

        for (i in out.indices) {
            val idx = sampleIndex++
            val t = idx.toDouble() / sampleRate

            // 1. Gentle ocean swell (2-pole low-pass filtered noise + slow LFO)
            val white = rng.nextDouble() * 2.0 - 1.0
            lp1 += (white - lp1) * 0.035
            lp2 += (lp1 - lp2) * 0.035
            val waveLfo = 0.55 + 0.45 * sin(2.0 * PI * 0.11 * t)
            val ocean = lp2 * waveLfo * 0.42

            // 2. Warm evolving chord pad
            val chordIdx = ((idx / chordLenSamples) % chords.size).toInt()
            val posInChord = (idx % chordLenSamples).toDouble() / chordLenSamples
            // Smooth sine-bell fade in/out so chord changes are seamless
            val chordEnv = sin(PI * posInChord).let { s -> 0.35 + 0.65 * s }
            val chord = chords[chordIdx]

            var pad = 0.0
            for (v in 0 until 4) {
                padPhases[v] += chord[v] * twoPiOverSr
                if (padPhases[v] > 2.0 * PI) padPhases[v] -= 2.0 * PI
                // Pure sine + tiny warm 2nd harmonic
                pad += sin(padPhases[v]) * 0.85 + sin(padPhases[v] * 2.0) * 0.10
            }
            pad = (pad * 0.25) * chordEnv * 0.30

            // 3. Sparse, gentle harp/marimba pluck
            if (samplesUntilNextPluck-- <= 0) {
                // Rest ~35% of the time so the music breathes
                if (rng.nextFloat() < 0.65f) {
                    pluckFreq = melodyScale[rng.nextInt(melodyScale.size)]
                    pluckPhase = 0.0
                    pluckEnv = 0.18 + rng.nextDouble() * 0.08
                }
                // Next note in 1.2s to 3.4s
                samplesUntilNextPluck = ((1.2 + rng.nextDouble() * 2.2) * sampleRate).toInt()
            }

            var pluck = 0.0
            if (pluckEnv > 0.0005) {
                pluckPhase += pluckFreq * twoPiOverSr
                if (pluckPhase > 2.0 * PI) pluckPhase -= 2.0 * PI
                pluck = (sin(pluckPhase) * 0.8 + sin(pluckPhase * 2.0) * 0.15) * pluckEnv
                pluckEnv *= exp(-1.6 / sampleRate)
            }

            // Soft mix with generous headroom to prevent clipping or listening fatigue
            val mixed = (ocean + pad + pluck).coerceIn(-0.95, 0.95)
            out[i] = (mixed * 24000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}

/**
 * Streams procedural ambient naval music in the background via Android AudioTrack.
 */
class AmbientMusicEngine(private val sampleRate: Int = 22050) {
    private val synth = AmbientSynth(sampleRate)

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    var muted: Boolean = false

    @Volatile
    var volume: Float = 0.28f

    private var thread: Thread? = null

    fun start() {
        if (running) {
            paused = false
            return
        }
        running = true
        paused = false
        thread = Thread({ streamLoop() }, "OverboardAmbientMusic").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
            start()
        }
    }

    fun pause() {
        paused = true
    }

    fun resume() {
        if (!running) {
            start()
        } else {
            paused = false
        }
    }

    fun release() {
        running = false
        paused = false
        thread?.interrupt()
        thread = null
    }

    private fun streamLoop() {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            var appliedVol = volume.coerceIn(0f, 1f)
            track.setVolume(appliedVol)
            if (!muted && appliedVol > 0.001f) {
                track.play()
            }

            val buffer = ShortArray(2048)
            val silence = ShortArray(2048)

            while (running) {
                val targetVol = volume.coerceIn(0f, 1f)
                if (paused || muted || targetVol <= 0.001f) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                    }
                    Thread.sleep(120)
                    continue
                }
                if (kotlin.math.abs(targetVol - appliedVol) > 0.002f) {
                    track.setVolume(targetVol)
                    appliedVol = targetVol
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.setVolume(targetVol)
                    appliedVol = targetVol
                    track.play()
                }
                synth.fillBuffer(buffer)
                val written = track.write(buffer, 0, buffer.size)
                if (written < 0) {
                    Thread.sleep(100)
                }
            }
            // Write brief silence before stopping to avoid click
            track.write(silence, 0, silence.size)
            track.stop()
        } catch (_: InterruptedException) {
            // Normal shutdown
        } catch (_: Throwable) {
            // Ignore audio errors on headless/unsupported devices
        } finally {
            try {
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
