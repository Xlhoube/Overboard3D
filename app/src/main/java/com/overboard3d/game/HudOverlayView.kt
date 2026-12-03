package com.overboard3d.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.overboard3d.engine.AudioState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Multi-touch Android overlay providing:
 * - Scenic animated Title Screen over the live 3D harbor with 4-Sea live preview selector,
 *   metallic gold logo & nautical helm crest, Audio controls, and Captain's Manual
 * - Left virtual thumbstick & right broadside/weapon controls during gameplay
 * - In-game quick Mute & Audio Volume settings buttons
 * - Architectural minimap, Hull/XP bars, Mission Objective, Boss HP bar & Level-Up cards
 */
class HudOverlayView(
    context: Context,
    private val input: InputState,
    private val versionLabel: String = "v1.3.0",
    private val onStartLevel: (Int) -> Unit,
    private val onPreviewLevel: (Int) -> Unit = {},
    private val onReturnToTitle: () -> Unit = {},
    private val onChooseSkill: (Int) -> Unit = {},
    private val onOpenAudioSettings: () -> Unit = {},
    private val onToggleQuickMute: () -> Unit = {},
    private val onOpenControlsGuide: () -> Unit = {}
) : View(context) {

    @Volatile
    private var hud: HudSnapshot = HudSnapshot()

    @Volatile
    private var audioState: AudioState = AudioState()

    @Volatile
    private var selectedStartLevel: Int = 1

    // Touch tracking
    private var joyPointerId = -1
    private var joyCenterX = 0f
    private var joyCenterY = 0f
    private var joyKnobX = 0f
    private var joyKnobY = 0f
    private var joyRadius = 120f

    // Gameplay button rects
    private var portBtnRect = RectF()
    private var starBtnRect = RectF()
    private var specialBtnRect = RectF()
    private var cycleBtnRect = RectF()
    private var hudMuteRect = RectF()
    private var hudAudioRect = RectF()

    // Title & end-screen rects
    private var titlePlayRect = RectF()
    private var titleAudioRect = RectF()
    private var titleControlsRect = RectF()
    private var titleQuickMuteRect = RectF()
    private val titleLevelCardRects = Array(4) { RectF() }

    private var endRetryRect = RectF()
    private var endMenuRect = RectF()
    private val skillCardRects = Array(3) { RectF() }

    private val activePortPointers = HashSet<Int>()
    private val activeStarPointers = HashSet<Int>()
    private val activeSpecialPointers = HashSet<Int>()

    // Reusable Paints
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(182, 10, 22, 38)
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(218, 174, 72)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val brightGoldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 224, 118)
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 210, 110)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val titleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val titleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(16, 12, 8)
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeJoin = Paint.Join.ROUND
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val titleShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 4, 10, 20)
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gradBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
    private val emblemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // Cached gradients rebuilt on size change
    private var topScrimShader: LinearGradient? = null
    private var bottomScrimShader: LinearGradient? = null
    private var titleGoldShader: LinearGradient? = null
    private var playRedShader: LinearGradient? = null
    private var navyBtnShader: LinearGradient? = null

    fun updateHud(snapshot: HudSnapshot) {
        hud = snapshot
        postInvalidate()
    }

    fun updateAudioState(state: AudioState) {
        audioState = state
        postInvalidate()
    }

    fun clearActiveControls() {
        activePortPointers.clear()
        activeStarPointers.clear()
        activeSpecialPointers.clear()
        joyPointerId = -1
        joyKnobX = joyCenterX
        joyKnobY = joyCenterY
        input.joyX = 0f
        input.joyY = 0f
        input.firePort = false
        input.fireStarboard = false
        input.fireSpecial = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val unit = min(w, h).toFloat()

        // Gameplay joystick & combat cluster
        joyRadius = unit * 0.145f
        joyCenterX = wf * 0.14f
        joyCenterY = hf * 0.72f
        joyKnobX = joyCenterX
        joyKnobY = joyCenterY

        val btnSize = unit * 0.17f
        val pad = unit * 0.03f
        val rightEdge = wf - pad

        starBtnRect.set(rightEdge - btnSize, hf - pad - btnSize, rightEdge, hf - pad)
        portBtnRect.set(starBtnRect.left - pad - btnSize, hf - pad - btnSize, starBtnRect.left - pad, hf - pad)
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

        // In-game compact audio controls right beneath top-left HUD bar
        val hudTopBottom = 14f + unit * 0.175f
        val smallH = unit * 0.072f
        val muteW = unit * 0.095f
        val audioW = unit * 0.185f
        hudMuteRect.set(18f, hudTopBottom + 10f, 18f + muteW, hudTopBottom + 10f + smallH)
        hudAudioRect.set(hudMuteRect.right + 10f, hudTopBottom + 10f, hudMuteRect.right + 10f + audioW, hudTopBottom + 10f + smallH)

        // Title Screen quick-mute button (top-right)
        val qSize = unit * 0.098f
        titleQuickMuteRect.set(wf - 20f - qSize, 18f, wf - 20f, 18f + qSize)

        // Title Screen 4-Sea live preview cards (lower-mid strip)
        val stripMargin = wf * 0.06f
        val cardGap = wf * 0.016f
        val cardW = (wf - stripMargin * 2f - cardGap * 3f) / 4f
        val cardTop = hf * 0.56f
        val cardBot = hf * 0.715f
        for (i in 0 until 4) {
            val l = stripMargin + i * (cardW + cardGap)
            titleLevelCardRects[i].set(l, cardTop, l + cardW, cardBot)
        }

        // Title Screen bottom action dock: [ AUDIO ]   [  ⚓ ZARPAR!  ]   [ CONTROLOS ]
        val dockTop = hf * 0.765f
        val dockBot = hf * 0.915f
        val playW = wf * 0.30f
        val sideW = wf * 0.21f
        val dockGap = wf * 0.025f
        val centerX = wf * 0.5f

        titlePlayRect.set(centerX - playW * 0.5f, dockTop, centerX + playW * 0.5f, dockBot)
        titleAudioRect.set(titlePlayRect.left - dockGap - sideW, dockTop + unit * 0.012f, titlePlayRect.left - dockGap, dockBot - unit * 0.012f)
        titleControlsRect.set(titlePlayRect.right + dockGap, dockTop + unit * 0.012f, titlePlayRect.right + dockGap + sideW, dockBot - unit * 0.012f)

        // Victory / Game Over dual action buttons
        val endW = wf * 0.27f
        val endH = hf * 0.135f
        val endY = hf * 0.65f
        endRetryRect.set(centerX - endW - wf * 0.02f, endY, centerX - wf * 0.02f, endY + endH)
        endMenuRect.set(centerX + wf * 0.02f, endY, centerX + wf * 0.02f + endW, endY + endH)

        // Level-up skill cards
        val sCardW = wf * 0.26f
        val sGap = wf * 0.025f
        val cardsLeft = (wf - (sCardW * 3 + sGap * 2)) / 2f
        for (i in 0 until 3) {
            val l = cardsLeft + i * (sCardW + sGap)
            skillCardRects[i].set(l, hf * 0.34f, l + sCardW, hf * 0.82f)
        }

        // Prebuild gradients
        topScrimShader = LinearGradient(
            0f, 0f, 0f, hf * 0.36f,
            Color.argb(215, 6, 15, 28), Color.argb(0, 6, 15, 28),
            Shader.TileMode.CLAMP
        )
        bottomScrimShader = LinearGradient(
            0f, hf * 0.50f, 0f, hf,
            Color.argb(0, 6, 15, 28), Color.argb(235, 6, 15, 28),
            Shader.TileMode.CLAMP
        )
        val titleBaseY = hf * 0.245f
        titleGoldShader = LinearGradient(
            0f, titleBaseY - unit * 0.11f, 0f, titleBaseY + unit * 0.02f,
            intArrayOf(
                Color.rgb(255, 245, 192),
                Color.rgb(245, 196, 68),
                Color.rgb(188, 120, 22)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        playRedShader = LinearGradient(
            0f, dockTop, 0f, dockBot,
            Color.rgb(224, 68, 42), Color.rgb(142, 24, 18),
            Shader.TileMode.CLAMP
        )
        navyBtnShader = LinearGradient(
            0f, dockTop, 0f, dockBot,
            Color.rgb(26, 56, 88), Color.rgb(12, 28, 48),
            Shader.TileMode.CLAMP
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val idx = event.actionIndex
        val pid = event.getPointerId(idx)
        val x = event.getX(idx)
        val y = event.getY(idx)

        if (hud.phase == GamePhase.LEVEL_UP) {
            clearActiveControls()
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

        if (hud.phase == GamePhase.TITLE) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                when {
                    titlePlayRect.contains(x, y) -> {
                        onStartLevel(selectedStartLevel)
                        return true
                    }
                    titleAudioRect.contains(x, y) -> {
                        onOpenAudioSettings()
                        return true
                    }
                    titleControlsRect.contains(x, y) -> {
                        onOpenControlsGuide()
                        return true
                    }
                    titleQuickMuteRect.contains(x, y) -> {
                        onToggleQuickMute()
                        return true
                    }
                    else -> {
                        for (i in 0 until 4) {
                            if (titleLevelCardRects[i].contains(x, y)) {
                                selectedStartLevel = i + 1
                                onPreviewLevel(selectedStartLevel)
                                invalidate()
                                return true
                            }
                        }
                    }
                }
            }
            return true
        }

        if (hud.phase == GamePhase.GAME_OVER || hud.phase == GamePhase.VICTORY) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                when {
                    endRetryRect.contains(x, y) -> {
                        onStartLevel(selectedStartLevel)
                        return true
                    }
                    endMenuRect.contains(x, y) -> {
                        onReturnToTitle()
                        return true
                    }
                }
            }
            return true
        }

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                when {
                    hudMuteRect.contains(x, y) -> {
                        onToggleQuickMute()
                        return true
                    }
                    hudAudioRect.contains(x, y) -> {
                        clearActiveControls()
                        onOpenAudioSettings()
                        return true
                    }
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
        input.joyY = (-ny * (clamped / joyRadius)).coerceIn(-1f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)

        if (hud.phase == GamePhase.TITLE) {
            drawTitleScreen(canvas, w, h, unit)
            return
        }

        if (hud.phase == GamePhase.GAME_OVER) {
            drawEndScreen(
                canvas, w, h, unit,
                title = "NAUFRÁGIO!",
                subtitle = "O TEU NAVIO FOI AO FUNDO",
                lines = listOf(
                    "PONTUAÇÃO FINAL: ${hud.score}   •   OURO: ${hud.gold}",
                    "NÍVEL ALCANÇADO: ${hud.levelIndex} / ${hud.totalLevels} (${hud.levelName})"
                ),
                primaryText = "⚓ TENTAR DE NOVO"
            )
            return
        }

        if (hud.phase == GamePhase.VICTORY) {
            drawEndScreen(
                canvas, w, h, unit,
                title = "REI DOS SETE MARES!",
                subtitle = "TODOS OS CENÁRIOS CONQUISTADOS",
                lines = listOf(
                    "PONTUAÇÃO TOTAL: ${hud.score}   •   OURO: ${hud.gold}",
                    "Derrotaste a frota pirata, as fortalezas, os monstros e o Almirante!"
                ),
                primaryText = "⚓ NOVA CAMPANHA"
            )
            return
        }

        // Top-left HUD panel: Hull bar, XP bar, Captain level, Gold, Score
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

        textPaint.textSize = unit * 0.025f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "CAP.${hud.playerLevel}  OURO ${hud.gold}  PTS ${hud.score}  ALVOS ${hud.enemiesRemaining}",
            topRect.left + 16f,
            topRect.bottom - unit * 0.018f,
            textPaint
        )

        // Compact In-Game Audio Controls right under the top-left panel
        drawHudAudioButtons(canvas, unit)

        // Top-right Architectural Minimap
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

        // Center status banner (positioned cleanly below objective panel)
        if (hud.statusBannerTimer > 0f && hud.statusBanner.isNotEmpty()) {
            textPaint.textSize = unit * 0.038f
            textPaint.textAlign = Paint.Align.CENTER
            val bw = textPaint.measureText(hud.statusBanner) + 44f
            val bh = unit * 0.068f
            val bx = w * 0.5f
            val by = unit * 0.18f
            val bRect = RectF(bx - bw * 0.5f, by - bh * 0.5f, bx + bw * 0.5f, by + bh * 0.5f)
            canvas.drawRoundRect(bRect, 12f, 12f, panelPaint)
            canvas.drawRoundRect(bRect, 12f, 12f, borderPaint)
            canvas.drawText(hud.statusBanner, bx, by + unit * 0.013f, textPaint)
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

    /**
     * Scenic, clutter-free Title Screen that showcases the live 3D ocean, ship, lighthouse,
     * bridges, and islands in the center while framing the hero crest & controls at top & bottom.
     */
    private fun drawTitleScreen(canvas: Canvas, w: Float, h: Float, unit: Float) {
        val t = hud.worldTime
        val audible = audioState.isAudible()

        // 1. Cinematic top & bottom gradient scrims (center stays wide open for the live 3D world!)
        vignettePaint.shader = topScrimShader
        canvas.drawRect(0f, 0f, w, h * 0.36f, vignettePaint)
        vignettePaint.shader = bottomScrimShader
        canvas.drawRect(0f, h * 0.50f, w, h, vignettePaint)
        vignettePaint.shader = null

        // 2. Animated Golden Ship's Helm / Compass Crest behind the title
        drawNauticalHelm(canvas, w * 0.5f, h * 0.19f, unit * 0.135f, t * 7f)

        // 3. Layered Metallic Gold Title "OVERBOARD 3D"
        val titleY = h * 0.245f
        val titleSize = unit * 0.125f
        titleShadowPaint.textSize = titleSize
        titleStrokePaint.textSize = titleSize
        titleFillPaint.textSize = titleSize
        titleFillPaint.shader = titleGoldShader

        canvas.drawText("OVERBOARD 3D", w * 0.5f + 5f, titleY + 7f, titleShadowPaint)
        canvas.drawText("OVERBOARD 3D", w * 0.5f, titleY, titleStrokePaint)
        canvas.drawText("OVERBOARD 3D", w * 0.5f, titleY, titleFillPaint)
        titleFillPaint.shader = null

        // Ornamental golden divider + ribbon subtitle
        val divY = titleY + unit * 0.032f
        val halfDiv = w * 0.22f
        emblemPaint.color = Color.argb(210, 232, 188, 84)
        emblemPaint.strokeWidth = 2.5f
        canvas.drawLine(w * 0.5f - halfDiv, divY, w * 0.5f - unit * 0.22f, divY, emblemPaint)
        canvas.drawLine(w * 0.5f + unit * 0.22f, divY, w * 0.5f + halfDiv, divY, emblemPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.032f
        canvas.drawText("★  AVENTURA NAVAL EM ALTO MAR  ★", w * 0.5f, divY + unit * 0.011f, subTextPaint)

        // 4. Top-Right Quick Mute Toggle
        btnFillPaint.color = if (audible) Color.argb(185, 16, 40, 66) else Color.argb(200, 138, 34, 28)
        canvas.drawRoundRect(titleQuickMuteRect, 14f, 14f, btnFillPaint)
        canvas.drawRoundRect(titleQuickMuteRect, 14f, 14f, borderPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.044f
        canvas.drawText(
            if (audible) "🔊" else "🔇",
            titleQuickMuteRect.centerX(),
            titleQuickMuteRect.centerY() + unit * 0.016f,
            textPaint
        )

        // 5. Interactive 4-Sea Live Preview Cards
        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.025f
        canvas.drawText("ESCOLHE O MAR PARA EXPLORAR E ZARPAR", w * 0.5f, h * 0.538f, subTextPaint)

        val stageMeta = listOf(
            Triple("I • TROPICAL", "CAÇA AO TESOURO", Color.rgb(42, 186, 178)),
            Triple("II • TEMPESTADE", "SOBREVIVÊNCIA", Color.rgb(88, 136, 224)),
            Triple("III • VULCÂNICO", "5 FORTALEZAS", Color.rgb(232, 102, 42)),
            Triple("IV • ÁRTICO", "FROTA ALMIRANTE", Color.rgb(122, 210, 242))
        )

        for (i in 0 until 4) {
            val r = titleLevelCardRects[i]
            val selected = (selectedStartLevel == i + 1)
            val (seaTitle, seaMission, accent) = stageMeta[i]

            btnFillPaint.color = if (selected) Color.argb(230, 18, 42, 70) else Color.argb(165, 10, 22, 38)
            canvas.drawRoundRect(r, 14f, 14f, btnFillPaint)

            // Colored biome top accent bar
            btnFillPaint.color = accent
            canvas.drawRoundRect(RectF(r.left + 8f, r.top + 6f, r.right - 8f, r.top + 13f), 4f, 4f, btnFillPaint)

            canvas.drawRoundRect(r, 14f, 14f, if (selected) brightGoldBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = unit * 0.029f
            canvas.drawText(seaTitle, r.centerX(), r.centerY() - unit * 0.004f, textPaint)

            subTextPaint.textAlign = Paint.Align.CENTER
            subTextPaint.textSize = unit * 0.022f
            canvas.drawText(seaMission, r.centerX(), r.centerY() + unit * 0.032f, subTextPaint)
        }

        // 6. Bottom Action Dock: [ 🔊 ÁUDIO ]   [ ⚓ ZARPAR! ]   [ ❓ CONTROLOS ]
        val pulse = 0.5f + 0.5f * sin(t * 3.8f)

        // Left: Audio Settings button with live status
        gradBtnPaint.shader = navyBtnShader
        canvas.drawRoundRect(titleAudioRect, 16f, 16f, gradBtnPaint)
        canvas.drawRoundRect(titleAudioRect, 16f, 16f, borderPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.031f
        canvas.drawText(
            if (audible) "🔊 ÁUDIO" else "🔇 MUDO",
            titleAudioRect.centerX(),
            titleAudioRect.centerY() - unit * 0.002f,
            textPaint
        )
        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.021f
        val volSummary = if (audioState.masterMuted) {
            "SILENCIADO"
        } else {
            "MÚS ${(audioState.musicVolume * 100).roundToInt()}% • SFX ${(audioState.sfxVolume * 100).roundToInt()}%"
        }
        canvas.drawText(volSummary, titleAudioRect.centerX(), titleAudioRect.centerY() + unit * 0.029f, subTextPaint)

        // Center Hero CTA: ⚓ ZARPAR! with subtle golden breathing glow
        val glowExpand = 4f + pulse * 5f
        emblemPaint.color = Color.argb((65 + pulse * 85).toInt(), 255, 212, 92)
        emblemPaint.strokeWidth = 5f
        canvas.drawRoundRect(
            RectF(
                titlePlayRect.left - glowExpand,
                titlePlayRect.top - glowExpand,
                titlePlayRect.right + glowExpand,
                titlePlayRect.bottom + glowExpand
            ),
            22f, 22f, emblemPaint
        )
        gradBtnPaint.shader = playRedShader
        canvas.drawRoundRect(titlePlayRect, 18f, 18f, gradBtnPaint)
        canvas.drawRoundRect(titlePlayRect, 18f, 18f, brightGoldBorderPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.048f
        canvas.drawText("⚓  ZARPAR!", titlePlayRect.centerX(), titlePlayRect.centerY() + unit * 0.017f, textPaint)

        // Right: Captain's Manual / Controls
        gradBtnPaint.shader = navyBtnShader
        canvas.drawRoundRect(titleControlsRect, 16f, 16f, gradBtnPaint)
        canvas.drawRoundRect(titleControlsRect, 16f, 16f, borderPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.031f
        canvas.drawText("❓ CONTROLOS", titleControlsRect.centerX(), titleControlsRect.centerY() - unit * 0.002f, textPaint)
        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.021f
        canvas.drawText("MANUAL DO CAPITÃO", titleControlsRect.centerX(), titleControlsRect.centerY() + unit * 0.029f, subTextPaint)

        gradBtnPaint.shader = null

        // Subtle version badge bottom-right
        subTextPaint.textAlign = Paint.Align.RIGHT
        subTextPaint.textSize = unit * 0.022f
        canvas.drawText(versionLabel, w - 18f, h - 12f, subTextPaint)
    }

    /** Draws a stylized rotating golden ship's wheel / compass emblem behind the title. */
    private fun drawNauticalHelm(canvas: Canvas, cx: Float, cy: Float, radius: Float, angleDeg: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)

        emblemPaint.color = Color.argb(90, 232, 188, 84)
        emblemPaint.strokeWidth = 4.5f
        canvas.drawCircle(0f, 0f, radius * 0.72f, emblemPaint)
        canvas.drawCircle(0f, 0f, radius * 0.24f, emblemPaint)

        // 8 wheel spokes with wooden handle tips
        emblemPaint.strokeWidth = 4f
        for (i in 0 until 8) {
            val a = (2.0 * PI * i / 8.0).toFloat()
            val x1 = cos(a) * radius * 0.24f
            val y1 = sin(a) * radius * 0.24f
            val x2 = cos(a) * radius * 1.05f
            val y2 = sin(a) * radius * 1.05f
            canvas.drawLine(x1, y1, x2, y2, emblemPaint)
        }
        canvas.restore()
    }

    /** Compact in-game Quick Mute + Audio Settings pills beneath the top-left HUD bar. */
    private fun drawHudAudioButtons(canvas: Canvas, unit: Float) {
        val audible = audioState.isAudible()

        btnFillPaint.color = if (audible) Color.argb(175, 14, 34, 56) else Color.argb(195, 148, 36, 30)
        canvas.drawRoundRect(hudMuteRect, 11f, 11f, btnFillPaint)
        canvas.drawRoundRect(hudMuteRect, 11f, 11f, borderPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.032f
        canvas.drawText(
            if (audible) "🔊" else "🔇",
            hudMuteRect.centerX(),
            hudMuteRect.centerY() + unit * 0.011f,
            textPaint
        )

        btnFillPaint.color = Color.argb(175, 14, 34, 56)
        canvas.drawRoundRect(hudAudioRect, 11f, 11f, btnFillPaint)
        canvas.drawRoundRect(hudAudioRect, 11f, 11f, borderPaint)
        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.025f
        canvas.drawText(
            "⚙ VOLUME",
            hudAudioRect.centerX(),
            hudAudioRect.centerY() + unit * 0.009f,
            subTextPaint
        )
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
        val mapSize = unit * 0.24f
        val left = w - mapSize - 18f
        val top = 14f
        val rect = RectF(left, top, left + mapSize, top + mapSize)
        canvas.drawRoundRect(rect, 12f, 12f, panelPaint)
        canvas.drawRoundRect(rect, 12f, 12f, borderPaint)

        canvas.save()
        canvas.clipRect(left + 4f, top + 4f, rect.right - 4f, rect.bottom - 4f)

        val cx = rect.centerX()
        val cy = rect.centerY()
        val scale = (mapSize * 0.45f) / hud.arenaHalfSize.coerceAtLeast(1f)
        val radToDeg = (180.0 / Math.PI).toFloat()

        // 1. Sculpted coastlines, seawalls, wooden piers, navigable bridges & destructible barricades
        for (box in hud.minimapBoxes) {
            val mx = cx - box.x * scale
            val my = cy - box.z * scale
            val hw = (box.halfW * scale).coerceAtLeast(1.8f)
            val hl = (box.halfL * scale).coerceAtLeast(1.5f)
            blipPaint.color = when (box.kind) {
                0 -> when (hud.biome) {
                    Biome.STORM -> Color.rgb(84, 96, 114)
                    Biome.VOLCANIC -> Color.rgb(98, 66, 56)
                    else -> Color.rgb(128, 122, 108)
                }
                1 -> Color.rgb(168, 118, 68)
                2 -> if (hud.biome == Biome.ARCTIC) Color.rgb(162, 214, 240) else Color.rgb(138, 64, 46)
                3 -> Color.rgb(214, 198, 152)
                else -> Color.rgb(235, 130, 40)
            }
            canvas.save()
            canvas.translate(mx, my)
            canvas.rotate(-box.yaw * radToDeg)
            canvas.drawRect(-hw, -hl, hw, hl, blipPaint)
            canvas.restore()
        }

        // 2. Islands, whirlpools, powder kegs, ships, towers, monsters & pickups
        val islandColor = when (hud.biome) {
            Biome.TROPICAL -> Color.rgb(108, 166, 86)
            Biome.STORM -> Color.rgb(78, 92, 110)
            Biome.VOLCANIC -> Color.rgb(122, 68, 52)
            Biome.ARCTIC -> Color.rgb(176, 224, 245)
        }
        for (b in hud.blips) {
            val mx = cx - b.x * scale
            val my = cy - b.z * scale
            when (b.kind) {
                0 -> {
                    blipPaint.color = islandColor
                    val r = (b.radius * scale).coerceIn(3.5f, 12f)
                    canvas.drawCircle(mx, my, r, blipPaint)
                }
                7 -> {
                    val r = (b.radius * scale).coerceIn(4f, 10f)
                    blipPaint.style = Paint.Style.STROKE
                    blipPaint.strokeWidth = 2f
                    blipPaint.color = Color.rgb(92, 212, 248)
                    canvas.drawCircle(mx, my, r, blipPaint)
                    blipPaint.style = Paint.Style.FILL
                }
                6 -> {
                    blipPaint.color = Color.rgb(245, 92, 42)
                    canvas.drawCircle(mx, my, 2.3f, blipPaint)
                }
                1 -> { blipPaint.color = Color.rgb(235, 72, 62); canvas.drawCircle(mx, my, 3.8f, blipPaint) }
                2 -> { blipPaint.color = Color.rgb(245, 166, 35); canvas.drawRect(mx - 3.6f, my - 3.6f, mx + 3.6f, my + 3.6f, blipPaint) }
                3 -> { blipPaint.color = Color.rgb(198, 76, 232); canvas.drawCircle(mx, my, 4.8f, blipPaint) }
                4 -> { blipPaint.color = Color.rgb(72, 224, 152); canvas.drawCircle(mx, my, 2.6f, blipPaint) }
                5 -> {
                    blipPaint.color = Color.rgb(255, 215, 42)
                    canvas.save()
                    canvas.translate(mx, my)
                    canvas.rotate(45f)
                    canvas.drawRect(-3.4f, -3.4f, 3.4f, 3.4f, blipPaint)
                    canvas.restore()
                }
            }
        }

        // 3. Directional Player Ship indicator
        val px = cx - hud.playerX * scale
        val py = cy - hud.playerZ * scale
        canvas.save()
        canvas.translate(px, py)
        canvas.rotate(-hud.playerYaw * radToDeg)
        val shipPath = Path().apply {
            moveTo(0f, -6.5f)
            lineTo(4.6f, 4.5f)
            lineTo(0f, 2.2f)
            lineTo(-4.6f, 4.5f)
            close()
        }
        blipPaint.color = Color.WHITE
        canvas.drawPath(shipPath, blipPaint)
        canvas.restore()

        canvas.restore()

        // Subtle version badge directly below the minimap during gameplay
        subTextPaint.textAlign = Paint.Align.RIGHT
        subTextPaint.textSize = unit * 0.022f
        canvas.drawText(versionLabel, rect.right, rect.bottom + unit * 0.026f, subTextPaint)
    }

    private fun drawEndScreen(
        canvas: Canvas,
        w: Float,
        h: Float,
        unit: Float,
        title: String,
        subtitle: String,
        lines: List<String>,
        primaryText: String
    ) {
        val bgRect = RectF(w * 0.14f, h * 0.14f, w * 0.86f, h * 0.86f)
        canvas.drawRoundRect(bgRect, 24f, 24f, panelPaint)
        canvas.drawRoundRect(bgRect, 24f, 24f, brightGoldBorderPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.082f
        canvas.drawText(title, w * 0.5f, h * 0.30f, textPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.036f
        canvas.drawText(subtitle, w * 0.5f, h * 0.38f, subTextPaint)

        textPaint.textSize = unit * 0.030f
        var ly = h * 0.48f
        for (line in lines) {
            canvas.drawText(line, w * 0.5f, ly, textPaint)
            ly += unit * 0.055f
        }

        btnFillPaint.color = Color.rgb(196, 52, 34)
        canvas.drawRoundRect(endRetryRect, 16f, 16f, btnFillPaint)
        canvas.drawRoundRect(endRetryRect, 16f, 16f, brightGoldBorderPaint)
        textPaint.textSize = unit * 0.036f
        canvas.drawText(primaryText, endRetryRect.centerX(), endRetryRect.centerY() + unit * 0.013f, textPaint)

        btnFillPaint.color = Color.rgb(24, 52, 82)
        canvas.drawRoundRect(endMenuRect, 16f, 16f, btnFillPaint)
        canvas.drawRoundRect(endMenuRect, 16f, 16f, borderPaint)
        canvas.drawText("MENU INICIAL", endMenuRect.centerX(), endMenuRect.centerY() + unit * 0.013f, textPaint)
    }
}
