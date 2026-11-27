package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VotTokenLifetimeTest {
    @Test
    fun finiteExpiryIsExactAndSdkSentinelDoesNotOverflow() {
        assertEquals(3601000L, VotTokenLifetime.expiresAt(1000, 3600))
        assertEquals(Long.MAX_VALUE, VotTokenLifetime.expiresAt(1000, Long.MAX_VALUE))
    }

    @Test
    fun invalidDurationsAndOverflowAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { VotTokenLifetime.expiresAt(1000, 0) }
        assertThrows(IllegalArgumentException::class.java) { VotTokenLifetime.expiresAt(1000, -1) }
        assertThrows(IllegalArgumentException::class.java) { VotTokenLifetime.expiresAt(-1, 3600) }
        assertThrows(IllegalArgumentException::class.java) { VotTokenLifetime.expiresAt(1000, Long.MAX_VALUE - 1) }
    }
}
