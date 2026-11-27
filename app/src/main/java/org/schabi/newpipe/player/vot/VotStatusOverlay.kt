package org.schabi.newpipe.player.vot

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import org.schabi.newpipe.R
import org.schabi.newpipe.vot.VotStage
import org.schabi.newpipe.vot.VotStatusNoticePolicy
import org.schabi.newpipe.vot.VotUiState

class VotStatusOverlay(
    private val context: Context,
    private val panel: View,
    private val text: TextView,
    private val progress: ProgressBar,
    private val anchor: View,
    private val toggle: ImageButton,
    private val anchorProgress: ProgressBar,
    private val settings: ImageButton,
    private val openSettings: Runnable
) : AutoCloseable {
    private val handler = Handler(Looper.getMainLooper())
    private val policy = VotStatusNoticePolicy()
    private var state = VotUiState()
    private var closed = false
    private val hide = Runnable { panel.visibility = View.GONE }

    init {
        toggle.setOnClickListener { reveal() }
        toggle.setOnLongClickListener {
            showSettings()
            true
        }
        settings.setOnClickListener { showSettings() }
    }

    fun update(next: VotUiState) {
        if (closed) return
        state = next
        val active = next.stage != VotStage.IDLE
        val color = when {
            next.stage == VotStage.ERROR -> Color.rgb(255, 156, 156)
            next.busy -> Color.rgb(255, 209, 122)
            else -> Color.rgb(156, 217, 174)
        }
        val description = VotStatusFormatter.describeNotice(context, next)
        text.text = description
        text.setTextColor(color)
        toggle.setColorFilter(color)
        toggle.contentDescription = context.getString(R.string.vot_show_information, description)
        progress.visibility = if (next.busy) View.VISIBLE else View.GONE
        anchorProgress.visibility = if (next.busy) View.VISIBLE else View.GONE
        anchor.visibility = if (active) View.VISIBLE else View.GONE
        if (active) anchor.bringToFront()
        val now = SystemClock.uptimeMillis()
        updateVisibility(policy.update(next, now), now)
    }

    fun reveal() {
        if (closed || state.stage == VotStage.IDLE) return
        val now = SystemClock.uptimeMillis()
        policy.reveal(now)
        updateVisibility(true, now)
    }

    private fun updateVisibility(visible: Boolean, now: Long) {
        handler.removeCallbacks(hide)
        panel.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            panel.bringToFront()
            anchor.bringToFront()
            handler.postDelayed(hide, policy.remainingMillis(now))
        }
    }

    private fun showSettings() {
        handler.removeCallbacks(hide)
        policy.dismiss()
        panel.visibility = View.GONE
        openSettings.run()
    }

    override fun close() {
        closed = true
        handler.removeCallbacks(hide)
        toggle.setOnClickListener(null)
        toggle.setOnLongClickListener(null)
        settings.setOnClickListener(null)
        panel.visibility = View.GONE
        anchor.visibility = View.GONE
        policy.reset()
    }
}
