package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.runtime.RateLimitGroup
import com.yugahashimoto.andcode.runtime.RateLimitTimestamps
import com.yugahashimoto.andcode.runtime.RateLimitWindow
import com.yugahashimoto.andcode.runtime.SubscriptionRateLimit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Parses OpenCode Go's usage endpoint (`GET https://opencode.ai/inference/go/v1/usage`) into a
 * [SubscriptionRateLimit] with the 5-hour (`rolling`), weekly and monthly meters.
 */
object OpenCodeGoUsage {
    internal const val USAGE_URL = "https://opencode.ai/inference/go/v1/usage"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(
        body: String,
        nowMs: Long = System.currentTimeMillis(),
    ): SubscriptionRateLimit? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val usage = root["usage"] as? JsonObject ?: root
        val rolling = parseWindow(usage["rolling"])
        val weekly = parseWindow(usage["weekly"])
        val monthly = parseWindow(usage["monthly"])
        if (rolling == null && weekly == null && monthly == null) return null
        return SubscriptionRateLimit(
            groups =
                listOf(
                    RateLimitGroup(
                        id = OPENCODE_GO_PROVIDER_ID,
                        label = "OpenCode Go",
                        fiveHour = rolling,
                        weekly = weekly,
                        monthly = monthly,
                    ),
                ),
            updatedAtMs = nowMs,
        )
    }

    private fun parseWindow(element: kotlinx.serialization.json.JsonElement?): RateLimitWindow? {
        val obj = element as? JsonObject ?: return null
        val percent =
            (obj["percent"] as? JsonPrimitive)?.doubleOrNull
                ?: (obj["usedPercent"] as? JsonPrimitive)?.doubleOrNull
                ?: return null
        val resetsAt = RateLimitTimestamps.parseIsoEpochSeconds((obj["resetsAt"] as? JsonPrimitive)?.contentOrNull)
        return RateLimitWindow(
            usedPercent = percent.toFloat().coerceIn(0f, 100f),
            resetsAtEpochSeconds = resetsAt,
        )
    }

    suspend fun fetch(
        apiKey: String,
        httpClient: OkHttpClient,
    ): SubscriptionRateLimit? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request =
                    Request.Builder()
                        .url(USAGE_URL)
                        .header("Authorization", "Bearer $apiKey")
                        .header("Accept", "application/json")
                        .get()
                        .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    parse(response.body?.string().orEmpty())
                }
            }.getOrNull()
        }
}
