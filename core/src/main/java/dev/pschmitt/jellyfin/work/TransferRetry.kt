package dev.pschmitt.jellyfin.work

import java.io.IOException

/** The server answered, but not with the file. */
internal class HttpStatusException(val code: Int, url: String) :
    IOException("Unexpected response $code for $url")

/**
 * Decides whether and when [VideoDownloadService] tries a failed transfer again. One instance per
 * download: failures in a row count, and getting further than before starts over.
 */
internal class TransferRetry {
    private var failures = 0

    /** Milliseconds to wait before the next attempt, or null to give up. */
    fun delayAfter(error: IOException, madeProgress: Boolean): Long? {
        if (error is HttpStatusException && error.code in 400..499 && error.code !in RETRYABLE) {
            return null
        }
        if (madeProgress) failures = 0
        failures++
        return if (failures > MAX_FAILURES) null else FIRST_DELAY_MS shl (failures - 1)
    }

    companion object {
        const val MAX_FAILURES = 5
        const val FIRST_DELAY_MS = 5_000L

        // Request timeout and too many requests
        private val RETRYABLE = setOf(408, 429)
    }
}
