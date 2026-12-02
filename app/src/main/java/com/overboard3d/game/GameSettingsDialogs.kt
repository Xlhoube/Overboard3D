package com.overboard3d.game

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.overboard3d.engine.AudioController
import com.overboard3d.engine.AudioState
import com.overboard3d.updater.GameDialog
import kotlin.math.roundToInt

/**
 * Naval-styled in-game dialogs for Audio/Volume Settings and Captain's Controls Guide.
 */
object GameSettingsDialogs {

    private val GOLD = Color.rgb(218, 174, 72)
    private val GOLD_TEXT = Color.rgb(245, 210, 110)
    private val GREEN_ON = Color.rgb(34, 134, 78)
    private val RED_OFF = Color.rgb(168, 42, 34)
    private val TRACK_BG = Color.rgb(34, 54, 78)

    fun showAudioDialog(
        activity: Activity,
        audioController: AudioController,
        onStateChanged: (AudioState) -> Unit,
        onDismiss: () -> Unit
    ) {
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(GameDialog.dp(activity, 4f), GameDialog.dp(activity, 4f), GameDialog.dp(activity, 4f), 0)
        }

        val muteBtn = TextView(activity).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(
                GameDialog.dp(activity, 12f),
                GameDialog.dp(activity, 11f),
                GameDialog.dp(activity, 12f),
                GameDialog.dp(activity, 11f)
            )
            isClickable = true
            isFocusable = true
        }

        val musicLabel = makeSliderLabel(activity)
        val musicSeek = makeGoldSeekBar(activity)
        val sfxLabel = makeSliderLabel(activity)
        val sfxSeek = makeGoldSeekBar(activity)

        fun refreshUi(s: AudioState) {
            if (s.masterMuted) {
                muteBtn.text = "🔇  SOM SILENCIADO  (TOCA PARA ATIVAR)"
                muteBtn.background = GameDialog.box(activity, RED_OFF, 12f, 2f, GOLD)
            } else {
                muteBtn.text = "🔊  SOM ATIVO  (TOCA PARA SILENCIAR)"
                muteBtn.background = GameDialog.box(activity, GREEN_ON, 12f, 2f, GOLD)
            }
            val mPct = (s.musicVolume * 100f).roundToInt()
            val sPct = (s.sfxVolume * 100f).roundToInt()
            musicLabel.text = "🎵  MÚSICA AMBIENTE:  $mPct%"
            sfxLabel.text = "💥  EFEITOS SONOROS:  $sPct%"
            if (musicSeek.progress != mPct) musicSeek.progress = mPct
            if (sfxSeek.progress != sPct) sfxSeek.progress = sPct
            musicSeek.alpha = if (s.masterMuted) 0.45f else 1f
            sfxSeek.alpha = if (s.masterMuted) 0.45f else 1f
        }

        muteBtn.setOnClickListener {
            val next = audioController.toggleMute()
            refreshUi(next)
            onStateChanged(next)
        }

        musicSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                audioController.setMusicVolume(progress / 100f)
                refreshUi(audioController.state)
                onStateChanged(audioController.state)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        sfxSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                audioController.setSfxVolume(progress / 100f)
                refreshUi(audioController.state)
                onStateChanged(audioController.state)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                audioController.previewSfx()
            }
        })

        refreshUi(audioController.state)

        content.addView(muteBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = GameDialog.dp(activity, 14f) })

        content.addView(musicLabel)
        content.addView(musicSeek, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = GameDialog.dp(activity, 4f)
            bottomMargin = GameDialog.dp(activity, 14f)
        })

        content.addView(sfxLabel)
        content.addView(sfxSeek, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = GameDialog.dp(activity, 4f)
            bottomMargin = GameDialog.dp(activity, 4f)
        })

        val dialog = GameDialog.build(
            activity = activity,
            title = "🔊  CONTROLO DE ÁUDIO",
            content = content,
            negative = GameDialog.Action("TESTAR SOM") {
                audioController.previewSfx()
            },
            positive = GameDialog.Action("FECHAR"),
            cancelable = true
        )
        dialog.setOnDismissListener { onDismiss() }
        GameDialog.show(activity, dialog)
    }

    fun showControlsDialog(activity: Activity, onDismiss: () -> Unit) {
        val text = """
            🧭 NAVEGAÇÃO
            • Joystick esquerdo: dirige o teu navio pirata por portos, canais, pontes e fiordes.
            • Passa por baixo das pontes e arcos de pedra, rocha, ferro ou gelo!

            💣 ARSENAL NAVAL
            • ◀ BOMB / ESTIB ▶: rajadas de 3 canhões laterais (Bombordo e Estibordo).
            • ARMA: dispara Lança-Chamas, larga Minas Aquáticas ou lança Relâmpago em Cadeia.
            • TROCAR: alterna entre as 3 armas especiais.

            🔥 CENÁRIOS INTERATIVOS
            • Barris de Pólvora: rebentam em cadeia e destroem inimigos e barricadas próximas!
            • Barricadas de Madeira: explode-as para abrir atalhos e enseadas com tesouros.
            • Redemoinhos: evitam que fiques preso no vórtice — ou atrai brulotes para lá!
        """.trimIndent()

        val dialog = GameDialog.build(
            activity = activity,
            title = "⚓  MANUAL DO CAPITÃO",
            content = GameDialog.messageView(activity, text),
            positive = GameDialog.Action("ENTENDIDO!"),
            cancelable = true
        )
        dialog.setOnDismissListener { onDismiss() }
        GameDialog.show(activity, dialog)
    }

    private fun makeSliderLabel(activity: Activity): TextView = TextView(activity).apply {
        setTextColor(GOLD_TEXT)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private fun makeGoldSeekBar(activity: Activity): SeekBar = SeekBar(activity).apply {
        max = 100
        progressTintList = ColorStateList.valueOf(GOLD)
        thumbTintList = ColorStateList.valueOf(GOLD_TEXT)
        progressBackgroundTintList = ColorStateList.valueOf(TRACK_BG)
    }
}
