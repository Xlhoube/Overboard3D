package com.overboard3d.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin procedural High-Seas Pirate Adventure & Sea-Shanty music synthesizer.
 * Features a rousing 6/8 swashbuckling rhythm in D minor across a 16-bar (A + B) theme:
 * - Expressive pirate fiddle / tin-whistle lead melody with subtle vibrato & ornament variation
 * - Warm concertina / accordion 6/8 off-beat chords
 * - Rolling root-fifth sea-shanty bass (beats 1 & 4)
 * - Ship-deck bodhrán drum & wooden rim percussion
 * - Gentle ocean waves underneath
 */
class AmbientSynth(
    val sampleRate: Int = 22050,
    seed: Int = 777
) {
    private val rng = Random(seed)
    private var sampleIndex = 0L

    // Ocean swell filter state
    private var lp1 = 0.0
    private var lp2 = 0.0

    // 16-bar pirate chord progression in D minor (each chord lasts 1 bar = 6 eighth-notes)
    // Section A: Dm -> C -> Bb -> A7 -> Dm -> F -> C -> A7
    // Section B: Bb -> C -> Dm -> Dm -> Bb -> C -> A7 -> Dm
    private val chords = arrayOf(
        doubleArrayOf(146.83, 174.61, 220.00), // 0: Dm  (D3, F3, A3)
        doubleArrayOf(130.81, 164.81, 196.00), // 1: C   (C3, E3, G3)
        doubleArrayOf(116.54, 146.83, 174.61), // 2: Bb  (Bb2, D3, F3)
        doubleArrayOf(110.00, 138.59, 164.81), // 3: A   (A2, C#3, E3)
        doubleArrayOf(146.83, 174.61, 220.00), // 4: Dm
        doubleArrayOf(174.61, 220.00, 261.63), // 5: F   (F3, A3, C4)
        doubleArrayOf(130.81, 164.81, 196.00), // 6: C
        doubleArrayOf(110.00, 138.59, 164.81), // 7: A
        doubleArrayOf(116.54, 146.83, 174.61), // 8: Bb
        doubleArrayOf(130.81, 164.81, 196.00), // 9: C
        doubleArrayOf(146.83, 174.61, 220.00), // 10: Dm
        doubleArrayOf(146.83, 174.61, 220.00), // 11: Dm
        doubleArrayOf(116.54, 146.83, 174.61), // 12: Bb
        doubleArrayOf(130.81, 164.81, 196.00), // 13: C
        doubleArrayOf(110.00, 138.59, 164.81), // 14: A
        doubleArrayOf(146.83, 174.61, 220.00)  // 15: Dm
    )

    // Bass root & fifth per bar (Hz)
    private val bassRoots = doubleArrayOf(
        73.42, 65.41, 58.27, 55.00, 73.42, 87.31, 65.41, 55.00,
        58.27, 65.41, 73.42, 73.42, 58.27, 65.41, 55.00, 73.42
    )
    private val bassFifths = doubleArrayOf(
        110.00, 98.00, 87.31, 82.41, 110.00, 130.81, 98.00, 82.41,
        87.31, 98.00, 110.00, 110.00, 87.31, 98.00, 82.41, 110.00
    )

    // Note frequencies (0.0 = rest / sustain)
    private val R = 0.0
    private val A3 = 220.00
    private val Bb3 = 233.08
    private val C4 = 261.63
    private val Cs4 = 277.18
    private val D4 = 293.66
    private val E4 = 329.63
    private val F4 = 349.23
    private val G4 = 392.00
    private val A4 = 440.00
    private val Bb4 = 466.16
    private val C5 = 523.25
    private val D5 = 587.33
    private val E5 = 659.25

    // 16 bars * 6 eighth-notes = 96 steps of heroic 6/8 pirate sea-shanty melody
    private val melody = doubleArrayOf(
        // Bar 0 (Dm): D4 - F4 - A4 | A4 - G4 - F4
        D4, F4, A4, A4, G4, F4,
        // Bar 1 (C): E4 - G4 - C5 | G4 - F4 - E4
        E4, G4, C5, G4, F4, E4,
        // Bar 2 (Bb): F4 - D4 - F4 | Bb4 - A4 - G4
        F4, D4, F4, Bb4, A4, G4,
        // Bar 3 (A): A4 - E4 - Cs4 | A3 - R - A3
        A4, E4, Cs4, A3, R, A3,
        // Bar 4 (Dm): D4 - E4 - F4 | A4 - G4 - F4
        D4, E4, F4, A4, G4, F4,
        // Bar 5 (F): C5 - A4 - F4 | A4 - G4 - F4
        C5, A4, F4, A4, G4, F4,
        // Bar 6 (C): G4 - E4 - C4 | E4 - G4 - F4
        G4, E4, C4, E4, G4, F4,
        // Bar 7 (A): E4 - Cs4 - A3 | A4 - G4 - E4
        E4, Cs4, A3, A4, G4, E4,

        // Section B — soaring high-seas chorus!
        // Bar 8 (Bb): Bb4 - Bb4 - A4 | G4 - F4 - D4
        Bb4, Bb4, A4, G4, F4, D4,
        // Bar 9 (C): C5 - C5 - Bb4 | A4 - G4 - E4
        C5, C5, Bb4, A4, G4, E4,
        // Bar 10 (Dm): D5 - D5 - C5 | A4 - F4 - A4
        D5, D5, C5, A4, F4, A4,
        // Bar 11 (Dm): D5 - C5 - A4 | F4 - E4 - D4
        D5, C5, A4, F4, E4, D4,
        // Bar 12 (Bb): Bb4 - A4 - G4 | F4 - G4 - Bb4
        Bb4, A4, G4, F4, G4, Bb4,
        // Bar 13 (C): C5 - D5 - E5 | C5 - G4 - E4
        C5, D5, E5, C5, G4, E4,
        // Bar 14 (A): A4 - G4 - F4 | E4 - Cs4 - E4
        A4, G4, F4, E4, Cs4, E4,
        // Bar 15 (Dm): D4 - F4 - A4 | D5 - R - R
        D4, F4, A4, D5, R, R
    )

    // Oscillator phases
    private var leadPhase = 0.0
    private var bassPhase = 0.0
    private val accPhases = DoubleArray(3)
    private var kickPhase = 0.0

    // Envelopes
    private var leadFreq = D4
    private var leadEnv = 0.0
    private var bassFreq = 73.42
    private var bassEnv = 0.0
    private var accEnv = 0.0
    private var kickEnv = 0.0
    private var rimEnv = 0.0
    private var rimLp = 0.0

    private var lastStepIndex = -1L
    private val stepDurationSec = 0.215 // ~139 BPM dotted-quarter 6/8 jig feel
    private val twoPiOverSr = (2.0 * PI) / sampleRate

    /** Fills [out] with 16-bit mono PCM samples. */
    fun fillBuffer(out: ShortArray) {
        val stepLenSamples = (stepDurationSec * sampleRate).toLong().coerceAtLeast(1L)

        for (i in out.indices) {
            val idx = sampleIndex++
            val t = idx.toDouble() / sampleRate
            val stepIdx = idx / stepLenSamples

            if (stepIdx != lastStepIndex) {
                lastStepIndex = stepIdx
                val stepInPhrase = (stepIdx % melody.size).toInt()
                val barIdx = stepInPhrase / 6
                val beatInBar = stepInPhrase % 6
                val phraseCycle = (stepIdx / melody.size).toInt()

                // Trigger Lead Fiddle / Whistle note
                val baseNote = melody[stepInPhrase]
                if (baseNote > 0.0) {
                    // Subtle octave lift on alternate chorus repeats for organic evolution
                    val octaveMult = if (phraseCycle % 2 == 1 && barIdx in 8..15 && rng.nextFloat() < 0.25f) 1.0 else 1.0
                    leadFreq = baseNote * octaveMult
                    leadEnv = if (beatInBar == 0 || beatInBar == 3) 0.28 else 0.22
                }

                // Trigger Bass on strong 6/8 compound beats (0 = root, 3 = fifth)
                if (beatInBar == 0) {
                    bassFreq = bassRoots[barIdx]
                    bassEnv = 0.34
                    kickEnv = 0.30
                    kickPhase = 0.0
                } else if (beatInBar == 3) {
                    bassFreq = bassFifths[barIdx]
                    bassEnv = 0.26
                    rimEnv = 0.16
                }

                // Trigger Accordion / Concertina off-beat chop (beats 1, 2, 4, 5)
                if (beatInBar == 1 || beatInBar == 4) {
                    accEnv = 0.20
                } else if (beatInBar == 2 || beatInBar == 5) {
                    accEnv = 0.13
                    if (rng.nextFloat() < 0.65f) rimEnv = 0.07
                }
            }

            val barIdx = ((stepIdx % melody.size).toInt()) / 6

            // 1. Subtle ocean swell underneath
            val white = rng.nextDouble() * 2.0 - 1.0
            lp1 += (white - lp1) * 0.032
            lp2 += (lp1 - lp2) * 0.032
            val waveLfo = 0.55 + 0.45 * sin(2.0 * PI * 0.12 * t)
            val ocean = lp2 * waveLfo * 0.16

            // 2. Pirate Fiddle / Whistle Lead with warm vibrato
            var lead = 0.0
            if (leadEnv > 0.0005) {
                val vib = 1.0 + 0.006 * sin(2.0 * PI * 5.5 * t)
                leadPhase += leadFreq * vib * twoPiOverSr
                if (leadPhase > 2.0 * PI) leadPhase -= 2.0 * PI
                // Bright yet smooth folk-fiddle harmonic blend
                lead = (sin(leadPhase) * 0.68 + sin(leadPhase * 2.0) * 0.22 + sin(leadPhase * 3.0) * 0.10) * leadEnv
                leadEnv *= exp(-4.8 / sampleRate)
            }

            // 3. Accordion / Concertina Chord
            var acc = 0.0
            if (accEnv > 0.0005) {
                val chord = chords[barIdx]
                for (v in 0 until 3) {
                    accPhases[v] += chord[v] * twoPiOverSr
                    if (accPhases[v] > 2.0 * PI) accPhases[v] -= 2.0 * PI
                    acc += sin(accPhases[v]) * 0.70 + sin(accPhases[v] * 2.0) * 0.20 + sin(accPhases[v] * 3.0) * 0.10
                }
                acc = (acc / 3.0) * accEnv
                accEnv *= exp(-6.5 / sampleRate)
            }

            // 4. Sea-Shanty Bass
            var bass = 0.0
            if (bassEnv > 0.0005) {
                bassPhase += bassFreq * twoPiOverSr
                if (bassPhase > 2.0 * PI) bassPhase -= 2.0 * PI
                bass = (sin(bassPhase) * 0.82 + sin(bassPhase * 2.0) * 0.18) * bassEnv
                bassEnv *= exp(-5.2 / sampleRate)
            }

            // 5. Ship-deck Bodhrán Kick & Wood-Rim Percussion
            var perc = 0.0
            if (kickEnv > 0.0005) {
                val kickHz = 52.0 + 75.0 * kickEnv
                kickPhase += kickHz * twoPiOverSr
                if (kickPhase > 2.0 * PI) kickPhase -= 2.0 * PI
                perc += sin(kickPhase) * kickEnv
                kickEnv *= exp(-18.0 / sampleRate)
            }
            if (rimEnv > 0.0005) {
                rimLp += (white - rimLp) * 0.35
                perc += rimLp * rimEnv
                rimEnv *= exp(-32.0 / sampleRate)
            }

            // Clean, punchy mix with generous headroom (never clips)
            val mixed = (ocean + lead + acc + bass + perc).coerceIn(-0.92, 0.92)
            out[i] = (mixed * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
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
