package com.movn.mcode.core.common

/**
 * Redacts secrets that must never reach logs, diagnostics exports or crash reports.
 *
 * Pure Kotlin so runtime adapters can use it on JVM and Android without pulling Android logging.
 */
object SecretRedactor {
    private val bearerPattern = Regex("""(?i)\b(Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{8,}""")
    private val querySecretPattern =
        Regex("""(?i)([?&](?:code|token|deviceToken|device_token|access_token|refresh_token|api_key|apikey|key|secret|password)=)[^&\s"']+""")
    private val jsonSecretPattern =
        Regex(
            "(?i)(\"(?:deviceToken|device_token|access_token|refresh_token|id_token|apiKey|api_key|password|secret|clientSecret|client_secret|authorization|code)\"\\s*:\\s*)\"[^\"]*\"",
        )
    private val keyValueSecretPattern =
        Regex(
            """(?im)^(\s*(?:device[_-]?token|access[_-]?token|refresh[_-]?token|api[_-]?key|password|secret|authorization)\s*[=:]\s*)(\S.*)$""",
        )

    fun redact(text: String): String {
        if (text.isEmpty()) return text
        var result = bearerPattern.replace(text) { "${it.groupValues[1]} <redacted>" }
        result = querySecretPattern.replace(result) { "${it.groupValues[1]}<redacted>" }
        result = jsonSecretPattern.replace(result) { "${it.groupValues[1]}\"<redacted>\"" }
        result = keyValueSecretPattern.replace(result) { "${it.groupValues[1]}<redacted>" }
        return result
    }

    /** Returns true when the text still looks like it contains a secret URL query or obvious secret assignment. */
    fun containsLikelySecret(text: String): Boolean =
        bearerPattern.containsMatchIn(text) ||
            querySecretPattern.containsMatchIn(text) ||
            jsonSecretPattern.containsMatchIn(text) ||
            keyValueSecretPattern.containsMatchIn(text)
}
