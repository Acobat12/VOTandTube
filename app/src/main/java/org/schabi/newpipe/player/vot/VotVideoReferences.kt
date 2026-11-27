package org.schabi.newpipe.player.vot

import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.vot.VotVideoReference

object VotVideoReferences {
    fun from(serviceId: Int, url: String): VotVideoReference? = runCatching {
        when (serviceId) {
            ServiceList.YouTube.serviceId -> VotVideoReference.youtube(ServiceList.YouTube.streamLHFactory.getId(url))
            ServiceList.PeerTube.serviceId -> VotVideoReference.peerTube(url)
            ServiceList.MediaCCC.serviceId -> VotVideoReference.ccc(url)
            else -> null
        }
    }.getOrNull()
}
