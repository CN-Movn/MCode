package com.yugahashimoto.andcode.runtime.local

import okhttp3.HttpUrl

/** Hosts that may be reached over plain HTTP when fetching release metadata or downloads. */
internal val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1")

internal fun requireHttpsOrLoopback(
    url: HttpUrl,
    message: String,
) {
    require(url.isHttps || url.host in LOOPBACK_HOSTS) { message }
}
