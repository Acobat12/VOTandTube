package org.schabi.newpipe.player.vot

import android.content.Context
import org.schabi.newpipe.R
import org.schabi.newpipe.vot.VotAudioRoute
import org.schabi.newpipe.vot.VotProxyRouting
import org.schabi.newpipe.vot.VotRequestEndpoint
import org.schabi.newpipe.vot.VotRequestInfo
import org.schabi.newpipe.vot.VotRequestPhase

internal object VotRequestFormatter {
    fun describe(context: Context, info: VotRequestInfo?): String {
        if (info == null) return ""
        val lines = mutableListOf<String>()
        if (info.fromMemory) {
            lines += context.getString(R.string.vot_request_memory)
        } else {
            val event = info.lastEvent
            lines += if (event == null) {
                context.getString(R.string.vot_request_pending, if (info.useProxy) VotProxyRouting.WORKER_HOST else VotProxyRouting.DIRECT_HOST)
            } else {
                val endpoint = context.getString(
                    when (event.endpoint) {
                        VotRequestEndpoint.SESSION -> R.string.vot_endpoint_session
                        VotRequestEndpoint.TRANSLATE -> R.string.vot_endpoint_translate
                        VotRequestEndpoint.UPLOAD -> R.string.vot_endpoint_upload
                    }
                )
                val response = when (event.phase) {
                    VotRequestPhase.STARTED -> context.getString(R.string.vot_request_sending)
                    VotRequestPhase.FAILED -> context.getString(R.string.vot_request_failed)
                    VotRequestPhase.RESPONSE -> "HTTP ${event.httpStatus}"
                }
                context.getString(R.string.vot_request_actual, event.host, info.count, endpoint, response)
            }
        }
        if (info.forceNew) lines += context.getString(R.string.vot_request_force_new)
        info.audioRoute?.let {
            lines += context.getString(
                when (it) {
                    VotAudioRoute.SERVER_URL -> R.string.vot_audio_server_url
                }
            )
        }
        return lines.joinToString("\n")
    }
}
