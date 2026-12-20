package com.yugahashimoto.andcode.data.repository

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.runtime.RuntimeConnectionStore
import com.yugahashimoto.andcode.runtime.RuntimeRegistry
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.feature.chat.ModelConfigTestBackend
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RuntimeCatalogPreviewTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun profile(id: String) =
        ConnectionProfile(
            id = id,
            name = id,
            baseUrl = "https://$id.example.test",
        )

    private class FakeStore(
        private val profiles: List<ConnectionProfile>,
        override var selectedRuntimeId: String?,
    ) : RuntimeConnectionStore {
        private val values = profiles.toMutableList()

        override fun connections(): List<ConnectionProfile> = values.toList()

        override fun upsertConnection(profile: ConnectionProfile) {
            values.removeAll { it.id == profile.id }
            values += profile
        }

        override fun deleteConnection(id: String) {
            values.removeAll { it.id == id }
        }
    }

    private fun catalog(providerId: String): ProviderCatalog =
        ProviderCatalog(
            all =
                listOf(
                    OpenCodeProvider(
                        id = providerId,
                        name = "Provider $providerId",
                        models = mapOf("model-$providerId" to OpenCodeModel("model-$providerId")),
                    ),
                ),
            default = mapOf(providerId to "model-$providerId"),
            connected = listOf(providerId),
        )

    private fun TestScope.fixture(
        linuxProviders: () -> ProviderCatalog,
        linuxAgents: () -> List<OpenCodeAgent> = { listOf(OpenCodeAgent("linux-build", mode = "primary")) },
        providerCache: ProviderCatalogCache? = null,
    ): Triple<RuntimeRegistry, RuntimeCatalogRepository, ModelConfigTestBackend> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val local =
            ModelConfigTestBackend(
                id = "local-android",
                displayName = "Local",
                type = RuntimeType.LOCAL,
                providerCatalog = { catalog("local-p") },
                agentCatalog = { listOf(OpenCodeAgent("local-build", mode = "primary")) },
            )
        val linux =
            ModelConfigTestBackend(
                id = "linux",
                displayName = "Linux",
                type = RuntimeType.REMOTE,
                providerCatalog = linuxProviders,
                agentCatalog = linuxAgents,
            )
        val registry =
            RuntimeRegistry(
                store = FakeStore(listOf(profile("linux")), selectedRuntimeId = "local-android"),
                localTarget = local,
                remoteFactory = { linux },
            )
        val repository =
            RuntimeCatalogRepository(
                registry = registry,
                scope = TestScope(dispatcher),
                providerCache = providerCache,
            )
        return Triple(registry, repository, linux)
    }

    @Test
    fun `preview loads target runtime models and agents without switching selection or active catalog`() =
        runTest {
            val (registry, repository, linux) = fixture(linuxProviders = { catalog("linux-p") })
            advanceUntilIdle()
            assertEquals("local-android", registry.selected.value?.id)
            val activeBefore = repository.state.value
            assertEquals(listOf("local-p"), activeBefore.providers.connected)
            assertEquals(listOf("local-build"), activeBefore.agents.map { it.name })

            val result = repository.previewCatalog("linux")

            assertTrue(result.isSuccess)
            val preview = result.getOrThrow()
            assertEquals("linux", preview.runtimeId)
            assertEquals(listOf("linux-p"), preview.providers.connected)
            assertEquals(listOf("model-linux-p"), preview.providers.all.single().models.keys.toList())
            assertEquals(listOf("linux-build"), preview.agents.map { it.name })
            assertFalse(preview.isLoading)
            assertNull(preview.error)
            assertEquals(preview, repository.previewCatalogs.value["linux"])
            assertEquals(listOf("linux-p"), preview.connectedProviders.map { it.id })

            assertEquals("local-android", registry.selected.value?.id)
            val activeAfter = repository.state.value
            assertEquals(activeBefore.runtime?.id, activeAfter.runtime?.id)
            assertEquals(activeBefore.providers, activeAfter.providers)
            assertEquals(activeBefore.agents, activeAfter.agents)
            assertEquals(activeBefore.sessions, activeAfter.sessions)
            assertFalse(activeAfter.isRefreshing)
            assertTrue(linux.sessionsById.isEmpty())
        }

    @Test
    fun `failed preview keeps cached target data exposes error and never touches active state`() =
        runTest {
            val cache =
                ProviderCatalogCache(
                    temporaryFolder.newFolder("provider-cache"),
                    Json { ignoreUnknownKeys = true },
                )
            cache.write("linux", "test", catalog("cached-p"))
            val (registry, repository, linux) =
                fixture(
                    linuxProviders = { error("preview offline") },
                    providerCache = cache,
                )
            advanceUntilIdle()
            val activeBefore = repository.state.value

            val result = repository.previewCatalog("linux")

            assertTrue(result.isFailure)
            val preview = repository.previewCatalogs.value["linux"]
            assertNotNull(preview)
            assertEquals(listOf("cached-p"), preview?.providers?.connected)
            assertNotNull(preview?.providersError)
            assertTrue(preview?.providersError?.contains("preview offline") == true)
            assertTrue(preview?.isLoading == false)
            assertEquals(listOf("linux-build"), preview?.agents?.map { it.name })
            assertEquals("local-android", registry.selected.value?.id)
            assertEquals(activeBefore, repository.state.value)
            assertTrue(linux.abortedSessions.isEmpty())
        }

    @Test
    fun `refreshing preview halves only updates the preview cache and leaves active catalog alone`() =
        runTest {
            var providers = catalog("linux-p")
            var agents = listOf(OpenCodeAgent("linux-build", mode = "primary"))
            val (registry, repository, _) =
                fixture(
                    linuxProviders = { providers },
                    linuxAgents = { agents },
                )
            advanceUntilIdle()
            val activeBefore = repository.state.value
            assertTrue(repository.previewCatalog("linux").isSuccess)

            providers = catalog("linux-p2")
            val providerRefresh = repository.refreshPreviewProviders("linux")
            assertTrue(providerRefresh.isSuccess)
            val afterProviders = repository.previewCatalogs.value.getValue("linux")
            assertEquals(listOf("linux-p2"), afterProviders.providers.connected)
            assertEquals(listOf("linux-build"), afterProviders.agents.map { it.name })
            assertEquals(activeBefore, repository.state.value)

            agents = listOf(OpenCodeAgent("linux-review", mode = "primary"))
            val agentRefresh = repository.refreshPreviewAgents("linux")
            assertTrue(agentRefresh.isSuccess)
            val afterAgents = repository.previewCatalogs.value.getValue("linux")
            assertEquals(listOf("linux-p2"), afterAgents.providers.connected)
            assertEquals(listOf("linux-review"), afterAgents.agents.map { it.name })
            assertEquals("local-android", registry.selected.value?.id)
            assertEquals(activeBefore, repository.state.value)
        }

    @Test
    fun `preview of an unknown runtime fails without changing active state`() =
        runTest {
            val (registry, repository, _) = fixture(linuxProviders = { catalog("linux-p") })
            advanceUntilIdle()
            val activeBefore = repository.state.value

            val result = repository.previewCatalog("missing")

            assertTrue(result.isFailure)
            assertEquals("local-android", registry.selected.value?.id)
            assertEquals(activeBefore, repository.state.value)
            assertNotNull(repository.previewCatalogs.value["missing"]?.error)
        }
}
