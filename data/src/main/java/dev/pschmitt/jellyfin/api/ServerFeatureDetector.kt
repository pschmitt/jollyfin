package dev.pschmitt.jellyfin.api

import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.settings.domain.models.ServerFeatures
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber

/**
 * Finds out which [ServerFeatures] the current server has.
 *
 * Silo calls itself "Jellyfin Server" and reports a Jellyfin version. What gives it away is its own
 * API: asked for that at the address for Jellyfin apps, it answers with an error of its own that is
 * documented for just this purpose. No sign-in is needed.
 */
class ServerFeatureDetector(
    private val appPreferences: AppPreferences,
    private val baseUrl: () -> String?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val known = ConcurrentHashMap<String, ServerFeatures>()
    private val client =
        OkHttpClient.Builder().callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).build()

    /** Asks the server ahead of time, so that nothing has to wait for it later. */
    fun prepare() {
        val address = baseUrl() ?: return
        if (address !in known.keys) scope.launch { get() }
    }

    /** Asks the server once; if it can't be reached, what it said last time counts. */
    suspend fun get(): ServerFeatures =
        withContext(Dispatchers.IO) {
            val address = baseUrl() ?: return@withContext ServerFeatures.JELLYFIN
            known[address]?.let {
                return@withContext it
            }
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            val before = appPreferences.getServerFeatures(serverId)
            val features =
                when (ask(address)) {
                    // Try again next time.
                    Answer.NONE -> return@withContext before
                    Answer.UNCLEAR -> before
                    Answer.SILO -> ServerFeatures.SILO
                    Answer.OTHER -> ServerFeatures.JELLYFIN
                }
            // The user may have switched servers meanwhile.
            if (serverId != null && address == baseUrl()) {
                appPreferences.cacheIsSilo(serverId, features == ServerFeatures.SILO)
            }
            known[address] = features
            features
        }

    private enum class Answer {
        SILO,
        OTHER,
        /** From something in between, like a login page of the network or a proxy. */
        UNCLEAR,
        NONE,
    }

    private fun ask(address: String): Answer {
        val url =
            address.toHttpUrlOrNull()?.newBuilder()?.addPathSegments(SILO_API)?.build()
                ?: return Answer.UNCLEAR
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                when {
                    response.code >= 500 -> Answer.NONE
                    response.code != 404 -> Answer.UNCLEAR
                    response.isSiloProblem() -> Answer.SILO
                    else -> Answer.OTHER
                }
            }
        } catch (e: IOException) {
            Timber.d(e, "Could not ask the server what it is")
            Answer.NONE
        }
    }

    private fun Response.isSiloProblem(): Boolean {
        if (body.contentType()?.subtype != "problem+json") return false
        return try {
            val problem = Json.parseToJsonElement(peekBody(MAX_ANSWER_BYTES).string()).jsonObject
            problem["type"]?.jsonPrimitive?.content == SILO_PROBLEM
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 5L
        const val MAX_ANSWER_BYTES = 16 * 1024L
        const val SILO_API = "api/v2/system"
        const val SILO_PROBLEM =
            "https://siloserver.org/docs/api/v2/problems/jellyfin_compat_endpoint"
    }
}
