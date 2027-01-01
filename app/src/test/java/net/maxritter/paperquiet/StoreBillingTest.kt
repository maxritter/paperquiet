package net.maxritter.paperquiet

import org.junit.Assert.*
import org.junit.Test

class StoreBillingTest {
    @Test
    fun noAccessForUnrelatedOrUnavailablePurchases() {
        assertNull(verifiedAccess(null, setOf("other"), setOf("other")))
        assertNull(verifiedAccess(null, null, null))
    }

    @Test
    fun confirmedRevocationDiffersFromConnectionLoss() {
        assertEquals(PLAY_SUB, verifiedAccess(PLAY_SUB, null, emptySet()))
        assertEquals(PLAY_LIFETIME, verifiedAccess(PLAY_LIFETIME, emptySet(), null))
        assertNull(verifiedAccess(PLAY_SUB, emptySet(), null))
        assertNull(verifiedAccess(PLAY_LIFETIME, null, emptySet()))
    }

    @Test
    fun lifetimeWinsAndSubscriptionSurvivesRefundOfLifetime() {
        assertEquals(PLAY_LIFETIME, verifiedAccess(null, setOf(PLAY_SUB), setOf(PLAY_LIFETIME)))
        assertEquals(PLAY_SUB, verifiedAccess(PLAY_LIFETIME, setOf(PLAY_SUB), emptySet()))
    }
}
