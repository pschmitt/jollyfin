package dev.pschmitt.jellyfin.repository

import dev.pschmitt.jellyfin.api.pvr.PvrAddressException
import dev.pschmitt.jellyfin.api.pvr.PvrApiException
import dev.pschmitt.jellyfin.api.pvr.PvrSignInPageException
import dev.pschmitt.jellyfin.models.PvrFailure
import java.io.IOException
import java.io.InterruptedIOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Error mapping and command-polling constants shared by everything that talks to Sonarr, Radarr or
 * Seerr.
 */

/** A failure whose [message] can be shown as it is: plain words that name the service. */
class PvrException(message: String, val failure: PvrFailure, cause: Throwable) :
    IOException(message, cause)

/** Turns whatever a request to [serviceName] threw into something worth reading. */
fun mapPvrError(serviceName: String, e: Throwable): PvrException {
    val failure =
        when {
            e is PvrException -> return e
            e is PvrSignInPageException -> PvrFailure.SIGN_IN_PAGE
            e is PvrAddressException -> PvrFailure.BAD_ADDRESS
            e is PvrApiException && e.httpCode in PVR_GATEWAY_ERROR_CODES ->
                PvrFailure.PROXY_GAVE_UP
            e is PvrApiException && e.httpCode in setOf(401, 403) -> PvrFailure.KEY_REFUSED
            e is SerializationException -> PvrFailure.UNREADABLE
            // Covers the timeouts of single reads as well as of whole calls.
            e is InterruptedIOException -> PvrFailure.TOO_SLOW
            e is IOException && e !is PvrApiException -> PvrFailure.UNREACHABLE
            else -> PvrFailure.OTHER
        }
    val message =
        failure.message(listOf(serviceName))
            ?: when (e) {
                is PvrApiException ->
                    listOfNotNull(
                            "$serviceName answered with an error (HTTP ${e.httpCode}).",
                            e.explanation(),
                        )
                        .joinToString(" ")
                // Written by us, such as "Could not find this movie in Radarr".
                is IllegalArgumentException,
                is IllegalStateException -> e.message
                else -> null
            }
            ?: "Something went wrong with $serviceName. Try again in a moment."
    return PvrException(message, failure, e)
}

/** What the service itself says about the error, if it says so in words. */
private fun PvrApiException.explanation(): String? {
    val answer =
        try {
            Json.parseToJsonElement(body)
        } catch (_: SerializationException) {
            return null
        }
    val error = (answer as? JsonArray)?.firstOrNull() ?: answer
    return listOf("message", "errorMessage").firstNotNullOfOrNull { name ->
        ((error as? JsonObject)?.get(name) as? JsonPrimitive)
            ?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.take(MAX_EXPLANATION_LENGTH)
    }
}

private const val MAX_EXPLANATION_LENGTH = 200

internal val PVR_GATEWAY_ERROR_CODES = setOf(502, 503, 504)

// Sonarr/Radarr's terminal command states - anything else (queued/started) means the search is
// still in progress.
internal val PVR_TERMINAL_COMMAND_STATUSES =
    setOf("completed", "failed", "aborted", "cancelled", "orphaned")

internal const val PVR_COMMAND_POLL_INTERVAL_MS = 5_000L

// Well above any realistic search duration - a safety net against polling forever if the
// service's command never reaches a terminal state for some reason.
internal const val PVR_COMMAND_AWAIT_TIMEOUT_MS = 15 * 60 * 1000L
