package com.overboard3d.game

import com.overboard3d.engine.Vec3

/**
 * Visual atmosphere for each level: lighting, fog, ocean palette, and island tint.
 */
enum class Biome(
    val labelPt: String,
    val fogColor: Vec3,
    val sunDir: Vec3,
    val sunColor: Vec3,
    val waterDeep: Vec3,
    val waterShallow: Vec3,
    val islandTint: Vec3,
    val waveScale: Float
) {
    TROPICAL(
        labelPt = "ARQUIPÉLAGO TROPICAL",
        fogColor = Vec3(0.10f, 0.34f, 0.56f),
        sunDir = Vec3(-0.45f, 0.82f, -0.35f),
        sunColor = Vec3(1.00f, 0.92f, 0.76f),
        waterDeep = Vec3(0.03f, 0.22f, 0.42f),
        waterShallow = Vec3(0.08f, 0.52f, 0.68f),
        islandTint = Vec3(1.00f, 1.00f, 1.00f),
        waveScale = 1.0f
    ),
    STORM(
        labelPt = "MAR DA TEMPESTADE",
        fogColor = Vec3(0.05f, 0.09f, 0.16f),
        sunDir = Vec3(0.30f, 0.55f, 0.40f),
        sunColor = Vec3(0.55f, 0.68f, 0.95f),
        waterDeep = Vec3(0.02f, 0.06f, 0.14f),
        waterShallow = Vec3(0.05f, 0.16f, 0.28f),
        islandTint = Vec3(0.62f, 0.68f, 0.78f),
        waveScale = 1.65f
    ),
    VOLCANIC(
        labelPt = "CALDEIRA VULCÂNICA",
        fogColor = Vec3(0.32f, 0.14f, 0.09f),
        sunDir = Vec3(-0.70f, 0.45f, -0.25f),
        sunColor = Vec3(1.05f, 0.58f, 0.30f),
        waterDeep = Vec3(0.10f, 0.06f, 0.08f),
        waterShallow = Vec3(0.28f, 0.14f, 0.12f),
        islandTint = Vec3(0.55f, 0.42f, 0.38f),
        waveScale = 1.25f
    ),
    ARCTIC(
        labelPt = "MAR ÁRTICO",
        fogColor = Vec3(0.52f, 0.66f, 0.78f),
        sunDir = Vec3(0.45f, 0.68f, -0.45f),
        sunColor = Vec3(0.92f, 0.96f, 1.05f),
        waterDeep = Vec3(0.05f, 0.18f, 0.32f),
        waterShallow = Vec3(0.20f, 0.46f, 0.62f),
        islandTint = Vec3(0.88f, 0.95f, 1.05f),
        waveScale = 0.85f
    )
}

/**
 * Distinct mission goals so levels are not all "kill everything".
 */
enum class MissionType(val labelPt: String) {
    TREASURE_HUNT("CAÇA AO TESOURO"),
    DESTROY_FORTS("DESTRUIR FORTALEZAS"),
    SURVIVE_WAVES("SOBREVIVÊNCIA"),
    BOSS_HUNT("CAÇA AO ALMIRANTE")
}
