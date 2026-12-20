package com.yugahashimoto.andcode.feature.chat

private const val DATA_URL_HEADER_LIMIT = 1024
private const val DATA_URL_PREFIX = "data:"
private const val BASE64_MARKER = ";base64"

/** MIME type of a base64 image `data:` URL read from its header only; null for anything else. */
internal fun dataImageMime(url: CharSequence): String? {
    if (!url.startsWith(DATA_URL_PREFIX)) return null
    val end = minOf(url.length, DATA_URL_HEADER_LIMIT)
    var comma = -1
    for (index in DATA_URL_PREFIX.length until end) {
        if (url[index] == ',') {
            comma = index
            break
        }
    }
    if (comma < 0) return null
    val meta = url.subSequence(DATA_URL_PREFIX.length, comma).toString()
    if (!meta.endsWith(BASE64_MARKER)) return null
    return meta.removeSuffix(BASE64_MARKER).takeIf { it.startsWith("image/") }
}
