package com.yugahashimoto.andcode.runtime.local

import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RuntimeClientPreflightValidationTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `downloader rejects non-loopback plaintext URLs before any network or file work`() =
        runTest {
            val destination = File(temp.root, "runtime.tar.gz")
            val downloader = VerifiedRuntimeDownloader(OkHttpClient())

            val error =
                runCatching {
                    downloader.download(
                        url = "http://example.com/runtime.tar.gz",
                        destination = destination,
                        expectedSha256 = "a".repeat(64),
                    )
                }.exceptionOrNull()

            assertTrue(error?.message.orEmpty().contains("HTTPS"))
            assertTrue(!destination.exists())
            assertTrue(temp.root.listFiles().orEmpty().isEmpty())
        }

    @Test
    fun `downloader rejects malformed digests and non-positive sizes before requesting`() =
        runTest {
            val destination = File(temp.root, "runtime.tar.gz")
            val downloader = VerifiedRuntimeDownloader(OkHttpClient())

            val badSha =
                runCatching {
                    downloader.download(
                        url = "https://example.com/runtime.tar.gz",
                        destination = destination,
                        expectedSha256 = "not-a-sha",
                    )
                }.exceptionOrNull()
            val badSize =
                runCatching {
                    downloader.download(
                        url = "https://example.com/runtime.tar.gz",
                        destination = destination,
                        expectedSha256 = "a".repeat(64),
                        expectedSizeBytes = 0L,
                    )
                }.exceptionOrNull()

            assertTrue(badSha?.message.orEmpty().contains("SHA-256"))
            assertTrue(badSize?.message.orEmpty().contains("positive"))
            assertTrue(!destination.exists())
        }

    @Test
    fun `release client rejects plaintext non-loopback endpoints and negative note limits`() {
        assertThrows(IllegalArgumentException::class.java) {
            LocalRuntimeReleaseClient(endpoint = "http://example.com/releases/latest".toHttpUrl())
        }
        assertThrows(IllegalArgumentException::class.java) {
            LocalRuntimeReleaseClient(maxReleaseNotesCharacters = -1)
        }
    }

    @Test
    fun `release client only sends the GitHub token to GitHub or loopback hosts`() =
        runTest {
            val requests = mutableListOf<Request>()
            val body =
                """
                {
                  "tag_name": "v1.19.0",
                  "body": "notes",
                  "assets": [
                    {
                      "name": "opencode-linux-arm64-musl.tar.gz",
                      "size": 100,
                      "browser_download_url": "https://github.com/anomalyco/opencode/releases/download/v1.19.0/opencode-linux-arm64-musl.tar.gz",
                      "digest": "sha256:${"b".repeat(64)}"
                    }
                  ]
                }
                """.trimIndent()
            val httpClient =
                OkHttpClient.Builder()
                    .addInterceptor(
                        Interceptor { chain ->
                            val request = chain.request()
                            requests += request
                            Response.Builder()
                                .request(request)
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(body.toResponseBody("application/json".toMediaType()))
                                .build()
                        },
                    )
                    .build()

            LocalRuntimeReleaseClient(
                httpClient = httpClient,
                endpoint = "https://api.github.com/repos/anomalyco/opencode/releases/latest".toHttpUrl(),
                tokenProvider = { "ghp_saved" },
            ).check("1.18.3", "arm64-v8a")
            LocalRuntimeReleaseClient(
                httpClient = httpClient,
                endpoint = "https://example.com/releases/latest".toHttpUrl(),
                tokenProvider = { "ghp_saved" },
            ).check("1.18.3", "arm64-v8a")

            assertEquals(2, requests.size)
            assertEquals("Bearer ghp_saved", requests[0].header("Authorization"))
            assertNull(requests[1].header("Authorization"))
            assertNotNull(requests[1].url)
        }
}
