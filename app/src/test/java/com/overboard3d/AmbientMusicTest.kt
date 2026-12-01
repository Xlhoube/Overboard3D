package com.overboard3d

import com.overboard3d.engine.AmbientSynth
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AmbientMusicTest {

    @Test
    fun synthGeneratesNonSilentUnclippedAudio() {
        val synth = AmbientSynth(sampleRate = 22050, seed = 42)
        val buf = ShortArray(4096)
        var maxAmp = 0
        var nonZero = 0

        repeat(10) {
            synth.fillBuffer(buf)
            for (s in buf) {
                val a = abs(s.toInt())
                if (a > maxAmp) maxAmp = a
                if (a > 0) nonZero++
            }
        }

        assertTrue("Ambient music should produce audible signal", nonZero > 1000)
        assertTrue("Ambient music should stay gentle and never clip", maxAmp in 100..30000)
    }

    @Test
    fun synthEvolvesOverTimeWithoutIdenticalShortLoop() {
        val synth = AmbientSynth(sampleRate = 22050, seed = 42)
        val first = ShortArray(2048)
        val later = ShortArray(2048)

        synth.fillBuffer(first)
        repeat(8) { synth.fillBuffer(later) }

        var diffs = 0
        for (i in first.indices) {
            if (first[i] != later[i]) diffs++
        }
        assertTrue("Ambient music should evolve continuously", diffs > 1500)
    }
}
