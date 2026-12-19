package com.yugahashimoto.andcode.core.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Reads GitHub over the REST API.
 *
 * The token is read per request rather than captured once, because it is stored encrypted and can
 * be connected, replaced, or disconnected while the app is running.
 */
class GitHubApiClient(
    private val token: () -> String?,
    private val client: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = "https://api.github.com",
) {
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    /**
     * The live state of a single pull request, or null when GitHub cannot be reached, the pull
     * request is private to an account the app is not signed in to, or the response is unusable.
     * Callers keep whatever they showed before rather than blanking the badge on a failed refresh.
     */
    suspend fun getPullRequest(ref: PullRequestRef): PullRequestStatus? =
        withContext(Dispatchers.IO) {
            try {
                val request = buildRequest("$baseUrl/repos/${ref.owner}/${ref.repo}/pulls/${ref.number}")
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val detail = json.decodeFromString<GitHubPullDetail>(response.body?.string().orEmpty())
                    PullRequestStatus(
                        ref = ref,
                        state =
                            pullRequestState(
                                state = detail.state,
                                draft = detail.draft,
                                merged = detail.merged,
                                mergeableState = detail.mergeableState,
                            ),
                        additions = detail.additions,
                        deletions = detail.deletions,
                    )
                }
            } catch (_: Exception) {
                null
            }
        }

    private fun buildRequest(url: String): Request =
        Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .apply {
                token()?.takeIf { it.isNotBlank() }?.let {
                    header("Authorization", "Bearer $it")
                }
            }
            .build()

    @Serializable
    private data class GitHubPullDetail(
        val state: String = "open",
        val draft: Boolean = false,
        val merged: Boolean = false,
        @SerialName("mergeable_state") val mergeableState: String? = null,
        val additions: Int = 0,
        val deletions: Int = 0,
    )
}
