package org.schabi.newpipe.player.vot

import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.SwitchCompat
import java.util.Locale
import org.schabi.newpipe.R
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.ui.MainPlayerUi
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.vot.VotAccountStore
import org.schabi.newpipe.vot.VotCatalog
import org.schabi.newpipe.vot.VotOptions
import org.schabi.newpipe.vot.VotPreferences
import org.schabi.newpipe.vot.VotStage
import org.schabi.newpipe.vot.VotUiState

object VotSettingsDialog {
    @JvmStatic
    fun show(player: Player) {
        val activity = player.UIs().get(MainPlayerUi::class.java).flatMap { it.parentActivity }.orElse(null)
        val base = activity ?: player.context
        val context = ContextThemeWrapper(base, ThemeHelper.getSettingsThemeStyle(base))
        val preferences = VotPreferences(context)
        val saved = preferences.read()
        val catalog = VotCatalog(context)
        val account = VotAccountStore(context)
        val ui = VotSettingsLayout(context)
        fun status(state: VotUiState) = if (state.stage == VotStage.IDLE) context.getString(R.string.vot_settings_intro) else VotStatusFormatter.describe(context, state)
        ui.status.text = status(player.translationState)
        fun diagnostics(state: VotUiState) {
            ui.diagnostics.text = VotRequestFormatter.describe(context, state.requestInfo)
            ui.diagnostics.visibility = if (state.requestInfo == null) View.GONE else View.VISIBLE
        }
        diagnostics(player.translationState)
        ui.stop.isEnabled = player.translationState.active
        fun labelsAdapter(labels: List<String>, selectedLabels: List<String> = labels) = object : ArrayAdapter<String>(context, R.layout.vot_spinner_item, labels) {
            init {
                setDropDownViewResource(R.layout.vot_spinner_item)
            }
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View = super.getView(position, convertView, parent).apply {
                (this as TextView).text = selectedLabels[position]
            }
        }
        fun languageSpinner(codes: List<String>, current: String, id: Int) = ui.spinner().apply {
            this.id = id
            val labels = codes.map {
                if (it == "auto") {
                    context.getString(R.string.vot_language_auto)
                } else {
                    "${Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault())} (${it.uppercase(Locale.ROOT)})"
                }
            }
            adapter = labelsAdapter(labels, codes.mapIndexed { index, code -> if (code == "auto") context.getString(R.string.vot_language_auto_short) else labels[index] })
            setSelection(codes.indexOf(current).coerceAtLeast(0))
        }
        val languages = ui.card(R.string.vot_group_languages, R.drawable.ic_language)
        val source = languageSpinner(catalog.sourceLanguages, saved.sourceLanguage, R.id.vot_settings_source)
        val target = languageSpinner(catalog.targetLanguages, saved.targetLanguage, R.id.vot_settings_target)
        ui.row(languages, R.string.vot_source_language, source)
        ui.divider(languages)
        ui.row(languages, R.string.vot_target_language, target)

        val voices = ui.card(R.string.vot_group_voice, R.drawable.ic_mic)
        val voice = ui.spinner().apply {
            id = R.id.vot_settings_voice
            adapter = labelsAdapter(listOf(context.getString(R.string.vot_voice_standard), context.getString(R.string.vot_voice_lively)))
            setSelection(if (saved.lively) 1 else 0)
        }
        ui.row(voices, R.string.vot_voice_mode, voice)
        ui.divider(voices)
        val accountStatus = ui.value(R.string.vot_not_logged_in)
        ui.row(voices, R.string.vot_account_label, accountStatus)
        ui.divider(voices)
        ui.note(voices, R.string.vot_lively_requires_login)
        val accountButton = ui.button(R.string.vot_login).apply { id = R.id.vot_settings_account }
        voices.addView(accountButton, LinearLayout.LayoutParams(-1, -2))

        val volume = ui.card(R.string.vot_group_volume, R.drawable.ic_volume_up)
        val original = ui.volume(volume, R.string.vot_original_audio_label, R.string.vot_original_volume, saved.originalPercent, R.id.vot_settings_original_volume)
        ui.divider(volume)
        val translated = ui.volume(volume, R.string.vot_translated_audio_label, R.string.vot_translation_volume, saved.translationPercent, R.id.vot_settings_translation_volume)

        val advanced = ui.card(R.string.vot_group_advanced, R.drawable.ic_settings)
        val bypass = AppCompatCheckBox(context).apply {
            id = R.id.vot_settings_bypass
            minimumHeight = (48 * resources.displayMetrics.density).toInt()
            minimumWidth = minimumHeight
        }
        val proxy = SwitchCompat(context).apply {
            id = R.id.vot_settings_proxy
            minimumHeight = (48 * resources.displayMetrics.density).toInt()
            minimumWidth = minimumHeight
            isChecked = saved.useProxy
        }
        ui.row(advanced, R.string.vot_bypass_cache, bypass, compact = true)
        ui.divider(advanced)
        ui.row(advanced, R.string.vot_proxy, proxy, compact = true, hint = R.string.vot_proxy_hint)
        fun options() = VotOptions(
            catalog.sourceLanguages[source.selectedItemPosition],
            catalog.targetLanguages[target.selectedItemPosition],
            voice.selectedItemPosition == 1,
            original.progress,
            translated.progress,
            bypass.isChecked,
            useProxy = proxy.isChecked
        )
        fun overlay(dialog: AlertDialog) {
            if (activity == null) {
                dialog.window?.setType(
                    if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
                )
            }
        }
        val dialog = AlertDialog.Builder(context).setView(ui.root).create()
        overlay(dialog)
        var proxyWarning: AlertDialog? = null
        proxy.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                proxyWarning = AlertDialog.Builder(context)
                    .setTitle(R.string.vot_proxy_warning_title)
                    .setMessage(R.string.vot_proxy_warning)
                    .setPositiveButton(R.string.vot_proxy_confirm, null)
                    .setNegativeButton(R.string.cancel) { _, _ -> proxy.isChecked = false }
                    .setOnCancelListener { proxy.isChecked = false }
                    .create().also {
                        overlay(it)
                        it.show()
                    }
            }
        }
        val handler = Handler(Looper.getMainLooper())
        var lastState = player.translationState
        var lastAccount: Boolean? = null
        val refresh = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                val state = player.translationState
                if (state != lastState) {
                    ui.status.text = status(state)
                    diagnostics(state)
                    lastState = state
                }
                val loggedIn = account.token() != null
                if (lastAccount != loggedIn) {
                    accountStatus.setText(if (loggedIn) R.string.vot_logged_in else R.string.vot_not_logged_in)
                    accountButton.setText(if (loggedIn) R.string.vot_logout else R.string.vot_login)
                    lastAccount = loggedIn
                }
                ui.stop.isEnabled = state.active
                handler.postDelayed(this, 500)
            }
        }
        dialog.setOnDismissListener {
            handler.removeCallbacks(refresh)
            proxyWarning?.dismiss()
        }
        accountButton.setOnClickListener {
            preferences.save(options())
            if (account.token() != null) {
                player.stopTranslation()
                account.clear()
                voice.setSelection(0)
                preferences.save(options())
                handler.post(refresh)
            } else {
                dialog.dismiss()
                context.startActivity(
                    Intent(context, VotYandexLoginActivity::class.java).apply {
                        if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
        ui.start.setOnClickListener {
            val selected = options()
            if (selected.lively && (account.token() == null || selected.targetLanguage != "ru")) {
                Toast.makeText(context, R.string.vot_lively_requires_login, Toast.LENGTH_LONG).show()
            } else {
                player.startTranslation(selected)
                dialog.dismiss()
            }
        }
        ui.stop.setOnClickListener {
            player.stopTranslation()
            dialog.dismiss()
        }
        ui.close.setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener {
            val metrics = context.resources.displayMetrics
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout(minOf((560 * metrics.density).toInt(), metrics.widthPixels - (24 * metrics.density).toInt()), (metrics.heightPixels * 0.9).toInt())
            }
            handler.post(refresh)
        }
        dialog.show()
    }
}
