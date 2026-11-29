package com.overboard3d.engine

import android.opengl.GLES30
import android.util.Log

/** Compiles and links an OpenGL ES 3.0 program from vertex + fragment sources. */
class ShaderProgram(vertexSrc: String, fragmentSrc: String) {
    val programId: Int

    init {
        val vert = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val frag = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vert)
        GLES30.glAttachShader(programId, frag)
        GLES30.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val info = GLES30.glGetProgramInfoLog(programId)
            GLES30.glDeleteProgram(programId)
            throw RuntimeException("Shader link error: $info")
        }
        GLES30.glDeleteShader(vert)
        GLES30.glDeleteShader(frag)
    }

    fun use() = GLES30.glUseProgram(programId)

    fun uniformLocation(name: String): Int = GLES30.glGetUniformLocation(programId, name)

    fun release() = GLES30.glDeleteProgram(programId)

    companion object {
        private const val TAG = "ShaderProgram"

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, source)
            GLES30.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                val info = GLES30.glGetShaderInfoLog(shader)
                Log.e(TAG, "Shader compile error: $info")
                GLES30.glDeleteShader(shader)
                throw RuntimeException("Shader compile error: $info")
            }
            return shader
        }
    }
}
