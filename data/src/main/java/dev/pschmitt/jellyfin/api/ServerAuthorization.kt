package dev.pschmitt.jellyfin.api

import dev.pschmitt.jellyfin.repository.JellyfinRepository
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

const val AUTHORIZATION = "Authorization"

/**
 * The [AUTHORIZATION] header for requests that don't go through the SDK, i.e. videos and subtitles.
 * Jellyfin hands these out to anybody who knows the address, other servers don't.
 *
 * Null for everything that isn't on the server at [baseUrl], so that the token stays there.
 */
fun authorizationFor(url: String, baseUrl: String?, accessToken: String?): String? {
    if (accessToken.isNullOrBlank()) return null
    val server = baseUrl?.toHttpUrlOrNull() ?: return null
    val target = url.toHttpUrlOrNull() ?: return null
    val isOnServer =
        target.scheme == server.scheme &&
            target.host == server.host &&
            target.port == server.port &&
            target.encodedPath.startsWith(server.encodedPath.trimEnd('/') + "/")
    return if (isOnServer) "MediaBrowser Token=\"$accessToken\"" else null
}

fun JellyfinRepository.authorizationFor(url: String): String? =
    authorizationFor(url, getBaseUrl(), getAccessToken())
