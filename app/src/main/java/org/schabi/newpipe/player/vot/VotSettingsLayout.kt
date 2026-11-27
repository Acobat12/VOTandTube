package org.schabi.newpipe.player.vot

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper

internal class VotSettingsLayout(private val context: Context) {
    val accent = color(androidx.appcompat.R.attr.colorAccent)
    private val surface = color(R.attr.card_item_background_color)
    private val primaryTextColor = color(android.R.attr.textColorPrimary)
    private val secondary = color(android.R.attr.textColorSecondary)
    private val outline = ColorUtils.setAlphaComponent(primaryTextColor, 28)
    private val background = color(android.R.attr.colorBackground)
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(this@VotSettingsLayout.background, 24)
        setPadding(dp(16), dp(18), dp(16), dp(12))
    }
    val status = text(14, secondary).apply {
        id = R.id.vot_settings_status
        setPadding(dp(4), dp(6), dp(4), dp(14))
    }
    val diagnostics = text(12, secondary).apply {
        id = R.id.vot_settings_diagnostics
        setPadding(dp(4), 0, dp(4), dp(14))
        setTextIsSelectable(true)
    }
    private val cards = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scrollContent = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(cards)
    }
    val start = button(R.string.vot_start_translation, primary = true).apply { id = R.id.vot_settings_start }
    val stop = button(R.string.vot_stop_translation, destructive = true).apply { id = R.id.vot_settings_stop }
    val close = button(R.string.close).apply { id = R.id.vot_settings_close }

    init {
        root.addView(
            text(23).apply {
                setText(R.string.vot_settings)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(4), 0, dp(4), 0)
                ViewCompat.setAccessibilityHeading(this, true)
            }
        )
        cards.addView(status)
        cards.addView(diagnostics)
        root.addView(
            ScrollView(context).apply {
                isFillViewport = false
                clipToPadding = false
                addView(scrollContent)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        val configuration = context.resources.configuration
        val actionsParent = if (configuration.screenHeightDp < 400 || configuration.fontScale > 1.5f) scrollContent else root
        actionsParent.addView(start, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        actionsParent.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(stop, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
                addView(close, LinearLayout.LayoutParams(0, -2, 1f))
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        )
    }

    fun card(title: Int, icon: Int): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surface, 18, outline)
            elevation = dp(1).toFloat()
            clipToOutline = true
            setPadding(dp(14), dp(8), dp(14), dp(10))
        }
        card.addView(
            LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(44)
                addView(
                    ImageView(context).apply {
                        setImageResource(icon)
                        imageTintList = ColorStateList.valueOf(accent)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    LinearLayout.LayoutParams(dp(23), dp(23)).apply { marginEnd = dp(12) }
                )
                addView(
                    text(17).apply {
                        setText(title)
                        setTypeface(typeface, Typeface.BOLD)
                        ViewCompat.setAccessibilityHeading(this, true)
                    }
                )
            }
        )
        divider(card)
        cards.addView(
            card,
            LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(14)
                marginStart = dp(2)
                marginEnd = dp(2)
            }
        )
        return card
    }

    fun divider(parent: LinearLayout) {
        parent.addView(View(context).apply { setBackgroundColor(outline) }, LinearLayout.LayoutParams(-1, dp(1)))
    }

    fun row(parent: LinearLayout, title: Int, control: View, compact: Boolean = false, hint: Int? = null) {
        val label = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                text(14).apply {
                    setText(title)
                    labelFor = control.id
                }
            )
            if (hint != null) {
                addView(
                    text(12, secondary).apply {
                        setText(hint)
                        setPadding(0, dp(4), 0, 0)
                    }
                )
            }
        }
        control.contentDescription = context.getString(title)
        parent.addView(AdaptiveRow(context, label, control, compact), LinearLayout.LayoutParams(-1, -2))
    }

    fun note(parent: LinearLayout, message: Int): TextView = text(12, secondary).apply {
        setText(message)
        setPadding(0, dp(8), 0, dp(8))
        parent.addView(this)
    }

    fun value(message: Int): TextView = text(13, secondary).apply {
        id = View.generateViewId()
        setText(message)
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
    }

    fun volume(parent: LinearLayout, title: Int, fullLabel: Int, initial: Int, viewId: Int): SeekBar {
        val percent = text(14, accent).apply {
            gravity = Gravity.END
            setTypeface(typeface, Typeface.BOLD)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val name = text(14).apply {
            setText(title)
            labelFor = viewId
        }
        parent.addView(
            LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(12), 0, 0)
                addView(name, LinearLayout.LayoutParams(0, -2, 1f))
                addView(percent, LinearLayout.LayoutParams(-2, -2))
            }
        )
        return androidx.appcompat.widget.AppCompatSeekBar(context).apply {
            id = viewId
            max = 100
            progress = initial
            minimumHeight = dp(48)
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            fun update(value: Int) {
                percent.text = context.getString(R.string.vot_percent, value)
                contentDescription = context.getString(fullLabel, value)
            }
            update(initial)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    update(progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) { }
                override fun onStopTrackingTouch(seekBar: SeekBar) { }
            })
            parent.addView(this, LinearLayout.LayoutParams(-1, dp(48)))
        }
    }

    fun button(label: Int, primary: Boolean = false, destructive: Boolean = false): AppCompatButton {
        val ink = when {
            primary -> if (ColorUtils.calculateLuminance(accent) > 0.4) Color.BLACK else Color.WHITE
            destructive -> if (ColorUtils.calculateLuminance(surface) < 0.3) Color.rgb(246, 177, 177) else Color.rgb(160, 35, 35)
            else -> accent
        }
        val fill = if (primary) accent else ColorUtils.blendARGB(surface, ink, if (destructive) 0.07f else 0.03f)
        val disabledFill = ColorUtils.blendARGB(surface, primaryTextColor, 0.07f)
        val enabledState = intArrayOf(android.R.attr.state_enabled)
        val states = arrayOf(enabledState, intArrayOf())
        return AppCompatButton(context).apply {
            setText(label)
            textSize = 13f
            setSingleLine(false)
            maxLines = 3
            isAllCaps = true
            minHeight = dp(if (primary) 52 else 48)
            minimumHeight = minHeight
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(ColorStateList(states, intArrayOf(ink, ColorUtils.setAlphaComponent(primaryTextColor, 90))))
            background = RippleDrawable(
                ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 35)),
                GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(ColorStateList(states, intArrayOf(fill, disabledFill)))
                    if (!primary) setStroke(dp(1), ColorStateList(states, intArrayOf(ColorUtils.setAlphaComponent(ink, 70), outline)))
                },
                null
            )
            supportBackgroundTintList = null
        }
    }

    fun spinner(): Spinner = androidx.appcompat.widget.AppCompatSpinner(context).apply {
        minimumHeight = dp(48)
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        setPaddingRelative(0, 0, dp(24), 0)
        dropDownWidth = minOf(dp(320), context.resources.displayMetrics.widthPixels - dp(48))
    }

    private fun text(size: Int, color: Int = primaryTextColor) = TextView(context).apply {
        textSize = size.toFloat()
        setTextColor(color)
        setLineSpacing(0f, 1.08f)
    }

    private fun rounded(fill: Int, radius: Int, border: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), border)
    }

    private fun color(attribute: Int) = ThemeHelper.resolveColorFromAttr(context, attribute)
    private fun dp(value: Int) = (value * context.resources.displayMetrics.density + 0.5f).toInt()

    private class AdaptiveRow(context: Context, private val label: View, private val control: View, private val compact: Boolean) : LinearLayout(context) {
        private val density = resources.displayMetrics.density
        private var stacked: Boolean? = null

        init {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (56 * density).toInt()
            setPadding(0, (6 * density).toInt(), 0, (6 * density).toInt())
            addView(label)
            addView(control)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val stack = !compact && (MeasureSpec.getSize(widthMeasureSpec) / density < 240 || resources.configuration.fontScale > 1.25f)
            if (stacked != stack) {
                stacked = stack
                orientation = if (stack) VERTICAL else HORIZONTAL
                label.layoutParams = if (stack) LayoutParams(-1, -2) else LayoutParams(0, -2, if (compact) 1f else 0.4f)
                control.layoutParams = if (stack) {
                    LayoutParams(-1, -2)
                } else if (compact) {
                    LayoutParams(-2, -2)
                } else {
                    LayoutParams(0, -2, 0.6f)
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }
}
