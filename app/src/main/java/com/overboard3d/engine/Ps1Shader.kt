package com.overboard3d.engine

import android.opengl.GLES30
import android.util.Log

/**
 * OpenGL ES 3.0 shaders crafted to emulate the PlayStation 1 (PS1) aesthetic:
 * - Clip-space vertex snapping (subtle integer grid jitter)
 * - Gouraud-style directional + hemisphere ambient lighting
 * - Atmospheric sea fog
 * - Subtle 5-bit color quantization & ordered dithering
 */
class Ps1Shader(vertexSrc: String, fragmentSrc: String) {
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
        private const val TAG = "Ps1Shader"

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

        val SOLID_VERTEX = """
            #version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec3 aColor;

            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform vec3 uSunDir;
            uniform vec3 uTint;
            uniform float uFlash;
            uniform vec2 uSnapRes;

            out vec3 vColor;
            out float vFogDist;

            void main() {
                vec4 clipPos = uMvp * vec4(aPos, 1.0);

                // Retro PS1 integer screen-space vertex snapping
                if (uSnapRes.x > 0.0 && clipPos.w > 0.001) {
                    vec2 ndc = clipPos.xy / clipPos.w;
                    ndc = floor(ndc * uSnapRes + 0.5) / uSnapRes;
                    clipPos.xy = ndc * clipPos.w;
                }

                gl_Position = clipPos;

                vec3 worldNormal = normalize(mat3(uModel) * aNormal);
                float ndotl = max(dot(worldNormal, normalize(uSunDir)), 0.0);
                // Warm sun + cool ocean sky hemisphere lighting (Gouraud-like per-vertex)
                vec3 ambient = mix(vec3(0.24, 0.30, 0.38), vec3(0.42, 0.45, 0.50), worldNormal.y * 0.5 + 0.5);
                vec3 lit = aColor * uTint * (ambient + vec3(0.88, 0.84, 0.74) * ndotl);
                vColor = mix(lit, vec3(1.0, 0.92, 0.75), clamp(uFlash, 0.0, 1.0));
                vFogDist = clipPos.w;
            }
        """.trimIndent()

        val SOLID_FRAGMENT = """
            #version 300 es
            precision mediump float;

            in vec3 vColor;
            in float vFogDist;

            uniform vec3 uFogColor;
            uniform float uFogStart;
            uniform float uFogEnd;
            uniform float uAlpha;

            out vec4 fragColor;

            void main() {
                float fogFactor = clamp((vFogDist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);
                vec3 col = mix(vColor, uFogColor, fogFactor);

                // Subtle PS1 5-bit color quantization + 2x2 ordered dither
                vec2 px = mod(floor(gl_FragCoord.xy), 2.0);
                float dither = (px.x * 2.0 + px.y * 3.0) * 0.006 - 0.012;
                col = floor(clamp(col + dither, 0.0, 1.0) * 31.0 + 0.5) / 31.0;

                fragColor = vec4(col, uAlpha);
            }
        """.trimIndent()

        val WATER_VERTEX = """
            #version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec3 aColor;

            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform float uTime;
            uniform vec2 uSnapRes;

            out vec3 vColor;
            out float vFogDist;

            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                float w1 = sin(worldPos.x * 0.42 + uTime * 2.1) * 0.22;
                float w2 = cos(worldPos.z * 0.36 - uTime * 1.7) * 0.20;
                float w3 = sin((worldPos.x + worldPos.z) * 0.28 + uTime * 1.3) * 0.14;
                float wave = w1 + w2 + w3;

                vec3 displaced = vec3(aPos.x, aPos.y + wave, aPos.z);
                vec4 clipPos = uMvp * vec4(displaced, 1.0);

                if (uSnapRes.x > 0.0 && clipPos.w > 0.001) {
                    vec2 ndc = clipPos.xy / clipPos.w;
                    ndc = floor(ndc * uSnapRes + 0.5) / uSnapRes;
                    clipPos.xy = ndc * clipPos.w;
                }

                gl_Position = clipPos;

                // Retro deep-to-turquoise wave shading with foam crests
                float crest = smoothstep(0.24, 0.52, wave);
                float trough = smoothstep(-0.45, 0.15, wave);
                vec3 deepBlue = vec3(0.05, 0.21, 0.39);
                vec3 midTeal = vec3(0.09, 0.38, 0.58);
                vec3 foam = vec3(0.76, 0.89, 0.96);

                vec3 waterCol = mix(deepBlue, midTeal, trough);
                waterCol = mix(waterCol, foam, crest * 0.72);

                vColor = waterCol;
                vFogDist = clipPos.w;
            }
        """.trimIndent()
    }
}
