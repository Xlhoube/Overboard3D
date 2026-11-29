package com.overboard3d.game

/** Permanent upgrades chosen when the player levels up. */
enum class Skill(val labelPt: String, val descPt: String, val maxRank: Int) {
    HULL("CASCO REFORÇADO", "+25 casco máx. e repara 30%", 5),
    CANNONS("CANHÕES PESADOS", "+15% dano dos canhões", 5),
    RELOAD("RECARGA RÁPIDA", "-12% recarga dos canhões", 4),
    SAILS("VELAS LEVES", "+8% velocidade", 4),
    FIRE("CHAMAS INTENSAS", "+15% dano do lança-chamas", 4),
    MINES("MINAS REFORÇADAS", "+20% dano e +10% raio das minas", 4),
    STORM("TEMPESTADE", "Relâmpago: +20% dano e +1 encadeamento", 5),
    SCAVENGER("SAQUEADOR", "+20% de ouro e XP", 4)
}

/** One entry of the level-up choice screen, ready to be drawn by the HUD. */
data class SkillChoiceInfo(val label: String, val desc: String, val rank: Int, val maxRank: Int)

object Progression {
    /** XP needed to go from [level] to [level] + 1. */
    fun xpForNext(level: Int): Int = 80 + (level - 1) * 45

    const val GOLD_SLOOP = 40
    const val GOLD_GALLEON = 90
    const val GOLD_TOWER = 70
    const val GOLD_KRAKEN = 200
    const val GOLD_SERPENT = 140
    const val GOLD_TREASURE = 100

    const val XP_SLOOP = 30
    const val XP_GALLEON = 70
    const val XP_TOWER = 50
    const val XP_KRAKEN = 150
    const val XP_SERPENT = 110
    const val XP_TREASURE = 20

    // Lightning balance (nerfed in v1.2.0)
    const val LIGHTNING_RANGE = 16f
    const val LIGHTNING_BOUNCE_RANGE = 10f
    const val LIGHTNING_BASE_CHAINS = 2
    const val LIGHTNING_COOLDOWN = 1.25f
    const val LIGHTNING_DAMAGE = 20f
    const val LIGHTNING_FALLOFF = 0.75f
}
