package com.example

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.engine.ASTA_CURRENT_ENGINE_VERSION
import com.example.engine.ASTA_PROJECT_FILE_NAME
import com.example.engine.CharacterCameraModeUi
import com.example.engine.EntityType
import com.example.engine.GraphicsQualityPreset
import com.example.engine.ProjectBrowserCategory
import com.example.engine.ProjectBrowserDraft
import com.example.engine.ProjectCreationEngine
import com.example.engine.ProjectCreationResult
import com.example.engine.ProjectItem
import com.example.engine.ProjectOptionsConfig
import com.example.engine.ProjectSortMode
import com.example.engine.ProjectTemplateId
import com.example.engine.ProjectTemplates
import com.example.engine.ProjectViewMode
import com.example.engine.SceneSerializer
import com.example.engine.SettingsRepository
import com.example.engine.TargetPlatformOption
import com.example.ui.EditorViewModel
import com.example.ui.launcher.ProjectBrowserScreen
import com.example.ui.theme.AstaEngineTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProjectBrowserTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun projectNameValidationEnforcesAllRules() {
        val tempRoot = createTempDirectory("asta_val_test").toFile()
        try {
            val blankTpl = ProjectTemplates.byId(ProjectTemplateId.BLANK)
            val unavailableTpl = ProjectTemplates.byId(ProjectTemplateId.SIDE_SCROLLER)

            // Empty
            assertFalse(ProjectCreationEngine.validateProject("", tempRoot.path, emptyList(), blankTpl).isValid)
            // Invalid chars
            assertNotNull(ProjectCreationEngine.validateProject("Bad/Name*", tempRoot.path, emptyList(), blankTpl).nameError)
            // Reserved OS name
            assertNotNull(ProjectCreationEngine.validateProject("CON", tempRoot.path, emptyList(), blankTpl).nameError)
            // Period rules
            assertNotNull(ProjectCreationEngine.validateProject(".hidden", tempRoot.path, emptyList(), blankTpl).nameError)
            assertNotNull(ProjectCreationEngine.validateProject("foo..bar", tempRoot.path, emptyList(), blankTpl).nameError)
            // Duplicate in library
            val existing = listOf(
                ProjectItem(id = "p1", name = "MyGame", path = File(tempRoot, "MyGame").path)
            )
            assertNotNull(ProjectCreationEngine.validateProject("mygame", tempRoot.path, existing, blankTpl).duplicateError)
            // Duplicate on disk
            File(tempRoot, "DiskProj").mkdirs()
            assertNotNull(ProjectCreationEngine.validateProject("DiskProj", tempRoot.path, emptyList(), blankTpl).duplicateError)
            // Unavailable template
            assertNotNull(ProjectCreationEngine.validateProject("ValidGame", tempRoot.path, emptyList(), unavailableTpl).templateError)
            // Valid
            val ok = ProjectCreationEngine.validateProject("ValidGame", tempRoot.path, emptyList(), blankTpl)
            assertTrue(ok.isValid)
            assertEquals("ValidGame", ok.normalizedFolderName)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun allAvailableTemplatesGenerateValidDeserializableScenesAndUnavailableAreBlocked() {
        val tempRoot = createTempDirectory("asta_tpl_test").toFile()
        try {
            val available = ProjectTemplates.availableTemplates()
            assertTrue(available.size >= 7)

            available.forEach { tpl ->
                val projName = "Test_${tpl.id.code}"
                val draft = ProjectBrowserDraft(
                    category = tpl.category,
                    selectedTemplateId = tpl.id,
                    projectName = projName,
                    projectLocation = tempRoot.path,
                    options = ProjectOptionsConfig(
                        blueprintSupport = true,
                        cppSupport = tpl.id == ProjectTemplateId.BLANK,
                        starterContent = true,
                        defaultLighting = true,
                        defaultCharacter = tpl.defaultCharacter,
                        defaultEnvironment = true,
                        graphicsQuality = GraphicsQualityPreset.HIGH,
                        targetPlatform = TargetPlatformOption.ANDROID_TABLET,
                    ),
                )
                val res = ProjectCreationEngine.createProject(draft, tpl, emptyList())
                assertTrue("Expected Success for ${tpl.id}: $res", res is ProjectCreationResult.Success)
                val success = res as ProjectCreationResult.Success

                val projDir = File(success.projectDirPath)
                assertTrue(projDir.exists())
                assertTrue(File(projDir, ASTA_PROJECT_FILE_NAME).exists())
                assertTrue(File(projDir, "Config/Engine.ini").exists())
                assertTrue(File(projDir, "Config/ProjectSettings.json").exists())
                assertTrue(File(projDir, "Saved/AssetRegistry.json").exists())
                assertTrue(File(success.sceneFilePath).exists())

                val parsedScene = SceneSerializer.fromJson(File(success.sceneFilePath).readText())
                assertNotNull("Scene should deserialize cleanly for ${tpl.id}", parsedScene)
                assertTrue(parsedScene!!.entities.isNotEmpty())

                when (tpl.id) {
                    ProjectTemplateId.THIRD_PERSON -> {
                        assertTrue(parsedScene.entities.any { it.characterEnabled && it.characterCameraMode == CharacterCameraModeUi.THIRD_PERSON })
                        assertTrue(parsedScene.entities.any { it.type == EntityType.PLAYER_START })
                    }
                    ProjectTemplateId.FIRST_PERSON -> {
                        assertTrue(parsedScene.entities.any { it.characterEnabled && it.characterCameraMode == CharacterCameraModeUi.FIRST_PERSON })
                    }
                    ProjectTemplateId.VEHICLE -> {
                        assertTrue(parsedScene.entities.any { it.vehicleEnabled })
                        assertTrue(File(projDir, "Content/Vehicles/VP_SportCoupe.aveh").exists())
                    }
                    ProjectTemplateId.OPEN_WORLD -> {
                        assertTrue(parsedScene.worldPartition.enableStreaming)
                        assertTrue(parsedScene.landscapeEnabled)
                        assertTrue(parsedScene.waterState.enabled)
                    }
                    ProjectTemplateId.CINEMATIC -> {
                        assertTrue(parsedScene.entities.any { it.cameraEnabled })
                        assertTrue(parsedScene.entities.any { it.type == EntityType.SPOT_LIGHT })
                    }
                    ProjectTemplateId.BLANK -> {
                        assertTrue(File(projDir, "Source/GameModule.h").exists())
                    }
                    else -> Unit
                }
            }

            // Ensure every unavailable template has a clear reason and fails creation safely
            val unavailable = ProjectTemplates.unavailableTemplates()
            assertTrue(unavailable.isNotEmpty())
            unavailable.forEach { tpl ->
                assertFalse(tpl.isAvailable)
                assertTrue(!tpl.unavailableReason.isNullOrBlank())
                val res = ProjectCreationEngine.createProject(
                    ProjectBrowserDraft(projectName = "ShouldFail_${tpl.id.code}", projectLocation = tempRoot.path),
                    tpl,
                    emptyList(),
                )
                assertTrue(res is ProjectCreationResult.Failure)
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun duplicateRenameSettingsImportAndSafeDeleteWorkOnDisk() {
        val tempRoot = createTempDirectory("asta_ops_test").toFile()
        val outsideDir = createTempDirectory("asta_outside_guard").toFile()
        try {
            val blank = ProjectTemplates.byId(ProjectTemplateId.BLANK)
            val created = ProjectCreationEngine.createProject(
                ProjectBrowserDraft(projectName = "AlphaGame", projectLocation = tempRoot.path),
                blank,
                emptyList(),
            ) as ProjectCreationResult.Success

            // Duplicate
            val dupRes = ProjectCreationEngine.duplicateProject(created.projectItem, "AlphaCopy", listOf(created.projectItem))
            assertTrue(dupRes.isSuccess)
            val dupItem = dupRes.getOrThrow()
            assertTrue(File(dupItem.path, ASTA_PROJECT_FILE_NAME).exists())

            // Rename
            val renameRes = ProjectCreationEngine.renameProject(dupItem, "BetaGame", listOf(created.projectItem, dupItem))
            assertTrue(renameRes.isSuccess)
            val renamed = renameRes.getOrThrow()
            assertEquals("BetaGame", renamed.name)
            assertTrue(File(renamed.path, ASTA_PROJECT_FILE_NAME).exists())
            assertFalse(File(dupItem.path).exists())

            // Settings update & persistence in Project.astaproj
            val updatedRes = ProjectCreationEngine.updateProjectSettings(
                renamed,
                renamed.copy(
                    projectVersion = "2.1.0",
                    defaultMap = "LevelTwo",
                    description = "Updated description",
                )
            )
            assertTrue(updatedRes.isSuccess)
            val reloadedMeta = ProjectCreationEngine.readProjectMetadata(File(renamed.path))
            assertEquals("2.1.0", reloadedMeta?.projectVersion)
            assertEquals("LevelTwo", reloadedMeta?.defaultMap)
            assertEquals("Updated description", reloadedMeta?.description)

            // Import from .astaproj
            val rawProjJson = File(created.projectDirPath, ASTA_PROJECT_FILE_NAME).readText()
            val importProjRes = ProjectCreationEngine.importFromRawFile(
                displayName = "Project.astaproj",
                rawText = rawProjJson,
                projectsRoot = tempRoot,
                existingProjects = listOf(created.projectItem, renamed),
            )
            assertTrue(importProjRes is ProjectCreationResult.Success)
            assertTrue(File((importProjRes as ProjectCreationResult.Success).projectDirPath).exists())

            // Import from .asta scene
            val rawSceneJson = File(created.sceneFilePath).readText()
            val importSceneRes = ProjectCreationEngine.importFromRawFile(
                displayName = "LegacyScene.asta",
                rawText = rawSceneJson,
                projectsRoot = tempRoot,
                existingProjects = listOf(created.projectItem, renamed),
            )
            assertTrue(importSceneRes is ProjectCreationResult.Success)

            // Safe delete removes inside root, refuses outside root
            assertTrue(ProjectCreationEngine.deleteProjectFromDisk(renamed, tempRoot))
            assertFalse(File(renamed.path).exists())

            val outsideSentinel = File(outsideDir, "keep_me.txt").apply { writeText("safe") }
            val outsideProj = ProjectItem("out", "Outside", outsideDir.path)
            assertFalse(ProjectCreationEngine.deleteProjectFromDisk(outsideProj, tempRoot))
            assertTrue(outsideSentinel.exists())
        } finally {
            tempRoot.deleteRecursively()
            outsideDir.deleteRecursively()
        }
    }

    @Test
    fun settingsRepositoryRoundTripsExtendedProjectMetadataAndLegacyFormat() = runTest {
        val tempDir = createTempDirectory("asta_proj_meta_test").toFile()
        try {
            val repo = SettingsRepository(filesDir = tempDir)
            val item = ProjectItem(
                id = "id_1",
                name = "ExtendedProj",
                path = "${tempDir.path}/ASTAProjects/ExtendedProj",
                engineVersion = ASTA_CURRENT_ENGINE_VERSION,
                lastModified = 1_750_000_000_000L,
                templateType = "Third Person",
                thumbnailName = "third_person",
                description = "My 3rd person game",
                projectVersion = "1.2.3",
                defaultMap = "ThirdPersonMap",
                renderingBackend = "OpenGL ES 3.0",
                targetPlatform = "Android Tablet",
                graphicsQuality = "High (Recommended)",
                templateId = "THIRD_PERSON",
                createdAt = 1_749_999_000_000L,
                status = "Ready",
                schemaVersion = 1,
            )
            assertTrue(repo.saveProjects(listOf(item)))
            val reloaded = SettingsRepository(filesDir = tempDir).loadProjects()
            assertEquals(listOf(item), reloaded)

            // Backward compatibility with legacy minimal JSON
            File(tempDir, "asta_projects.json").writeText(
                """[{"id":"old_1","name":"LegacyProj","path":"Internal/projects/LegacyProj.asta"}]"""
            )
            val legacyLoaded = SettingsRepository(filesDir = tempDir).loadProjects()
            assertEquals(1, legacyLoaded?.size)
            assertEquals("LegacyProj", legacyLoaded?.first()?.name)
            assertEquals("OpenGL ES 3.0", legacyLoaded?.first()?.renderingBackend)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun viewModelProjectBrowserNavigationAndManagementWork() {
        val tempRoot = createTempDirectory("asta_vm_pb_test").toFile()
        try {
            val vm = EditorViewModel()
            vm.attachProjectsRoot(tempRoot)

            vm.openProjectBrowser(ProjectBrowserCategory.GAMES)
            assertTrue(vm.uiState.value.showProjectBrowser)
            assertEquals(ProjectBrowserCategory.GAMES, vm.uiState.value.projectBrowserDraft.category)

            vm.selectProjectCategory(ProjectBrowserCategory.FILM_VIDEO)
            assertEquals(ProjectBrowserCategory.FILM_VIDEO, vm.uiState.value.projectBrowserDraft.category)
            assertEquals(ProjectTemplateId.CINEMATIC, vm.uiState.value.projectBrowserDraft.selectedTemplateId)

            vm.navigateProjectBrowserBack()
            assertEquals(ProjectBrowserCategory.GAMES, vm.uiState.value.projectBrowserDraft.category)

            vm.setMyProjectsSearchQuery("foo")
            vm.setMyProjectsSortMode(ProjectSortMode.NAME_ASC)
            vm.setMyProjectsVersionFilter(ASTA_CURRENT_ENGINE_VERSION)
            vm.setMyProjectsViewMode(ProjectViewMode.LIST)
            assertEquals("foo", vm.uiState.value.myProjectsSearchQuery)
            assertEquals(ProjectSortMode.NAME_ASC, vm.uiState.value.myProjectsSortMode)
            assertEquals(ProjectViewMode.LIST, vm.uiState.value.myProjectsViewMode)

            vm.openOpenProjectDialog()
            assertTrue(vm.uiState.value.showOpenProjectDialog)
            vm.closeOpenProjectDialog()
            assertFalse(vm.uiState.value.showOpenProjectDialog)

            vm.closeProjectBrowser()
            assertFalse(vm.uiState.value.showProjectBrowser)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun tabletLandscapeProjectBrowserUiRendersAndDisablesCreateForUnavailableTemplate() {
        val tempRoot = createTempDirectory("asta_ui_pb_test").toFile()
        try {
            val vm = EditorViewModel()
            vm.attachProjectsRoot(tempRoot)
            vm.openProjectBrowser(ProjectBrowserCategory.GAMES)

            composeRule.setContent {
                val state by vm.uiState.collectAsState()
                AstaEngineTheme {
                    ProjectBrowserScreen(
                        uiState = state,
                        viewModel = vm,
                        onImportProjectClicked = {},
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("project_browser_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("project_category_games").assertIsDisplayed()
            composeRule.onNodeWithTag("template_card_blank").assertIsDisplayed()
            composeRule.onNodeWithTag("browser_project_name_input").assertIsDisplayed()
            composeRule.onNodeWithTag("browser_browse_button").assertIsDisplayed()
            composeRule.onNodeWithTag("browser_create_button").assertIsEnabled()

            // Switch to Architecture category (unavailable templates) and verify Create is disabled
            composeRule.onNodeWithTag("project_category_architecture").performClick()
            composeRule.waitForIdle()
            assertEquals(ProjectBrowserCategory.ARCHITECTURE, vm.uiState.value.projectBrowserDraft.category)
            assertNull(vm.uiState.value.projectBrowserError)
            composeRule.onNodeWithTag("browser_create_button").assertIsNotEnabled()
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
