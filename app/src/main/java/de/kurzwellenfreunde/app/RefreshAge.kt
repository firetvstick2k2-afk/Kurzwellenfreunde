package de.kurzwellenfreunde.app

import java.time.Instant

/** A future timestamp (clock rollback) or a missing timestamp is not fresh. */
internal object RefreshAge {
    fun isFresh(last: Instant?, now: Instant, maxAgeSeconds: Long): Boolean =
        last != null && maxAgeSeconds > 0 && !last.isAfter(now) &&
            last.isAfter(now.minusSeconds(maxAgeSeconds))
}
