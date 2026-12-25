package dev.pschmitt.jellyfin.player.local.mpv

/**
 * mpv's command to load [url]. The header [authorization] has for it becomes an option of just this
 * file, which its external subtitles share; mpv's global option would send it to every server.
 */
internal fun loadFileCommand(
    url: String,
    flags: String,
    index: Int?,
    authorization: (String) -> String?,
): Array<String> {
    val command = arrayOf("loadfile", url, flags)
    val header = authorization(url)?.let { "Authorization: $it" }
    return when {
        // %length% is mpv's way of quoting a value.
        header != null ->
            command +
                arrayOf(
                    (index ?: -1).toString(),
                    "http-header-fields=%${header.toByteArray().size}%$header",
                )
        index != null -> command + index.toString()
        else -> command
    }
}
