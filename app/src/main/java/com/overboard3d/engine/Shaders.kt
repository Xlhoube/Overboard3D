package com.overboard3d.engine

/**
 * Modern shading: per-pixel lighting with procedural surface grain, soft shadow mapping,
 * emissive accents for bloom, analytic water normals with Fresnel/caustics/specular,
 * plus post-processing (bloom, tone mapping, vignette).
 */
object Shaders {

    private const val SHADOW_FUNC = """
        float shadowFactor(vec3 wp, vec3 n) {
            vec4 lp = uLightVP * vec4(wp + n * 0.12, 1.0);
            vec3 sc = lp.xyz / lp.w * 0.5 + 0.5;
            if (sc.x < 0.0 || sc.x > 1.0 || sc.y < 0.0 || sc.y > 1.0 || sc.z > 1.0) return 1.0;
            float bias = 0.0012;
            float t = uShadowTexel * 0.75;
            float s = 0.0;
            s += texture(uShadowMap, vec3(sc.xy + vec2(-t, -t), sc.z - bias));
            s += texture(uShadowMap, vec3(sc.xy + vec2( t, -t), sc.z - bias));
            s += texture(uShadowMap, vec3(sc.xy + vec2(-t,  t), sc.z - bias));
            s += texture(uShadowMap, vec3(sc.xy + vec2( t,  t), sc.z - bias));
            return s * 0.25;
        }
    """

    val SOLID_VERTEX = """
        #version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec3 aColor;

        uniform mat4 uMvp;
        uniform mat4 uModel;
        uniform vec3 uTint;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec3 vAlbedo;
        out float vFogDist;

        void main() {
            vec4 wp = uModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vNormal = mat3(uModel) * aNormal;
            vAlbedo = aColor * uTint;
            gl_Position = uMvp * vec4(aPos, 1.0);
            vFogDist = gl_Position.w;
        }
    """.trimIndent()

    val SOLID_FRAGMENT = """
        #version 300 es
        precision highp float;
        precision highp sampler2DShadow;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec3 vAlbedo;
        in float vFogDist;

        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uCamPos;
        uniform vec3 uFogColor;
        uniform float uFogStart;
        uniform float uFogEnd;
        uniform float uAlpha;
        uniform float uFlash;
        uniform float uEmissive;
        uniform mat4 uLightVP;
        uniform sampler2DShadow uShadowMap;
        uniform float uShadowTexel;

        out vec4 fragColor;

        $SHADOW_FUNC

        float surfaceGrain(vec3 wp, vec3 n) {
            // Subtle world-space stone/timber micro-detail so large architecture feels sculpted
            float coarse = sin(wp.x * 1.45 + wp.z * 1.15) * cos(wp.y * 2.1 - wp.x * 0.7);
            float fine = sin(wp.x * 5.2 - wp.z * 4.7) * sin(wp.y * 6.4 + wp.z * 3.8);
            // Faint masonry/plank horizontal stratification on vertical walls
            float strata = sin(wp.y * 5.5) * (1.0 - abs(n.y));
            return 1.0 + coarse * 0.055 + fine * 0.028 + strata * 0.035;
        }

        void main() {
            vec3 N = normalize(vNormal);
            vec3 L = normalize(uSunDir);
            vec3 V = normalize(uCamPos - vWorldPos);

            float ndl = dot(N, L);
            float diff = max(ndl, 0.0);
            float sh = shadowFactor(vWorldPos, N);

            float grain = mix(surfaceGrain(vWorldPos, N), 1.0, clamp(uEmissive, 0.0, 1.0));
            vec3 albedo = vAlbedo * grain;

            // Subtle wet darkening near waterline on rocks, cliffs, piers & walls
            float waterline = smoothstep(-0.3, 1.05, vWorldPos.y);
            albedo *= mix(0.76, 1.0, waterline);

            vec3 hemi = mix(vec3(0.20, 0.27, 0.36), vec3(0.50, 0.58, 0.68), N.y * 0.5 + 0.5);
            vec3 sunCol = uSunColor * 1.15;

            vec3 H = normalize(L + V);
            float spec = pow(max(dot(N, H), 0.0), 40.0) * step(0.0, ndl) * 0.28;
            float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.22;

            vec3 lit = albedo * (hemi + sunCol * diff * sh);
            lit += sunCol * spec * sh;
            lit += vec3(0.55, 0.70, 0.90) * rim * (0.5 + 0.5 * sh);

            // Emissive self-illumination for beacons, lava craters, lanterns & flames
            vec3 col = mix(lit, vAlbedo * 1.35, clamp(uEmissive, 0.0, 1.0));
            col = mix(col, vec3(1.0, 0.92, 0.75), clamp(uFlash, 0.0, 1.0));

            float fogF = clamp((vFogDist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);
            col = mix(col, uFogColor, fogF);
            fragColor = vec4(col, uAlpha);
        }
    """.trimIndent()

    val WATER_VERTEX = """
        #version 300 es
        layout(location = 0) in vec3 aPos;

        uniform mat4 uMvp;
        uniform mat4 uModel;
        uniform float uTime;
        uniform float uWaveScale;

        out vec3 vWorldPos;
        out float vFogDist;
        out float vWave;

        void main() {
            vec4 worldPos = uModel * vec4(aPos, 1.0);
            float w1 = sin(worldPos.x * 0.42 + uTime * 2.1) * 0.22;
            float w2 = cos(worldPos.z * 0.36 - uTime * 1.7) * 0.20;
            float w3 = sin((worldPos.x + worldPos.z) * 0.28 + uTime * 1.3) * 0.14;
            float wave = (w1 + w2 + w3) * uWaveScale;

            vec3 displaced = vec3(aPos.x, aPos.y + wave, aPos.z);
            gl_Position = uMvp * vec4(displaced, 1.0);
            vWorldPos = (uModel * vec4(displaced, 1.0)).xyz;
            vWave = wave;
            vFogDist = gl_Position.w;
        }
    """.trimIndent()

    val WATER_FRAGMENT = """
        #version 300 es
        precision highp float;
        precision highp sampler2DShadow;

        in vec3 vWorldPos;
        in float vFogDist;
        in float vWave;

        uniform float uTime;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uWaterDeep;
        uniform vec3 uWaterShallow;
        uniform vec3 uCamPos;
        uniform vec3 uFogColor;
        uniform float uFogStart;
        uniform float uFogEnd;
        uniform mat4 uLightVP;
        uniform sampler2DShadow uShadowMap;
        uniform float uShadowTexel;

        out vec4 fragColor;

        $SHADOW_FUNC

        void main() {
            float x = vWorldPos.x;
            float z = vWorldPos.z;
            float t = uTime;

            // Analytic wave slopes + fine ripples for per-pixel normals
            float dx = 0.42 * 0.22 * cos(x * 0.42 + t * 2.1)
                     + 0.28 * 0.14 * cos((x + z) * 0.28 + t * 1.3)
                     + 0.05 * cos(x * 2.3 + z * 1.1 + t * 3.1);
            float dz = -0.36 * 0.20 * sin(z * 0.36 - t * 1.7)
                     + 0.28 * 0.14 * cos((x + z) * 0.28 + t * 1.3)
                     + 0.05 * cos(z * 2.7 - x * 0.9 + t * 2.6);
            vec3 N = normalize(vec3(-dx, 1.0, -dz));

            vec3 L = normalize(uSunDir);
            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 R = reflect(-V, N);

            float fres = 0.04 + 0.96 * pow(1.0 - max(dot(N, V), 0.0), 5.0);
            fres = clamp(fres * 1.6, 0.0, 0.85);

            vec3 deep = uWaterDeep;
            vec3 shallow = uWaterShallow;
            vec3 body = mix(deep, shallow, clamp(vWave * 1.2 + 0.5, 0.0, 1.0));

            // Animated submerged caustic shimmer
            float c1 = sin(x * 0.85 + t * 1.4) * cos(z * 0.78 - t * 1.1);
            float c2 = sin((x - z) * 0.62 - t * 1.6);
            float caustic = smoothstep(0.45, 0.98, abs(c1 + c2) * 0.6);
            body += uWaterShallow * caustic * 0.18;

            vec3 skyHi = mix(uFogColor, vec3(0.45, 0.68, 0.95), 0.45);
            vec3 skyLo = mix(uFogColor, vec3(0.78, 0.88, 0.97), 0.35);
            vec3 sky = mix(skyLo, skyHi, clamp(R.y, 0.0, 1.0));

            vec3 col = mix(body, sky, fres);

            float sh = shadowFactor(vWorldPos, vec3(0.0, 1.0, 0.0));
            col *= mix(0.55, 1.0, sh);

            // Sun glint
            float glint = pow(max(dot(R, L), 0.0), 220.0) * 2.4 * sh;
            col += uSunColor * glint;

            // Foam on crests
            float crest = smoothstep(0.26, 0.50, vWave);
            col = mix(col, vec3(0.86, 0.94, 0.98), crest * 0.65);

            float fogF = clamp((vFogDist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);
            col = mix(col, uFogColor, fogF);
            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    val DEPTH_VERTEX = """
        #version 300 es
        layout(location = 0) in vec3 aPos;
        uniform mat4 uMvp;
        void main() {
            gl_Position = uMvp * vec4(aPos, 1.0);
        }
    """.trimIndent()

    val DEPTH_FRAGMENT = """
        #version 300 es
        precision mediump float;
        void main() {}
    """.trimIndent()

    // ---- Post-processing ----

    val FULLSCREEN_VERTEX = """
        #version 300 es
        out vec2 vUv;
        void main() {
            vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
            vUv = p;
            gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
        }
    """.trimIndent()

    val BRIGHT_FRAGMENT = """
        #version 300 es
        precision mediump float;
        in vec2 vUv;
        uniform sampler2D uScene;
        out vec4 fragColor;
        void main() {
            vec3 c = texture(uScene, vUv).rgb;
            float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
            float k = smoothstep(0.62, 1.0, lum);
            fragColor = vec4(c * k, 1.0);
        }
    """.trimIndent()

    val BLUR_FRAGMENT = """
        #version 300 es
        precision mediump float;
        in vec2 vUv;
        uniform sampler2D uTex;
        uniform vec2 uDir;
        out vec4 fragColor;
        void main() {
            vec3 c = texture(uTex, vUv).rgb * 0.227027;
            c += texture(uTex, vUv + uDir * 1.3846).rgb * 0.3162162;
            c += texture(uTex, vUv - uDir * 1.3846).rgb * 0.3162162;
            c += texture(uTex, vUv + uDir * 3.2308).rgb * 0.0702703;
            c += texture(uTex, vUv - uDir * 3.2308).rgb * 0.0702703;
            fragColor = vec4(c, 1.0);
        }
    """.trimIndent()

    val COMPOSITE_FRAGMENT = """
        #version 300 es
        precision mediump float;
        in vec2 vUv;
        uniform sampler2D uScene;
        uniform sampler2D uBloom;
        out vec4 fragColor;

        vec3 aces(vec3 x) {
            return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        void main() {
            vec3 c = texture(uScene, vUv).rgb;
            vec3 b = texture(uBloom, vUv).rgb;
            c += b * 0.7;
            c = mix(c, aces(c * 1.1), 0.6);
            float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
            c = mix(vec3(l), c, 1.12);
            vec2 q = vUv - 0.5;
            c *= 1.0 - dot(q, q) * 0.85;
            fragColor = vec4(c, 1.0);
        }
    """.trimIndent()
}
