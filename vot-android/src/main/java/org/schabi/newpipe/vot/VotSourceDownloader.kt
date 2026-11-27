package org.schabi.newpipe.vot

import java.io.File

data class VotDownloadedSource(val file: File, val url: String, val itag: Int)

fun interface VotSourceDownloader {
    suspend fun download(sources: List<VotAudioSource>, progress: (VotProgress) -> Unit): VotDownloadedSource
}
