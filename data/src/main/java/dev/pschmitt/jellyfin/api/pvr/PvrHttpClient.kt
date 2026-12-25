package dev.pschmitt.jellyfin.api.pvr

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber

/**
 * Shared holder for the [OkHttpClient] used to talk to a Sonarr/Radarr instance. The base client
 * (connection pool, timeouts, dispatcher) is built once and reused via [OkHttpClient.newBuilder] so
 * every [SonarrApi]/[RadarrApi] instance can be constructed cheaply per-call - only a fresh
 * `X-Api-Key` interceptor is attached per instance, since the key can change at runtime if the user
 * reconfigures the server in settings. Not `internal`: the local control API's debug-proxy endpoint
 * (`core/.../localcontrol/LocalControlRouter.kt`) reuses [create] directly rather than duplicating
 * this auth/logging setup for its own raw PVR calls.
 */
object PvrHttpClient {
    private const val API_KEY_HEADER = "X-Api-Key"

    private val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            // Sonarr/Radarr occasionally take a while to answer the queue/series endpoints
            // during their own busy periods (a scheduled disk scan, an import in progress) -
            // generous enough that a momentarily-slow-but-alive instance doesn't trip a timeout
            // and get mistaken for actually being down. QueueStatusRepositoryImpl also tolerates a
            // couple of consecutive failures before surfacing an error, so this isn't the only
            // layer of resilience.
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(LoggingInterceptor())
            .addNetworkInterceptor(StayOnHostInterceptor())
            .build()
    }

    fun create(apiKey: String, service: PvrService): OkHttpClient {
        return baseClient.newBuilder().addInterceptor(AuthInterceptor(apiKey, service)).build()
    }

    /**
     * Sends [request] and returns the body, which is JSON or empty. Anything a sign-in page in
     * front of [serviceName] may answer with ends in a [PvrSignInPageException].
     */
    internal fun execute(client: OkHttpClient, request: Request, serviceName: String): String =
        client.newCall(request).execute().use { response ->
            val body = response.body.string()
            val isWebPage =
                body.trimStart().startsWith("<") ||
                    (response.body.contentType()?.subtype?.contains("html") == true &&
                        !body.trimStart().startsWith("{") &&
                        !body.trimStart().startsWith("["))
            when {
                response.isRedirect ||
                    (isWebPage && (response.isSuccessful || response.code in SIGN_IN_CODES)) ->
                    throw PvrSignInPageException(
                        "$serviceName answered with HTTP ${response.code} and a web page"
                    )
                !response.isSuccessful ->
                    throw PvrApiException(
                        "$serviceName request to ${request.url} failed with HTTP ${response.code}",
                        httpCode = response.code,
                        body = body,
                    )
                else -> body
            }
        }

    /** [baseUrl] as typed into the settings. */
    internal fun parseBaseUrl(baseUrl: String): HttpUrl =
        baseUrl.toHttpUrlOrNull() ?: throw PvrAddressException("Not an address: $baseUrl")

    private val SIGN_IN_CODES = setOf(401, 403)

    /**
     * Keeps the API key, the Basic auth and the custom headers on the host they were made for.
     * OkHttp repeats all headers but `Authorization` when it follows a redirect to another host, so
     * such a redirect loses its target here and comes back as the answer instead.
     */
    private class StayOnHostInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val response = chain.proceed(chain.request())
            val location = response.header("Location") ?: return response
            val from = chain.request().url
            val to = from.resolve(location)
            // Another scheme brings another port along: http to https on the same host is fine.
            val sameHost =
                to != null &&
                    to.host == from.host &&
                    (to.port == from.port || to.scheme != from.scheme)
            return if (sameHost) response
            else response.newBuilder().removeHeader("Location").build()
        }
    }

    private class AuthInterceptor(private val apiKey: String, private val service: PvrService) :
        Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val advanced = PvrAdvancedSettings.provider(service)
            val requestBuilder = chain.request().newBuilder().header(API_KEY_HEADER, apiKey)
            if (
                !advanced.basicAuthUsername.isNullOrBlank() &&
                    !advanced.basicAuthPassword.isNullOrBlank()
            ) {
                requestBuilder.header(
                    "Authorization",
                    Credentials.basic(advanced.basicAuthUsername, advanced.basicAuthPassword),
                )
            }
            // Apply custom headers last so an explicit Authorization header wins over Basic auth.
            advanced.headers.forEach { (name, value) -> requestBuilder.header(name, value) }
            val request = requestBuilder.build()
            return chain.proceed(request)
        }
    }

    /**
     * Method/URL/status/timing only - never headers or bodies, since the API key travels as a
     * header (see [ApiKeyInterceptor]). The interactive release search in particular can run for a
     * long time waiting on indexers, and otherwise leaves zero trace of having happened at all if
     * it never returns - this is the only way to tell, from logcat, whether a request is still in
     * flight, came back with an unexpected status, or never made it out at all.
     *
     * `BaseApplication` plants a [Timber.DebugTree] regardless of build type specifically so this
     * (and other `Timber` diagnostics) aren't silent on the release builds users actually run.
     */
    private class LoggingInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val startNs = System.nanoTime()
            Timber.d("PVR --> %s %s", request.method, request.url)
            try {
                val response = chain.proceed(request)
                val tookMs = (System.nanoTime() - startNs) / 1_000_000
                Timber.d("PVR <-- %s %s (%dms)", response.code, request.url, tookMs)
                return response
            } catch (e: IOException) {
                val tookMs = (System.nanoTime() - startNs) / 1_000_000
                Timber.w(e, "PVR <-- FAILED %s %s (%dms)", request.method, request.url, tookMs)
                throw e
            }
        }
    }
}
