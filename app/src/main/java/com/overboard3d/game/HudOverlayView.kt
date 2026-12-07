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
 * Multi-touch Android overlay for Jojo Overboard:
 * - Scenic animated Title Screen over the live 3D harbor with 4-Sea live preview selector
 * - 1942 Rectangular Sea Corridor HUD: vertical radar minimap, docking progress, crew count,
 *   virtual thumbstick, broadside/weapon controls, and audio controls
 * - Turn-Based 3D Fortress Battle HUD: crew cards, tappable enemy targets, Attack/Special/Defend
 * - Post-Level Port Shipyard Screen: recruit crew (up to 5), train crew, and upgrade ship
 */
class HudOverlayView(
    context: Context,
    private val input: InputState,
    private val versionLabel: String = "v2.0.0",
    private val onStartLevel: (Int) -> Unit,
    private val onPreviewLevel: (Int) -> Unit = {},
    private val onSelectShip: (PlayerShipClass) -> Unit = {},
    private val onReturnToTitle: () -> Unit = {},
    private val onChooseSkill: (Int) -> Unit = {},
    private val onBattleAction: (TurnAction) -> Unit = {},
    private val onSelectBattleTarget: (Int) -> Unit = {},
    private val onBuyRecruit: (Int) -> Unit = {},
    private val onBuyCrewTraining: () -> Unit = {},
    private val onBuyShipUpgrade: (Int) -> Unit = {},
    private val onProceedFromPort: () -> Unit = {},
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

    @Volatile
    private var highestUnlockedLevel: Int = 1

    @Volatile
    private var selectedShipClass: PlayerShipClass = PlayerShipClass.CARAVELA

    fun updateUnlockedLevel(maxLevel: Int) {
        val clamped = maxLevel.coerceIn(1, LevelGenerator.TOTAL_LEVELS)
        highestUnlockedLevel = clamped
        selectedStartLevel = clamped
        postInvalidateOnAnimation()
    }

    fun updateSelectedShip(shipClass: PlayerShipClass) {
        selectedShipClass = shipClass
        postInvalidateOnAnimation()
    }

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
    private var titleShipPrevRect = RectF()
    private var titleShipCenterRect = RectF()
    private var titleShipNextRect = RectF()
    private val titleLevelCardRects = Array(4) { RectF() }

    // Turn-based Fortress Battle rects
    private var battleAttackRect = RectF()
    private var battleSpecialRect = RectF()
    private var battleDefendRect = RectF()
    private val battleEnemyRects = Array(4) { RectF() }

    // Port Recruit & Ship Upgrade rects
    private val portRecruitRects = Array(3) { RectF() }
    private var portTrainRect = RectF()
    private val portUpgradeRects = Array(4) { RectF() }
    private var portSailRect = RectF()

    private var endRetryRect = RectF()
    private var endMenuRect = RectF()
    private val skillCardRects = Array(3) { RectF() }

    private val activePortPointers = HashSet<Int>()
    private val activeStarPointers = HashSet<Int>()
    private val activeSpecialPointers = HashSet<Int>()

    // Reusable Paints
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(188, 10, 22, 38)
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
    private val crimsonBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 76, 62)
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

        // Title Screen Ship Selector Strip (between title header and campaign levels)
        val shipTop = hf * 0.365f
        val shipBot = hf * 0.490f
        val shipPanelW = wf * 0.56f
        val shipLeft = (wf - shipPanelW) * 0.5f
        val arrowW = wf * 0.075f
        titleShipPrevRect.set(shipLeft, shipTop, shipLeft + arrowW, shipBot)
        titleShipCenterRect.set(shipLeft + arrowW + 6f, shipTop, shipLeft + shipPanelW - arrowW - 6f, shipBot)
        titleShipNextRect.set(shipLeft + shipPanelW - arrowW, shipTop, shipLeft + shipPanelW, shipBot)

        // Title Screen 4-Sea live preview cards (lower-mid strip)
        val stripMargin = wf * 0.05f
        val cardGap = wf * 0.015f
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

        // Turn-based Fortress Battle HUD layout
        val bBtnW = wf * 0.25f
        val bBtnGap = wf * 0.024f
        val bTotalW = bBtnW * 3 + bBtnGap * 2
        val bStartX = (wf - bTotalW) * 0.5f
        val bTop = hf * 0.80f
        val bBot = hf * 0.955f
        battleAttackRect.set(bStartX, bTop, bStartX + bBtnW, bBot)
        battleSpecialRect.set(bStartX + bBtnW + bBtnGap, bTop, bStartX + bBtnW * 2 + bBtnGap, bBot)
        battleDefendRect.set(bStartX + (bBtnW + bBtnGap) * 2, bTop, bStartX + bTotalW, bBot)

        val eCardW = wf * 0.225f
        val eCardH = hf * 0.132f
        val eCardGap = hf * 0.016f
        val eStartY = hf * 0.185f
        for (i in 0 until 4) {
            val ey = eStartY + i * (eCardH + eCardGap)
            battleEnemyRects[i].set(wf - 18f - eCardW, ey, wf - 18f, ey + eCardH)
        }

        // Port Upgrade / Recruit layout
        val colMargin = wf * 0.045f
        val colGap = wf * 0.03f
        val colW = (wf - colMargin * 2f - colGap) * 0.5f
        val leftColX = colMargin
        val rightColX = colMargin + colW + colGap
        val listTop = hf * 0.205f
        val rowH = hf * 0.125f
        val rowGap = hf * 0.018f
        for (i in 0 until 3) {
            val ry = listTop + i * (rowH + rowGap)
            portRecruitRects[i].set(leftColX, ry, leftColX + colW, ry + rowH)
        }
        val trainY = listTop + 3 * (rowH + rowGap)
        portTrainRect.set(leftColX, trainY, leftColX + colW, trainY + rowH)

        for (i in 0 until 4) {
            val uy = listTop + i * (rowH + rowGap)
            portUpgradeRects[i].set(rightColX, uy, rightColX + colW, uy + rowH)
        }
        val sailW = wf * 0.36f
        portSailRect.set(centerX - sailW * 0.5f, hf * 0.825f, centerX + sailW * 0.5f, hf * 0.955f)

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

        if (hud.phase == GamePhase.FORTRESS_BATTLE) {
            clearActiveControls()
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                when {
                    titleQuickMuteRect.contains(x, y) -> {
                        onToggleQuickMute()
                        return true
                    }
                    battleAttackRect.contains(x, y) -> {
                        onBattleAction(TurnAction.ATTACK)
                        return true
                    }
                    battleSpecialRect.contains(x, y) -> {
                        onBattleAction(TurnAction.SPECIAL)
                        return true
                    }
                    battleDefendRect.contains(x, y) -> {
                        onBattleAction(TurnAction.DEFEND)
                        return true
                    }
                    else -> {
                        val enemyCount = hud.battle?.enemies?.size ?: 0
                        for (i in 0 until min(enemyCount, 4)) {
                            if (battleEnemyRects[i].contains(x, y)) {
                                onSelectBattleTarget(i)
                                return true
                            }
                        }
                    }
                }
            }
            return true
        }

        if (hud.phase == GamePhase.PORT_UPGRADE) {
            clearActiveControls()
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                when {
                    titleQuickMuteRect.contains(x, y) -> {
                        onToggleQuickMute()
                        return true
                    }
                    portSailRect.contains(x, y) -> {
                        onProceedFromPort()
                        return true
                    }
                    portTrainRect.contains(x, y) -> {
                        onBuyCrewTraining()
                        return true
                    }
                    else -> {
                        val recruitsCount = hud.port?.recruits?.size ?: 0
                        for (i in 0 until min(recruitsCount, 3)) {
                            if (portRecruitRects[i].contains(x, y)) {
                                onBuyRecruit(i)
                                return true
                            }
                        }
                        val upgCount = hud.port?.shipUpgrades?.size ?: 0
                        for (i in 0 until min(upgCount, 4)) {
                            if (portUpgradeRects[i].contains(x, y)) {
                                onBuyShipUpgrade(i)
                                return true
                            }
                        }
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
                    titleShipPrevRect.contains(x, y) -> {
                        val all = PlayerShipClass.entries
                        val prevIdx = (selectedShipClass.ordinal - 1 + all.size) % all.size
                        selectedShipClass = all[prevIdx]
                        onSelectShip(selectedShipClass)
                        invalidate()
                        return true
                    }
                    titleShipNextRect.contains(x, y) || titleShipCenterRect.contains(x, y) -> {
                        val all = PlayerShipClass.entries
                        val nextIdx = (selectedShipClass.ordinal + 1) % all.size
                        selectedShipClass = all[nextIdx]
                        onSelectShip(selectedShipClass)
                        invalidate()
                        return true
                    }
                    else -> {
                        for (i in 0 until 4) {
                            if (titleLevelCardRects[i].contains(x, y)) {
                                val levelNum = i + 1
                                if (levelNum <= highestUnlockedLevel) {
                                    selectedStartLevel = levelNum
                                    onPreviewLevel(selectedStartLevel)
                                    invalidate()
                                }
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

        when (hud.phase) {
            GamePhase.TITLE -> {
                drawTitleScreen(canvas, w, h, unit)
                return
            }
            GamePhase.FORTRESS_BATTLE -> {
                drawFortressBattleHud(canvas, w, h, unit)
                return
            }
            GamePhase.PORT_UPGRADE -> {
                drawPortUpgradeScreen(canvas, w, h, unit)
                return
            }
            GamePhase.GAME_OVER -> {
                drawEndScreen(
                    canvas, w, h, unit,
                    title = "NAUFRÁGIO!",
                    subtitle = "A EXPEDIÇÃO CAIU NO MAR",
                    lines = listOf(
                        "PONTUAÇÃO FINAL: ${hud.score}   •   OURO: ${hud.gold}",
                        "NÍVEL ALCANÇADO: ${hud.levelIndex} / ${hud.totalLevels} (${hud.levelName})"
                    ),
                    primaryText = "⚓ TENTAR DE NOVO"
                )
                return
            }
            GamePhase.VICTORY -> {
                drawEndScreen(
                    canvas, w, h, unit,
                    title = "REI DOS SETE MARES!",
                    subtitle = "TODAS AS FORTALEZAS CONQUISTADAS",
                    lines = listOf(
                        "PONTUAÇÃO TOTAL: ${hud.score}   •   OURO: ${hud.gold}",
                        "Jojo e a sua tripulação conquistaram todas as fortalezas!"
                    ),
                    primaryText = "⚓ NOVA CAMPANHA"
                )
                return
            }
            else -> Unit
        }

        // Top-left HUD panel: Hull bar, XP bar, Captain level, Crew count, Gold, Score
        val topH = unit * 0.175f
        val topW = w * 0.36f
        val topRect = RectF(18f, 14f, 18f + topW, 14f + topH)
        canvas.drawRoundRect(topRect, 14f, 14f, panelPaint)
        canvas.drawRoundRect(topRect, 14f, 14f, borderPaint)

        subTextPaint.textSize = unit * 0.028f
        subTextPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "NV ${hud.levelIndex}: ${hud.levelName}",
            topRect.left + 16f,
            topRect.top + unit * 0.040f,
            subTextPaint
        )

        val barLeft = topRect.left + 16f
        val barTop = topRect.top + unit * 0.054f
        val barRight = topRect.right - 16f
        val barBot = barTop + unit * 0.031f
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

        val xpTop = barBot + unit * 0.008f
        val xpBot = xpTop + unit * 0.014f
        val xpFrac = (hud.xp.toFloat() / hud.xpNext.coerceAtLeast(1)).coerceIn(0f, 1f)
        canvas.drawRoundRect(RectF(barLeft, xpTop, barRight, xpBot), 4f, 4f, hpBgPaint)
        hpFillPaint.color = Color.rgb(86, 156, 255)
        canvas.drawRoundRect(RectF(barLeft, xpTop, barLeft + (barRight - barLeft) * xpFrac, xpBot), 4f, 4f, hpFillPaint)

        textPaint.textSize = unit * 0.024f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "CAP.${hud.playerLevel}  👥${hud.crewCount}/${hud.crewMax}  🪙${hud.gold}  PTS ${hud.score}",
            topRect.left + 16f,
            topRect.bottom - unit * 0.016f,
            textPaint
        )

        // Compact In-Game Audio Controls right under the top-left panel
        drawHudAudioButtons(canvas, unit)

        // Top-right 1942 Vertical Rectangular Radar Minimap
        drawMinimap(canvas, w, unit)

        // Top-center Mission Objective + Docking Progress + Boss HP Bar
        if (hud.objectiveText.isNotEmpty()) {
            subTextPaint.textSize = unit * 0.023f
            subTextPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = unit * 0.028f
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
            canvas.drawText(hud.biomeName, ox, oy + unit * 0.031f, subTextPaint)
            canvas.drawText(hud.objectiveText, ox, oy + unit * 0.066f, textPaint)

            var nextTop = objRect.bottom + 8f
            if (hud.dockProgress > 0.01f) {
                val dw = w * 0.30f
                val dh = unit * 0.026f
                val dx = ox - dw * 0.5f
                canvas.drawRoundRect(RectF(dx, nextTop, dx + dw, nextTop + dh), 6f, 6f, hpBgPaint)
                hpFillPaint.color = Color.rgb(245, 202, 58)
                canvas.drawRoundRect(RectF(dx, nextTop, dx + dw * hud.dockProgress.coerceIn(0f, 1f), nextTop + dh), 6f, 6f, hpFillPaint)
                canvas.drawRoundRect(RectF(dx, nextTop, dx + dw, nextTop + dh), 6f, 6f, borderPaint)
                nextTop += dh + 8f
            }

            if (hud.bossMaxHp > 0f && hud.bossHp > 0f) {
                val bw = w * 0.36f
                val bh = unit * 0.032f
                val bx = ox - bw * 0.5f
                canvas.drawRoundRect(RectF(bx, nextTop, bx + bw, nextTop + bh), 6f, 6f, hpBgPaint)
                hpFillPaint.color = Color.rgb(220, 48, 48)
                val frac = (hud.bossHp / hud.bossMaxHp).coerceIn(0f, 1f)
                canvas.drawRoundRect(RectF(bx, nextTop, bx + bw * frac, nextTop + bh), 6f, 6f, hpFillPaint)
                canvas.drawRoundRect(RectF(bx, nextTop, bx + bw, nextTop + bh), 6f, 6f, borderPaint)
                textPaint.textSize = unit * 0.022f
                canvas.drawText(hud.bossName, ox, nextTop + bh * 0.78f, textPaint)
            }
        }

        // Center status banner
        if (hud.statusBannerTimer > 0f && hud.statusBanner.isNotEmpty()) {
            textPaint.textSize = unit * 0.036f
            textPaint.textAlign = Paint.Align.CENTER
            val bw = textPaint.measureText(hud.statusBanner) + 44f
            val bh = unit * 0.066f
            val bx = w * 0.5f
            val by = unit * 0.22f
            val bRect = RectF(bx - bw * 0.5f, by - bh * 0.5f, bx + bw * 0.5f, by + bh * 0.5f)
            canvas.drawRoundRect(bRect, 12f, 12f, panelPaint)
            canvas.drawRoundRect(bRect, 12f, 12f, borderPaint)
            canvas.drawText(hud.statusBanner, bx, by + unit * 0.012f, textPaint)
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
     * Scenic Title Screen showcasing Jojo Overboard over the live 3D 1942 sea corridor.
     */
    private fun drawTitleScreen(canvas: Canvas, w: Float, h: Float, unit: Float) {
        val t = hud.worldTime
        val audible = audioState.isAudible()

        vignettePaint.shader = topScrimShader
        canvas.drawRect(0f, 0f, w, h * 0.36f, vignettePaint)
        vignettePaint.shader = bottomScrimShader
        canvas.drawRect(0f, h * 0.50f, w, h, vignettePaint)
        vignettePaint.shader = null

        drawNauticalHelm(canvas, w * 0.5f, h * 0.19f, unit * 0.135f, t * 7f)

        val titleY = h * 0.245f
        val titleSize = min(unit * 0.115f, w * 0.088f)
        titleShadowPaint.textSize = titleSize
        titleStrokePaint.textSize = titleSize
        titleFillPaint.textSize = titleSize
        titleFillPaint.shader = titleGoldShader

        canvas.drawText("JOJO OVERBOARD", w * 0.5f + 5f, titleY + 7f, titleShadowPaint)
        canvas.drawText("JOJO OVERBOARD", w * 0.5f, titleY, titleStrokePaint)
        canvas.drawText("JOJO OVERBOARD", w * 0.5f, titleY, titleFillPaint)
        titleFillPaint.shader = null

        val divY = titleY + unit * 0.032f
        val halfDiv = w * 0.28f
        emblemPaint.color = Color.argb(210, 232, 188, 84)
        emblemPaint.strokeWidth = 2.5f
        canvas.drawLine(w * 0.5f - halfDiv, divY, w * 0.5f - unit * 0.26f, divY, emblemPaint)
        canvas.drawLine(w * 0.5f + unit * 0.26f, divY, w * 0.5f + halfDiv, divY, emblemPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.030f
        canvas.drawText("★  ARCADE NAVAL 1942 • ASSALTO À FORTALEZA  ★", w * 0.5f, divY + unit * 0.011f, subTextPaint)

        // Top-Right Quick Mute Toggle
        drawQuickMuteIcon(canvas, unit)

        // Playable Pirate Ship Selector Strip
        val shipIdx = selectedShipClass.ordinal + 1
        val shipCount = PlayerShipClass.entries.size
        btnFillPaint.color = Color.argb(210, 14, 34, 58)
        canvas.drawRoundRect(titleShipPrevRect, 14f, 14f, btnFillPaint)
        canvas.drawRoundRect(titleShipPrevRect, 14f, 14f, brightGoldBorderPaint)
        canvas.drawRoundRect(titleShipCenterRect, 14f, 14f, btnFillPaint)
        canvas.drawRoundRect(titleShipCenterRect, 14f, 14f, brightGoldBorderPaint)
        canvas.drawRoundRect(titleShipNextRect, 14f, 14f, btnFillPaint)
        canvas.drawRoundRect(titleShipNextRect, 14f, 14f, brightGoldBorderPaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.042f
        canvas.drawText("◀", titleShipPrevRect.centerX(), titleShipPrevRect.centerY() + unit * 0.015f, textPaint)
        canvas.drawText("▶", titleShipNextRect.centerX(), titleShipNextRect.centerY() + unit * 0.015f, textPaint)

        textPaint.textSize = unit * 0.032f
        canvas.drawText(
            "⛵ ${selectedShipClass.labelPt}  ($shipIdx/$shipCount)",
            titleShipCenterRect.centerX(),
            titleShipCenterRect.centerY() - unit * 0.006f,
            textPaint
        )
        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.021f
        canvas.drawText(
            selectedShipClass.statsPt,
            titleShipCenterRect.centerX(),
            titleShipCenterRect.centerY() + unit * 0.028f,
            subTextPaint
        )

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.025f
        canvas.drawText("CAMPANHA • PROGRESSO DE NÍVEIS ($highestUnlockedLevel/4 DESBLOQUEADOS)", w * 0.5f, h * 0.538f, subTextPaint)

        val stageMeta = listOf(
            Triple("NÍVEL 1", "FORTE DA BAÍA", Color.rgb(42, 186, 178)),
            Triple("NÍVEL 2", "BASTIÃO TEMPESTADE", Color.rgb(88, 136, 224)),
            Triple("NÍVEL 3", "CIDADELA MAGMA", Color.rgb(232, 102, 42)),
            Triple("NÍVEL 4", "FORTALEZA GLACIAL", Color.rgb(122, 210, 242))
        )

        for (i in 0 until 4) {
            val r = titleLevelCardRects[i]
            val levelNum = i + 1
            val unlocked = levelNum <= highestUnlockedLevel
            val completed = levelNum < highestUnlockedLevel
            val selected = unlocked && (selectedStartLevel == levelNum)
            val (lvlTitle, seaFortress, accent) = stageMeta[i]

            btnFillPaint.color = when {
                !unlocked -> Color.argb(120, 12, 16, 24)
                selected -> Color.argb(235, 18, 42, 70)
                else -> Color.argb(175, 12, 26, 44)
            }
            canvas.drawRoundRect(r, 14f, 14f, btnFillPaint)

            btnFillPaint.color = if (unlocked) accent else Color.rgb(72, 78, 88)
            canvas.drawRoundRect(RectF(r.left + 8f, r.top + 6f, r.right - 8f, r.top + 13f), 4f, 4f, btnFillPaint)
            canvas.drawRoundRect(r, 14f, 14f, if (selected) brightGoldBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = unit * 0.028f
            val prefix = when {
                !unlocked -> "🔒 "
                completed -> "✓ "
                else -> "★ "
            }
            canvas.drawText("$prefix$lvlTitle", r.centerX(), r.centerY() - unit * 0.004f, textPaint)

            subTextPaint.textAlign = Paint.Align.CENTER
            subTextPaint.textSize = unit * 0.021f
            canvas.drawText(if (unlocked) seaFortress else "BLOQUEADO", r.centerX(), r.centerY() + unit * 0.032f, subTextPaint)
        }

        // Bottom dock
        val pulse = 0.5f + 0.5f * sin(t * 3.8f)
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
        textPaint.textSize = unit * 0.044f
        canvas.drawText("⚓ JOGAR NÍVEL $selectedStartLevel", titlePlayRect.centerX(), titlePlayRect.centerY() + unit * 0.016f, textPaint)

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

        subTextPaint.textAlign = Paint.Align.RIGHT
        subTextPaint.textSize = unit * 0.022f
        canvas.drawText(versionLabel, w - 18f, h - 12f, subTextPaint)
    }

    /**
     * Turn-based 3D Fortress Battle overlay:
     * - Top header with Fortress Name, Turn #, Phase, and Combat Log
     * - Left side Crew Roster cards (HP bar, Energy pips, Guard & Active turn glow)
     * - Right side Tappable Enemy cards (HP bar, BOSS tag, Stunned indicator, Crimson target ring)
     * - Bottom 3 large action buttons: ATTACK, SPECIAL (2⚡), DEFEND
     */
    private fun drawFortressBattleHud(canvas: Canvas, w: Float, h: Float, unit: Float) {
        val b = hud.battle ?: return

        // Top header bar
        val hdrW = w * 0.72f
        val hdrRect = RectF(w * 0.5f - hdrW * 0.5f, 14f, w * 0.5f + hdrW * 0.5f, 14f + unit * 0.132f)
        canvas.drawRoundRect(hdrRect, 14f, 14f, panelPaint)
        canvas.drawRoundRect(hdrRect, 14f, 14f, brightGoldBorderPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.026f
        val phaseLabel = when (b.turnPhase) {
            BattleTurnPhase.PLAYER_INPUT -> "VEZ DA TRIPULAÇÃO"
            BattleTurnPhase.ANIMATING_PLAYER -> "A EXECUTAR AÇÃO..."
            BattleTurnPhase.ENEMY_TURN -> "TURNO DA GUARNIÇÃO INIMIGA!"
            BattleTurnPhase.VICTORY_DELAY -> "VITÓRIA NA FORTALEZA!"
            BattleTurnPhase.DEFEAT_DELAY -> "DERROTA..."
        }
        canvas.drawText(
            "⚔ ${b.fortressName}  •  TURNO ${b.turnNumber}  •  $phaseLabel",
            w * 0.5f,
            hdrRect.top + unit * 0.044f,
            subTextPaint
        )

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.030f
        canvas.drawText(b.combatLog, w * 0.5f, hdrRect.bottom - unit * 0.026f, textPaint)

        drawQuickMuteIcon(canvas, unit)

        // Left side: Crew Roster cards
        val cW = w * 0.225f
        val cH = h * 0.112f
        val cGap = h * 0.012f
        val cStartY = h * 0.185f
        for ((idx, c) in b.crew.withIndex()) {
            val cy = cStartY + idx * (cH + cGap)
            val r = RectF(18f, cy, 18f + cW, cy + cH)
            btnFillPaint.color = when {
                c.hp <= 0 -> Color.argb(140, 38, 16, 16)
                c.isActive -> Color.argb(230, 26, 56, 88)
                else -> Color.argb(185, 10, 22, 38)
            }
            canvas.drawRoundRect(r, 12f, 12f, btnFillPaint)
            canvas.drawRoundRect(r, 12f, 12f, if (c.isActive) brightGoldBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = unit * 0.025f
            val statusTag = if (c.hp <= 0) " [KO]" else if (c.guarding) " 🛡" else ""
            canvas.drawText("${c.name}$statusTag", r.left + 12f, r.top + unit * 0.034f, textPaint)

            // HP bar
            val bLeft = r.left + 12f
            val bRight = r.right - 12f
            val bTop = r.top + unit * 0.044f
            val bBot = bTop + unit * 0.019f
            canvas.drawRoundRect(RectF(bLeft, bTop, bRight, bBot), 4f, 4f, hpBgPaint)
            hpFillPaint.color = Color.rgb(46, 204, 113)
            val frac = (c.hp.toFloat() / c.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
            canvas.drawRoundRect(RectF(bLeft, bTop, bLeft + (bRight - bLeft) * frac, bBot), 4f, 4f, hpFillPaint)

            subTextPaint.textAlign = Paint.Align.LEFT
            subTextPaint.textSize = unit * 0.021f
            val bolts = "⚡".repeat(c.energy) + "·".repeat((c.maxEnergy - c.energy).coerceAtLeast(0))
            canvas.drawText("HP ${c.hp}/${c.maxHp}  $bolts", r.left + 12f, r.bottom - unit * 0.012f, subTextPaint)
        }

        // Right side: Tappable Enemy Target cards
        for ((idx, e) in b.enemies.withIndex().take(4)) {
            val r = battleEnemyRects[idx]
            val alive = e.hp > 0
            btnFillPaint.color = when {
                !alive -> Color.argb(120, 30, 14, 14)
                e.isSelected -> Color.argb(230, 74, 22, 26)
                else -> Color.argb(185, 10, 22, 38)
            }
            canvas.drawRoundRect(r, 12f, 12f, btnFillPaint)
            canvas.drawRoundRect(r, 12f, 12f, if (e.isSelected && alive) crimsonBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = unit * 0.024f
            val tag = if (!alive) " [KO]" else if (e.stunned) " 💫" else if (e.archetype.isBoss) " 👑" else ""
            canvas.drawText("${e.name}$tag", r.left + 12f, r.top + unit * 0.036f, textPaint)

            val bLeft = r.left + 12f
            val bRight = r.right - 12f
            val bTop = r.top + unit * 0.048f
            val bBot = bTop + unit * 0.020f
            canvas.drawRoundRect(RectF(bLeft, bTop, bRight, bBot), 4f, 4f, hpBgPaint)
            hpFillPaint.color = Color.rgb(231, 76, 60)
            val frac = (e.hp.toFloat() / e.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
            canvas.drawRoundRect(RectF(bLeft, bTop, bLeft + (bRight - bLeft) * frac, bBot), 4f, 4f, hpFillPaint)

            subTextPaint.textAlign = Paint.Align.LEFT
            subTextPaint.textSize = unit * 0.021f
            val targetHint = if (e.isSelected && alive) "ALVO SELECIONADO" else if (alive) "TOCA PARA MIRAR" else "DERROTADO"
            canvas.drawText("${e.hp}/${e.maxHp} • $targetHint", r.left + 12f, r.bottom - unit * 0.013f, subTextPaint)
        }

        // Bottom Turn Action Buttons (enabled on PLAYER_INPUT)
        val activeCrew = b.crew.getOrNull(b.activeCrewIndex)
        val canInput = (b.turnPhase == BattleTurnPhase.PLAYER_INPUT && activeCrew != null)
        val canSpecial = (canInput && (activeCrew?.energy ?: 0) >= 2)

        drawActionButton(
            canvas, battleAttackRect,
            "⚔ ATACAR",
            if (activeCrew != null) "ATQ ${activeCrew.atk} (+1⚡)" else "ATAQUE",
            pressed = false,
            baseColor = if (canInput) Color.argb(225, 186, 48, 36) else Color.argb(120, 42, 42, 48),
            unit = unit
        )
        drawActionButton(
            canvas, battleSpecialRect,
            "★ ${activeCrew?.role?.specialNamePt ?: "ESPECIAL"}",
            if (canSpecial) "CUSTA 2⚡ • PRONTO!" else "PRECISA DE 2⚡ (${activeCrew?.energy ?: 0}/2)",
            pressed = false,
            baseColor = if (canSpecial) Color.argb(230, 214, 114, 24) else Color.argb(120, 48, 44, 38),
            unit = unit
        )
        drawActionButton(
            canvas, battleDefendRect,
            "🛡 DEFENDER",
            "+1⚡ • CURA 12% • -50% DANO",
            pressed = false,
            baseColor = if (canInput) Color.argb(225, 28, 92, 148) else Color.argb(120, 38, 44, 52),
            unit = unit
        )
    }

    /**
     * Post-Level Port Shipyard screen: spend Gold to recruit crew (up to 5),
     * train the whole crew, and upgrade the ship before sailing to the next sea.
     */
    private fun drawPortUpgradeScreen(canvas: Canvas, w: Float, h: Float, unit: Float) {
        val port = hud.port ?: return

        // Dark backdrop tint over the docked 3D harbor view
        btnFillPaint.color = Color.argb(150, 6, 14, 26)
        canvas.drawRect(0f, 0f, w, h, btnFillPaint)

        // Header bar
        val hdrRect = RectF(w * 0.045f, 14f, w * 0.88f, 14f + unit * 0.135f)
        canvas.drawRoundRect(hdrRect, 14f, 14f, panelPaint)
        canvas.drawRoundRect(hdrRect, 14f, 14f, brightGoldBorderPaint)

        subTextPaint.textAlign = Paint.Align.LEFT
        subTextPaint.textSize = unit * 0.032f
        canvas.drawText(
            "⚓ PORTO SEGURO — NÍVEL ${port.completedLevel} CONQUISTADO!",
            hdrRect.left + 18f,
            hdrRect.top + unit * 0.048f,
            subTextPaint
        )
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = unit * 0.028f
        canvas.drawText(
            "🪙 OURO DISPONÍVEL: ${hud.gold}     •     👥 TRIPULAÇÃO: ${port.crewCount}/${port.crewMax}",
            hdrRect.left + 18f,
            hdrRect.bottom - unit * 0.024f,
            textPaint
        )

        drawQuickMuteIcon(canvas, unit)

        // Column headers
        subTextPaint.textAlign = Paint.Align.LEFT
        subTextPaint.textSize = unit * 0.027f
        canvas.drawText("RECRUTAR & TREINAR TRIPULAÇÃO", portRecruitRects[0].left, h * 0.19f, subTextPaint)
        canvas.drawText("MELHORAR O BARCO (ESTALEIRO)", portUpgradeRects[0].left, h * 0.19f, subTextPaint)

        // Left Column: 3 Recruit offers
        for ((idx, rec) in port.recruits.withIndex().take(3)) {
            val r = portRecruitRects[idx]
            val crewFull = port.crewCount >= port.crewMax
            val affordable = hud.gold >= rec.cost && !rec.purchased && !crewFull
            btnFillPaint.color = when {
                rec.purchased -> Color.argb(190, 24, 68, 42)
                affordable -> Color.argb(220, 18, 42, 70)
                else -> Color.argb(175, 16, 24, 36)
            }
            canvas.drawRoundRect(r, 12f, 12f, btnFillPaint)
            canvas.drawRoundRect(r, 12f, 12f, if (affordable) brightGoldBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = unit * 0.026f
            canvas.drawText("${rec.name} (${rec.role.labelPt})", r.left + 14f, r.top + unit * 0.036f, textPaint)

            subTextPaint.textAlign = Paint.Align.LEFT
            subTextPaint.textSize = unit * 0.021f
            canvas.drawText(
                "HP ${rec.maxHp} • ATQ ${rec.atk} • ★ ${rec.role.specialNamePt}",
                r.left + 14f, r.bottom - unit * 0.016f, subTextPaint
            )

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.textSize = unit * 0.025f
            val badge = when {
                rec.purchased -> "✓ RECRUTADO"
                crewFull -> "LOTAÇÃO CHEIA"
                else -> "🪙 ${rec.cost}"
            }
            canvas.drawText(badge, r.right - 14f, r.top + unit * 0.036f, textPaint)
        }

        // Left Column row 4: Crew Training
        run {
            val r = portTrainRect
            val affordable = hud.gold >= port.crewTrainCost
            btnFillPaint.color = if (affordable) Color.argb(220, 26, 62, 54) else Color.argb(175, 16, 24, 36)
            canvas.drawRoundRect(r, 12f, 12f, btnFillPaint)
            canvas.drawRoundRect(r, 12f, 12f, if (affordable) brightGoldBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = unit * 0.026f
            canvas.drawText("⚔ TREINAR TODA A TRIPULAÇÃO (Nv.${port.crewTrainCount + 1})", r.left + 14f, r.top + unit * 0.036f, textPaint)
            subTextPaint.textAlign = Paint.Align.LEFT
            subTextPaint.textSize = unit * 0.021f
            canvas.drawText("+15 HP, +4 ATQ, +1 DEF para todos os ${port.crewCount} piratas", r.left + 14f, r.bottom - unit * 0.016f, subTextPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.textSize = unit * 0.025f
            canvas.drawText("🪙 ${port.crewTrainCost}", r.right - 14f, r.top + unit * 0.036f, textPaint)
        }

        // Right Column: 4 Ship Upgrades
        for ((idx, upg) in port.shipUpgrades.withIndex().take(4)) {
            val r = portUpgradeRects[idx]
            val maxed = upg.currentRank >= upg.maxRank
            val affordable = hud.gold >= upg.cost && !upg.purchased && !maxed
            btnFillPaint.color = when {
                upg.purchased -> Color.argb(190, 24, 68, 42)
                affordable -> Color.argb(220, 18, 42, 70)
                else -> Color.argb(175, 16, 24, 36)
            }
            canvas.drawRoundRect(r, 12f, 12f, btnFillPaint)
            canvas.drawRoundRect(r, 12f, 12f, if (affordable) brightGoldBorderPaint else borderPaint)

            textPaint.textAlign = Paint.Align.LEFT
            textPaint.textSize = unit * 0.026f
            canvas.drawText("${upg.skill.labelPt} (${upg.currentRank}/${upg.maxRank})", r.left + 14f, r.top + unit * 0.036f, textPaint)

            subTextPaint.textAlign = Paint.Align.LEFT
            subTextPaint.textSize = unit * 0.021f
            canvas.drawText(upg.skill.descPt, r.left + 14f, r.bottom - unit * 0.016f, subTextPaint)

            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.textSize = unit * 0.025f
            val badge = when {
                upg.purchased -> "✓ EQUIPADO"
                maxed -> "MÁXIMO"
                else -> "🪙 ${upg.cost}"
            }
            canvas.drawText(badge, r.right - 14f, r.top + unit * 0.036f, textPaint)
        }

        // Bottom Continue Button
        btnFillPaint.color = Color.rgb(196, 52, 34)
        canvas.drawRoundRect(portSailRect, 18f, 18f, btnFillPaint)
        canvas.drawRoundRect(portSailRect, 18f, 18f, brightGoldBorderPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = unit * 0.036f
        canvas.drawText(
            "⚓ ZARPAR PARA O NÍVEL ${port.nextLevel} ▶",
            portSailRect.centerX(),
            portSailRect.centerY() + unit * 0.013f,
            textPaint
        )
    }

    private fun drawQuickMuteIcon(canvas: Canvas, unit: Float) {
        val audible = audioState.isAudible()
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
    }

    private fun drawNauticalHelm(canvas: Canvas, cx: Float, cy: Float, radius: Float, angleDeg: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)

        emblemPaint.color = Color.argb(90, 232, 188, 84)
        emblemPaint.strokeWidth = 4.5f
        canvas.drawCircle(0f, 0f, radius * 0.72f, emblemPaint)
        canvas.drawCircle(0f, 0f, radius * 0.24f, emblemPaint)

        emblemPaint.strokeWidth = 4f
        for (i in 0 until 8) {
            val a = (2.0 * PI * i / 8.0).toFloat()
            canvas.drawLine(
                cos(a) * radius * 0.24f, sin(a) * radius * 0.24f,
                cos(a) * radius * 1.05f, sin(a) * radius * 1.05f,
                emblemPaint
            )
        }
        canvas.restore()
    }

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
        textPaint.textSize = unit * 0.028f
        canvas.drawText(title, rect.centerX(), rect.centerY() - unit * 0.004f, textPaint)

        subTextPaint.textAlign = Paint.Align.CENTER
        subTextPaint.textSize = unit * 0.021f
        canvas.drawText(subtitle, rect.centerX(), rect.centerY() + unit * 0.030f, subTextPaint)
    }

    /**
     * Vertical 1942-style rectangular radar minimap showing corridor coastlines, bridges,
     * islands, barricades, ships, treasures, the golden Fortress at the top, and player heading.
     */
    private fun drawMinimap(canvas: Canvas, w: Float, unit: Float) {
        val mapW = unit * 0.155f
        val mapH = unit * 0.36f
        val left = w - mapW - 18f
        val top = 14f
        val rect = RectF(left, top, left + mapW, top + mapH)
        canvas.drawRoundRect(rect, 12f, 12f, panelPaint)
        canvas.drawRoundRect(rect, 12f, 12f, borderPaint)

        canvas.save()
        canvas.clipRect(left + 4f, top + 4f, rect.right - 4f, rect.bottom - 4f)

        val pad = 8f
        val innerW = (mapW - pad * 2f).coerceAtLeast(10f)
        val innerH = (mapH - pad * 2f).coerceAtLeast(10f)
        val scaleX = innerW / (hud.arenaHalfX * 2f).coerceAtLeast(1f)
        val zSpan = (hud.arenaMaxZ - hud.arenaMinZ).coerceAtLeast(1f)
        val scaleZ = innerH / zSpan
        val cx = rect.centerX()
        val radToDeg = (180.0 / Math.PI).toFloat()

        fun toMapX(wx: Float): Float = cx - wx * scaleX
        fun toMapY(wz: Float): Float = (rect.bottom - pad) - (wz - hud.arenaMinZ) * scaleZ

        // 1. Coastlines, piers, bridges & barricades
        for (box in hud.minimapBoxes) {
            val mx = toMapX(box.x)
            val my = toMapY(box.z)
            val hw = (box.halfW * scaleX).coerceAtLeast(1.6f)
            val hl = (box.halfL * scaleZ).coerceAtLeast(1.4f)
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

        // 2. EndFortress golden castle icon at the north end
        val fx = toMapX(hud.fortressX)
        val fy = toMapY(hud.fortressZ)
        blipPaint.color = if (hud.fortressUnlocked) Color.rgb(255, 208, 64) else Color.rgb(185, 92, 72)
        canvas.drawRect(fx - 12f, fy - 4.5f, fx + 12f, fy + 4.5f, blipPaint)

        // 2b. Active Section Barrier line across the corridor
        val barrierZ = hud.activeBarrierZ
        if (barrierZ != null) {
            val by = toMapY(barrierZ)
            blipPaint.color = Color.rgb(245, 58, 52)
            canvas.drawRect(rect.left + pad, by - 1.8f, rect.right - pad, by + 1.8f, blipPaint)
        }

        // 3. Islands, whirlpools, powder kegs, ships, towers, monsters & pickups
        val islandColor = when (hud.biome) {
            Biome.TROPICAL -> Color.rgb(108, 166, 86)
            Biome.STORM -> Color.rgb(78, 92, 110)
            Biome.VOLCANIC -> Color.rgb(122, 68, 52)
            Biome.ARCTIC -> Color.rgb(176, 224, 245)
        }
        for (b in hud.blips) {
            val mx = toMapX(b.x)
            val my = toMapY(b.z)
            when (b.kind) {
                0 -> {
                    blipPaint.color = islandColor
                    val r = (b.radius * scaleX).coerceIn(3.0f, 9.0f)
                    canvas.drawCircle(mx, my, r, blipPaint)
                }
                7 -> {
                    val r = (b.radius * scaleX).coerceIn(3.5f, 8.5f)
                    blipPaint.style = Paint.Style.STROKE
                    blipPaint.strokeWidth = 1.8f
                    blipPaint.color = Color.rgb(92, 212, 248)
                    canvas.drawCircle(mx, my, r, blipPaint)
                    blipPaint.style = Paint.Style.FILL
                }
                6 -> {
                    blipPaint.color = Color.rgb(245, 92, 42)
                    canvas.drawCircle(mx, my, 1.9f, blipPaint)
                }
                1 -> { blipPaint.color = Color.rgb(235, 72, 62); canvas.drawCircle(mx, my, 3.0f, blipPaint) }
                2 -> { blipPaint.color = Color.rgb(245, 166, 35); canvas.drawRect(mx - 2.6f, my - 2.6f, mx + 2.6f, my + 2.6f, blipPaint) }
                3 -> { blipPaint.color = Color.rgb(198, 76, 232); canvas.drawCircle(mx, my, 3.6f, blipPaint) }
                4 -> { blipPaint.color = Color.rgb(72, 224, 152); canvas.drawCircle(mx, my, 2.1f, blipPaint) }
                5 -> {
                    blipPaint.color = Color.rgb(255, 215, 42)
                    canvas.save()
                    canvas.translate(mx, my)
                    canvas.rotate(45f)
                    canvas.drawRect(-2.6f, -2.6f, 2.6f, 2.6f, blipPaint)
                    canvas.restore()
                }
            }
        }

        // 4. Directional Player Ship indicator
        val px = toMapX(hud.playerX)
        val py = toMapY(hud.playerZ)
        canvas.save()
        canvas.translate(px, py)
        canvas.rotate(-hud.playerYaw * radToDeg)
        val shipPath = Path().apply {
            moveTo(0f, -5.5f)
            lineTo(3.8f, 3.8f)
            lineTo(0f, 1.8f)
            lineTo(-3.8f, 3.8f)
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
