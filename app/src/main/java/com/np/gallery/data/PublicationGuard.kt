package com.np.gallery.data

/** Final publication check: evaluate inside the same lock used to revoke private projections. */
internal object PublicationGuard {
    fun permits(request: Long, currentRequest: Long, privacy: Long, currentPrivacy: Long,
                requestedHidden: Boolean, hiddenNow: Boolean, active: Boolean): Boolean =
        active && request == currentRequest && privacy == currentPrivacy && requestedHidden == hiddenNow
}
