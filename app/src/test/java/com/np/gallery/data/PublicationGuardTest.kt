package com.np.gallery.data

import org.junit.Assert.*
import org.junit.Test

class PublicationGuardTest {
    @Test fun currentPublicRequestMayPublish() = assertTrue(PublicationGuard.permits(1, 1, 0, 0, false, false, true))
    @Test fun relockDuringComputationRejectsOldResult() = assertFalse(PublicationGuard.permits(1, 1, 0, 1, true, false, true))
    @Test fun newerRequestWins() = assertFalse(PublicationGuard.permits(1, 2, 0, 0, true, true, true))
    @Test fun cancellationAndModeChangeFailClosed() {
        assertFalse(PublicationGuard.permits(1, 1, 0, 0, true, true, false))
        assertFalse(PublicationGuard.permits(1, 1, 0, 0, true, false, true))
    }
}
