package dev.pschmitt.jellyfin.api.pvr

import java.io.IOException

/** Thrown when a Sonarr/Radarr/Seerr request completes but with a non-2xx HTTP status. */
class PvrApiException(message: String, val httpCode: Int, val body: String = "") :
    IOException(message)

/** Something in front of the service answered with a web page, or sent the request elsewhere. */
class PvrSignInPageException(message: String) : IOException(message)

/** The address in the settings is not one a request can be sent to. */
class PvrAddressException(message: String) : IOException(message)
