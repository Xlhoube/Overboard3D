package com.overboard3d.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/**
 * Multi-touch Android overlay providing:
 * - Left virtual thumbstick for smooth 360° pirate ship navigation
 * - Right classic Overboard! action buttons:
 *     - BOMB (Port / Left broadside)
 *     - ESTIB (Starboard / Right broadside)
 *     - ARMA (Flamethrower / Sea Mines / Chain Lightning)
 *     - TROCAR (Cycle special weapon)
 * - Retro PS1 HUD: Hull bar, Score, Level, Enemies counter, Minimap, and Title/Victory/Game Over screens
 */
class HudOverlayView(
    context: Context,
    private val input: InputState,
    private val onStartOrRestart: () -> Unit,
    private val onChooseSkill: (Int) -> Unit = {}
) : View(context) {

    @Volatile
    private var hud: HudSnapshot = HudSnapshot()

    // Touch tracking
    private var joyPointerId = -1
    private var joyCenterX = 0f
    private var joyCenterY = 0f
    private var joyKnobX = 0f
    private var joyKnobY = 0f
    private var joyRadius = 120f

    private var portBtnRect = RectF()
    private var starBtnRect = RectF()
    private var specialBtnRect = RectF()
    private var cycleBtnRect = RectF()
    private var startBtnRect = RectF()
    private val skillCardRects = Array(3) { RectF() }

    private val activePortPointers = HashSet<Int>()
    private val activeStarPointers = HashSet<Int>()
    private val activeSpecialPointers = HashSet<Int>()

    // Paints
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 10, 22, 38)
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(218, 174, 72)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 210, 110)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val hpBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(55, 20, 20)
    }
    private val hpFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(46, 204, 113)
    }
    private val joyBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val joyKnobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 238, 190, 74)
        style = Paint.Style.FILL
    }
    private val btnFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val blipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun updateHud(snapshot: HudSnapshot) {
        hud = snapshot
        postInvalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val unit = min(w, h).toFloat()
        joyRadius = unit * 0.145f
        joyCenterX = w * 0.14f
        joyCenterY = h * 0.72f
        joyKnobX = joyCenterX
        joyKnobY = joyCenterY

        val btnSize = unit * 0.17f
        val pad = unit * 0.03f
        val rightEdge = w - pad

        // Right-hand combat cluster:
        // Bottom-right: ESTIB (Starboard), left of it: BOMB (Port)
        starBtnRect.set(rightEdge - btnSize, h - pad - btnSize, rightEdge, h - pad)
        portBtnRect.set(starBtnRect.left - pad - btnSize, h - pad - btnSize, starBtnRect.left - pad, h - pad)

        // Above them: ARMA (Special weapon) & TROCAR (Cycle weapon)
        specialBtnRect.set(
            rightEdge - btnSize * 1.05f,
            starBtnRect.top - pad - btnSize * 0.92f,
            rightEdge,
            starBtnRect.top - pad
        )
        cycleBtnRect.set(
            portBtnRect.left,
            portBtnRect.top - pad - btnSize * 0.72f,
            portBtnRect.right,
            portBtnRect.top - pad
        )

        // Center start / retry button
        val sw = w * 0.34f
        val sh = h * 0.14f
        startBtnRect.set(w * 0.5f - sw * 0.5f, h * 0.64f, w * 0.5f + sw * 0.5f, h * 0.64f + sh)

        // Level-up skill cards
        val cardW = w * 0.26f
        val gap = w * 0.025f
        val cardsLeft = (w - (cardW * 3 + gap * 2)) / 2f
        for (i in 0 until 3) {
            val l = cardsLeft + i * (cardW + gap)
            skillCardRects[i].set(l, h * 0.34f, l + cardW, h * 0.82f)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val idx = event.actionIndex
        val pid = event.getPointerId(idx)
        val x = event.getX(idx)
        val y = event.getY(idx)

        if (hud.phase == GamePhase.LEVEL_UP) {
            // Release all controls so nothing stays stuck while the game is paused
            activePortPointers.clear(); activeStarPointers.clear(); activeSpecialPointers.clear()
            joyPointerId = -1; joyKnobX = joyCenterX; joyKnobY = joyCenterY
            input.joyX = 0f; input.joyY = 0f
            input.firePort = false; input.fireStarboard = false; input.fireSpecial = false
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                for (i in 0 until hud.skillChoices.size.coerceAtMost(3)) {
                    if (skillCardRects[i].contains(x, y)) {
                        onChooseSkill(i)
                        break
                    }
                }
            }
            return true
        }

        if (hud.phase == GamePhase.TITLE || hud.phase == GamePhase.GAME_OVER || hud.phase == GamePhase.VICTORY) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                if (startBtnRect.contains(x, y)) {
                    onStartOrRestart()
                    return true
                }
            }
            return true
        }

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                when {
                    portBtnRect.contains(x, y) -> activePortPointers.add(pid)
                    starBtnRect.contains(x, y) -> activeStarPointers.add(pid)
                    specialBtnRect.contains(x, y) -> activeSpecialPointers.add(pid)
                    cycleBtnRect.contains(x, y) -> input.cycleWeaponRequested = true
                    x < width * 0.45f && joyPointerId == -1 -> {
                        joyPointerId = pid
                        updateJoystick(x, y)
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val mpId = event.getPointerId(i)
                    if (mpId == joyPointerId) {
                        updateJoystick(event.getX(i), event.getY(i))
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                activePortPointers.remove(pid)
                activeStarPointers.remove(pid)
                activeSpecialPointers.remove(pid)
                if (pid == joyPointerId) {
                    joyPointerId = -1
                    joyKnobX = joyCenterX
                    joyKnobY = joyCenterY
                    input.joyX = 0f
                    input.joyY = 0f
                }
            }
        }

        input.firePort = activePortPointers.isNotEmpty()
        input.fireStarboard = activeStarPointers.isNotEmpty()
        input.fireSpecial = activeSpecialPointers.isNotEmpty()
        invalidate()
        return true
    }

    private fun updateJoystick(x: Float, y: Float) {
        val dx = x - joyCenterX
        val dy = y - joyCenterY
        val dist = hypot(dx, dy)
        val clamped = dist.coerceAtMost(joyRadius)
        val nx = if (dist > 1f) dx / dist else 0f
        val ny = if (dist > 1f) dy / dist else 0f
        joyKnobX = joyCenterX + nx * clamped
        joyKnobY = joyCenterY + ny * clamped
        input.joyX = (nx * (clamped / joyRadius)).coerceIn(-1f, 1f)
        // Screen Y grows downward; joyY = +1 means UP
        input.joyY = (-ny * (clamped / joyRadius)).coerceIn(-1f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)

        if (hud.phase == GamePhase.TITLE) {
            drawOverlayScreen(
                canvas,
                title = "OVERBOARD 3D",
                subtitle = "EDIÇÃO RETRO PS1 • COMBATE NAVAL",
                lines = listOf(
                    "• Joystick esquerdo: Navegar o navio pirata",
                    "• BOMB / ESTIB: Canhões laterais (Bombordo / Estibordo)",
                    "• ARMA: Lança-Chamas, Minas Aquáticas e Relâmpago",
                    "• Afunda navios inimigos, torres costeiras e monstros marinhos!"
                ),
                buttonText = "ZARPAR!"
            )
            return
        }

        if (hud.phase == GamePhase.GAME_OVER) {
            drawOverlayScreen(
                canvas,
                title = "NAUFRÁGIO!",
                subtitle = "O TEU NAVIO FOI AO FUNDO",
                lines = listOf(
                    "PONTUAÇÃO FINAL: ${hud.score}",
                    "NÍVEL ALCANÇADO: ${hud.levelIndex} / ${hud.totalLevels} (${hud.levelName})"
                ),
                buttonText = "JOGAR NOVAMENTE"
            )
            return
        }

        if (hud.phase == GamePhase.VICTORY) {
            drawOverlayScreen(
                canvas,
                title = "REI DOS SETE MARES!",
                subtitle = "TODOS OS NÍVEIS CONCLUÍDOS",
                lines = listOf(
                    "PONTUAÇÃO TOTAL: ${hud.score}",
                    "Derrotaste a frota pirata, as fortalezas e os Krakens!"
                ),
                buttonText = "NOVA CAMPANHA"
            )
            return
        }

        // Top-left HUD panel: Hull bar, Level, Score
        val topH = unit * 0.175f
        val topW = w * 0.34f
        val topRect = RectF(18f, 14f, 18f + topW, 14f + topH)
        canvas.drawRoundRect(topRect, 14f, 14f, panelPaint)
        canvas.drawRoundRect(topRect, 14f, 14f, borderPaint)

        subTextPaint.textSize = unit * 0.030f
        subTextPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "NV ${hud.levelIndex}: ${hud.levelName}",
            topRect.left + 16f,
            topRect.top + unit * 0.042f,
            subTextPaint
        )

        // Hull HP Bar
        val barLeft = topRect.left + 16f
        val barTop = topRect.top + unit * 0.056f
        val barRight = topRect.right - 16f
        val barBot = barTop + unit * 0.032f
        val hpFrac = (hud.hp / hud.maxHp).coerceIn(0f, 1f)
        canvas.drawRoundRect(RectF(barLeft, barTop, barRight, barBot), 6f, 6f, hpBgPaint)
        hpFillPaint.color = when {
            hpFrac > 0.5f -> Color.rgb(46, 204, 113)
            hpFrac > 0.25f -> Color.rgb(241, 196, 15)
            else -> Color.rgb(231, 76, 60)
        }
        canvas.drawRoundRect(
            RectF(barLeft, barTop, barLeft + (barRight - barLeft) * hpFrac, barBot),
            6f, 6f, hpFillPaint
        )

        // XP bar
        val xpTop = barBot + unit * 0.008f
        val xpBot = xpTop + unit * 0.014f
        val xpFrac = (hud.xp.toFloat() / hud.xpNext.coerceAtLeast(1)).coerceIn(0f, 1f)
        canvas.drawRoundRect(RectF(barLeft, xpTop, barRight, xpBot), 4f, 4f, hpBgPaint)
        hpFillPaint.color = Color.rgb(86, 156, 255)
        canvas.drawRoundRect(RectF(barLeft, xpTop, barLeft + (barRight - barLeft) * xpFrac, xpBot), 4f, 4f, hpFillPaint)

        textPaint.textSize = unit * 0.026f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "CAP. ${hud.playerLevel}  OURO ${hud.gold}  PTS ${hud.score}  ALVOS ${hud.enemiesRemaining}",
            topRect.left + 16f,
            topRect.bottom - unit * 0.018f,
            textPaint
        )

        // Top-right Minimap
        drawMinimap(canvas, w, unit)

        // Top-center Mission Objective + Boss HP Bar
        if (hud.objectiveText.isNotEmpty()) {
            subTextPaint.textSize = unit * 0.024f
            subTextPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = unit * 0.030f
            textPaint.textAlign = Paint.Align.CENTER
            val objW = maxOf(
                textPaint.measureText(hud.objectiveText),
                subTextPaint.measureText(hud.biomeName)
            ) + 42f
            val objH = unit * 0.088f
            val ox = w * 0.5f
            val oy = 14f
            val objRect = RectF(ox - objW * 0.5f, oy, ox + objW * 0.5f, oy + objH)
            canvas.drawRoundRect(objRect, 12f, 12f, panelPaint)
            canvas.drawRoundRect(objRect, 12f, 12f, borderPaint)
            canvas.drawText(hud.biomeName, ox, oy + unit * 0.032f, subTextPaint)
            canvas.drawText(hud.objectiveText, ox, oy + unit * 0.068f, textPaint)

            // Boss Health Bar if active
            if (hud.bossMaxHp > 0f && hud.bossHp > 0f) {
                val bw = w * 0.36f
                val bh = unit * 0.032f
                val bx = ox - bw * 0.5f
                val by = objRect.bottom + 8f
                canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 6f, 6f, hpBgPaint)
                hpFillPaint.color = Color.rgb(220, 48, 48)
                val frac = (hud.bossHp / hud.bossMaxHp).coerceIn(0f, 1f)
                canvas.drawRoundRect(RectF(bx, by, bx + bw * frac, by + bh), 6f, 6f, hpFillPaint)
                canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 6f, 6f, borderPaint)
                textPaint.textSize = unit * 0.022f
                canvas.drawText(hud.bossName, ox, by + bh * 0.78f, textPaint)
            }
        }

        // Center status banner (level name, pickups, weapon switch)
        if (hud.statusBannerTimer > 0f && hud.statusBanner.isNotEmpty()) {
            textPaint.textSize = unit * 0.042f
            textPaint.textAlign = Paint.Align.CENTER
            val bw = textPaint.measureText(hud.statusBanner) + 44f
            val bh = unit * 0.075f
            val bx = w * 0.5f
            val by = unit * 0.09f
            val bRect = RectF(bx - bw * 0.5f, by - bh * 0.5f, bx + bw * 0.5f, by + bh * 0.5f)
            canvas.drawRoundRect(bRect, 12f, 12f, panelPaint)
            canvas.drawRoundRect(bRect, 12f, 12f, borderPaint)
            canvas.drawText(hud.statusBanner, bx, by + unit * 0.015f, textPaint)
        }

        // Virtual Joystick (bottom-left)
        canvas.drawCircle(joyCenterX, joyCenterY, joyRadius, joyBasePaint)
        canvas.drawCircle(joyCenterX, joyCenterY, joyRadius, borderPaint)
        canvas.drawCircle(joyKnobX, joyKnobY, joyRadius * 0.42f, joyKnobPaint)

        // Action Buttons (bottom-right)
        drawActionButton(
            canvas, portBtnRect, "◀ BOMB", "CANHÃO",
            pressed = activePortPointers.isNotEmpty(),
            baseColor = Color.argb(185, 168, 48, 36),
            unit = unit
        )
        drawActionButton(
            canvas, starBtnRect, "ESTIB ▶", "CANHÃO",
            pressed = activeStarPointers.isNotEmpty(),
            baseColor = Color.argb(185, 168, 48, 36),
            unit = unit
        )

        val ammoCount = when (hud.selectedWeapon) {
            WeaponType.FLAMETHROWER -> hud.flameAmmo
            WeaponType.SEA_MINES -> hud.mineAmmo
            WeaponType.LIGHTNING -> hud.lightningAmmo
        }
        val specialColor = when (hud.selectedWeapon) {
            WeaponType.FLAMETHROWER -> Color.argb(195, 214, 98, 22)
            WeaponType.SEA_MINES -> Color.argb(195, 68, 76, 88)
            WeaponType.LIGHTNING -> Color.argb(195, 36, 126, 206)
        }
        drawActionButton(
            canvas, specialBtnRect, hud.selectedWeapon.shortLabel, "x$ammoCount",
            pressed = activeSpecialPointers.isNotEmpty(),
            baseColor = specialColor,
            unit = unit
        )
        drawActionButton(
            canvas, cycleBtnRect, "TROCAR", "ARMA",
            pressed = false,
            baseColor = Color.argb(175, 26, 56, 86),
            unit = unit
        )

        if (hud.phase == GamePhase.LEVEL_UP) drawLevelUp(canvas, w, h, unit)
    }

    private fun drawLevelUp(canvas: Canvas, w: Float, h: Float, unit: Float) {
        btnFillPaint.color = Color.argb(170, 0, 0, 0)
        canvas.drawRect(0f, 0f, w, h, btnFillPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.07f
        canvas.drawText("SUBISTE DE NÍVEL!", w * 0.5f, h * 0.17f, textPaint)
        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.036f
        canvas.drawText("CAPITÃO NÍVEL ${hud.playerLevel} • ESCOLHE UMA MELHORIA", w * 0.5f, h * 0.25f, subTextPaint)

        for ((i, choice) in hud.skillChoices.withIndex().take(3)) {
            val r = skillCardRects[i]
            btnFillPaint.color = Color.argb(225, 22, 46, 74)
            canvas.drawRoundRect(r, 20f, 20f, btnFillPaint)
            canvas.drawRoundRect(r, 20f, 20f, borderPaint)

            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = unit * 0.034f
            canvas.drawText(choice.label, r.centerX(), r.top + r.height() * 0.2f, textPaint)

            subTextPaint.textAlign = Paint.Align.CENTER
            subTextPaint.textSize = unit * 0.026f
            var ty = r.top + r.height() * 0.42f
            for (line in wrapText(choice.desc, 20)) {
                canvas.drawText(line, r.centerX(), ty, subTextPaint)
                ty += unit * 0.04f
            }

            textPaint.textSize = unit * 0.03f
            canvas.drawText("RANGO ${choice.rank} → ${choice.rank + 1} / ${choice.maxRank}", r.centerX(), r.bottom - r.height() * 0.1f, textPaint)
        }
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        val lines = ArrayList<String>()
        var cur = ""
        for (word in text.split(" ")) {
            if (cur.isNotEmpty() && cur.length + 1 + word.length > maxChars) {
                lines.add(cur); cur = word
            } else {
                cur = if (cur.isEmpty()) word else "$cur $word"
            }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        return lines
    }

    private fun drawActionButton(
        canvas: Canvas,
        rect: RectF,
        title: String,
        subtitle: String,
        pressed: Boolean,
        baseColor: Int,
        unit: Float
    ) {
        btnFillPaint.color = if (pressed) Color.argb(235, 245, 198, 72) else baseColor
        canvas.drawRoundRect(rect, 18f, 18f, btnFillPaint)
        canvas.drawRoundRect(rect, 18f, 18f, borderPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.030f
        canvas.drawText(title, rect.centerX(), rect.centerY() - unit * 0.004f, textPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.024f
        canvas.drawText(subtitle, rect.centerX(), rect.centerY() + unit * 0.032f, subTextPaint)
    }

    private fun drawMinimap(canvas: Canvas, w: Float, unit: Float) {
        val mapSize = unit * 0.22f
        val left = w - mapSize - 18f
        val top = 14f
        val rect = RectF(left, top, left + mapSize, top + mapSize)
        canvas.drawRoundRect(rect, 12f, 12f, panelPaint)
        canvas.drawRoundRect(rect, 12f, 12f, borderPaint)

        val cx = rect.centerX()
        val cy = rect.centerY()
        val scale = (mapSize * 0.44f) / hud.arenaHalfSize.coerceAtLeast(1f)

        // Note: world -X is right on screen, world +Z is up on screen
        for (b in hud.blips) {
            val mx = cx - b.x * scale
            val my = cy - b.z * scale
            when (b.kind) {
                0 -> { blipPaint.color = Color.rgb(120, 155, 92); canvas.drawCircle(mx, my, 6.5f, blipPaint) }
                1 -> { blipPaint.color = Color.rgb(235, 72, 62); canvas.drawCircle(mx, my, 4.2f, blipPaint) }
                2 -> { blipPaint.color = Color.rgb(245, 166, 35); canvas.drawCircle(mx, my, 4.5f, blipPaint) }
                3 -> { blipPaint.color = Color.rgb(192, 68, 224); canvas.drawCircle(mx, my, 5.2f, blipPaint) }
                4 -> { blipPaint.color = Color.rgb(72, 224, 152); canvas.drawCircle(mx, my, 3.0f, blipPaint) }
            }
        }
        // Player blip (bright white/gold)
        blipPaint.color = Color.WHITE
        canvas.drawCircle(cx - hud.playerX * scale, cy - hud.playerZ * scale, 5.0f, blipPaint)
    }

    private fun drawOverlayScreen(
        canvas: Canvas,
        title: String,
        subtitle: String,
        lines: List<String>,
        buttonText: String
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)

        val bgRect = RectF(w * 0.14f, h * 0.10f, w * 0.86f, h * 0.88f)
        canvas.drawRoundRect(bgRect, 24f, 24f, panelPaint)
        canvas.drawRoundRect(bgRect, 24f, 24f, borderPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.085f
        canvas.drawText(title, w * 0.5f, h * 0.25f, textPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.036f
        canvas.drawText(subtitle, w * 0.5f, h * 0.32f, subTextPaint)

        textPaint.textSize = unit * 0.030f
        var ly = h * 0.41f
        for (line in lines) {
            canvas.drawText(line, w * 0.5f, ly, textPaint)
            ly += unit * 0.052f
        }

        btnFillPaint.color = Color.rgb(196, 52, 34)
        canvas.drawRoundRect(startBtnRect, 18f, 18f, btnFillPaint)
        canvas.drawRoundRect(startBtnRect, 18f, 18f, borderPaint)
        textPaint.textSize = unit * 0.048f
        canvas.drawText(buttonText, startBtnRect.centerX(), startBtnRect.centerY() + unit * 0.017f, textPaint)
    }
}
