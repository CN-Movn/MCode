package com.yugahashimoto.andcode.runtime.local

import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CodexReleaseClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `resolves the latest platform package with its integrity and tarball`() =
        runTest {
            val integrity = "sha512-${"A".repeat(86)}=="
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0"}"""))
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "version": "0.42.0-linux-arm64",
                      "dist": {
                        "tarball": "https://registry.npmjs.org/@openai/codex/-/codex-0.42.0-linux-arm64.tgz",
                        "integrity": "$integrity",
                        "unpackedSize": 123456
                      }
                    }
                    """.trimIndent(),
                ),
            )

            val release = client().latest("arm64-v8a")

            assertEquals("0.42.0", release.version)
            assertEquals(
                "https://registry.npmjs.org/@openai/codex/-/codex-0.42.0-linux-arm64.tgz",
                release.tarballUrl,
            )
            assertEquals(integrity, release.integrity)
            val latestRequest = server.takeRequest()
            assertEquals("/@openai/codex/latest", latestRequest.path)
            assertEquals("AndCode", latestRequest.getHeader("User-Agent"))
            val platformRequest = server.takeRequest()
            assertEquals("/@openai/codex/0.42.0-linux-arm64", platformRequest.path)
            assertEquals("AndCode", platformRequest.getHeader("User-Agent"))
        }

    @Test
    fun `maps x86_64 to the linux x64 platform package`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0"}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody(platformJson("0.42.0-linux-x64")))

            val release = client().latest("x86_64")

            assertEquals("0.42.0", release.version)
            server.takeRequest()
            assertEquals("/@openai/codex/0.42.0-linux-x64", server.takeRequest().path)
        }

    @Test
    fun `rejects an unsupported ABI before making any request`() =
        runTest {
            val error = runCatching { client().latest("armeabi-v7a") }.exceptionOrNull()

            assertTrue(error is IllegalArgumentException)
            assertTrue(error?.message.orEmpty().contains("ABI"))
            assertEquals(0, server.requestCount)
        }

    @Test
    fun `rejects a release without platform dist`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0"}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0-linux-arm64"}"""))

            val error = runCatching { client().latest("arm64-v8a") }.exceptionOrNull()

            assertTrue(error?.message.orEmpty().contains("platform package"))
        }

    @Test
    fun `rejects missing or malformed SHA-512 integrity`() =
        runTest {
            listOf("", "sha512-", "sha256-${"a".repeat(64)}", "sha512-not base64!").forEach { integrity ->
                server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0"}"""))
                server.enqueue(
                    MockResponse().setResponseCode(200).setBody(
                        """
                        {
                          "version": "0.42.0-linux-arm64",
                          "dist": {
                            "tarball": "https://registry.npmjs.org/@openai/codex/-/codex.tgz",
                            "integrity": "$integrity",
                            "unpackedSize": 100
                          }
                        }
                        """.trimIndent(),
                    ),
                )

                val error = runCatching { client().latest("arm64-v8a") }.exceptionOrNull()

                assertTrue(error is IllegalArgumentException)
                assertTrue(error?.message.orEmpty().contains("integrity"))
            }
        }

    @Test
    fun `rejects a plaintext tarball URL`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0"}"""))
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "version": "0.42.0-linux-arm64",
                      "dist": {
                        "tarball": "http://registry.npmjs.org/@openai/codex/-/codex.tgz",
                        "integrity": "sha512-${"A".repeat(86)}==",
                        "unpackedSize": 100
                      }
                    }
                    """.trimIndent(),
                ),
            )

            val error = runCatching { client().latest("arm64-v8a") }.exceptionOrNull()

            assertTrue(error?.message.orEmpty().contains("HTTPS"))
        }

    @Test
    fun `rejects a non-positive unpacked size`() =
        runTest {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.42.0"}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody(platformJson("0.42.0-linux-arm64", unpackedSize = 0)))

            val error = runCatching { client().latest("arm64-v8a") }.exceptionOrNull()

            assertTrue(error?.message.orEmpty().contains("size"))
        }

    @Test
    fun `rejects a plaintext non-loopback registry endpoint`() {
        assertThrows(IllegalArgumentException::class.java) {
            CodexReleaseClient(registry = "http://registry.npmjs.org/".toHttpUrl())
        }
    }

    private fun client(registryUrl: String = server.url("/").toString()) =
        CodexReleaseClient(
            httpClient = OkHttpClient(),
            registry = registryUrl.toHttpUrl(),
        )

    private fun platformJson(
        version: String,
        unpackedSize: Long = 100L,
    ): String =
        """
        {
          "version": "$version",
          "dist": {
            "tarball": "https://registry.npmjs.org/@openai/codex/-/codex.tgz",
            "integrity": "sha512-${"A".repeat(86)}==",
            "unpackedSize": $unpackedSize
          }
        }
        """.trimIndent()
}
