package com.example

import com.example.engine.SampleCategory
import com.example.engine.SampleCompatibility
import com.example.engine.SampleInstallStatus
import com.example.engine.SamplesRepository
import com.example.engine.SettingsRepository
import com.example.ui.EditorViewModel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
class SamplesRepositoryTest {

    @Test
    fun catalogIncludesFeaturedSamplesAllEightCategoriesAndRealHttpsUrls() {
        val catalog = SamplesRepository.defaultCatalog()
        val featuredNames = catalog.filter { it.isFeatured }.map { it.name }.toSet()
        assertTrue(featuredNames.contains("ASTA Open World Sample"))
        assertTrue(featuredNames.contains("ASTA Horror Environment"))
        assertTrue(featuredNames.contains("ASTA Racing Demo"))
        assertTrue(featuredNames.contains("ASTA Fantasy World"))

        val categories = catalog.map { it.category }.toSet()
        assertEquals(SampleCategory.entries.toSet(), categories)

        catalog.forEach { sample ->
            assertTrue(
                "Sample ${sample.id} must have a real HTTPS download URL",
                sample.remoteDownloadUrl.startsWith("https://") && SamplesRepository.isValidHttpUrl(sample.remoteDownloadUrl),
            )
            assertTrue(sample.remoteFileName.endsWith(".glb"))
        }

        // Verify real bandwidth cap conversion
        assertEquals(0L, SettingsRepository.speedLimitBytesPerSec("Unlimited"))
        assertTrue(SettingsRepository.speedLimitBytesPerSec("10 MB/s") > SettingsRepository.speedLimitBytesPerSec("2 MB/s"))
    }

    @Test
    fun compatibilityFilterExcludesFutureVersions() {
        assertTrue(SampleCompatibility.isCompatible("0.6.0", "0.6.5"))
        assertTrue(SampleCompatibility.isCompatible("0.6.5", "0.6.5"))
        assertFalse(SampleCompatibility.isCompatible("0.7.0", "0.6.5"))
        assertFalse(SampleCompatibility.isCompatible("1.0.0", "0.6.5"))

        val repo = SamplesRepository(currentEngineVersion = "0.6.5")
        val mixed = SamplesRepository.defaultCatalog() +
            SamplesRepository.defaultCatalog().first().copy(id = "future_sample", requiredEngineVersion = "0.7.0")
        val compatible = repo.getCompatibleSamples(mixed)
        assertTrue(compatible.none { it.id == "future_sample" })
    }

    @Test
    fun searchAndCategoryFilteringWorkAccurately() {
        val repo = SamplesRepository(currentEngineVersion = "0.6.5")
        val catalog = repo.getCompatibleSamples()

        val racingResults = repo.filterSamples(catalog, "Racing", null)
        assertEquals(1, racingResults.size)
        assertEquals("asta_racing_demo", racingResults.first().id)

        val physicsResults = repo.filterSamples(catalog, "", SampleCategory.PHYSICS_SAMPLES)
        assertEquals(1, physicsResults.size)
        assertEquals("asta_physics_lab", physicsResults.first().id)

        val pbrSearch = repo.filterSamples(catalog, "Frustum", null)
        assertTrue(pbrSearch.any { it.id == "asta_open_world" })
    }

    @Test
    fun realHttpDownloadVerifyClonePersistAndOpenProjectEndToEnd() = runTest {
        val tempDir: File = createTempDirectory("asta_samples_http_test").toFile()
        val payload = ByteArray(128 * 1024) { idx -> ((idx * 31) % 251).toByte() }
        val expectedSha = sha256Hex(payload)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ToyCar.glb") { exchange ->
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.start()

        try {
            val port = server.address.port
            val repo = SamplesRepository(filesDir = tempDir, currentEngineVersion = "0.6.5")
            val sample = repo.getCompatibleSamples().first { it.id == "asta_racing_demo" }.copy(
                remoteDownloadUrl = "http://127.0.0.1:$port/ToyCar.glb",
                remoteFileName = "ToyCar.glb",
            )

            val progressValues = mutableListOf<Float>()
            val finalState = repo.downloadAndExtractSample(sample, maxBytesPerSec = 0L) { st ->
                progressValues.add(st.progress)
            }
            assertEquals(SampleInstallStatus.DOWNLOADED, finalState.status)
            assertEquals(1f, finalState.progress)
            assertEquals(expectedSha, finalState.checksumSha256)
            assertEquals(payload.size.toLong(), finalState.archiveBytes)
            assertTrue(File(finalState.extractedPath, "sample_manifest.json").exists())
            assertTrue(File(finalState.extractedPath, "Content/Models/ToyCar.glb").exists())
            assertArrayEquals(payload, File(finalState.extractedPath, "Content/Models/ToyCar.glb").readBytes())
            assertTrue(progressValues.first() < progressValues.last())

            // Reload from disk to verify persistence across app restarts
            val reloaded = SamplesRepository(filesDir = tempDir).loadDownloadedStates()
            assertEquals(SampleInstallStatus.DOWNLOADED, reloaded[sample.id]?.status)
            assertEquals(expectedSha, reloaded[sample.id]?.checksumSha256)

            // Create independent project copy
            val cloneRes = repo.createIndependentProject(sample, "MyCustomRace")
            assertTrue(cloneRes.isSuccess)
            val clonedProject = cloneRes.getOrThrow()
            assertEquals("MyCustomRace", clonedProject.name)
            val projectDir = File(clonedProject.path)
            assertTrue(File(projectDir, "project.json").exists())
            assertTrue(File(projectDir, "Content/Maps/${sample.sceneTemplateName}.asta").exists())
            assertArrayEquals(payload, File(projectDir, "Content/Models/ToyCar.glb").readBytes())

            // Open cloned project inside EditorViewModel
            val vm = EditorViewModel()
            vm.openProject(clonedProject)
            assertFalse(vm.uiState.value.isInLauncher)
            assertEquals("MyCustomRace", vm.uiState.value.currentSceneName)

            // Delete downloaded sample & verify cleanup while independent project remains
            val afterDelete = repo.deleteDownloadedSample(sample.id)
            assertTrue(afterDelete[sample.id] == null)
            assertFalse(File(finalState.extractedPath).exists())
            assertTrue(File(projectDir, "project.json").exists())
        } finally {
            server.stop(0)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun httpRangeResumeAndErrorHandlingWorkHonestly() = runTest {
        val tempDir: File = createTempDirectory("asta_samples_range_test").toFile()
        val payload = ByteArray(64 * 1024) { idx -> ((idx * 17 + 5) % 256).toByte() }
        val expectedSha = sha256Hex(payload)
        var sawRangeHeader = ""

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/DamagedHelmet.glb") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=")) {
                sawRangeHeader = range
                val start = range.removePrefix("bytes=").substringBefore('-').toIntOrNull() ?: 0
                val slice = payload.copyOfRange(start, payload.size)
                exchange.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
                exchange.sendResponseHeaders(206, slice.size.toLong())
                exchange.responseBody.use { it.write(slice) }
            } else {
                exchange.sendResponseHeaders(200, payload.size.toLong())
                exchange.responseBody.use { it.write(payload) }
            }
        }
        server.createContext("/missing.glb") { exchange ->
            exchange.sendResponseHeaders(404, 0)
            exchange.responseBody.close()
        }
        server.start()

        try {
            val port = server.address.port
            val repo = SamplesRepository(filesDir = tempDir, currentEngineVersion = "0.6.5")
            val sample = repo.getCompatibleSamples().first { it.id == "asta_open_world" }.copy(
                remoteDownloadUrl = "http://127.0.0.1:$port/DamagedHelmet.glb",
                remoteFileName = "DamagedHelmet.glb",
            )

            // Seed a real partial .part file representing an interrupted download
            val dlDir = File(tempDir, "samples/downloads").apply { mkdirs() }
            val splitOffset = 20_000
            File(dlDir, "DamagedHelmet.glb.part").writeBytes(payload.copyOfRange(0, splitOffset))
            assertEquals(splitOffset.toLong(), repo.findPartialDownloadBytes(sample))

            val resumed = repo.downloadAndExtractSample(sample) { }
            assertEquals("bytes=$splitOffset-", sawRangeHeader)
            assertEquals(SampleInstallStatus.DOWNLOADED, resumed.status)
            assertEquals(expectedSha, resumed.checksumSha256)
            assertEquals(payload.size.toLong(), resumed.archiveBytes)
            assertArrayEquals(payload, File(resumed.localFilePath).readBytes())

            // Verify 404 returns honest ERROR state instead of faking success
            val missingSample = sample.copy(
                id = "missing_test",
                remoteDownloadUrl = "http://127.0.0.1:$port/missing.glb",
                remoteFileName = "missing.glb",
            )
            val errState = repo.downloadAndExtractSample(missingSample) { }
            assertEquals(SampleInstallStatus.ERROR, errState.status)
            assertTrue(errState.errorMessage.orEmpty().contains("404"))

            // Verify custom URL download works over real HTTP
            val customRes = repo.downloadCustomAsset(
                id = "custom_1",
                url = "http://127.0.0.1:$port/DamagedHelmet.glb",
                displayTitle = "CustomHelmet",
            ) { _, _, _, _ -> }
            assertTrue(customRes.isSuccess)
            assertArrayEquals(payload, customRes.getOrThrow().readBytes())
        } finally {
            server.stop(0)
            tempDir.deleteRecursively()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
