package org.schabi.newpipe.vot

object VotTokenLifetime {
    fun expiresAt(nowMillis: Long, expiresInSeconds: Long): Long {
        require(nowMillis >= 0 && expiresInSeconds > 0)
        // LoginSDK explicitly uses this sentinel when no expires_in was supplied.
        if (expiresInSeconds == Long.MAX_VALUE) return Long.MAX_VALUE
        require(expiresInSeconds <= (Long.MAX_VALUE - nowMillis) / 1000)
        return nowMillis + expiresInSeconds * 1000
    }
}
