package com.overboard3d.updater

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * Diálogos estilizados com o tema HUD do jogo:
 * Painel azul-marinho profundo, rebordo dourado, tipografia monoespaçada
 * e botões temáticos tácteis.
 */
object GameDialog {
    private val PANEL = Color.argb(245, 10, 22, 38)
    private val GOLD = Color.rgb(218, 174, 72)
    private val GOLD_TEXT = Color.rgb(245, 210, 110)
    private val RED = Color.rgb(196, 52, 34)
    private val BLUE = Color.rgb(26, 56, 86)

    class Action(val label: String, val onClick: () -> Unit = {})

    fun dp(activity: Activity, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, activity.resources.displayMetrics).toInt()

    fun box(activity: Activity, fill: Int, radiusDp: Float, strokeDp: Float, stroke: Int) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(activity, radiusDp).toFloat()
            setStroke(dp(activity, strokeDp), stroke)
        }

    fun messageView(activity: Activity, text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setLineSpacing(0f, 1.15f)
    }

    private fun button(activity: Activity, action: Action, fill: Int): TextView = TextView(activity).apply {
        text = action.label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = box(activity, fill, 14f, 2f, GOLD)
        setPadding(dp(activity, 12f), dp(activity, 12f), dp(activity, 12f), dp(activity, 12f))
        isClickable = true
        isFocusable = true
    }

    /** Constrói o diálogo com o tema naval do Overboard 3D. */
    fun build(
        activity: Activity,
        title: String,
        content: View,
        positive: Action? = null,
        negative: Action? = null,
        cancelable: Boolean = true
    ): AlertDialog {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = box(activity, PANEL, 20f, 3f, GOLD)
            setPadding(dp(activity, 20f), dp(activity, 16f), dp(activity, 20f), dp(activity, 16f))
        }

        root.addView(TextView(activity).apply {
            text = title
            setTextColor(GOLD_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
        })

        root.addView(View(activity).apply { setBackgroundColor(GOLD) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 2f)).apply {
                topMargin = dp(activity, 10f)
                bottomMargin = dp(activity, 12f)
            })

        val scroll = ScrollView(activity).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val dialog = AlertDialog.Builder(activity)
            .setView(root)
            .setCancelable(cancelable)
            .create()

        if (positive != null || negative != null) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            fun add(action: Action, fill: Int, first: Boolean) {
                val b = button(activity, action, fill)
                b.setOnClickListener {
                    dialog.dismiss()
                    action.onClick()
                }
                row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (!first) marginStart = dp(activity, 12f)
                })
            }
            var first = true
            if (negative != null) { add(negative, BLUE, first); first = false }
            if (positive != null) add(positive, RED, first)
            root.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(activity, 16f) })
        }
        return dialog
    }

    fun show(activity: Activity, dialog: AlertDialog) {
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            val w = activity.resources.displayMetrics.widthPixels
            setLayout((w * 0.62f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }
}
