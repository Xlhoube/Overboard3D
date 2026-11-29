package com.overboard3d.engine

import android.opengl.GLES30

/**
 * Offscreen pipeline: 4x MSAA scene -> resolve -> bloom (quarter res, 2 blur iterations)
 * -> composite (tone mapping, vignette) to the default framebuffer.
 */
class PostProcess {
    private var width = 0
    private var height = 0
    private var bw = 0
    private var bh = 0

    private var msaaFbo = 0
    private var msaaColorRb = 0
    private var msaaDepthRb = 0
    private var resolveFbo = 0
    private var sceneTex = 0
    private val bloomFbo = IntArray(2)
    private val bloomTex = IntArray(2)
    private var emptyVao = 0
    private var allocated = false

    private val brightProg = ShaderProgram(Shaders.FULLSCREEN_VERTEX, Shaders.BRIGHT_FRAGMENT)
    private val blurProg = ShaderProgram(Shaders.FULLSCREEN_VERTEX, Shaders.BLUR_FRAGMENT)
    private val compositeProg = ShaderProgram(Shaders.FULLSCREEN_VERTEX, Shaders.COMPOSITE_FRAGMENT)

    private val uBrightScene = brightProg.uniformLocation("uScene")
    private val uBlurTex = blurProg.uniformLocation("uTex")
    private val uBlurDir = blurProg.uniformLocation("uDir")
    private val uCompScene = compositeProg.uniformLocation("uScene")
    private val uCompBloom = compositeProg.uniformLocation("uBloom")

    init {
        val v = IntArray(1)
        GLES30.glGenVertexArrays(1, v, 0)
        emptyVao = v[0]
    }

    fun resize(w: Int, h: Int) {
        if (allocated) freeTargets()
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        bw = (width / 4).coerceAtLeast(1)
        bh = (height / 4).coerceAtLeast(1)

        val ids = IntArray(1)

        // MSAA scene target
        GLES30.glGenRenderbuffers(1, ids, 0); msaaColorRb = ids[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msaaColorRb)
        GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, SAMPLES, GLES30.GL_RGBA8, width, height)
        GLES30.glGenRenderbuffers(1, ids, 0); msaaDepthRb = ids[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msaaDepthRb)
        GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, SAMPLES, GLES30.GL_DEPTH_COMPONENT24, width, height)
        GLES30.glGenFramebuffers(1, ids, 0); msaaFbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msaaFbo)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, msaaColorRb)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, msaaDepthRb)

        // Resolve target
        sceneTex = createColorTexture(width, height)
        GLES30.glGenFramebuffers(1, ids, 0); resolveFbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, resolveFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, sceneTex, 0)

        // Bloom ping-pong targets
        for (i in 0..1) {
            bloomTex[i] = createColorTexture(bw, bh)
            GLES30.glGenFramebuffers(1, ids, 0); bloomFbo[i] = ids[0]
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo[i])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bloomTex[i], 0)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        allocated = true
    }

    private fun createColorTexture(w: Int, h: Int): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun freeTargets() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(msaaFbo), 0)
        GLES30.glDeleteFramebuffers(1, intArrayOf(resolveFbo), 0)
        GLES30.glDeleteFramebuffers(2, bloomFbo, 0)
        GLES30.glDeleteRenderbuffers(1, intArrayOf(msaaColorRb), 0)
        GLES30.glDeleteRenderbuffers(1, intArrayOf(msaaDepthRb), 0)
        GLES30.glDeleteTextures(1, intArrayOf(sceneTex), 0)
        GLES30.glDeleteTextures(2, bloomTex, 0)
        allocated = false
    }

    fun beginScene() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msaaFbo)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
    }

    fun endScene() {
        // Resolve MSAA into a texture
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msaaFbo)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, resolveFbo)
        GLES30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBindVertexArray(emptyVao)

        // Bright pass -> bloomTex[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo[0])
        GLES30.glViewport(0, 0, bw, bh)
        brightProg.use()
        bindTexture(0, sceneTex)
        GLES30.glUniform1i(uBrightScene, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

        // Two separable blur iterations
        blurProg.use()
        GLES30.glUniform1i(uBlurTex, 0)
        for (iter in 0 until 2) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo[1])
            bindTexture(0, bloomTex[0])
            GLES30.glUniform2f(uBlurDir, 1f / bw, 0f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo[0])
            bindTexture(0, bloomTex[1])
            GLES30.glUniform2f(uBlurDir, 0f, 1f / bh)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        }

        // Composite to screen
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        compositeProg.use()
        bindTexture(0, sceneTex)
        bindTexture(1, bloomTex[0])
        GLES30.glUniform1i(uCompScene, 0)
        GLES30.glUniform1i(uCompBloom, 1)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

        GLES30.glBindVertexArray(0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun bindTexture(unit: Int, tex: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
    }

    companion object {
        private const val SAMPLES = 4
    }
}
