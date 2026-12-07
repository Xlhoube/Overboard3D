package com.overboard3d.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Lightweight procedural retro sound synthesizer using Android AudioTrack.
 * Generates punchy PS1-era SFX in memory with zero external audio assets.
 */
class SoundEngine {
    private val sampleRate = 22050
    private val executor = Executors.newFixedThreadPool(4)
    @Volatile
    var muted: Boolean = false

    @Volatile
    var masterVolume: Float = AudioState.DEFAULT_SFX_VOLUME

    private val cannonVariantIdx = AtomicInteger(0)
    private val cannonPcms: Array<ShortArray> by lazy {
        arrayOf(synthCannon(0), synthCannon(1), synthCannon(2))
    }
    private val explosionPcm: ShortArray by lazy { synthExplosion() }
    private val flamePcm: ShortArray by lazy { synthFlame() }
    private val lightningPcm: ShortArray by lazy { synthLightning() }
    private val mineDropPcm: ShortArray by lazy { synthMineDrop() }
    private val pickupPcm: ShortArray by lazy { synthPickup() }
    private val splashPcm: ShortArray by lazy { synthSplash() }
    private val swordSlashPcm: ShortArray by lazy { synthSwordSlash() }
    private val healPcm: ShortArray by lazy { synthHeal() }

    fun playCannon() {
        val idx = (cannonVariantIdx.getAndIncrement() and Int.MAX_VALUE) % cannonPcms.size
        playAsync(cannonPcms[idx], 0.72f)
    }
    fun playExplosion() = playAsync(explosionPcm, 0.72f)
    fun playFlame() = playAsync(flamePcm, 0.30f)
    fun playLightning() = playAsync(lightningPcm, 0.55f)
    fun playMineDrop() = playAsync(mineDropPcm, 0.45f)
    fun playPickup() = playAsync(pickupPcm, 0.45f)
    fun playSplash() = playAsync(splashPcm, 0.35f)
    fun playSwordSlash() = playAsync(swordSlashPcm, 0.48f)
    fun playHeal() = playAsync(healPcm, 0.46f)

    private fun playAsync(pcm: ShortArray, volume: Float) {
        val scaled = (volume * masterVolume).coerceIn(0f, 1f)
        if (muted || scaled <= 0.001f) return
        executor.execute {
            try {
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
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.setVolume(scaled)
                track.play()
                val durationMs = (pcm.size * 1000L) / sampleRate + 30L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore audio errors on headless/muted devices
            }
        }
    }

    fun release() {
        executor.shutdownNow()
    }

    private fun synthCannon(variant: Int = 0): ShortArray {
        val duration = 0.54f
        val len = (sampleRate * duration).toInt()
        val dry = FloatArray(len)
        val out = ShortArray(len)
        val rng = Random(101 + variant * 73)

        val pitchScale = when (variant) {
            1 -> 0.93
            2 -> 1.07
            else -> 1.00
        }
        val twoPiOverSr = (2.0 * PI) / sampleRate

        var subPhase = 0.0
        var barrelPhase = 0.0
        var hullPhase = 0.0
        var lp1 = 0f
        var lp2 = 0f
        var crackLp = 0f

        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val white = rng.nextFloat() * 2f - 1f

            // 1. Sharp gunpowder ignition crack (first ~20ms)
            crackLp += (white - crackLp) * 0.55f
            val crackEnv = exp(-t * 68f)
            val crack = crackLp * crackEnv * 0.95f

            // 2. Iron cannon barrel metallic ring (brief punchy resonance)
            barrelPhase += (510.0 * pitchScale) * twoPiOverSr
            val barrel = sin(barrelPhase).toFloat() * exp(-t * 52f) * 0.22f

            // 3. Phase-integrated deep sub-bass thump (145 Hz -> 36 Hz)
            val subFreq = (36.0 + 109.0 * exp(-t * 16.0)) * pitchScale
            subPhase += subFreq * twoPiOverSr
            val subEnv = exp(-t * 6.8f)
            val sub = (sin(subPhase) * 0.85 + sin(subPhase * 2.0) * 0.15).toFloat() * subEnv * 1.15f

            // 4. Oak ship-deck carriage recoil knock (~96 Hz)
            hullPhase += (96.0 * pitchScale) * twoPiOverSr
            val hull = sin(hullPhase).toFloat() * exp(-t * 22f) * 0.34f

            // 5. Sweeping 2-pole low-pass filtered black-powder roar (bright -> warm rumble)
            val cutoff = (0.34f * exp(-t * 4.5f) + 0.055f).coerceIn(0.04f, 0.45f)
            lp1 += (white - lp1) * cutoff
            lp2 += (lp1 - lp2) * cutoff
            val roarEnv = exp(-t * 5.2f) * (1f - exp(-t * 180f))
            val roar = lp2 * roarEnv * 1.65f

            dry[i] = crack + barrel + sub + hull + roar
        }

        // Subtle open-sea acoustic reflection / rolling rumble tail (~105ms & ~215ms)
        val echo1 = (sampleRate * 0.105f).toInt()
        val echo2 = (sampleRate * 0.215f).toInt()
        var echoLp = 0f
        for (i in 0 until len) {
            var sample = dry[i]
            if (i >= echo1) {
                echoLp += (dry[i - echo1] - echoLp) * 0.18f
                sample += echoLp * 0.28f
            }
            if (i >= echo2) {
                sample += dry[i - echo2] * 0.12f
            }
            // Soft analog-style saturation for cinematic punch without harsh digital clipping
            val saturated = tanh(sample.toDouble() * 1.35).toFloat()
            out[i] = (saturated * 28500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthExplosion(): ShortArray {
        val len = (sampleRate * 0.52f).toInt()
        val out = ShortArray(len)
        val rng = Random(202)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 5.2f)
            val white = rng.nextFloat() * 2f - 1f
            lp += (white - lp) * 0.16f
            val sub = sin(2.0 * PI * 58.0 * t).toFloat() * 0.55f
            out[i] = ((lp * 1.4f + sub) * env * 26000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthFlame(): ShortArray {
        val len = (sampleRate * 0.14f).toInt()
        val out = ShortArray(len)
        val rng = Random(303)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = sin(PI * t / 0.14).toFloat()
            lp += ((rng.nextFloat() * 2f - 1f) - lp) * 0.25f
            out[i] = (lp * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthLightning(): ShortArray {
        val len = (sampleRate * 0.28f).toInt()
        val out = ShortArray(len)
        val rng = Random(404)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 9f)
            val buzz = if (sin(2.0 * PI * (520.0 + rng.nextDouble() * 480.0) * t) > 0) 0.6f else -0.6f
            val crackle = (rng.nextFloat() * 2f - 1f) * 0.5f
            out[i] = ((buzz + crackle) * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthMineDrop(): ShortArray {
        val len = (sampleRate * 0.18f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 14f)
            val freq = 340.0 - t * 900.0
            val s = sin(2.0 * PI * freq * t).toFloat()
            out[i] = (s * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthPickup(): ShortArray {
        val len = (sampleRate * 0.22f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val freq = if (t < 0.08f) 523.25 else if (t < 0.15f) 659.25 else 783.99
            val env = exp(-t * 8f)
            val s = sin(2.0 * PI * freq * t).toFloat()
            out[i] = (s * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthSplash(): ShortArray {
        val len = (sampleRate * 0.22f).toInt()
        val out = ShortArray(len)
        val rng = Random(505)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 10f)
            lp += ((rng.nextFloat() * 2f - 1f) - lp) * 0.35f
            out[i] = (lp * env * 15000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthSwordSlash(): ShortArray {
        val len = (sampleRate * 0.16f).toInt()
        val out = ShortArray(len)
        val rng = Random(606)
        var prev = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 17f)
            val white = rng.nextFloat() * 2f - 1f
            // High-pass filtered noise + crisp metallic shimmer
            val hp = white - prev * 0.82f
            prev = white
            val ring = sin(2.0 * PI * (1450.0 + t * 2200.0) * t).toFloat() * 0.42f
            out[i] = ((hp * 0.65f + ring) * env * 20000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthHeal(): ShortArray {
        val len = (sampleRate * 0.28f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val freq = when {
                t < 0.07f -> 440.0
                t < 0.14f -> 554.37
                t < 0.21f -> 659.25
                else -> 880.0
            }
            val env = exp(-t * 5.5f)
            val chime = sin(2.0 * PI * freq * t).toFloat() + sin(2.0 * PI * freq * 2.0 * t).toFloat() * 0.22f
            out[i] = (chime * env * 14500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }
}
