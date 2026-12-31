package com.example.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Debug
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.CloudRemoteConfigState
import com.example.engine.EngineReleaseNoteUi
import com.example.engine.FirebaseAuthHelper
import com.example.engine.FirebaseRepository
import com.example.engine.OperationType
import com.example.engine.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.engine.ActorMobility
import com.example.engine.AnimClipUi
import com.example.engine.AnimInterpModeUi
import com.example.engine.AssetDatabase
import com.example.engine.AssetRecordUi
import com.example.engine.AstaGLTextureView
import com.example.engine.AstaNativeBridge
import com.example.engine.BlueprintActionCommand
import com.example.engine.BlueprintAssetUi
import com.example.engine.BlueprintNodeType
import com.example.engine.BlueprintNodeUi
import com.example.engine.BlueprintRuntime
import com.example.engine.BoneUi
import com.example.engine.CameraViewPreset
import com.example.engine.ComponentTypeUi
import com.example.engine.ContentBrowserRepository
import com.example.engine.CustomAnimClipData
import com.example.engine.DockSlot
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EditorWindowId
import com.example.engine.EntityType
import com.example.engine.EnvironmentStateUi
import com.example.engine.ExponentialHeightFogUi
import com.example.engine.GizmoAxisLock
import com.example.engine.GpuStressTestSuite
import com.example.engine.GltfImporter
import com.example.engine.ImportedAssetKind
import com.example.engine.KeyframeUi
import com.example.engine.LightKindUi
import com.example.engine.MaterialUi
import com.example.engine.OutputLogEntryUi
import com.example.engine.PerformanceTracker
import com.example.engine.ProjectionMode
import com.example.engine.RenderMode
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.SceneUndoSnapshot
import com.example.engine.ShadowQuality
import com.example.engine.SkyAtmosphereUi
import com.example.engine.SnapSettingsUi
import com.example.engine.SoakCheckpoint
import com.example.engine.StressRunStatus
import com.example.engine.StressStageKind
import com.example.engine.StressStageResult
import com.example.engine.StressStageSpec
import com.example.engine.TransformTool
import com.example.engine.Vec3Data
import com.example.engine.VehiclePartRole
import com.example.engine.AnimBlueprintDef
import com.example.engine.AnimCondOp
import com.example.engine.AnimCondParam
import com.example.engine.AnimStateNodeDef
import com.example.engine.AnimTransitionDef
import com.example.engine.BoneTransformOverrideUi
import com.example.engine.CharacterAssetDef
import com.example.engine.CharacterBodyType
import com.example.engine.CharacterPartCategory
import com.example.engine.CharacterCameraModeUi
import com.example.engine.CharacterStudioMode
import com.example.engine.MobileControlsConfig
import com.example.engine.RetargetBoneMapping
import com.example.engine.RetargetConfigDef
import com.example.engine.RetargetValidationReport
import com.example.engine.SkeletonAssetDef
import com.example.engine.SkeletonBoneDef
import com.example.engine.SkeletonRetargetValidator
import com.example.engine.VehicleCameraModeUi
import com.example.engine.VolumetricCloudUi
import com.example.engine.WindowConfigUi
import com.example.engine.LauncherTab
import com.example.engine.ProjectItem
import com.example.engine.NewsCategory
import com.example.engine.NewsItemUi
import com.example.engine.NewsRepository
import com.example.engine.NewsSourceType
import com.example.engine.MarketplaceItemUi
import com.example.engine.DownloadItemUi
import com.example.engine.LauncherNotificationType
import com.example.engine.LauncherNotificationUi
import com.example.engine.LauncherSettingsUi
import com.example.engine.SampleCategory
import com.example.engine.SampleDownloadState
import com.example.engine.SampleInstallStatus
import com.example.engine.SampleProjectItem
import com.example.engine.SampleSceneLoaderType
import com.example.engine.SamplesRepository
import com.example.engine.SettingsRepository
import com.example.engine.SettingsSection
import com.example.engine.formatNewsDate
import com.example.engine.Asta10Serializers
import com.example.engine.AudioEngine
import com.example.engine.BlueprintCompiler
import com.example.engine.BuildManager
import com.example.engine.EnvironmentLightingUi
import com.example.engine.EnvironmentPresetUi
import com.example.engine.FoliageStateUi
import com.example.engine.FoliageTypeUi
import com.example.engine.LandscapePaintLayerUi
import com.example.engine.LandscapeStateUi
import com.example.engine.ProjectSettingsUi
import com.example.engine.TerrainBrushModeUi
import com.example.engine.WaterStateUi
import com.example.engine.WorldPartitionConfigUi
import com.example.engine.WorldStudioMode
import com.example.engine.ASTA_CURRENT_ENGINE_VERSION
import com.example.engine.ProjectBrowserCategory
import com.example.engine.ProjectBrowserDraft
import com.example.engine.ProjectCreationEngine
import com.example.engine.ProjectCreationResult
import com.example.engine.ProjectOptionsConfig
import com.example.engine.ProjectSortMode
import com.example.engine.ProjectTemplateDef
import com.example.engine.ProjectTemplateId
import com.example.engine.ProjectTemplates
import com.example.engine.ProjectTypeOption
import com.example.engine.ProjectViewMode
import com.example.engine.TemplateSceneSnapshot
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EditorViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val audioEngine: AudioEngine = AudioEngine()

    private var newsRepo: NewsRepository = NewsRepository()
    private var samplesRepo: SamplesRepository = SamplesRepository()
    private var settingsRepo: SettingsRepository = SettingsRepository()
    private var firebaseRepo: FirebaseRepository? = null
    private var authObserverJob: Job? = null
    private var personalCloudNewsJob: Job? = null

    init {
        loadLauncherData()
    }

    private fun loadLauncherData() {
        val news = NewsRepository.sortNewestFirst(NewsRepository.defaultSampleNews())
        val releases = FirebaseRepository.defaultReleaseCatalog01To011()
        val market = listOf(
            MarketplaceItemUi("m1", "Sci-Fi Industrial Pack", "Environments", "Free", 4.9f, "Complete sci-fi industrial asset bundle with PBR materials and 4K textures.", true),
            MarketplaceItemUi("m2", "Low Poly Vehicle Pack", "Vehicles", "$14.99", 4.8f, "12 fully rigged vehicles with physics setup and wheel rotation animation clips.", false),
            MarketplaceItemUi("m3", "Fantasy Medieval Castle", "Environments", "$29.99", 4.9f, "Epic castle asset kit with modular walls, towers, and lighting props.", false),
            MarketplaceItemUi("m4", "Procedural Sky & Weather", "Blueprints", "Free", 4.7f, "Dynamic skybox blueprint with real-time sun rotation and volumetric cloud simulation.", true),
        )
        val downloads = emptyList<DownloadItemUi>()
        _uiState.update {
            it.copy(
                projects = emptyList(),
                newsItems = news,
                samplesList = samplesRepo.getCompatibleSamples(),
                marketplaceItems = market,
                downloadsList = downloads,
                engineReleasesCatalog = releases,
            )
        }
    }

    fun setLauncherTab(tab: LauncherTab) = _uiState.update { it.copy(launcherTab = tab) }

    fun openProject(project: ProjectItem) {
        val loadedSnapshot = ProjectCreationEngine.loadProjectScene(project)
        val now = System.currentTimeMillis()
        val updatedProject = project.copy(lastModified = now)
        val updatedProjects = _uiState.value.projects.map {
            if (it.id == project.id) updatedProject else it
        }
        if (loadedSnapshot != null) {
            applyTemplateSnapshot(loadedSnapshot, project.name)
        }
        val existedInLibrary = _uiState.value.projects.any { p -> p.id == project.id }
        _uiState.update {
            it.copy(
                projects = if (existedInLibrary) updatedProjects else it.projects,
                activeProjectItem = updatedProject,
                showProjectBrowser = false,
                showOpenProjectDialog = false,
                showNewProjectDialog = false,
                isInLauncher = false,
                currentSceneName = project.name,
                statusMessage = "Opened project: ${project.name}",
            )
        }
        if (project.templateId.equals(ProjectTemplateId.VEHICLE.code, ignoreCase = true) && glView != null) {
            loadVehicleValidationScene()
        }
        if (existedInLibrary) {
            persistProjectsIfEnabled(updatedProjects)
        }
    }

    private fun applyTemplateSnapshot(snapshot: TemplateSceneSnapshot, projectName: String) {
        val firstEntId = snapshot.entities.firstOrNull {
            it.characterEnabled || it.vehicleEnabled || it.type == EntityType.PLAYER_START
        }?.id ?: snapshot.entities.firstOrNull()?.id ?: 0
        _uiState.update {
            it.copy(
                currentSceneName = snapshot.sceneName.ifBlank { projectName },
                entities = snapshot.entities,
                materials = snapshot.materials,
                selectedEntityId = firstEntId,
                multiSelectIds = if (firstEntId > 0) setOf(firstEntId) else emptySet(),
                ambientColor = snapshot.ambientColor,
                ambientIntensity = snapshot.ambientIntensity,
                savedAmbientIntensityBeforeMute = snapshot.ambientIntensity,
                shadowQuality = snapshot.shadowQuality,
                environment = snapshot.environment,
                waterState = snapshot.waterState,
                worldPartition = snapshot.worldPartition,
                terrainEnabled = snapshot.landscapeEnabled || it.terrainEnabled,
                landscapeState = it.landscapeState.copy(enabled = snapshot.landscapeEnabled),
                vehicleCameraMode = snapshot.vehicleCameraMode,
                cameraPreset = snapshot.cameraPreset,
                isPlaying = false,
                isDirty = false,
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetShadowQuality(snapshot.shadowQuality.resolution)
            AstaNativeBridge.nativeSetAmbientLighting(
                snapshot.ambientColor.x,
                snapshot.ambientColor.y,
                snapshot.ambientColor.z,
                snapshot.ambientIntensity,
            )
            AstaNativeBridge.nativeSetTerrainEnabled(snapshot.landscapeEnabled)
            if (snapshot.vehicleCameraMode != VehicleCameraModeUi.EDITOR_ORBIT) {
                AstaNativeBridge.nativeSetVehicleCameraMode(snapshot.vehicleCameraMode.nativeValue)
            }
        }
    }

    fun returnToLauncher() {
        _uiState.update {
            it.copy(
                isInLauncher = true,
                statusMessage = "Returned to ASTA ENGINE LAUNCHER",
            )
        }
    }

    fun setShowNewProjectDialog(show: Boolean) {
        if (show) {
            openProjectBrowser(ProjectBrowserCategory.GAMES)
        } else {
            _uiState.update { it.copy(showNewProjectDialog = false, showProjectBrowser = false) }
        }
    }
    fun setShowImportProjectDialog(show: Boolean) = _uiState.update { it.copy(showImportProjectDialog = show) }
    fun setDeletingProject(project: ProjectItem?) = _uiState.update { it.copy(deletingProject = project) }

    fun requestDeleteProject(project: ProjectItem) {
        if (_uiState.value.launcherSettings.confirmBeforeDeletingProjects) {
            setDeletingProject(project)
        } else {
            confirmDeleteProject(project)
        }
    }

    fun requestExitLauncher(onConfirmedImmediateExit: () -> Unit) {
        if (_uiState.value.launcherSettings.confirmBeforeExiting) {
            _uiState.update { it.copy(showExitConfirmationDialog = true) }
        } else {
            onConfirmedImmediateExit()
        }
    }

    fun dismissExitConfirmation() = _uiState.update { it.copy(showExitConfirmationDialog = false) }

    private fun persistProjectsIfEnabled(projects: List<ProjectItem>) {
        if (_uiState.value.launcherSettings.autoSaveProjectInfo) {
            viewModelScope.launch {
                settingsRepo.saveProjects(projects)
            }
        }
    }

    private var toastDismissJob: Job? = null
    private var systemNotificationDispatcher: ((LauncherNotificationUi) -> Boolean)? = null

    fun attachSystemNotificationDispatcher(dispatcher: (LauncherNotificationUi) -> Boolean) {
        systemNotificationDispatcher = dispatcher
    }

    fun dispatchLauncherNotification(
        type: LauncherNotificationType,
        title: String,
        message: String,
        forceShow: Boolean = false,
    ) {
        val s = _uiState.value.launcherSettings
        val allowed = forceShow || (s.enableNotifications && when (type) {
            LauncherNotificationType.NEWS -> s.notifyNews
            LauncherNotificationType.ENGINE_UPDATE -> s.notifyEngineUpdates && s.notifyWhenUpdatesAvailable
            LauncherNotificationType.DOWNLOAD_COMPLETED -> s.notifyDownloadCompleted && s.showDownloadNotifications
            LauncherNotificationType.NEW_FEATURE -> s.notifyNewFeatures
            LauncherNotificationType.SYSTEM -> true
        })
        if (!allowed) return
        val notif = LauncherNotificationUi(
            id = "notif_${System.currentTimeMillis()}",
            title = title,
            message = message,
            type = type,
        )
        // Post real Android OS notification if runtime permission & channels allow
        systemNotificationDispatcher?.invoke(notif)
        _uiState.update {
            it.copy(
                activeToastNotification = notif,
                notificationHistory = (listOf(notif) + it.notificationHistory).take(20),
            )
        }
        toastDismissJob?.cancel()
        toastDismissJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { state ->
                if (state.activeToastNotification?.id == notif.id) {
                    state.copy(activeToastNotification = null)
                } else state
            }
        }
    }

    fun dismissToastNotification() {
        toastDismissJob?.cancel()
        _uiState.update { it.copy(activeToastNotification = null) }
    }

    fun sendTestNotification() {
        dispatchLauncherNotification(
            type = LauncherNotificationType.NEW_FEATURE,
            title = "ASTA Notification Test",
            message = "Alerts are enabled and working according to your Settings.",
        )
    }

    fun createNewProject(name: String, templateType: String) {
        val cleanName = name.ifBlank { "NewProject" }
        val newProj = ProjectItem(
            id = "proj_${System.currentTimeMillis()}",
            name = cleanName,
            path = "${_uiState.value.launcherSettings.projectSavePath}/$cleanName.asta",
            engineVersion = "ASTA 0.6.5",
            lastModified = System.currentTimeMillis(),
            templateType = templateType,
            thumbnailName = "showcase",
        )
        newEmptyScene()
        val updatedProjects = listOf(newProj) + _uiState.value.projects
        _uiState.update {
            it.copy(
                projects = updatedProjects,
                showNewProjectDialog = false,
                isInLauncher = false,
                currentSceneName = cleanName,
                statusMessage = "Created new empty project $cleanName",
            )
        }
        persistProjectsIfEnabled(updatedProjects)
    }

    fun confirmDeleteProject(project: ProjectItem) {
        val deleteFromDisk = _uiState.value.deleteProjectFromDiskOption
        if (deleteFromDisk) {
            val rootDir = File(_uiState.value.projectsRootPath.ifBlank { ProjectCreationEngine.defaultProjectsRoot(null).path })
            ProjectCreationEngine.deleteProjectFromDisk(project, rootDir)
        }
        val updatedProjects = _uiState.value.projects.filter { p -> p.id != project.id }
        _uiState.update {
            it.copy(
                projects = updatedProjects,
                deletingProject = null,
                selectedExistingProjectId = if (it.selectedExistingProjectId == project.id) null else it.selectedExistingProjectId,
                statusMessage = "Deleted project ${project.name}",
            )
        }
        persistProjectsIfEnabled(updatedProjects)
    }

    fun setDeleteProjectFromDiskOption(deleteFromDisk: Boolean) = _uiState.update {
        it.copy(deleteProjectFromDiskOption = deleteFromDisk)
    }

    fun importProject(uri: Uri, displayName: String) {
        val imported = ProjectItem(
            id = "proj_${System.currentTimeMillis()}",
            name = displayName.substringBeforeLast('.'),
            path = "${_uiState.value.launcherSettings.projectSavePath}/$displayName",
            engineVersion = ASTA_CURRENT_ENGINE_VERSION,
            lastModified = System.currentTimeMillis(),
            templateType = "Imported Scene",
            thumbnailName = "blank",
        )
        val updatedProjects = listOf(imported) + _uiState.value.projects
        _uiState.update {
            it.copy(
                projects = updatedProjects,
                showImportProjectDialog = false,
                statusMessage = "Imported project $displayName successfully",
            )
        }
        persistProjectsIfEnabled(updatedProjects)
    }

    // ==================== ASTA 0.11 Professional Project Browser ====================

    private var managedProjectsRoot: File? = null

    fun attachProjectsRoot(filesDir: File) {
        val root = ProjectCreationEngine.defaultProjectsRoot(filesDir)
        if (!root.exists()) root.mkdirs()
        managedProjectsRoot = root
        _uiState.update { st ->
            val updatedDraft = if (st.projectBrowserDraft.projectLocation.isBlank()) {
                st.projectBrowserDraft.copy(projectLocation = root.path)
            } else st.projectBrowserDraft
            val template = ProjectTemplates.byId(updatedDraft.selectedTemplateId)
            val validation = ProjectCreationEngine.validateProject(
                updatedDraft.projectName,
                updatedDraft.projectLocation,
                st.projects,
                template,
            )
            val discovered = ProjectCreationEngine.scanProjectsDirectory(root)
            val merged = buildList {
                addAll(st.projects)
                discovered.forEach { d ->
                    if (none { it.path == d.path || it.id == d.id }) add(d)
                }
            }.sortedByDescending { it.lastModified }
            st.copy(
                projectsRootPath = root.path,
                projectBrowserDraft = updatedDraft,
                projectBrowserValidation = validation,
                projects = merged,
            )
        }
    }

    fun openProjectBrowser(initialCategory: ProjectBrowserCategory = ProjectBrowserCategory.GAMES) {
        val currentRoot = _uiState.value.projectsRootPath.ifBlank {
            ProjectCreationEngine.defaultProjectsRoot(null).also { it.mkdirs() }.path
        }
        val currentDraft = _uiState.value.projectBrowserDraft
        val initialTemplate = if (initialCategory == ProjectBrowserCategory.RECENT) {
            ProjectTemplates.byId(currentDraft.selectedTemplateId)
        } else {
            ProjectTemplates.forCategory(initialCategory).firstOrNull { it.isAvailable }
                ?: ProjectTemplates.forCategory(initialCategory).firstOrNull()
                ?: ProjectTemplates.byId(ProjectTemplateId.BLANK)
        }
        val nextDraft = currentDraft.copy(
            category = initialCategory,
            selectedTemplateId = initialTemplate.id,
            projectLocation = currentDraft.projectLocation.ifBlank { currentRoot },
            projectType = initialTemplate.defaultProjectType,
            options = applyTemplateDefaults(currentDraft.options, initialTemplate),
        )
        val validation = ProjectCreationEngine.validateProject(
            nextDraft.projectName,
            nextDraft.projectLocation,
            _uiState.value.projects,
            initialTemplate,
        )
        _uiState.update {
            it.copy(
                showProjectBrowser = true,
                showNewProjectDialog = false,
                projectBrowserDraft = nextDraft,
                projectBrowserValidation = validation,
                projectBrowserHistoryStack = emptyList(),
                projectBrowserError = null,
                isCreatingProject = false,
                projectCreationProgress = 0f,
                projectCreationStage = "",
                selectedExistingProjectId = it.selectedExistingProjectId ?: it.projects.firstOrNull()?.id,
            )
        }
    }

    fun closeProjectBrowser() {
        if (_uiState.value.isCreatingProject) return
        _uiState.update {
            it.copy(
                showProjectBrowser = false,
                projectBrowserError = null,
                projectBrowserHistoryStack = emptyList(),
            )
        }
    }

    fun navigateProjectBrowserBack() {
        if (_uiState.value.isCreatingProject) return
        val stack = _uiState.value.projectBrowserHistoryStack
        if (stack.isEmpty()) {
            closeProjectBrowser()
            return
        }
        val prevCategory = stack.last()
        val remaining = stack.dropLast(1)
        val targetTemplate = if (prevCategory == ProjectBrowserCategory.RECENT) {
            ProjectTemplates.byId(_uiState.value.projectBrowserDraft.selectedTemplateId)
        } else {
            ProjectTemplates.forCategory(prevCategory).firstOrNull { it.isAvailable }
                ?: ProjectTemplates.forCategory(prevCategory).firstOrNull()
                ?: ProjectTemplates.byId(ProjectTemplateId.BLANK)
        }
        val nextDraft = _uiState.value.projectBrowserDraft.copy(
            category = prevCategory,
            selectedTemplateId = targetTemplate.id,
            projectType = targetTemplate.defaultProjectType,
            options = applyTemplateDefaults(_uiState.value.projectBrowserDraft.options, targetTemplate),
        )
        val validation = ProjectCreationEngine.validateProject(
            nextDraft.projectName,
            nextDraft.projectLocation,
            _uiState.value.projects,
            targetTemplate,
        )
        _uiState.update {
            it.copy(
                projectBrowserDraft = nextDraft,
                projectBrowserValidation = validation,
                projectBrowserHistoryStack = remaining,
                projectBrowserError = null,
            )
        }
    }

    fun selectProjectCategory(category: ProjectBrowserCategory) {
        val st = _uiState.value
        if (st.projectBrowserDraft.category == category) return
        val nextStack = (st.projectBrowserHistoryStack + st.projectBrowserDraft.category).takeLast(12)
        val nextTemplate = if (category == ProjectBrowserCategory.RECENT) {
            ProjectTemplates.byId(st.projectBrowserDraft.selectedTemplateId)
        } else {
            ProjectTemplates.forCategory(category).firstOrNull { it.isAvailable }
                ?: ProjectTemplates.forCategory(category).firstOrNull()
                ?: ProjectTemplates.byId(ProjectTemplateId.BLANK)
        }
        val nextDraft = st.projectBrowserDraft.copy(
            category = category,
            selectedTemplateId = nextTemplate.id,
            projectType = nextTemplate.defaultProjectType,
            options = applyTemplateDefaults(st.projectBrowserDraft.options, nextTemplate),
        )
        val validation = ProjectCreationEngine.validateProject(
            nextDraft.projectName,
            nextDraft.projectLocation,
            st.projects,
            nextTemplate,
        )
        _uiState.update {
            it.copy(
                projectBrowserDraft = nextDraft,
                projectBrowserValidation = validation,
                projectBrowserHistoryStack = nextStack,
                projectBrowserError = null,
            )
        }
    }

    fun selectProjectTemplate(templateId: ProjectTemplateId) {
        val template = ProjectTemplates.byId(templateId)
        val st = _uiState.value
        val nextDraft = st.projectBrowserDraft.copy(
            selectedTemplateId = template.id,
            projectType = template.defaultProjectType,
            options = applyTemplateDefaults(st.projectBrowserDraft.options, template),
        )
        val validation = ProjectCreationEngine.validateProject(
            nextDraft.projectName,
            nextDraft.projectLocation,
            st.projects,
            template,
        )
        _uiState.update {
            it.copy(
                projectBrowserDraft = nextDraft,
                projectBrowserValidation = validation,
                projectBrowserError = null,
            )
        }
    }

    fun updateProjectBrowserDraft(transform: (ProjectBrowserDraft) -> ProjectBrowserDraft) {
        val st = _uiState.value
        val nextDraft = transform(st.projectBrowserDraft)
        val template = ProjectTemplates.byId(nextDraft.selectedTemplateId)
        val validation = ProjectCreationEngine.validateProject(
            nextDraft.projectName,
            nextDraft.projectLocation,
            st.projects,
            template,
        )
        _uiState.update {
            it.copy(
                projectBrowserDraft = nextDraft,
                projectBrowserValidation = validation,
                projectBrowserError = null,
            )
        }
    }

    fun updateProjectBrowserLocation(path: String) {
        val clean = path.trim()
        if (clean.isEmpty()) return
        updateProjectBrowserDraft { it.copy(projectLocation = clean) }
    }

    fun setSelectedExistingProject(projectId: String?) = _uiState.update {
        it.copy(selectedExistingProjectId = projectId)
    }

    fun createProjectFromBrowser() {
        val st = _uiState.value
        if (st.isCreatingProject) return
        val template = ProjectTemplates.byId(st.projectBrowserDraft.selectedTemplateId)
        val validation = ProjectCreationEngine.validateProject(
            st.projectBrowserDraft.projectName,
            st.projectBrowserDraft.projectLocation,
            st.projects,
            template,
        )
        if (!validation.isValid) {
            val err = validation.templateError
                ?: validation.nameError
                ?: validation.locationError
                ?: validation.duplicateError
                ?: "Please fix project configuration errors."
            _uiState.update {
                it.copy(projectBrowserValidation = validation, projectBrowserError = err)
            }
            return
        }

        _uiState.update {
            it.copy(
                isCreatingProject = true,
                projectCreationProgress = 0.05f,
                projectCreationStage = "Preparing project workspace...",
                projectBrowserError = null,
            )
        }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ProjectCreationEngine.createProject(
                    draft = st.projectBrowserDraft,
                    template = template,
                    existingProjects = st.projects,
                ) { progress, stage ->
                    _uiState.update {
                        it.copy(projectCreationProgress = progress, projectCreationStage = stage)
                    }
                }
            }
            when (result) {
                is ProjectCreationResult.Success -> {
                    val updatedProjects = listOf(result.projectItem) + _uiState.value.projects.filterNot { it.id == result.projectItem.id }
                    applyTemplateSnapshot(result.sceneSnapshot, result.projectItem.name)
                    _uiState.update {
                        it.copy(
                            projects = updatedProjects,
                            activeProjectItem = result.projectItem,
                            selectedExistingProjectId = result.projectItem.id,
                            showProjectBrowser = false,
                            showNewProjectDialog = false,
                            isCreatingProject = false,
                            projectCreationProgress = 1f,
                            projectCreationStage = "",
                            projectBrowserError = null,
                            isInLauncher = false,
                            statusMessage = "Created '${result.projectItem.name}' (${template.name})",
                        )
                    }
                    persistProjectsIfEnabled(updatedProjects)
                    if (template.id == ProjectTemplateId.VEHICLE && glView != null) {
                        loadVehicleValidationScene()
                    }
                }
                is ProjectCreationResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isCreatingProject = false,
                            projectCreationProgress = 0f,
                            projectCreationStage = "",
                            projectBrowserValidation = result.validation ?: it.projectBrowserValidation,
                            projectBrowserError = result.errorMessage,
                            statusMessage = result.errorMessage,
                        )
                    }
                }
            }
        }
    }

    fun importProjectFromContentUri(context: android.content.Context, uri: Uri, displayName: String) {
        val root = managedProjectsRoot ?: File(
            _uiState.value.projectsRootPath.ifBlank { ProjectCreationEngine.defaultProjectsRoot(context.filesDir).path }
        )
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ProjectCreationEngine.importFromUri(
                    context = context,
                    uri = uri,
                    displayName = displayName,
                    projectsRoot = root,
                    existingProjects = _uiState.value.projects,
                )
            }
            when (result) {
                is ProjectCreationResult.Success -> {
                    val updated = listOf(result.projectItem) + _uiState.value.projects
                    _uiState.update {
                        it.copy(
                            projects = updated,
                            selectedExistingProjectId = result.projectItem.id,
                            projectBrowserError = null,
                            statusMessage = "Imported project '${result.projectItem.name}'",
                        )
                    }
                    persistProjectsIfEnabled(updated)
                }
                is ProjectCreationResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            projectBrowserError = result.errorMessage,
                            statusMessage = result.errorMessage,
                        )
                    }
                }
            }
        }
    }

    fun openOpenProjectDialog() = _uiState.update {
        it.copy(
            showOpenProjectDialog = true,
            selectedExistingProjectId = it.selectedExistingProjectId ?: it.projects.firstOrNull()?.id,
        )
    }

    fun closeOpenProjectDialog() = _uiState.update { it.copy(showOpenProjectDialog = false) }

    fun setMyProjectsSearchQuery(query: String) = _uiState.update { it.copy(myProjectsSearchQuery = query) }
    fun setMyProjectsSortMode(mode: ProjectSortMode) = _uiState.update { it.copy(myProjectsSortMode = mode) }
    fun setMyProjectsVersionFilter(version: String) = _uiState.update { it.copy(myProjectsVersionFilter = version) }
    fun setMyProjectsViewMode(mode: ProjectViewMode) = _uiState.update { it.copy(myProjectsViewMode = mode) }

    fun startRenameProject(project: ProjectItem?) = _uiState.update { it.copy(renamingProjectTarget = project) }
    fun commitRenameProject(project: ProjectItem, newName: String): String? {
        val result = ProjectCreationEngine.renameProject(project, newName, _uiState.value.projects)
        return result.fold(
            onSuccess = { renamed ->
                val updated = _uiState.value.projects.map { if (it.id == project.id) renamed else it }
                _uiState.update {
                    it.copy(
                        projects = updated,
                        renamingProjectTarget = null,
                        activeProjectItem = if (it.activeProjectItem?.id == project.id) renamed else it.activeProjectItem,
                        statusMessage = "Renamed project to '${renamed.name}'",
                    )
                }
                persistProjectsIfEnabled(updated)
                null
            },
            onFailure = { err -> err.message ?: "Failed to rename project" },
        )
    }

    fun startDuplicateProject(project: ProjectItem?) = _uiState.update { it.copy(duplicatingProjectTarget = project) }
    fun commitDuplicateProject(project: ProjectItem, newName: String): String? {
        val result = ProjectCreationEngine.duplicateProject(project, newName, _uiState.value.projects)
        return result.fold(
            onSuccess = { dup ->
                val updated = listOf(dup) + _uiState.value.projects
                _uiState.update {
                    it.copy(
                        projects = updated,
                        duplicatingProjectTarget = null,
                        selectedExistingProjectId = dup.id,
                        statusMessage = "Duplicated project as '${dup.name}'",
                    )
                }
                persistProjectsIfEnabled(updated)
                null
            },
            onFailure = { err -> err.message ?: "Failed to duplicate project" },
        )
    }

    fun openProjectSettingsDialog(project: ProjectItem) = _uiState.update {
        it.copy(editingProjectSettingsTarget = project)
    }

    fun closeProjectSettingsDialog() = _uiState.update {
        it.copy(editingProjectSettingsTarget = null)
    }

    fun saveProjectSettingsFor(original: ProjectItem, updated: ProjectItem): String? {
        val res = ProjectCreationEngine.updateProjectSettings(original, updated)
        return res.fold(
            onSuccess = { saved ->
                val nextList = _uiState.value.projects.map { if (it.id == original.id) saved else it }
                _uiState.update {
                    it.copy(
                        projects = nextList,
                        editingProjectSettingsTarget = null,
                        activeProjectItem = if (it.activeProjectItem?.id == original.id) saved else it.activeProjectItem,
                        statusMessage = "Saved project settings for '${saved.name}'",
                    )
                }
                persistProjectsIfEnabled(nextList)
                null
            },
            onFailure = { it.message ?: "Failed to save project settings" },
        )
    }

    fun inspectProjectFolder(project: ProjectItem) {
        val tree = ProjectCreationEngine.readProjectDirectoryTree(project)
        _uiState.update {
            it.copy(
                inspectingProjectFolderTarget = project,
                inspectedProjectTree = tree,
            )
        }
    }

    fun closeInspectProjectFolder() = _uiState.update {
        it.copy(inspectingProjectFolderTarget = null, inspectedProjectTree = emptyList())
    }

    private fun applyTemplateDefaults(
        current: ProjectOptionsConfig,
        template: ProjectTemplateDef,
    ): ProjectOptionsConfig = current.copy(
        blueprintSupport = template.defaultBlueprintSupport,
        cppSupport = template.defaultCppSupport,
        starterContent = template.defaultStarterContent,
        defaultLighting = template.defaultLighting,
        defaultCharacter = template.defaultCharacter,
        defaultEnvironment = template.defaultEnvironment,
    )

    fun updateLauncherSettings(newSettings: LauncherSettingsUi) {
        _uiState.update { it.copy(launcherSettings = newSettings, statusMessage = "Settings saved") }
        viewModelScope.launch {
            settingsRepo.saveSettings(newSettings)
        }
    }

    fun attachSettingsRepository(repository: SettingsRepository) {
        settingsRepo = repository
        viewModelScope.launch {
            val loaded = settingsRepo.loadSettings()
            val cacheBytes = settingsRepo.measureDownloadCacheBytes()
            val storage = settingsRepo.getStorageInfo()
            val savedProjects = if (loaded.autoSaveProjectInfo) settingsRepo.loadProjects() else null
            _uiState.update {
                it.copy(
                    launcherSettings = loaded,
                    downloadCacheBytes = cacheBytes,
                    storageStats = storage,
                    projects = savedProjects ?: it.projects,
                )
            }
            // Auto-check updates on startup if enabled and stale (>12 hours)
            val twelveHoursMs = 12L * 3600L * 1000L
            if (loaded.autoCheckUpdates && System.currentTimeMillis() - loaded.lastUpdateCheckTimestamp > twelveHoursMs) {
                checkForEngineUpdates()
            }
        }
    }

    fun refreshSettingsStorageStats() {
        viewModelScope.launch {
            val cacheBytes = settingsRepo.measureDownloadCacheBytes()
            val storage = settingsRepo.getStorageInfo()
            _uiState.update { it.copy(downloadCacheBytes = cacheBytes, storageStats = storage) }
        }
    }

    fun setActiveSettingsSection(section: SettingsSection) = _uiState.update {
        it.copy(activeSettingsSection = section)
    }

    fun resetLauncherSettings() {
        viewModelScope.launch {
            val defaults = settingsRepo.resetDefaults()
            _uiState.update {
                it.copy(launcherSettings = defaults, statusMessage = "Settings reset to defaults")
            }
        }
    }

    fun clearLauncherDownloadCache() {
        viewModelScope.launch {
            val freed = settingsRepo.clearDownloadCache()
            val remainingCache = settingsRepo.measureDownloadCacheBytes()
            val storage = settingsRepo.getStorageInfo()
            _uiState.update {
                it.copy(
                    downloadCacheBytes = remainingCache,
                    storageStats = storage,
                    statusMessage = "Cleared ${SettingsRepository.formatBytes(freed)} from download cache",
                )
            }
        }
    }

    fun addEngineInstallLocation(path: String) {
        val clean = path.trim()
        if (clean.isEmpty()) return
        val current = _uiState.value.launcherSettings
        if (current.additionalInstallLocations.contains(clean) || current.engineInstallDir == clean) return
        updateLauncherSettings(
            current.copy(additionalInstallLocations = current.additionalInstallLocations + clean)
        )
    }

    fun removeEngineInstallLocation(path: String) {
        val current = _uiState.value.launcherSettings
        updateLauncherSettings(
            current.copy(additionalInstallLocations = current.additionalInstallLocations.filterNot { it == path })
        )
    }

    fun clearRecentProjects() {
        _uiState.update {
            it.copy(
                projects = emptyList(),
                statusMessage = "Cleared recent projects list",
            )
        }
        persistProjectsIfEnabled(emptyList())
    }

    fun checkForEngineUpdates() {
        if (_uiState.value.isCheckingEngineUpdates) return
        _uiState.update { it.copy(isCheckingEngineUpdates = true) }
        viewModelScope.launch {
            val repo = firebaseRepo
            if (repo != null) {
                val online = repo.isNetworkAvailable()
                val rcResult = repo.fetchAndCacheRemoteConfig()
                val rc = rcResult.getOrDefault(repo.loadCachedRemoteConfig())
                val releases = repo.fetchEngineReleases().getOrDefault(repo.loadCachedOrDefaultReleases())
                val now = System.currentTimeMillis()
                val formatted = formatNewsDate(now)
                val cacheLabel = if (online && !rc.fromCache) {
                    "Firebase Remote Config · ${rc.releaseChannel}"
                } else {
                    "Offline Cache · ${rc.releaseChannel}"
                }
                val msg = "Latest Cloud Version: ${rc.latestEngineVersion} (checked $formatted · $cacheLabel)"
                val updated = _uiState.value.launcherSettings.copy(
                    lastUpdateCheckTimestamp = now,
                    lastUpdateCheckMessage = msg,
                )
                _uiState.update {
                    it.copy(
                        launcherSettings = updated,
                        cloudRemoteConfig = rc,
                        engineReleasesCatalog = releases,
                        isNetworkOnline = online,
                        isCheckingEngineUpdates = false,
                        statusMessage = msg,
                    )
                }
                settingsRepo.saveSettings(updated)
                dispatchLauncherNotification(
                    type = LauncherNotificationType.ENGINE_UPDATE,
                    title = "ASTA Cloud Updates",
                    message = "Latest release ${rc.latestEngineVersion} ($cacheLabel).",
                )
            } else {
                delay(250L)
                val now = System.currentTimeMillis()
                val formatted = formatNewsDate(now)
                val msg = "ASTA Engine 0.11 ready (checked $formatted · offline cache archive 0.1–0.11)"
                val updated = _uiState.value.launcherSettings.copy(
                    lastUpdateCheckTimestamp = now,
                    lastUpdateCheckMessage = msg,
                )
                _uiState.update {
                    it.copy(
                        launcherSettings = updated,
                        isCheckingEngineUpdates = false,
                        statusMessage = msg,
                    )
                }
                settingsRepo.saveSettings(updated)
                dispatchLauncherNotification(
                    type = LauncherNotificationType.ENGINE_UPDATE,
                    title = "Engine Update Check",
                    message = "ASTA Engine 0.11 archive (0.1–0.11) is loaded.",
                )
            }
        }
    }

    // ==================== ASTA ENGINE CLOUD (Firebase Auth, Remote Config, Releases) ====================

    fun attachFirebaseRepository(repository: FirebaseRepository) {
        firebaseRepo = repository
        val online = repository.isNetworkAvailable()
        val cachedConfig = repository.loadCachedRemoteConfig()
        val cachedReleases = repository.loadCachedOrDefaultReleases()
        val summary = repository.getCurrentUserSummary()

        _uiState.update {
            it.copy(
                isNetworkOnline = online,
                cloudRemoteConfig = cachedConfig,
                engineReleasesCatalog = cachedReleases,
                firebaseSignedIn = summary != null,
                firebaseUid = summary?.uid,
                firebaseUserName = summary?.displayName ?: "Asta Developer",
                firebaseUserEmail = summary?.email.orEmpty(),
                newsSyncStatus = when {
                    summary != null && online -> "Firebase Cloud Connected"
                    summary != null -> "Firebase Cloud (Offline Cache)"
                    online -> "Local · Sign in for Cloud"
                    else -> "Offline Cache Active"
                },
            )
        }

        // Fetch Remote Config & release archive updates on launch when internet is available
        syncCloudConfigAndReleases()

        authObserverJob?.cancel()
        authObserverJob = viewModelScope.launch {
            repository.observeAuthState().collect { user ->
                if (user != null) {
                    val userSummary = repository.getCurrentUserSummary()
                    val isOnlineNow = repository.isNetworkAvailable()
                    _uiState.update {
                        it.copy(
                            firebaseSignedIn = true,
                            firebaseUid = user.uid,
                            firebaseUserName = userSummary?.displayName ?: "Asta Developer",
                            firebaseUserEmail = userSummary?.email.orEmpty(),
                            isNetworkOnline = isOnlineNow,
                            cloudErrorMessage = null,
                            newsSyncStatus = if (isOnlineNow) "Firebase Cloud Connected" else "Firebase Cloud (Offline Cache)",
                        )
                    }
                    repository.syncUserProfile(
                        preferredChannel = _uiState.value.cloudRemoteConfig.releaseChannel,
                        engineVersion = ASTA_CURRENT_ENGINE_VERSION,
                    )
                    startPersonalCloudNewsObserver(repository, user.uid)
                    syncCloudConfigAndReleases()
                    if (_uiState.value.cloudRemoteConfig.newsSyncEnabled && isOnlineNow) {
                        syncNewsFromFirebase()
                    }
                } else {
                    personalCloudNewsJob?.cancel()
                    personalCloudNewsJob = null
                    val isOnlineNow = repository.isNetworkAvailable()
                    _uiState.update {
                        it.copy(
                            firebaseSignedIn = false,
                            firebaseUid = null,
                            firebaseUserName = "Asta Developer",
                            firebaseUserEmail = "",
                            isNetworkOnline = isOnlineNow,
                            newsSyncStatus = if (isOnlineNow) "Local · Sign in for Cloud" else "Offline Cache Active",
                        )
                    }
                }
            }
        }
    }

    private fun startPersonalCloudNewsObserver(repository: FirebaseRepository, expectedUid: String) {
        personalCloudNewsJob?.cancel()
        personalCloudNewsJob = viewModelScope.launch {
            repository.observePersonalCloudNews()
                .catch { err ->
                    val firestoreError = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && err is CancellationException) throw err
                    if (repository.currentUser?.uid == expectedUid) {
                        val rootErr = firestoreError ?: err
                        handleFirestoreError(rootErr, OperationType.LIST, "users/$expectedUid/news")
                        _uiState.update {
                            it.copy(cloudErrorMessage = rootErr.localizedMessage ?: "Cloud news stream unavailable")
                        }
                    }
                }
                .collect { cloudItems ->
                    if (cloudItems.isNotEmpty() && repository.currentUser?.uid == expectedUid) {
                        val current = _uiState.value.newsItems
                        val merged = NewsRepository.sortNewestFirst(
                            (cloudItems + current).distinctBy { it.id }
                        )
                        _uiState.update { it.copy(newsItems = merged) }
                    }
                }
        }
    }

    fun trySilentCloudSignIn(context: Context) {
        val repo = firebaseRepo ?: return
        if (!repo.isNetworkAvailable()) return
        FirebaseAuthHelper.attemptAutoSignIn(
            context = context,
            onAuthSuccess = {
                _uiState.update { it.copy(isAuthenticatingCloud = false, cloudErrorMessage = null) }
            },
            onUnauthenticated = {
                _uiState.update { it.copy(isAuthenticatingCloud = false) }
            },
            scope = viewModelScope,
        )
    }

    fun signInWithGoogle(context: Context) {
        if (_uiState.value.isAuthenticatingCloud) return
        _uiState.update { it.copy(isAuthenticatingCloud = true, cloudErrorMessage = null) }
        FirebaseAuthHelper.onGoogleSignInClicked(
            context = context,
            onAuthSuccess = {
                _uiState.update {
                    it.copy(
                        isAuthenticatingCloud = false,
                        cloudErrorMessage = null,
                        statusMessage = "Signed in to ASTA Cloud",
                    )
                }
            },
            onAuthError = { msg ->
                _uiState.update {
                    it.copy(
                        isAuthenticatingCloud = false,
                        cloudErrorMessage = msg,
                        statusMessage = msg,
                    )
                }
            },
            scope = viewModelScope,
            onAuthCancelled = {
                _uiState.update { it.copy(isAuthenticatingCloud = false) }
            },
        )
    }

    fun signOutFromCloud(context: Context) {
        personalCloudNewsJob?.cancel()
        personalCloudNewsJob = null
        FirebaseAuthHelper.signOut(
            context = context,
            scope = viewModelScope,
            onSignOutComplete = {
                _uiState.update {
                    it.copy(
                        firebaseSignedIn = false,
                        firebaseUid = null,
                        firebaseUserName = "Asta Developer",
                        firebaseUserEmail = "",
                        statusMessage = "Signed out of ASTA Cloud (offline cache retained)",
                    )
                }
            },
        )
    }

    fun syncCloudConfigAndReleases() {
        val repo = firebaseRepo ?: return
        if (_uiState.value.isRemoteConfigSyncing) return
        _uiState.update { it.copy(isRemoteConfigSyncing = true) }
        viewModelScope.launch {
            val online = repo.isNetworkAvailable()
            val config = repo.fetchAndCacheRemoteConfig().getOrDefault(repo.loadCachedRemoteConfig())
            val releases = repo.fetchEngineReleases().getOrDefault(repo.loadCachedOrDefaultReleases())
            _uiState.update {
                it.copy(
                    isNetworkOnline = online,
                    cloudRemoteConfig = config,
                    engineReleasesCatalog = releases,
                    isRemoteConfigSyncing = false,
                )
            }
        }
    }

    suspend fun resolveNewsImageUrl(imageSource: String): String {
        val repo = firebaseRepo ?: return imageSource
        return repo.resolveStorageImageUrl(imageSource)
    }

    // ==================== Engine News & Updates Center ====================

    fun attachNewsRepository(repository: NewsRepository) {
        newsRepo = repository
        viewModelScope.launch {
            val loaded = newsRepo.loadNews()
            _uiState.update {
                it.copy(
                    newsItems = loaded,
                    newsSyncStatus = if (newsRepo.isRemoteSyncReady) "Firebase Cloud Connected" else "Local · Firebase Ready",
                )
            }
        }
    }

    fun openNewsDetail(item: NewsItemUi) = _uiState.update {
        it.copy(selectedNewsItem = item)
    }

    fun closeNewsDetail() = _uiState.update {
        it.copy(selectedNewsItem = null)
    }

    fun setShowAllNewsView(show: Boolean) = _uiState.update {
        it.copy(
            showAllNewsView = show,
            selectedNewsItem = if (!show) null else it.selectedNewsItem,
        )
    }

    fun setNewsCategoryFilter(category: NewsCategory?) = _uiState.update {
        it.copy(selectedNewsCategoryFilter = category)
    }

    fun openAddNewsDialog() = _uiState.update {
        it.copy(editingNewsItem = null, showNewsEditorDialog = true)
    }

    fun openEditNewsDialog(item: NewsItemUi) = _uiState.update {
        it.copy(editingNewsItem = item, showNewsEditorDialog = true)
    }

    fun closeNewsEditorDialog() = _uiState.update {
        it.copy(editingNewsItem = null, showNewsEditorDialog = false)
    }

    fun setDeletingNewsItem(item: NewsItemUi?) = _uiState.update {
        it.copy(deletingNewsItem = item)
    }

    fun saveNewsItem(
        existingId: String?,
        title: String,
        description: String,
        fullContent: String,
        category: NewsCategory,
        publishedAtMillis: Long,
        imageSource: String,
        author: String,
        isSample: Boolean,
        engineVersion: String? = null,
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val cleanDesc = description.trim().ifEmpty { cleanTitle }
        val cleanBody = fullContent.trim().ifEmpty { cleanDesc }
        val cleanAuthor = author.trim().ifEmpty { "ASTA Engine Team" }
        val item = NewsItemUi(
            id = existingId ?: "",
            title = cleanTitle,
            description = cleanDesc,
            fullContent = cleanBody,
            category = category,
            tag = category.badgeCode,
            publishedAtMillis = publishedAtMillis,
            date = formatNewsDate(publishedAtMillis),
            imageSource = imageSource.ifBlank { "preset:rendering" },
            isSample = isSample,
            author = cleanAuthor,
            sourceType = if (isSample) NewsSourceType.SAMPLE else NewsSourceType.LOCAL,
            engineVersion = engineVersion?.takeIf { it.isNotBlank() },
        )
        viewModelScope.launch {
            val updatedList = if (existingId == null) {
                newsRepo.addNews(item)
            } else {
                newsRepo.updateNews(item)
            }
            val refreshedDetail = if (existingId != null && _uiState.value.selectedNewsItem?.id == existingId) {
                updatedList.firstOrNull { it.id == existingId }
            } else {
                _uiState.value.selectedNewsItem
            }
            _uiState.update {
                it.copy(
                    newsItems = updatedList,
                    selectedNewsItem = refreshedDetail,
                    showNewsEditorDialog = false,
                    editingNewsItem = null,
                    statusMessage = if (existingId == null) "Published news: $cleanTitle" else "Updated news: $cleanTitle",
                )
            }
            if (existingId == null) {
                val notifType = if (category == NewsCategory.NEW_FEATURES) {
                    LauncherNotificationType.NEW_FEATURE
                } else {
                    LauncherNotificationType.NEWS
                }
                dispatchLauncherNotification(
                    type = notifType,
                    title = "Published: ${category.displayName}",
                    message = cleanTitle,
                )
            }
        }
    }

    fun confirmDeleteNewsItem(item: NewsItemUi) {
        viewModelScope.launch {
            val updatedList = newsRepo.deleteNews(item.id)
            _uiState.update {
                it.copy(
                    newsItems = updatedList,
                    deletingNewsItem = null,
                    selectedNewsItem = if (it.selectedNewsItem?.id == item.id) null else it.selectedNewsItem,
                    statusMessage = "Deleted news: ${item.title}",
                )
            }
        }
    }

    fun resetSampleNews() {
        viewModelScope.launch {
            val samples = newsRepo.restoreSampleNews()
            _uiState.update {
                it.copy(
                    newsItems = samples,
                    selectedNewsCategoryFilter = null,
                    statusMessage = "Loaded sample preview news",
                )
            }
        }
    }

    fun syncNewsFromFirebase() {
        if (_uiState.value.isSyncingNews) return
        _uiState.update { it.copy(isSyncingNews = true) }
        viewModelScope.launch {
            val repo = firebaseRepo
            val isOnline = repo?.isNetworkAvailable() ?: false
            val rc = repo?.fetchAndCacheRemoteConfig()?.getOrDefault(repo.loadCachedRemoteConfig())
                ?: _uiState.value.cloudRemoteConfig
            val releases = repo?.fetchEngineReleases()?.getOrDefault(repo.loadCachedOrDefaultReleases())
                ?: _uiState.value.engineReleasesCatalog
            val (items, msg) = newsRepo.syncFromRemote()
            _uiState.update {
                it.copy(
                    newsItems = items,
                    isSyncingNews = false,
                    isNetworkOnline = isOnline,
                    cloudRemoteConfig = rc,
                    engineReleasesCatalog = releases,
                    newsSyncStatus = when {
                        newsRepo.isRemoteSyncReady && isOnline -> "Firebase Synced"
                        newsRepo.isRemoteSyncReady -> "Offline Cache Active"
                        isOnline -> "Local · Sign in for Cloud"
                        else -> "Offline Cache Active"
                    },
                    statusMessage = msg,
                )
            }
        }
    }

    suspend fun importNewsCoverImage(uri: Uri): String? {
        return newsRepo.importImage(uri)
    }

    // ==================== ASTA Samples Center ====================

    private val activeDownloadJobs = mutableMapOf<String, Job>()

    fun attachSamplesRepository(repository: SamplesRepository) {
        samplesRepo = repository
        val compatible = samplesRepo.getCompatibleSamples()
        _uiState.update { it.copy(samplesList = compatible) }
        viewModelScope.launch {
            val savedStates = samplesRepo.loadDownloadedStates().toMutableMap()
            val restoredDownloads = mutableListOf<DownloadItemUi>()

            compatible.forEach { sample ->
                val doneState = savedStates[sample.id]
                if (doneState != null && doneState.status == SampleInstallStatus.DOWNLOADED) {
                    restoredDownloads.add(
                        DownloadItemUi(
                            id = "sample_dl_${sample.id}",
                            title = sample.name,
                            progress = 1f,
                            speed = "0 KB/s",
                            status = "Installed",
                            sampleId = sample.id,
                            downloadedBytes = doneState.archiveBytes,
                            totalBytes = doneState.archiveBytes,
                            sourceUrl = sample.remoteDownloadUrl,
                            filePath = doneState.localFilePath,
                        )
                    )
                } else {
                    val partialBytes = samplesRepo.findPartialDownloadBytes(sample)
                    if (partialBytes > 0L) {
                        savedStates[sample.id] = SampleDownloadState(
                            sampleId = sample.id,
                            status = SampleInstallStatus.PAUSED,
                            progress = 0f,
                            statusMessage = "Paused at ${SettingsRepository.formatBytes(partialBytes)}",
                            downloadedBytes = partialBytes,
                        )
                        restoredDownloads.add(
                            DownloadItemUi(
                                id = "sample_dl_${sample.id}",
                                title = sample.name,
                                progress = 0f,
                                speed = "0 KB/s",
                                status = "Paused",
                                sampleId = sample.id,
                                downloadedBytes = partialBytes,
                                sourceUrl = sample.remoteDownloadUrl,
                                isPaused = true,
                            )
                        )
                    }
                }
            }

            _uiState.update {
                it.copy(
                    sampleDownloadStates = savedStates,
                    downloadsList = restoredDownloads,
                )
            }

            // Auto-resume interrupted .part downloads when enabled in Settings
            if (_uiState.value.launcherSettings.autoResumeInterruptedDownloads) {
                compatible.filter { savedStates[it.id]?.status == SampleInstallStatus.PAUSED }
                    .forEach { downloadSample(it) }
            }
        }
    }

    fun openSampleDetail(sample: SampleProjectItem) = _uiState.update {
        it.copy(selectedSampleDetail = sample)
    }

    fun closeSampleDetail() = _uiState.update {
        it.copy(selectedSampleDetail = null)
    }

    fun setSampleSearchQuery(query: String) = _uiState.update {
        it.copy(sampleSearchQuery = query)
    }

    fun setSampleCategoryFilter(category: SampleCategory?) = _uiState.update {
        it.copy(selectedSampleCategory = category)
    }

    fun showCreateProjectFromSampleDialog(sample: SampleProjectItem?) = _uiState.update {
        it.copy(createProjectFromSampleTarget = sample)
    }

    fun downloadSample(sample: SampleProjectItem) {
        val current = _uiState.value.sampleDownloadStates[sample.id]
        if (current?.status == SampleInstallStatus.DOWNLOADING ||
            current?.status == SampleInstallStatus.VERIFYING
        ) {
            return
        }
        val speedLimit = _uiState.value.launcherSettings.downloadSpeedLimit
        val maxBytesPerSec = SettingsRepository.speedLimitBytesPerSec(speedLimit)
        val jobKey = "sample_dl_${sample.id}"

        activeDownloadJobs[jobKey]?.cancel()
        val job = viewModelScope.launch {
            try {
                val result = samplesRepo.downloadAndExtractSample(
                    sample = sample,
                    maxBytesPerSec = maxBytesPerSec,
                ) { progressState ->
                    _uiState.update { state ->
                        val updatedMap = state.sampleDownloadStates.toMutableMap().apply {
                            put(sample.id, progressState)
                        }
                        val dlEntry = DownloadItemUi(
                            id = jobKey,
                            title = sample.name,
                            progress = progressState.progress,
                            speed = when (progressState.status) {
                                SampleInstallStatus.DOWNLOADING -> SettingsRepository.formatSpeed(progressState.speedBytesPerSec)
                                SampleInstallStatus.VERIFYING -> "SHA-256"
                                else -> "0 KB/s"
                            },
                            status = when (progressState.status) {
                                SampleInstallStatus.DOWNLOADED -> "Installed"
                                SampleInstallStatus.VERIFYING -> "Verifying..."
                                SampleInstallStatus.DOWNLOADING -> "Downloading..."
                                SampleInstallStatus.PAUSED -> "Paused"
                                SampleInstallStatus.ERROR -> "Error"
                                else -> "Queued"
                            },
                            sampleId = sample.id,
                            downloadedBytes = progressState.downloadedBytes,
                            totalBytes = progressState.totalBytes,
                            sourceUrl = sample.remoteDownloadUrl,
                            filePath = progressState.localFilePath,
                            errorMessage = progressState.errorMessage,
                            isPaused = progressState.status == SampleInstallStatus.PAUSED,
                        )
                        val filteredDl = state.downloadsList.filterNot { it.id == jobKey }
                        state.copy(
                            sampleDownloadStates = updatedMap,
                            downloadsList = listOf(dlEntry) + filteredDl,
                            statusMessage = "${sample.name}: ${progressState.statusMessage}",
                        )
                    }
                }
                if (result.status == SampleInstallStatus.DOWNLOADED) {
                    refreshSettingsStorageStats()
                    dispatchLauncherNotification(
                        type = LauncherNotificationType.DOWNLOAD_COMPLETED,
                        title = "Download Complete",
                        message = "${sample.name} (${SettingsRepository.formatBytes(result.archiveBytes)}) verified and ready.",
                    )
                } else if (result.status == SampleInstallStatus.ERROR) {
                    _uiState.update {
                        it.copy(statusMessage = "Download failed: ${result.errorMessage ?: "Network error"}")
                    }
                }
            } finally {
                activeDownloadJobs.remove(jobKey)
            }
        }
        activeDownloadJobs[jobKey] = job
    }

    fun pauseSampleDownload(sampleId: String) {
        val jobKey = "sample_dl_$sampleId"
        activeDownloadJobs[jobKey]?.cancel()
        activeDownloadJobs.remove(jobKey)
    }

    fun resumeSampleDownload(sampleId: String) {
        val sample = _uiState.value.samplesList.firstOrNull { it.id == sampleId } ?: return
        downloadSample(sample)
    }

    fun cancelSampleDownload(sampleId: String) {
        val jobKey = "sample_dl_$sampleId"
        activeDownloadJobs[jobKey]?.cancel()
        activeDownloadJobs.remove(jobKey)
        val sample = _uiState.value.samplesList.firstOrNull { it.id == sampleId }
        if (sample != null) {
            samplesRepo.cancelAndDeletePartial(sample)
        }
        _uiState.update { state ->
            val updatedMap = state.sampleDownloadStates.toMutableMap().apply { remove(sampleId) }
            state.copy(
                sampleDownloadStates = updatedMap,
                downloadsList = state.downloadsList.filterNot { it.id == jobKey },
                statusMessage = "Cancelled download: ${sample?.name ?: sampleId}",
            )
        }
    }

    fun downloadCustomUrl(url: String, customTitle: String) {
        val trimmedUrl = url.trim()
        if (!SamplesRepository.isValidHttpUrl(trimmedUrl)) {
            _uiState.update { it.copy(statusMessage = "Invalid URL — use http:// or https://") }
            return
        }
        val title = customTitle.trim().ifBlank {
            trimmedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Custom Asset" }
        }
        val id = "custom_dl_${System.currentTimeMillis()}"
        val maxBytesPerSec = SettingsRepository.speedLimitBytesPerSec(_uiState.value.launcherSettings.downloadSpeedLimit)

        _uiState.update { state ->
            val initial = DownloadItemUi(
                id = id,
                title = title,
                progress = 0f,
                speed = "Connecting...",
                status = "Downloading...",
                sourceUrl = trimmedUrl,
            )
            state.copy(downloadsList = listOf(initial) + state.downloadsList)
        }

        val job = viewModelScope.launch {
            try {
                val res = samplesRepo.downloadCustomAsset(
                    id = id,
                    url = trimmedUrl,
                    displayTitle = title,
                    maxBytesPerSec = maxBytesPerSec,
                ) { dl, total, bps, _ ->
                    val frac = if (total > 0L) (dl.toFloat() / total.toFloat()).coerceIn(0f, 0.99f) else 0.35f
                    _uiState.update { state ->
                        val updated = state.downloadsList.map { item ->
                            if (item.id == id) {
                                item.copy(
                                    progress = frac,
                                    speed = SettingsRepository.formatSpeed(bps),
                                    status = "Downloading...",
                                    downloadedBytes = dl,
                                    totalBytes = total,
                                )
                            } else item
                        }
                        state.copy(downloadsList = updated)
                    }
                }
                res.onSuccess { file ->
                    refreshSettingsStorageStats()
                    _uiState.update { state ->
                        val updated = state.downloadsList.map { item ->
                            if (item.id == id) {
                                item.copy(
                                    progress = 1f,
                                    speed = "0 KB/s",
                                    status = "Installed",
                                    downloadedBytes = file.length(),
                                    totalBytes = file.length(),
                                    filePath = file.absolutePath,
                                )
                            } else item
                        }
                        state.copy(
                            downloadsList = updated,
                            statusMessage = "Downloaded ${file.name} (${SettingsRepository.formatBytes(file.length())})",
                        )
                    }
                    dispatchLauncherNotification(
                        type = LauncherNotificationType.DOWNLOAD_COMPLETED,
                        title = "Download Complete",
                        message = "${file.name} (${SettingsRepository.formatBytes(file.length())}) saved locally.",
                    )
                }.onFailure { err ->
                    _uiState.update { state ->
                        val updated = state.downloadsList.map { item ->
                            if (item.id == id) {
                                item.copy(
                                    speed = "0 KB/s",
                                    status = "Error",
                                    errorMessage = err.message ?: "Download failed",
                                )
                            } else item
                        }
                        state.copy(
                            downloadsList = updated,
                            statusMessage = "URL download failed: ${err.message}",
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { state ->
                    val updated = state.downloadsList.map { item ->
                        if (item.id == id) item.copy(speed = "0 KB/s", status = "Paused", isPaused = true) else item
                    }
                    state.copy(downloadsList = updated, statusMessage = "Paused: $title")
                }
            } finally {
                activeDownloadJobs.remove(id)
            }
        }
        activeDownloadJobs[id] = job
    }

    fun cancelDownloadItem(id: String) {
        activeDownloadJobs[id]?.cancel()
        activeDownloadJobs.remove(id)
        val item = _uiState.value.downloadsList.firstOrNull { it.id == id }
        if (item?.sampleId != null) {
            cancelSampleDownload(item.sampleId)
        } else {
            _uiState.update { state ->
                state.copy(
                    downloadsList = state.downloadsList.filterNot { it.id == id },
                    statusMessage = "Removed download item",
                )
            }
        }
    }

    fun removeDownloadedSample(sample: SampleProjectItem) {
        activeDownloadJobs["sample_dl_${sample.id}"]?.cancel()
        activeDownloadJobs.remove("sample_dl_${sample.id}")
        viewModelScope.launch {
            val updated = samplesRepo.deleteDownloadedSample(sample.id)
            refreshSettingsStorageStats()
            _uiState.update { state ->
                state.copy(
                    sampleDownloadStates = updated,
                    downloadsList = state.downloadsList.filterNot { it.id == "sample_dl_${sample.id}" },
                    statusMessage = "Removed local package: ${sample.name}",
                )
            }
        }
    }

    /**
     * Real end-to-end Create Project workflow:
     * 1. Ensures sample archive is downloaded, extracted & SHA-256 verified.
     * 2. Clones sample into an independent folder under filesDir/projects/<newId>/.
     * 3. Adds the new ProjectItem to My Projects.
     * 4. Opens the project straight inside ASTA ENGINE Editor with the matching native scene.
     */
    fun createProjectFromSample(sample: SampleProjectItem, customProjectName: String) {
        if (_uiState.value.isCreatingSampleProject) return
        _uiState.update { it.copy(isCreatingSampleProject = true) }
        viewModelScope.launch {
            val existingState = _uiState.value.sampleDownloadStates[sample.id]
            val ready = if (existingState?.status == SampleInstallStatus.DOWNLOADED) {
                existingState
            } else {
                val maxBps = SettingsRepository.speedLimitBytesPerSec(_uiState.value.launcherSettings.downloadSpeedLimit)
                samplesRepo.downloadAndExtractSample(sample, maxBytesPerSec = maxBps) { progressState ->
                    _uiState.update { state ->
                        val updatedMap = state.sampleDownloadStates.toMutableMap().apply {
                            put(sample.id, progressState)
                        }
                        state.copy(
                            sampleDownloadStates = updatedMap,
                            statusMessage = "${sample.name}: ${progressState.statusMessage}",
                        )
                    }
                }
            }

            if (ready.status != SampleInstallStatus.DOWNLOADED) {
                _uiState.update {
                    it.copy(
                        isCreatingSampleProject = false,
                        statusMessage = "Could not prepare sample: ${ready.errorMessage ?: "Download failed"}",
                    )
                }
                return@launch
            }

            val cloneResult = samplesRepo.createIndependentProject(sample, customProjectName)
            cloneResult.onSuccess { newProject ->
                val updatedProjects = listOf(newProject) + _uiState.value.projects
                _uiState.update { state ->
                    state.copy(
                        projects = updatedProjects,
                        isCreatingSampleProject = false,
                        createProjectFromSampleTarget = null,
                        selectedSampleDetail = null,
                        isInLauncher = false,
                        currentSceneName = newProject.name,
                        statusMessage = "Created project '${newProject.name}' from ${sample.name}",
                    )
                }
                persistProjectsIfEnabled(updatedProjects)
                // Launch the matching real native scene inside OpenGL ES 3.0 viewport
                when (sample.sceneLoaderType) {
                    SampleSceneLoaderType.GRAPHICS -> loadGraphicsValidationScene()
                    SampleSceneLoaderType.PHYSICS -> loadPhysicsValidationScene()
                    SampleSceneLoaderType.VEHICLE -> loadVehicleValidationScene()
                    SampleSceneLoaderType.ANIMATION -> loadAnimationValidationScene()
                    SampleSceneLoaderType.BLUEPRINT -> newEmptyScene()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCreatingSampleProject = false,
                        statusMessage = "Failed to create project: ${err.message}",
                    )
                }
            }
        }
    }

    fun setGameResolution(profile: com.example.engine.GameResolutionProfile) = _uiState.update {
        it.copy(gameResolution = profile, showGameResolutionMenu = false, statusMessage = "Target Resolution: ${profile.label} (${profile.width}x${profile.height})")
    }
    fun toggleGameResolutionMenu() = _uiState.update { it.copy(showGameResolutionMenu = !it.showGameResolutionMenu) }
    fun toggleGamePreviewMode() = _uiState.update {
        val next = !it.isGamePreviewMode
        it.copy(isGamePreviewMode = next, statusMessage = if (next) "Game Preview Mode (Target Resolution)" else "Standard Editor Viewport")
    }
    fun toggleOutlinerPanel() = _uiState.update { it.copy(showOutlinerPanel = !it.showOutlinerPanel) }
    fun toggleDetailsPanel() = _uiState.update { it.copy(showDetailsPanel = !it.showDetailsPanel) }
    fun togglePlaceActorsPanel() = _uiState.update { it.copy(showPlaceActorsPanel = !it.showPlaceActorsPanel) }
    fun setPlaceActorsCategory(cat: String) = _uiState.update { it.copy(placeActorsCategory = cat) }

    private val undoStack = ArrayDeque<SceneUndoSnapshot>()
    private val redoStack = ArrayDeque<SceneUndoSnapshot>()
    private val maxHistory = 25

    private var repo: ContentBrowserRepository? = null
    private var glView: AstaGLTextureView? = null
    private val perfTracker = PerformanceTracker()
    private var lastReportPath: String? = null
    private var stressJob: Job? = null

    private val customClipsCache = linkedMapOf<String, CustomAnimClipData>()
    private val entityCustomClipNames = linkedMapOf<Int, String>()

    private var logSequence = 0L

    fun attachEnvironment(repository: ContentBrowserRepository, viewportView: AstaGLTextureView?) {
        repo = repository
        glView = viewportView
        viewportView?.isMultiSelectMode = _uiState.value.multiSelectMode
        viewportView?.onSceneSync = { entities, materials, selectedId ->
            _uiState.update { state ->
                val prevEntById = state.entities.associateBy { it.id }
                val mergedEntities = entities.map { ent ->
                    val prev = prevEntById[ent.id]
                    val meta = importedEntityMetaCache[ent.id]
                    ent.copy(
                        characterMeshRef = meta?.characterMeshRef ?: prev?.characterMeshRef ?: ent.characterMeshRef,
                        characterSkeletonRef = meta?.characterSkeletonRef ?: prev?.characterSkeletonRef ?: ent.characterSkeletonRef,
                        characterAnimBlueprintRef = prev?.characterAnimBlueprintRef ?: ent.characterAnimBlueprintRef,
                        characterHiddenParts = prev?.characterHiddenParts ?: ent.characterHiddenParts,
                        characterAvailableParts = meta?.availableParts?.ifEmpty { prev?.characterAvailableParts.orEmpty() }
                            ?: prev?.characterAvailableParts ?: ent.characterAvailableParts,
                        characterMaterialSlotRefs = prev?.characterMaterialSlotRefs ?: ent.characterMaterialSlotRefs,
                        characterBodyType = meta?.characterBodyType ?: prev?.characterBodyType ?: ent.characterBodyType,
                        characterClothingRef = prev?.characterClothingRef ?: ent.characterClothingRef,
                        characterHairRef = prev?.characterHairRef ?: ent.characterHairRef,
                        characterHeadRef = prev?.characterHeadRef ?: ent.characterHeadRef,
                        characterBodyRef = prev?.characterBodyRef ?: ent.characterBodyRef,
                        characterMorphTargetNames = meta?.morphTargetNames?.ifEmpty { prev?.characterMorphTargetNames.orEmpty() }
                            ?: prev?.characterMorphTargetNames ?: ent.characterMorphTargetNames,
                        characterMorphTargetWeights = prev?.characterMorphTargetWeights ?: ent.characterMorphTargetWeights,
                        characterRootMotion = meta?.hasRootMotion ?: prev?.characterRootMotion ?: ent.characterRootMotion,
                        characterLodLevel = prev?.characterLodLevel ?: ent.characterLodLevel,
                        characterThumbnailPath = meta?.thumbnailPath?.ifBlank { prev?.characterThumbnailPath.orEmpty() }
                            ?: prev?.characterThumbnailPath ?: ent.characterThumbnailPath,
                        meshAssetRef = meta?.meshAssetRef ?: prev?.meshAssetRef ?: ent.meshAssetRef,
                        meshPartRole = meta?.meshPartRole ?: prev?.meshPartRole ?: ent.meshPartRole,
                        isImportedAsset = meta?.isImportedAsset ?: prev?.isImportedAsset ?: ent.isImportedAsset,
                    )
                }
                val prevMatById = state.materials.associateBy { it.id }
                val mergedMaterials = materials.map { mat ->
                    val prev = prevMatById[mat.id]
                    val extra = importedMaterialPbrCache[mat.id]
                    mat.copy(
                        metallicRoughnessTextureId = extra?.metallicRoughnessTextureId ?: prev?.metallicRoughnessTextureId ?: mat.metallicRoughnessTextureId,
                        occlusionTextureId = extra?.occlusionTextureId ?: prev?.occlusionTextureId ?: mat.occlusionTextureId,
                        emissiveTextureId = extra?.emissiveTextureId ?: prev?.emissiveTextureId ?: mat.emissiveTextureId,
                        alphaCutoff = extra?.alphaCutoff ?: prev?.alphaCutoff ?: mat.alphaCutoff,
                        doubleSided = extra?.doubleSided ?: prev?.doubleSided ?: mat.doubleSided,
                    )
                }
                val validIds = mergedEntities.map { it.id }.toSet()
                val resolvedSel = if (selectedId > 0 || mergedEntities.isEmpty()) selectedId else state.selectedEntityId
                val updatedMulti = buildSet {
                    state.multiSelectIds.filterTo(this) { it in validIds }
                    if (resolvedSel > 0 && resolvedSel in validIds) add(resolvedSel)
                }
                state.copy(
                    entities = mergedEntities,
                    materials = mergedMaterials,
                    selectedEntityId = resolvedSel,
                    multiSelectIds = updatedMulti,
                )
            }
        }
        viewportView?.onAnimationStateSync = { clips, bones, keyframes, events ->
            val st = _uiState.value
            val sel = st.selectedEntity
            if (sel != null && sel.animClipId > 7 && keyframes.isNotEmpty()) {
                val clipMeta = clips.firstOrNull { it.id == sel.animClipId }
                if (clipMeta != null) {
                    customClipsCache[clipMeta.name] = CustomAnimClipData(
                        name = clipMeta.name,
                        durationSec = clipMeta.durationSec,
                        loop = clipMeta.loop,
                        keyframes = keyframes,
                    )
                    entityCustomClipNames[sel.id] = clipMeta.name
                }
            }
            _uiState.update { state ->
                state.copy(
                    animClips = clips,
                    skeletonBones = bones,
                    entityKeyframes = keyframes,
                    recentAnimEvents = events,
                )
            }
        }
        viewportView?.onEnvironmentSync = { env ->
            _uiState.update { state -> state.copy(environment = env) }
        }
        viewportView?.onEntityPicked = { pickedId ->
            if (pickedId > 0) {
                val name = _uiState.value.entities.firstOrNull { it.id == pickedId }?.name ?: "#$pickedId"
                setStatus("Selected: $name")
            }
        }
        viewportView?.onTransformEditBegin = {
            val s = _uiState.value
            if (!s.isPlaying && s.transformTool != TransformTool.SELECT) {
                val sel = s.selectedEntity
                if (sel != null && sel.type != EntityType.GROUP) {
                    pushUndoSnapshot()
                }
            }
        }
        viewportView?.onTransformEdited = null
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureDefaultDirectories()
            val folders = repository.listFolders()
            val entries = filterEntries(repository, _uiState.value.currentFolder, _uiState.value.assetSearchQuery, _uiState.value.assetTypeFilter)
            val blueprints = repository.loadBlueprints()
            val loadedLayout = repository.loadEditorLayout()
            val mobileControls = repository.loadMobileControlsConfig()
            val charAssets = repository.loadCharacterAssets()
            val skelAssets = repository.loadSkeletonAssets()
            val animBps = repository.loadAnimBlueprints()
            val rtConfigs = repository.loadRetargetConfigs()
            val records = repository.assetDatabase.getAll()
            val recent = repository.loadRecentScenes()
            val backups = repository.listBackups()
            _uiState.update { st ->
                st.copy(
                    assetFolders = folders,
                    assetEntries = entries,
                    assetRegistryRecords = records,
                    blueprintAssets = blueprints,
                    selectedBlueprintId = st.selectedBlueprintId.ifBlank { blueprints.firstOrNull()?.id.orEmpty() },
                    windowConfigs = loadedLayout?.first ?: st.windowConfigs,
                    floatingWindowId = loadedLayout?.second ?: st.floatingWindowId,
                    mobileControlsConfig = mobileControls,
                    characterAssets = charAssets,
                    skeletonAssets = skelAssets,
                    animBlueprints = animBps,
                    selectedAnimBlueprintId = st.selectedAnimBlueprintId.ifBlank { animBps.firstOrNull()?.id.orEmpty() },
                    selectedSkeletonAssetId = st.selectedSkeletonAssetId.ifBlank { skelAssets.firstOrNull()?.id.orEmpty() },
                    retargetConfigs = rtConfigs,
                    recentSceneFiles = recent,
                    projectBackups = backups,
                )
            }
            appendLog("INFO", "Engine", "Project tree, AssetDatabase (${records.size} assets) & Blueprints (${blueprints.size}) initialized")
        }
    }

    fun setGles3Supported(supported: Boolean) {
        _uiState.update { it.copy(gles3Supported = supported) }
    }

    fun refreshTelemetry() {
        if (!_uiState.value.gles3Supported || !AstaNativeBridge.isLoaded()) return
        val snapshot = AstaNativeBridge.readTelemetrySnapshot()
        val perf = perfTracker.recordSample(
            telemetry = snapshot,
            surfaceCreatedCount = glView?.getSurfaceCreatedCount() ?: 0,
            surfaceDestroyedCount = glView?.getSurfaceDestroyedCount() ?: 0,
            eglErrorCount = glView?.getEglErrorCount() ?: 0,
            lastReportPath = lastReportPath,
        )
        val events = runCatching { AstaNativeBridge.nativeGetAnimEvents() }.getOrDefault(_uiState.value.recentAnimEvents)
        _uiState.update { it.copy(telemetry = snapshot, perfStats = perf, recentAnimEvents = events) }
        val st = _uiState.value
        if (st.isPlaying && !st.simPaused) {
            tickBlueprints(0.2f)
        }
    }

    fun resetPerformanceStats() {
        perfTracker.reset()
        val perf = perfTracker.snapshot(
            surfaceCreatedCount = glView?.getSurfaceCreatedCount() ?: 0,
            surfaceDestroyedCount = glView?.getSurfaceDestroyedCount() ?: 0,
            eglErrorCount = glView?.getEglErrorCount() ?: 0,
            lastReportPath = lastReportPath,
        )
        _uiState.update { it.copy(perfStats = perf, statusMessage = "Performance counters reset") }
    }

    fun exportPerformanceReport() {
        val r = repo
        if (r == null) {
            setStatus("Storage repository unavailable — report not saved")
            return
        }
        val stateSnapshot = _uiState.value
        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"
        val nativeDiag = if (AstaNativeBridge.isLoaded()) {
            runCatching { AstaNativeBridge.nativeGetDiagnosticsReport() }.getOrDefault("")
        } else {
            "Native engine library not loaded yet."
        }
        val report = PerformanceTracker.buildReportText(stateSnapshot, stateSnapshot.perfStats, nativeDiag, deviceLabel)
        val fileName = "asta_perf_${stateSnapshot.currentSceneName}_${stateSnapshot.shadowQuality.resolution}px_${System.currentTimeMillis()}.md"
        viewModelScope.launch(Dispatchers.IO) {
            val saved = r.savePerformanceReport(fileName, report)
            withContext(Dispatchers.Main) {
                if (saved != null) {
                    lastReportPath = saved.absolutePath
                    _uiState.update { st ->
                        st.copy(
                            perfStats = st.perfStats.copy(lastReportPath = saved.absolutePath),
                            statusMessage = "Report saved: Assets/Reports/${saved.name}",
                        )
                    }
                    refreshAssets()
                } else {
                    setStatus("Failed to write performance report")
                }
            }
        }
    }

    fun loadGraphicsValidationScene() {
        pushUndoSnapshot()
        _uiState.update { it.copy(currentSceneName = "GraphicsValidationScene", isPlaying = false) }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeLoadValidationScene()
        }
        resetPerformanceStats()
        setStatus("Loaded Graphics Validation Scene (PBR + Normal Map + 5 Lights)")
    }

    fun openGraphicsDiagnostics() {
        if (!AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.DIAGNOSTICS,
                    diagnosticsText = "Native engine library is not loaded yet.\nWait for the viewport to initialize and retry.",
                )
            }
            return
        }
        val report = runCatching { AstaNativeBridge.nativeGetDiagnosticsReport() }
            .getOrElse { "Failed to read native diagnostics: ${it.message}" }
        _uiState.update {
            it.copy(
                activeDialog = EditorDialogType.DIAGNOSTICS,
                diagnosticsText = report,
            )
        }
    }

    fun setStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    private fun captureCustomClipState(entities: List<SceneEntityUi>): Pair<List<CustomAnimClipData>, Map<Int, String>> {
        val st = _uiState.value
        val activeSel = st.selectedEntity
        if (activeSel != null && activeSel.animClipId > 7 && st.entityKeyframes.isNotEmpty()) {
            val clipName = st.animClips.firstOrNull { it.id == activeSel.animClipId }?.name
                ?: entityCustomClipNames[activeSel.id]
                ?: "Anim_${activeSel.name}"
            val clipMeta = st.animClips.firstOrNull { it.id == activeSel.animClipId }
            customClipsCache[clipName] = CustomAnimClipData(
                name = clipName,
                durationSec = clipMeta?.durationSec ?: (st.entityKeyframes.maxOfOrNull { it.timeSec }?.coerceAtLeast(2f) ?: 2f),
                loop = clipMeta?.loop ?: activeSel.animLoop,
                keyframes = st.entityKeyframes.map { it.copy() },
            )
            entityCustomClipNames[activeSel.id] = clipName
        }
        // Also resolve any entity referencing a clip id > 7 via animClips list
        val byId = st.animClips.associateBy { it.id }
        val namesMap = linkedMapOf<Int, String>()
        entities.forEach { e ->
            val mapped = entityCustomClipNames[e.id] ?: byId[e.animClipId]?.takeIf { it.id > 7 }?.name
            if (mapped != null) {
                namesMap[e.id] = mapped
            }
        }
        val clips = customClipsCache.values.map { clip ->
            clip.copy(keyframes = clip.keyframes.map { it.copy() })
        }
        return clips to namesMap
    }

    // ======================== Undo / Redo ========================
    private fun pushUndoSnapshot() {
        val s = _uiState.value
        _uiState.update { it.copy(isDirty = true) }
        if (s.entities.isEmpty()) return
        val (clips, clipNames) = captureCustomClipState(s.entities)
        undoStack.addLast(
            SceneUndoSnapshot(
                entities = s.entities.map { it.copy() },
                materials = s.materials.map { it.copy() },
                selectedEntityId = s.selectedEntityId,
                multiSelectIds = s.multiSelectIds,
                customClips = clips,
                entityCustomClipNames = clipNames,
                environment = s.environment,
            )
        )
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
        updateHistoryFlags()
    }

    private fun updateHistoryFlags() {
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value
        val (curClips, curNames) = captureCustomClipState(current.entities)
        redoStack.addLast(
            SceneUndoSnapshot(
                entities = current.entities,
                materials = current.materials,
                selectedEntityId = current.selectedEntityId,
                multiSelectIds = current.multiSelectIds,
                customClips = curClips,
                entityCustomClipNames = curNames,
                environment = current.environment,
            )
        )
        val prev = undoStack.removeLast()
        customClipsCache.clear()
        prev.customClips.forEach { customClipsCache[it.name] = it }
        entityCustomClipNames.clear()
        entityCustomClipNames.putAll(prev.entityCustomClipNames)
        val selEntity = prev.entities.firstOrNull { it.id == prev.selectedEntityId }
        val selClipName = selEntity?.let { prev.entityCustomClipNames[it.id] }
        val restoredKeyframes = if (selClipName != null) {
            customClipsCache[selClipName]?.keyframes ?: emptyList()
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                entities = prev.entities,
                materials = prev.materials,
                selectedEntityId = prev.selectedEntityId,
                multiSelectIds = prev.multiSelectIds.ifEmpty {
                    if (prev.selectedEntityId > 0) setOf(prev.selectedEntityId) else emptySet()
                },
                entityKeyframes = restoredKeyframes,
                environment = prev.environment,
            )
        }
        applySnapshotToNative(prev)
        updateHistoryFlags()
        setStatus("Undo applied")
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value
        val (curClips, curNames) = captureCustomClipState(current.entities)
        undoStack.addLast(
            SceneUndoSnapshot(
                entities = current.entities,
                materials = current.materials,
                selectedEntityId = current.selectedEntityId,
                multiSelectIds = current.multiSelectIds,
                customClips = curClips,
                entityCustomClipNames = curNames,
                environment = current.environment,
            )
        )
        val next = redoStack.removeLast()
        customClipsCache.clear()
        next.customClips.forEach { customClipsCache[it.name] = it }
        entityCustomClipNames.clear()
        entityCustomClipNames.putAll(next.entityCustomClipNames)
        val selEntity = next.entities.firstOrNull { it.id == next.selectedEntityId }
        val selClipName = selEntity?.let { next.entityCustomClipNames[it.id] }
        val restoredKeyframes = if (selClipName != null) {
            customClipsCache[selClipName]?.keyframes ?: emptyList()
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                entities = next.entities,
                materials = next.materials,
                selectedEntityId = next.selectedEntityId,
                multiSelectIds = next.multiSelectIds.ifEmpty {
                    if (next.selectedEntityId > 0) setOf(next.selectedEntityId) else emptySet()
                },
                entityKeyframes = restoredKeyframes,
                environment = next.environment,
            )
        }
        applySnapshotToNative(next)
        updateHistoryFlags()
        setStatus("Redo applied")
    }

    private fun applySnapshotToNative(snapshot: SceneUndoSnapshot) {
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeClearScene()
            val clipNameToNewId = mutableMapOf<String, Int>()
            snapshot.customClips.forEach { clip ->
                val payload = AstaNativeBridge.serializeCustomClipPayload(clip)
                val cid = AstaNativeBridge.nativeCreateCustomAnimationClip(payload)
                if (cid > 0) clipNameToNewId[clip.name] = cid
            }

            val idMap = mutableMapOf<Int, Int>()
            // Topologically order entities by parent depth so nested groups restore accurately
            val byId = snapshot.entities.associateBy { it.id }
            fun depthOf(entity: SceneEntityUi): Int {
                var d = 0
                var cursor = entity.parentId
                val seen = mutableSetOf(entity.id)
                while (cursor != 0 && d < 32 && seen.add(cursor)) {
                    val parent = byId[cursor] ?: break
                    d++
                    cursor = parent.parentId
                }
                return d
            }
            val ordered = snapshot.entities.sortedWith(compareBy<SceneEntityUi> { depthOf(it) }.thenBy { it.id })
            ordered.forEach { e ->
                val parentNew = idMap[e.parentId] ?: 0
                val newId = AstaNativeBridge.nativeCreateEntity(e.name, e.type.nativeValue, parentNew)
                idMap[e.id] = newId
                AstaNativeBridge.nativeSetEntityVisible(newId, e.visible)
                AstaNativeBridge.nativeSetEntityLocked(newId, e.locked)
                AstaNativeBridge.nativeSetEntityTransform(
                    newId,
                    e.position.x, e.position.y, e.position.z,
                    e.rotation.x, e.rotation.y, e.rotation.z,
                    e.scale.x, e.scale.y, e.scale.z,
                )
                AstaNativeBridge.nativeSetEntityMaterial(newId, e.materialId)
                AstaNativeBridge.nativeSetEntityShadows(newId, e.castShadows, e.receiveShadows)
                AstaNativeBridge.nativeSetEntityAutoRotate(newId, e.autoRotate)
                AstaNativeBridge.nativeSetEntityPhysics(
                    newId,
                    e.physicsEnabled,
                    e.mass,
                    e.gravityEnabled,
                    e.isStatic,
                    e.isKinematic,
                    e.collisionEnabled,
                    e.collisionShape.nativeValue,
                )
                AstaNativeBridge.nativeSetEntityVehicle(
                    newId,
                    e.vehicleEnabled,
                    e.vehicleMass,
                    e.engineForce,
                    e.brakeForce,
                    e.maxSteerAngleDeg,
                    e.maxSpeedKmh,
                    e.gearCount,
                    e.wheelRadius,
                    e.suspensionStrength,
                    e.suspensionDamping,
                )
                val customClipName = snapshot.entityCustomClipNames[e.id]
                val resolvedClipId = if (customClipName != null && clipNameToNewId.containsKey(customClipName)) {
                    clipNameToNewId.getValue(customClipName)
                } else {
                    e.animClipId
                }
                if (e.animEnabled || e.type == EntityType.SKINNED_MESH) {
                    AstaNativeBridge.nativeSetEntityAnimation(
                        newId,
                        e.animEnabled || e.type == EntityType.SKINNED_MESH,
                        e.animSkeletonId,
                        resolvedClipId,
                        e.animSecondaryClipId,
                        e.animBlendWeight,
                        e.animPlaybackSpeed,
                        e.animPlaying,
                        e.animLoop,
                        e.animUseStateMachine,
                        e.animStateSpeedParam,
                        e.animBindToVehicle,
                    )
                    if (e.animTimeSec > 0f) {
                        AstaNativeBridge.nativeSeekEntityAnimation(newId, e.animTimeSec)
                    }
                }
                if (e.hasLightComponent || e.type.isLight) {
                    if (!e.type.isLight) AstaNativeBridge.nativeAddComponent(newId, ComponentTypeUi.LIGHT.nativeValue)
                    AstaNativeBridge.nativeSetEntityLight(
                        newId, e.lightColor.x, e.lightColor.y, e.lightColor.z,
                        e.lightIntensity, e.lightRange, e.lightInnerCone, e.lightOuterCone, e.lightCastShadows
                    )
                }
                if (!e.hasStaticMeshComponent && e.type.isMesh) {
                    AstaNativeBridge.nativeRemoveComponent(newId, ComponentTypeUi.STATIC_MESH.nativeValue)
                }
                if (e.cameraEnabled) {
                    AstaNativeBridge.nativeSetEntityCameraComponent(newId, true, e.cameraFovDeg, e.cameraActivePreview)
                }
                if (e.audioEnabled) {
                    AstaNativeBridge.nativeSetEntityAudioComponent(
                        newId, true, e.audioClipPath, e.audioVolume, e.audioLoop, e.audioSpatial3D, e.audioMaxDistance, e.audioPlaying
                    )
                }
                if (e.characterEnabled) {
                    AstaNativeBridge.nativeSetEntityCharacterSettings(
                        newId, true, e.characterMoveSpeed, e.characterRunMult, e.characterCrouchSpeedMult,
                        e.characterJumpVel, e.characterCapsuleRadius, e.characterCapsuleHeight,
                        e.characterCrouchHeight, e.characterGravityScale,
                        e.characterCameraMode.nativeValue, e.characterCameraCollision,
                        e.characterFollowDistance, e.characterFollowHeight,
                    )
                }
                if (e.movementEnabled) {
                    AstaNativeBridge.nativeSetEntityMovementComponent(
                        newId, true, e.movementLinearSpeed, 0f, 1f, 0f, 0.5f, 0f, e.movementRotateY, 0f
                    )
                }
            }
            ordered.filter { it.vehicleEnabled }.forEach { e ->
                val newId = idMap[e.id] ?: return@forEach
                AstaNativeBridge.nativeAttachVehicleWheels(newId)
            }
            snapshot.materials.forEach { m ->
                AstaNativeBridge.nativeUpdateMaterial(
                    m.id, m.baseColor.x, m.baseColor.y, m.baseColor.z,
                    m.metallic, m.roughness, m.normalStrength,
                    m.emissive.x, m.emissive.y, m.emissive.z,
                    m.uvTiling, m.useCheckerPattern, m.alpha,
                )
            }
            val selId = idMap[snapshot.selectedEntityId] ?: idMap.values.firstOrNull() ?: 0
            AstaNativeBridge.nativeSelectEntityEx(selId, false)
            snapshot.multiSelectIds.forEach { oldMultiId ->
                val mapped = idMap[oldMultiId]
                if (mapped != null && mapped != selId) {
                    AstaNativeBridge.nativeSelectEntityEx(mapped, true)
                }
            }
            pushEnvironmentSettingsToNative(snapshot.environment)
        }
    }

    private fun pushEnvironmentSettingsToNative(env: EnvironmentStateUi) {
        val sky = env.sky
        AstaNativeBridge.nativeSetAtmosphereSettings(
            sky.zenithColor.x, sky.zenithColor.y, sky.zenithColor.z,
            sky.horizonColor.x, sky.horizonColor.y, sky.horizonColor.z,
            sky.rayleighScatter, sky.mieScatter, sky.sunDiscSize, sky.sunGlowIntensity,
        )
        val cl = env.clouds
        AstaNativeBridge.nativeSetCloudSettings(
            cl.coverage, cl.density, cl.altitude, cl.cloudScale, cl.windSpeed,
        )
        val fg = env.fog
        AstaNativeBridge.nativeSetFogSettings(
            fg.fogColor.x, fg.fogColor.y, fg.fogColor.z,
            fg.density, fg.startDistance, fg.horizonFalloff,
        )
    }

    // ======================== Viewport & Engine Controls ========================
    fun setProjectionMode(mode: ProjectionMode) {
        _uiState.update {
            it.copy(
                projectionMode = mode,
                cameraPreset = if (mode == ProjectionMode.PERSPECTIVE) CameraViewPreset.PERSPECTIVE else it.cameraPreset,
            )
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetProjectionMode(mode.nativeValue) }
        setStatus("Camera: ${mode.label}")
    }

    fun setCameraViewPreset(preset: CameraViewPreset) {
        val proj = if (preset == CameraViewPreset.PERSPECTIVE) ProjectionMode.PERSPECTIVE else ProjectionMode.ORTHOGRAPHIC
        _uiState.update { it.copy(cameraPreset = preset, projectionMode = proj) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetCameraViewPreset(preset.nativeValue) }
        setStatus("View: ${preset.label}")
    }

    fun setTransformTool(tool: TransformTool) {
        _uiState.update { it.copy(transformTool = tool) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetTransformTool(tool.nativeValue) }
        setStatus("Tool: ${tool.label}")
    }

    fun setGizmoAxisLock(axis: GizmoAxisLock) {
        _uiState.update { it.copy(gizmoAxisLock = axis) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetGizmoAxisLock(axis.nativeValue) }
        setStatus("Axis Lock: ${axis.label}")
    }

    fun setRenderMode(mode: RenderMode) {
        _uiState.update { it.copy(renderMode = mode) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetRenderMode(mode.nativeValue) }
        setStatus("Shading: ${mode.label}")
    }

    fun setShadowQuality(quality: ShadowQuality) {
        _uiState.update { it.copy(shadowQuality = quality) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetShadowQuality(quality.resolution) }
        setStatus("Shadows: ${quality.label} (${quality.resolution}px)")
    }

    fun setAmbientLighting(color: Vec3Data, intensity: Float) {
        _uiState.update {
            it.copy(
                ambientColor = color,
                ambientIntensity = intensity,
                lightingEnabled = intensity > 0.001f || it.entities.any { e -> e.type.isLight && e.visible },
                isDirty = true,
            )
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetAmbientLighting(color.x, color.y, color.z, intensity) }
    }

    fun updateSkyAtmosphere(sky: SkyAtmosphereUi, recordUndo: Boolean = false) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(
                environment = st.environment.copy(sky = sky),
                isDirty = true,
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetAtmosphereSettings(
                sky.zenithColor.x, sky.zenithColor.y, sky.zenithColor.z,
                sky.horizonColor.x, sky.horizonColor.y, sky.horizonColor.z,
                sky.rayleighScatter, sky.mieScatter, sky.sunDiscSize, sky.sunGlowIntensity,
            )
        }
    }

    fun updateVolumetricCloud(clouds: VolumetricCloudUi, recordUndo: Boolean = false) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(
                environment = st.environment.copy(clouds = clouds),
                isDirty = true,
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetCloudSettings(
                clouds.coverage, clouds.density, clouds.altitude, clouds.cloudScale, clouds.windSpeed,
            )
        }
    }

    fun updateExponentialHeightFog(fog: ExponentialHeightFogUi, recordUndo: Boolean = false) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(
                environment = st.environment.copy(fog = fog),
                isDirty = true,
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetFogSettings(
                fog.fogColor.x, fog.fogColor.y, fog.fogColor.z,
                fog.density, fog.startDistance, fog.horizonFalloff,
            )
        }
    }

    fun toggleLightingEnabled() {
        val st = _uiState.value
        val nextOn = !st.lightingEnabled
        val restoredAmbient = if (st.savedAmbientIntensityBeforeMute > 0.01f) st.savedAmbientIntensityBeforeMute else 0.28f
        val lightIds = st.entities.filter { it.type.isLight }.map { it.id }.toSet()
        _uiState.update { cur ->
            cur.copy(
                lightingEnabled = nextOn,
                savedAmbientIntensityBeforeMute = if (!nextOn && cur.ambientIntensity > 0.01f) cur.ambientIntensity else cur.savedAmbientIntensityBeforeMute,
                ambientIntensity = if (nextOn) restoredAmbient else 0f,
                entities = cur.entities.map { e -> if (e.id in lightIds) e.copy(visible = nextOn) else e },
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetAmbientLighting(
                st.ambientColor.x, st.ambientColor.y, st.ambientColor.z,
                if (nextOn) restoredAmbient else 0f,
            )
            lightIds.forEach { id -> AstaNativeBridge.nativeSetEntityVisible(id, nextOn) }
        }
        appendLog("INFO", "Viewport", "Scene Lighting: ${if (nextOn) "ON" else "OFF"}")
        setStatus("Lighting ${if (nextOn) "ON" else "OFF"}")
    }

    fun toggleGrid() {
        val next = !_uiState.value.showGrid
        _uiState.update { it.copy(showGrid = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetGridVisible(next) }
    }

    fun toggleAxes() {
        val next = !_uiState.value.showAxes
        _uiState.update { it.copy(showAxes = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetAxesVisible(next) }
    }

    fun toggleGizmos() {
        val next = !_uiState.value.showGizmos
        _uiState.update { it.copy(showGizmos = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetGizmosVisible(next) }
    }

    fun toggleFrustumCulling() {
        val next = !_uiState.value.frustumCullingEnabled
        _uiState.update { it.copy(frustumCullingEnabled = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetFrustumCullingEnabled(next) }
        setStatus("Frustum Culling: ${if (next) "ON" else "OFF"}")
    }

    fun toggleBatching() {
        val next = !_uiState.value.batchingEnabled
        _uiState.update { it.copy(batchingEnabled = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetBatchingEnabled(next) }
        setStatus("Render Batching & Instancing: ${if (next) "ON" else "OFF"}")
    }

    fun togglePhysicsDebug() {
        val next = !_uiState.value.physicsDebugVisible
        _uiState.update { it.copy(physicsDebugVisible = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetPhysicsDebugVisible(next) }
        setStatus("Physics Debug Wireframe: ${if (next) "ON" else "OFF"}")
    }

    fun toggleTerrainEnabled() {
        val next = !_uiState.value.terrainEnabled
        _uiState.update { it.copy(terrainEnabled = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetTerrainEnabled(next) }
        setStatus("Procedural Terrain Heightfield: ${if (next) "ON" else "OFF"}")
    }

    fun loadPhysicsValidationScene() {
        pushUndoSnapshot()
        _uiState.update {
            it.copy(
                currentSceneName = "PhysicsValidationScene",
                isPlaying = false,
                physicsDebugVisible = true,
                lastRaycastInfo = "",
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeLoadPhysicsValidationScene()
        }
        setStatus("Loaded Physics Validation Scene (Box, Sphere, AABB Stack + Floor)")
    }

    fun runPhysicsSelfTests() {
        if (!AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = "Native physics self-tests require libasta_engine.so loaded.\nOpen the viewport on an Android device/emulator first.",
                    statusMessage = "Physics self-tests unavailable (native library not loaded)",
                )
            }
            return
        }
        val report = runCatching { AstaNativeBridge.nativeRunPhysicsSelfTests() }
            .getOrElse { "Error executing native physics self-tests: ${it.message}" }
        _uiState.update {
            it.copy(
                activeDialog = EditorDialogType.BUILD_REPORT,
                buildReportText = report,
                statusMessage = if (report.contains("[FAIL]")) "Physics self-tests reported failures" else "All native C++ physics self-tests passed",
            )
        }
    }

    // ======================== ASTA 0.5 Vehicle Physics & Driving ========================
    fun createVehicleActor() {
        pushUndoSnapshot()
        val count = _uiState.value.entities.count { it.vehicleEnabled } + 1
        val name = "Vehicle_SUV_$count"
        _uiState.update { it.copy(vehicleCameraMode = VehicleCameraModeUi.THIRD_PERSON) }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeCreateVehicleActor(name, 0)
            AstaNativeBridge.nativeSetVehicleCameraMode(VehicleCameraModeUi.THIRD_PERSON.nativeValue)
        }
        setStatus("Created drivable $name (4 wheels + suspension + transmission)")
    }

    fun attachVehicleWheels(entityId: Int) {
        pushUndoSnapshot()
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeAttachVehicleWheels(entityId)
        }
        setStatus("Attached 4 wheel cylinders to vehicle #$entityId")
    }

    fun updateEntityVehicle(entity: SceneEntityUi, recordUndo: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { state ->
            state.copy(entities = state.entities.map { if (it.id == entity.id) entity else it })
        }
        glView?.runOnGlThread(syncAfter = recordUndo) {
            AstaNativeBridge.nativeSetEntityVehicle(
                entity.id,
                entity.vehicleEnabled,
                entity.vehicleMass,
                entity.engineForce,
                entity.brakeForce,
                entity.maxSteerAngleDeg,
                entity.maxSpeedKmh,
                entity.gearCount,
                entity.wheelRadius,
                entity.suspensionStrength,
                entity.suspensionDamping,
            )
        }
    }

    fun setVehicleTouchInput(throttle: Float, brakeOrReverse: Float, steer: Float, handbrake: Boolean) {
        if (!AstaNativeBridge.isLoaded()) return
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetVehicleTouchInput(throttle, brakeOrReverse, steer, handbrake)
        }
    }

    fun setVehicleKeyboardInput(forward: Boolean, backward: Boolean, left: Boolean, right: Boolean, handbrake: Boolean) {
        if (!AstaNativeBridge.isLoaded()) return
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetVehicleKeyboardInput(forward, backward, left, right, handbrake)
        }
    }

    fun resetActiveVehicle(entityId: Int = 0) {
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeResetVehicle(entityId)
        }
        setStatus("Vehicle reset upright with zero velocity")
    }

    // ======================== ASTA 0.11 Vehicle Editor Controls ========================
    fun openVehicleEditor(entityId: Int = 0) {
        val targetId = if (entityId > 0) entityId else {
            _uiState.value.selectedEntity?.takeIf { it.vehicleEnabled || it.meshPartRole.isNotBlank() }?.id
                ?: _uiState.value.entities.firstOrNull { it.vehicleEnabled }?.id
                ?: 0
        }
        if (targetId > 0) selectEntity(targetId)
        _uiState.update {
            it.copy(
                showVehicleEditor = true,
                vehiclePreviewSteerDeg = 0f,
                vehiclePreviewWheelSpinDeg = 0f,
            )
        }
    }

    fun closeVehicleEditor() {
        _uiState.update { it.copy(showVehicleEditor = false) }
    }

    fun setVehiclePreviewSteer(steerDeg: Float, vehicleRootId: Int) {
        val clamped = steerDeg.coerceIn(-45f, 45f)
        _uiState.update { it.copy(vehiclePreviewSteerDeg = clamped) }
        val state = _uiState.value
        val frontWheels = state.entities.filter {
            it.parentId == vehicleRootId && (it.meshPartRole == "WHEEL_FL" || it.meshPartRole == "WHEEL_FR")
        }
        if (frontWheels.isEmpty()) return
        val spin = state.vehiclePreviewWheelSpinDeg
        glView?.runOnGlThread(syncAfter = false) {
            frontWheels.forEach { w ->
                AstaNativeBridge.nativeSetEntityTransform(
                    w.id,
                    w.position.x, w.position.y, w.position.z,
                    spin, clamped, w.rotation.z,
                    w.scale.x, w.scale.y, w.scale.z,
                )
            }
        }
    }

    fun setVehiclePreviewWheelSpin(spinDeg: Float, vehicleRootId: Int) {
        val wrapped = spinDeg % 360f
        _uiState.update { it.copy(vehiclePreviewWheelSpinDeg = wrapped) }
        val state = _uiState.value
        val wheels = state.entities.filter {
            it.parentId == vehicleRootId && it.meshPartRole.startsWith("WHEEL_")
        }
        if (wheels.isEmpty()) return
        val steer = state.vehiclePreviewSteerDeg
        glView?.runOnGlThread(syncAfter = false) {
            wheels.forEach { w ->
                val yaw = if (w.meshPartRole == "WHEEL_FL" || w.meshPartRole == "WHEEL_FR") steer else w.rotation.y
                AstaNativeBridge.nativeSetEntityTransform(
                    w.id,
                    w.position.x, w.position.y, w.position.z,
                    wrapped, yaw, w.rotation.z,
                    w.scale.x, w.scale.y, w.scale.z,
                )
            }
        }
    }

    fun toggleVehiclePartVisibility(partId: Int) {
        val ent = _uiState.value.entities.firstOrNull { it.id == partId } ?: return
        val next = !ent.visible
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == partId) it.copy(visible = next) else it })
        }
        glView?.runOnGlThread(syncAfter = false) {
            AstaNativeBridge.nativeSetEntityVisible(partId, next)
        }
    }

    fun setVehicleCameraMode(mode: VehicleCameraModeUi) {
        _uiState.update { it.copy(vehicleCameraMode = mode) }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetVehicleCameraMode(mode.nativeValue)
        }
        setStatus("Vehicle Camera: ${mode.label}")
    }

    fun cycleVehicleCameraMode() {
        val next = when (_uiState.value.vehicleCameraMode) {
            VehicleCameraModeUi.THIRD_PERSON -> VehicleCameraModeUi.FIRST_PERSON
            VehicleCameraModeUi.FIRST_PERSON -> VehicleCameraModeUi.EDITOR_ORBIT
            VehicleCameraModeUi.EDITOR_ORBIT -> VehicleCameraModeUi.THIRD_PERSON
        }
        setVehicleCameraMode(next)
    }

    fun updateVehicleCameraConfig(distance: Float, height: Float) {
        val safeDist = distance.coerceIn(2.2f, 20f)
        val safeHeight = height.coerceIn(0.4f, 8f)
        _uiState.update {
            it.copy(vehicleCameraDistance = safeDist, vehicleCameraHeight = safeHeight)
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetVehicleCameraConfig(safeDist, safeHeight, 7.5f)
        }
    }

    fun toggleVehicleDebug() {
        val next = !_uiState.value.vehicleDebugVisible
        _uiState.update { it.copy(vehicleDebugVisible = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetVehicleDebugVisible(next) }
        setStatus("Vehicle Debug Wireframe: ${if (next) "ON" else "OFF"}")
    }

    fun loadVehicleValidationScene() {
        pushUndoSnapshot()
        _uiState.update {
            it.copy(
                currentSceneName = "VehicleTestTrack",
                isPlaying = false,
                vehicleDebugVisible = true,
                vehicleCameraMode = VehicleCameraModeUi.THIRD_PERSON,
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeLoadVehicleValidationScene()
            AstaNativeBridge.nativeSetVehicleDebugVisible(true)
            AstaNativeBridge.nativeSetVehicleCameraMode(VehicleCameraModeUi.THIRD_PERSON.nativeValue)
        }
        setStatus("Loaded Vehicle Driving Track (Press Play to drive with Touch or WASD/Arrows)")
    }

    fun runVehicleSelfTests() {
        if (!AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = "Native vehicle self-tests require libasta_engine.so loaded.\nOpen the viewport on an Android device/emulator first.",
                    statusMessage = "Vehicle self-tests unavailable (native library not loaded)",
                )
            }
            return
        }
        val report = runCatching { AstaNativeBridge.nativeRunVehicleSelfTests() }
            .getOrElse { "Error executing native vehicle self-tests: ${it.message}" }
        _uiState.update {
            it.copy(
                activeDialog = EditorDialogType.BUILD_REPORT,
                buildReportText = report,
                statusMessage = if (report.contains("[FAIL]")) "Vehicle self-tests reported failures" else "All native C++ vehicle self-tests passed",
            )
        }
    }

    // ======================== ASTA 0.6 Advanced Animation System ========================
    fun createSkinnedCharacter() {
        pushUndoSnapshot()
        val count = _uiState.value.entities.count { it.type == EntityType.SKINNED_MESH } + 1
        val name = "Hero_Character_$count"
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeCreateSkinnedCharacter(name, 0)
        }
        setStatus("Created Skinned Character $name (12-Bone Humanoid + GPU Skinning)")
    }

    fun updateEntityAnimation(entity: SceneEntityUi, recordUndo: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { state ->
            state.copy(entities = state.entities.map { if (it.id == entity.id) entity else it })
        }
        glView?.runOnGlThread(syncAfter = recordUndo) {
            AstaNativeBridge.nativeSetEntityAnimation(
                entity.id,
                entity.animEnabled,
                entity.animSkeletonId,
                entity.animClipId,
                entity.animSecondaryClipId,
                entity.animBlendWeight,
                entity.animPlaybackSpeed,
                entity.animPlaying,
                entity.animLoop,
                entity.animUseStateMachine,
                entity.animStateSpeedParam,
                entity.animBindToVehicle,
            )
        }
    }

    fun triggerAnimationAction(entityId: Int) {
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeTriggerEntityAnimationAction(entityId)
        }
        setStatus("Triggered Action state transition on actor #$entityId")
    }

    fun seekAnimationPlayhead(entityId: Int, timeSec: Float) {
        val clamped = timeSec.coerceAtLeast(0f)
        _uiState.update { state ->
            state.copy(
                entities = state.entities.map {
                    if (it.id == entityId) it.copy(animTimeSec = clamped, animEnabled = true) else it
                }
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSeekEntityAnimation(entityId, clamped)
        }
    }

    fun addKeyframeAtPlayhead(entityId: Int) {
        val ent = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        pushUndoSnapshot()
        val timeSec = ent.animTimeSec.coerceIn(0f, 60f)
        val interp = _uiState.value.selectedInterpMode
        val clipName = entityCustomClipNames[entityId]
            ?: _uiState.value.animClips.firstOrNull { it.id == ent.animClipId && it.id > 7 }?.name
            ?: "Anim_${ent.name}"
        val updatedKeys = (_uiState.value.entityKeyframes.filterNot { kotlin.math.abs(it.timeSec - timeSec) < 0.06f } +
            KeyframeUi(timeSec, interp, ent.position, ent.rotation, ent.scale)).sortedBy { it.timeSec }
        customClipsCache[clipName] = CustomAnimClipData(
            name = clipName,
            durationSec = maxOf(2f, updatedKeys.maxOfOrNull { it.timeSec } ?: 2f),
            loop = ent.animLoop,
            keyframes = updatedKeys,
        )
        entityCustomClipNames[entityId] = clipName
        _uiState.update { st ->
            st.copy(
                entityKeyframes = updatedKeys,
                entities = st.entities.map { if (it.id == entityId) it.copy(animEnabled = true) else it },
                statusMessage = "Recorded ${interp.label} keyframe @ ${"%.2f".format(timeSec)}s for ${ent.name}",
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeAddOrUpdateEntityKeyframe(entityId, timeSec, interp.nativeValue)
        }
    }

    fun removeKeyframeAtPlayhead(entityId: Int) {
        val ent = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        val existingKeys = _uiState.value.entityKeyframes
        if (existingKeys.size <= 1) {
            setStatus("Keep at least 1 keyframe in custom clip")
            return
        }
        val nearest = existingKeys.minByOrNull { kotlin.math.abs(it.timeSec - ent.animTimeSec) } ?: return
        if (kotlin.math.abs(nearest.timeSec - ent.animTimeSec) > 0.15f) {
            setStatus("Move playhead near a keyframe to remove it")
            return
        }
        pushUndoSnapshot()
        val remaining = existingKeys.filterNot { it === nearest }
        val clipName = entityCustomClipNames[entityId] ?: "Anim_${ent.name}"
        customClipsCache[clipName]?.let { existing ->
            customClipsCache[clipName] = existing.copy(keyframes = remaining)
        }
        _uiState.update { it.copy(entityKeyframes = remaining, statusMessage = "Removed keyframe @ ${"%.2f".format(nearest.timeSec)}s") }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeRemoveEntityKeyframe(entityId, ent.animTimeSec)
        }
    }

    fun setSelectedInterpMode(mode: AnimInterpModeUi) {
        _uiState.update { it.copy(selectedInterpMode = mode) }
        setStatus("Keyframe Interpolation: ${mode.label}")
    }

    fun toggleSkeletonDebug() {
        val next = !_uiState.value.skeletonDebugVisible
        _uiState.update { it.copy(skeletonDebugVisible = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetSkeletonDebugVisible(next) }
        setStatus("Skeleton & Motion Debug: ${if (next) "ON" else "OFF"}")
    }

    fun loadAnimationValidationScene() {
        pushUndoSnapshot()
        _uiState.update {
            it.copy(
                currentSceneName = "AnimationShowcase",
                isPlaying = false,
                skeletonDebugVisible = true,
                bottomDockTab = 1,
                showBottomPanel = true,
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetSkeletonDebugVisible(true)
            AstaNativeBridge.nativeLoadAnimationValidationScene()
        }
        setStatus("Loaded Animation Showcase (Skinned Humanoid + Door + Wheel + Patrol Crate)")
    }

    fun runAnimationSelfTests() {
        if (!AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = "Native animation self-tests require libasta_engine.so loaded.\nOpen the viewport on an Android device/emulator first.",
                    statusMessage = "Animation self-tests unavailable (native library not loaded)",
                )
            }
            return
        }
        val report = runCatching { AstaNativeBridge.nativeRunAnimationSelfTests() }
            .getOrElse { "Error executing native animation self-tests: ${it.message}" }
        _uiState.update {
            it.copy(
                activeDialog = EditorDialogType.BUILD_REPORT,
                buildReportText = report,
                statusMessage = if (report.contains("[FAIL]")) "Animation self-tests reported failures" else "All native C++ animation self-tests passed",
            )
        }
    }

    fun releaseUnusedAssets() {
        val view = glView
        if (view == null || !AstaNativeBridge.isLoaded()) {
            setStatus("Cannot free GPU assets: viewport not initialized")
            return
        }
        view.runOnGlThread {
            val freed = AstaNativeBridge.nativeReleaseUnusedAssets()
            val snap = AstaNativeBridge.readTelemetrySnapshot()
            _uiState.update { st ->
                st.copy(
                    telemetry = snap,
                    statusMessage = "Released $freed unused GPU asset(s) · GPU Mem: ${snap.gpuMemoryKb} KB",
                )
            }
        }
    }

    fun focusSelected() {
        glView?.runOnGlThread { AstaNativeBridge.nativeFocusSelected() }
        setStatus("Focused on selection")
    }

    fun resetCamera() {
        _uiState.update {
            it.copy(
                cameraPreset = CameraViewPreset.PERSPECTIVE,
                projectionMode = ProjectionMode.PERSPECTIVE,
            )
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeResetCamera() }
        setStatus("Camera reset")
    }

    fun togglePlayStop() {
        val next = !_uiState.value.isPlaying
        val camMode = _uiState.value.vehicleCameraMode
        _uiState.update { it.copy(isPlaying = next, simPaused = false, editingMobileControls = false) }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetSimPaused(false)
            if (next) {
                AstaNativeBridge.nativeSetVehicleCameraMode(camMode.nativeValue)
            } else {
                AstaNativeBridge.nativeSetVehicleTouchInput(0f, 0f, 0f, false)
                AstaNativeBridge.nativeSetVehicleKeyboardInput(false, false, false, false, false)
                AstaNativeBridge.nativeSetCharacterTouchInputV2(0f, 0f, false, false, false)
                AstaNativeBridge.nativeSetCharacterKeyboardInputV2(false, false, false, false, false, false, false)
            }
            AstaNativeBridge.nativeSetPlaying(next)
        }
        if (next) {
            appendLog("INFO", "PIE", "Play In Editor started (Scene: ${_uiState.value.currentSceneName})")
            val cmds = BlueprintRuntime.evaluate(
                _uiState.value.blueprintAssets,
                _uiState.value.entities,
                BlueprintNodeType.EVENT_BEGIN_PLAY,
            )
            executeBlueprintCommands(cmds)
        } else {
            appendLog("INFO", "PIE", "Play In Editor stopped — transforms restored")
        }
        setStatus(if (next) "PIE Running (WASD/Touch · Pause or Stop anytime)" else "Stopped · Transforms restored")
    }

    fun togglePauseSimulation() {
        if (!_uiState.value.isPlaying) {
            setStatus("Start Play mode first to pause simulation")
            return
        }
        val next = !_uiState.value.simPaused
        _uiState.update { it.copy(simPaused = next) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetSimPaused(next) }
        appendLog("INFO", "PIE", if (next) "Simulation paused" else "Simulation resumed")
        setStatus(if (next) "Simulation Paused (Camera inspection active)" else "Simulation Resumed")
    }

    fun stepSimulationFrame() {
        val st = _uiState.value
        if (!st.isPlaying) {
            setStatus("Press Play first, then Pause to Step Frame")
            appendLog("WARN", "PIE", "Step Frame requires active Play mode")
            return
        }
        if (!st.simPaused) {
            _uiState.update { it.copy(simPaused = true) }
        }
        // Advance one fixed simulation step (1/60s = 16.67ms)
        tickBlueprints(1f / 60f)
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetSimPaused(false)
            AstaNativeBridge.nativeOnDrawFrame()
            AstaNativeBridge.nativeSetSimPaused(true)
        }
        appendLog("INFO", "PIE", "Stepped 1 simulation frame (16.7ms)")
        setStatus("Stepped 1 frame (Paused)")
    }

    // ======================== Snapping & Transform Space ========================
    private fun syncSnapSettingsToNative(snap: SnapSettingsUi) {
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetSnapSettings(
                snap.gridSnapEnabled,
                snap.gridSnapSize,
                snap.rotSnapEnabled,
                snap.rotSnapDeg,
                snap.scaleSnapEnabled,
                snap.scaleSnapStep,
                snap.localSpace,
            )
        }
    }

    fun setGridSnap(enabled: Boolean, size: Float = _uiState.value.snapSettings.gridSnapSize) {
        val next = _uiState.value.snapSettings.copy(gridSnapEnabled = enabled, gridSnapSize = size.coerceIn(0.05f, 10f))
        _uiState.update { it.copy(snapSettings = next) }
        syncSnapSettingsToNative(next)
        setStatus("Grid Snap: ${if (next.gridSnapEnabled) "${next.gridSnapSize}m" else "OFF"}")
    }

    fun setRotSnap(enabled: Boolean, deg: Float = _uiState.value.snapSettings.rotSnapDeg) {
        val next = _uiState.value.snapSettings.copy(rotSnapEnabled = enabled, rotSnapDeg = deg.coerceIn(1f, 90f))
        _uiState.update { it.copy(snapSettings = next) }
        syncSnapSettingsToNative(next)
        setStatus("Rotation Snap: ${if (next.rotSnapEnabled) "${next.rotSnapDeg.toInt()}°" else "OFF"}")
    }

    fun setScaleSnap(enabled: Boolean, step: Float = _uiState.value.snapSettings.scaleSnapStep) {
        val next = _uiState.value.snapSettings.copy(scaleSnapEnabled = enabled, scaleSnapStep = step.coerceIn(0.05f, 2f))
        _uiState.update { it.copy(snapSettings = next) }
        syncSnapSettingsToNative(next)
        setStatus("Scale Snap: ${if (next.scaleSnapEnabled) "${next.scaleSnapStep}x" else "OFF"}")
    }

    fun setLocalSpace(local: Boolean) {
        val next = _uiState.value.snapSettings.copy(localSpace = local)
        _uiState.update { it.copy(snapSettings = next) }
        syncSnapSettingsToNative(next)
        setStatus("Transform Space: ${if (local) "Local" else "World"}")
    }

    fun recompileShadersAndBuild() {
        val view = glView
        if (view == null || !view.hasActiveContext() || !AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = "BUILD SKIPPED\n• GPU viewport EGL context is not active.\n• Open the 3D viewport to compile OpenGL ES 3.0 shaders.",
                    statusMessage = "Shader build skipped (GPU viewport not active)",
                )
            }
            return
        }
        view.runOnGlThread {
            val ok = AstaNativeBridge.nativeRecompileShaders()
            val stats = AstaNativeBridge.readTelemetrySnapshot()
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = if (ok) {
                        "BUILD SUCCEEDED\n• PBR Shader (ASTA_PBRStandard): OK\n• Sky Shader (ASTA_SkyAtmosphere): OK\n• Shadow Pass Shader (ASTA_ShadowDepth): OK\n• Gizmo/Line Shader (ASTA_DebugLine): OK\n• Water Shader (ASTA_WaterPlane): OK\n• GPU: ${stats.gpuRenderer}\n• Shadow Map: ${stats.shadowMapSize}x${stats.shadowMapSize}\n• Draw Calls: ${stats.drawCalls} | Tris: ${stats.triangles}"
                    } else {
                        "BUILD FAILED\nShader compilation error. Check Logcat tag ASTA_ENGINE."
                    },
                    statusMessage = if (ok) "Shaders rebuilt successfully" else "Shader rebuild failed",
                )
            }
        }
    }

    fun buildAllSystems() {
        val s = _uiState.value
        val lights = s.entities.count { it.type.isLight && it.visible }
        val meshes = s.entities.count { it.type.isMesh }
        val physics = s.entities.count { it.physicsEnabled }
        val staticActors = s.entities.count { it.effectiveMobility() == ActorMobility.STATIC }
        val actorCount = s.entities.size
        val shadowRes = s.shadowQuality.resolution
        val ambientInt = s.ambientIntensity

        fun publishReport(shadersMsg: String) {
            val report = buildString {
                appendLine("BUILD ALL — ASTA ENGINE")
                appendLine("• Shaders: $shadersMsg")
                appendLine("• Lighting Pass: $lights active light(s) · Shadow Map ${shadowRes}px · Ambient ${"%.2f".format(ambientInt)}")
                appendLine("• Geometry Audit: $meshes mesh actor(s) · $staticActors static")
                appendLine("• Physics Audit: $physics body/bodies enabled")
                appendLine("• Navigation: Bounds checked ($actorCount actors). Full NavMesh baking is not yet implemented in native C++.")
            }
            appendLog("INFO", "Build", "Build All finished ($meshes meshes, $lights lights)")
            _uiState.update { it.copy(activeDialog = EditorDialogType.BUILD_REPORT, buildReportText = report, statusMessage = "Build All completed") }
        }

        val view = glView
        if (view != null && view.hasActiveContext() && AstaNativeBridge.isLoaded()) {
            view.runOnGlThread {
                val ok = runCatching { AstaNativeBridge.nativeRecompileShaders() }.getOrDefault(false)
                val shadersMsg = if (ok) "OK (recompiled on GL thread)" else "FAILED (check Logcat)"
                publishReport(shadersMsg)
            }
        } else {
            publishReport("SKIPPED (GPU viewport not initialized)")
        }
    }

    fun buildLightingReport() {
        val s = _uiState.value
        val lights = s.entities.filter { it.type.isLight }
        val activeLights = lights.count { it.visible }
        val shadowCasters = lights.count { it.visible && it.lightCastShadows }
        val report = buildString {
            appendLine("BUILD LIGHTING")
            appendLine("• Lighting State: ${if (s.lightingEnabled) "ENABLED" else "MUTED"}")
            appendLine("• Total Lights: ${lights.size} ($activeLights visible, $shadowCasters casting shadows)")
            appendLine("• Ambient Intensity: ${"%.2f".format(s.ambientIntensity)}")
            appendLine("• Shadow Map Resolution: ${s.shadowQuality.resolution}x${s.shadowQuality.resolution}")
            appendLine("Note: Uses real-time dynamic OpenGL ES 3.0 shadow mapping (no baked offline lightmaps).")
        }
        appendLog("INFO", "Build", "Lighting pass audited ($activeLights active lights)")
        _uiState.update { it.copy(activeDialog = EditorDialogType.BUILD_REPORT, buildReportText = report, statusMessage = "Lighting audit complete") }
    }

    fun buildGeometryReport() {
        val s = _uiState.value
        val meshes = s.entities.filter { it.type.isMesh }
        val staticCount = meshes.count { it.effectiveMobility() == ActorMobility.STATIC }
        val movableCount = meshes.count { it.effectiveMobility() == ActorMobility.MOVABLE }
        val hiddenCount = meshes.count { !it.visible }
        val report = buildString {
            appendLine("BUILD GEOMETRY")
            appendLine("• Mesh Actors: ${meshes.size}")
            appendLine("• Static: $staticCount · Movable: $movableCount · Hidden: $hiddenCount")
            appendLine("• Active Materials: ${s.materials.size}")
            appendLine("• Draw Calls: ${s.telemetry.drawCalls} · Triangles: ${s.telemetry.triangles}")
        }
        appendLog("INFO", "Build", "Geometry audit complete (${meshes.size} meshes)")
        _uiState.update { it.copy(activeDialog = EditorDialogType.BUILD_REPORT, buildReportText = report, statusMessage = "Geometry audit complete") }
    }

    fun buildNavigationReport() {
        val s = _uiState.value
        val colliders = s.entities.count { it.collisionEnabled && it.type.isMesh }
        val report = buildString {
            appendLine("BUILD NAVIGATION")
            appendLine("• Walkable / Collidable Mesh Count: $colliders")
            appendLine("• Terrain Enabled: ${if (s.terrainEnabled) "YES" else "NO"}")
            appendLine("• Status: NavMesh polygon generation (Recast/Detour) is not yet implemented in the native C++ runtime.")
        }
        appendLog("WARN", "Build", "Navigation audit only — native NavMesh baking not yet implemented")
        _uiState.update { it.copy(activeDialog = EditorDialogType.BUILD_REPORT, buildReportText = report, statusMessage = "Navigation audit complete (no NavMesh baker)") }
    }

    fun buildProjectReport() {
        saveAllProjectAssets()
        val s = _uiState.value
        val report = buildString {
            appendLine("BUILD PROJECT — ${s.currentSceneName}")
            appendLine("• Scene saved: Content/Maps/${s.currentSceneName}.asta")
            appendLine("• Blueprints saved: ${s.blueprintAssets.size}")
            appendLine("• Materials tracked: ${s.materials.size}")
            appendLine("• Assets indexed: ${s.assetRegistryRecords.size}")
            appendLine("• Target Profile: ${s.gameResolution.label}")
            appendLine("Note: APK/AAB packaging is managed by the Gradle/Android Studio build system, not inside runtime.")
        }
        appendLog("INFO", "Build", "Project state saved & validated (${s.currentSceneName})")
        _uiState.update { it.copy(activeDialog = EditorDialogType.BUILD_REPORT, buildReportText = report, statusMessage = "Project saved & validated") }
    }

    // ======================== Window / Panel Layout (10 Dockable Windows) ========================
    private fun persistLayout(configs: List<WindowConfigUi>, floating: EditorWindowId?) {
        val r = repo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            r.saveEditorLayout(configs, floating)
        }
    }

    fun toggleRightPanel() = _uiState.update { it.copy(showRightPanel = !it.showRightPanel) }
    fun toggleBottomPanel() = _uiState.update { it.copy(showBottomPanel = !it.showBottomPanel) }
    fun toggleStatsOverlay() = _uiState.update { it.copy(showStatsOverlay = !it.showStatsOverlay) }
    fun toggleMaximizeViewport() = _uiState.update { it.copy(isViewportMaximized = !it.isViewportMaximized) }
    fun setDetailsTab(tab: Int) = _uiState.update { it.copy(detailsTab = tab) }
    fun setBottomDockTab(tab: Int) = _uiState.update {
        it.copy(bottomDockTab = tab.coerceIn(0, 6), showBottomPanel = true)
    }
    fun setOutlinerSearch(query: String) = _uiState.update { it.copy(outlinerSearch = query) }
    fun resizeRightPanel(deltaDp: Float) = _uiState.update {
        it.copy(rightPanelWidthDp = (it.rightPanelWidthDp - deltaDp).coerceIn(220f, 440f))
    }
    fun resizeBottomPanel(deltaDp: Float) = _uiState.update {
        it.copy(bottomPanelHeightDp = (it.bottomPanelHeightDp - deltaDp).coerceIn(120f, 320f))
    }
    fun resizeOutlinerWeight(deltaFraction: Float) = _uiState.update {
        it.copy(outlinerWeight = (it.outlinerWeight + deltaFraction).coerceIn(0.24f, 0.78f))
    }

    fun toggleWindowOpen(windowId: EditorWindowId) {
        _uiState.update { st ->
            val updated = st.windowConfigs.map { w ->
                if (w.windowId == windowId) w.copy(isOpen = !w.isOpen) else w
            }
            val nowOpen = updated.firstOrNull { it.windowId == windowId }?.isOpen == true
            val clearFloat = if (!nowOpen && st.floatingWindowId == windowId) null else st.floatingWindowId
            val showRight = updated.any { it.isOpen && (it.dockSlot == DockSlot.RIGHT_TOP || it.dockSlot == DockSlot.RIGHT_BOTTOM) }
            val showBottom = updated.any { it.isOpen && it.dockSlot == DockSlot.BOTTOM }
            persistLayout(updated, clearFloat)
            st.copy(
                windowConfigs = updated,
                floatingWindowId = clearFloat,
                showRightPanel = showRight,
                showBottomPanel = showBottom,
                statusMessage = "${windowId.title}: ${if (nowOpen) "Opened" else "Closed"}",
            )
        }
    }

    fun focusOrOpenWindow(windowId: EditorWindowId) {
        _uiState.update { st ->
            val updated = st.windowConfigs.map { w ->
                if (w.windowId == windowId) w.copy(isOpen = true) else w
            }
            val targetCfg = updated.first { it.windowId == windowId }
            val bottomOrder = updated.filter { it.isOpen && it.dockSlot == DockSlot.BOTTOM }.sortedBy { it.order }
            val bottomIdx = bottomOrder.indexOfFirst { it.windowId == windowId }
            persistLayout(updated, st.floatingWindowId)
            st.copy(
                windowConfigs = updated,
                showRightPanel = if (targetCfg.dockSlot == DockSlot.RIGHT_TOP || targetCfg.dockSlot == DockSlot.RIGHT_BOTTOM) true else st.showRightPanel,
                showBottomPanel = if (targetCfg.dockSlot == DockSlot.BOTTOM) true else st.showBottomPanel,
                bottomDockTab = if (bottomIdx >= 0) bottomIdx else st.bottomDockTab,
            )
        }
    }

    fun swapDockWindowOrder(windowId: EditorWindowId, delta: Int) {
        _uiState.update { st ->
            val target = st.windowConfigs.firstOrNull { it.windowId == windowId } ?: return@update st
            val peers = st.windowConfigs.filter { it.isOpen && it.dockSlot == target.dockSlot }.sortedBy { it.order }
            val idx = peers.indexOfFirst { it.windowId == windowId }
            val swapIdx = idx + delta
            if (idx < 0 || swapIdx !in peers.indices) return@update st
            val a = peers[idx]
            val b = peers[swapIdx]
            val updated = st.windowConfigs.map { w ->
                when (w.windowId) {
                    a.windowId -> w.copy(order = b.order)
                    b.windowId -> w.copy(order = a.order)
                    else -> w
                }
            }.sortedBy { it.order }
            persistLayout(updated, st.floatingWindowId)
            st.copy(windowConfigs = updated, statusMessage = "Reordered ${windowId.title}")
        }
    }

    fun moveWindowDock(windowId: EditorWindowId, newDock: DockSlot) {
        _uiState.update { st ->
            val updated = st.windowConfigs.map { w ->
                if (w.windowId == windowId) w.copy(isOpen = true, dockSlot = newDock) else w
            }
            persistLayout(updated, st.floatingWindowId)
            st.copy(
                windowConfigs = updated,
                showRightPanel = if (newDock == DockSlot.RIGHT_TOP || newDock == DockSlot.RIGHT_BOTTOM) true else st.showRightPanel,
                showBottomPanel = if (newDock == DockSlot.BOTTOM) true else st.showBottomPanel,
                statusMessage = "Docked ${windowId.title} -> ${newDock.name}",
            )
        }
    }

    fun toggleFloatingWindow(windowId: EditorWindowId) {
        _uiState.update { st ->
            val nextFloat = if (st.floatingWindowId == windowId) null else windowId
            val updated = st.windowConfigs.map { w ->
                if (w.windowId == windowId) w.copy(isOpen = true) else w
            }
            persistLayout(updated, nextFloat)
            st.copy(
                windowConfigs = updated,
                floatingWindowId = nextFloat,
                statusMessage = if (nextFloat != null) "Popped out ${windowId.title}" else "Re-docked ${windowId.title}",
            )
        }
    }

    fun resetWindowLayout() {
        val defaults = EditorWindowId.entries.map { WindowConfigUi(it) }
        persistLayout(defaults, null)
        _uiState.update {
            it.copy(
                showRightPanel = true,
                showBottomPanel = true,
                showStatsOverlay = true,
                isViewportMaximized = false,
                rightPanelWidthDp = 300f,
                bottomPanelHeightDp = 178f,
                bottomDockTab = 0,
                windowConfigs = defaults,
                floatingWindowId = null,
                activeLayoutPreset = "Default",
                statusMessage = "Layout reset",
            )
        }
    }

    fun setEditorLayoutPreset(preset: String) {
        _uiState.update { st ->
            when (preset) {
                "Wide Viewport" -> st.copy(
                    showPlaceActorsPanel = false,
                    showRightPanel = true,
                    showBottomPanel = false,
                    isViewportMaximized = false,
                    rightPanelWidthDp = 250f,
                    activeLayoutPreset = preset,
                    statusMessage = "Layout: $preset",
                )
                "Tall Inspector" -> st.copy(
                    showPlaceActorsPanel = false,
                    showRightPanel = true,
                    showBottomPanel = true,
                    isViewportMaximized = false,
                    rightPanelWidthDp = 360f,
                    bottomPanelHeightDp = 150f,
                    outlinerWeight = 0.36f,
                    activeLayoutPreset = preset,
                    statusMessage = "Layout: $preset",
                )
                "Animation Focus" -> st.copy(
                    showPlaceActorsPanel = false,
                    showRightPanel = true,
                    showBottomPanel = true,
                    isViewportMaximized = false,
                    bottomPanelHeightDp = 260f,
                    bottomDockTab = 1,
                    activeLayoutPreset = preset,
                    statusMessage = "Layout: $preset",
                )
                else -> st.copy(
                    showPlaceActorsPanel = false,
                    showRightPanel = true,
                    showBottomPanel = true,
                    isViewportMaximized = false,
                    rightPanelWidthDp = 300f,
                    bottomPanelHeightDp = 178f,
                    outlinerWeight = 0.42f,
                    bottomDockTab = 0,
                    activeLayoutPreset = "Default",
                    statusMessage = "Layout: Default",
                )
            }
        }
    }

    // ======================== Entity CRUD & Multi-Selection ========================
    fun toggleMultiSelectMode() {
        val next = !_uiState.value.multiSelectMode
        glView?.isMultiSelectMode = next
        _uiState.update {
            val base = if (it.selectedEntityId > 0) setOf(it.selectedEntityId) else emptySet()
            it.copy(
                multiSelectMode = next,
                multiSelectIds = if (next) (it.multiSelectIds + base) else base,
                statusMessage = if (next) "Multi-Select Mode ON (Tap actors to add/remove)" else "Single-Select Mode",
            )
        }
    }

    fun selectEntity(id: Int, additive: Boolean = false) {
        val target = _uiState.value.entities.firstOrNull { it.id == id }
        val clipName = target?.let { entityCustomClipNames[it.id] }
        val cachedKeys = if (clipName != null) customClipsCache[clipName]?.keyframes ?: emptyList() else emptyList()
        _uiState.update { st ->
            val nextSet = if (additive || st.multiSelectMode) {
                if (id <= 0) st.multiSelectIds
                else if (id in st.multiSelectIds && st.multiSelectIds.size > 1) st.multiSelectIds - id
                else st.multiSelectIds + id
            } else {
                if (id > 0) setOf(id) else emptySet()
            }
            val nextPrimary = if (id in nextSet) id else nextSet.lastOrNull() ?: id
            st.copy(
                selectedEntityId = nextPrimary,
                multiSelectIds = nextSet,
                entityKeyframes = if (cachedKeys.isNotEmpty()) cachedKeys else st.entityKeyframes,
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSelectEntityEx(id, additive || _uiState.value.multiSelectMode)
        }
    }

    fun toggleSelectEntity(id: Int) {
        selectEntity(id, additive = true)
    }

    fun selectAllMeshActors() {
        val ids = _uiState.value.entities.filter { it.type != EntityType.GROUP }.map { it.id }.toSet()
        if (ids.isEmpty()) return
        val primary = ids.first()
        _uiState.update {
            it.copy(
                selectedEntityId = primary,
                multiSelectIds = ids,
                statusMessage = "Selected ${ids.size} actors",
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSelectEntityEx(primary, false)
            ids.drop(1).forEach { AstaNativeBridge.nativeSelectEntityEx(it, true) }
        }
    }

    fun selectNone() {
        _uiState.update { it.copy(selectedEntityId = 0, multiSelectIds = emptySet(), statusMessage = "Selection cleared") }
        glView?.runOnGlThread { AstaNativeBridge.nativeSelectEntity(0) }
    }

    fun invertSelection() {
        val st = _uiState.value
        val allIds = st.entities.filter { it.type != EntityType.GROUP }.map { it.id }.toSet()
        val currentIds = st.multiSelectIds.ifEmpty { if (st.selectedEntityId > 0) setOf(st.selectedEntityId) else emptySet() }
        val inverted = allIds - currentIds
        if (inverted.isEmpty()) {
            selectNone()
            return
        }
        val primary = inverted.first()
        _uiState.update {
            it.copy(
                selectedEntityId = primary,
                multiSelectIds = inverted,
                statusMessage = "Inverted selection (${inverted.size} actors)",
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSelectEntityEx(primary, false)
            inverted.drop(1).forEach { AstaNativeBridge.nativeSelectEntityEx(it, true) }
        }
    }

    fun selectSimilar() {
        val target = _uiState.value.selectedEntity ?: run {
            setStatus("Select an actor first")
            return
        }
        selectByType(target.type)
    }

    fun selectByType(type: EntityType) {
        val ids = _uiState.value.entities.filter { it.type == type }.map { it.id }.toSet()
        if (ids.isEmpty()) {
            setStatus("No actors of type ${type.label}")
            return
        }
        val primary = ids.first()
        _uiState.update {
            it.copy(
                selectedEntityId = primary,
                multiSelectIds = ids,
                statusMessage = "Selected ${ids.size} ${type.label} actor(s)",
            )
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSelectEntityEx(primary, false)
            ids.drop(1).forEach { AstaNativeBridge.nativeSelectEntityEx(it, true) }
        }
    }

    fun createCameraActor() {
        pushUndoSnapshot()
        val existing = _uiState.value.entities
        val count = existing.count { it.cameraEnabled } + 1
        val name = "Camera_$count"
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                val id = AstaNativeBridge.nativeCreateEntity(name, EntityType.GROUP.nativeValue, 0)
                if (id > 0) {
                    AstaNativeBridge.nativeAddComponent(id, ComponentTypeUi.CAMERA.nativeValue)
                    AstaNativeBridge.nativeSetEntityCameraComponent(id, true, 60f, false)
                }
            }
        } else {
            val nextId = (existing.maxOfOrNull { it.id } ?: 0) + 1
            val created = SceneEntityUi(
                id = nextId,
                parentId = 0,
                name = name,
                type = EntityType.GROUP,
                cameraEnabled = true,
                cameraFovDeg = 60f,
            )
            _uiState.update {
                it.copy(entities = it.entities + created, selectedEntityId = nextId, multiSelectIds = setOf(nextId))
            }
        }
        appendLog("INFO", "Outliner", "Spawned $name")
        setStatus("Created $name")
    }

    fun copySelectedEntities() {
        val st = _uiState.value
        val selIds = st.multiSelectIds.ifEmpty { st.selectedEntityId.takeIf { it > 0 }?.let { setOf(it) } ?: emptySet() }
        val copied = st.entities.filter { it.id in selIds }
        if (copied.isEmpty()) {
            setStatus("Nothing selected to copy")
            return
        }
        _uiState.update { it.copy(clipboardEntities = copied, clipboardIsCut = false) }
        setStatus("Copied ${copied.size} actor(s)")
    }

    fun cutSelectedEntities() {
        val st = _uiState.value
        val selIds = st.multiSelectIds.ifEmpty { st.selectedEntityId.takeIf { it > 0 }?.let { setOf(it) } ?: emptySet() }
        val unlocked = st.entities.filter { it.id in selIds && !it.locked }
        if (unlocked.isEmpty()) {
            setStatus("Nothing unlocked to cut")
            return
        }
        _uiState.update { it.copy(clipboardEntities = unlocked, clipboardIsCut = true) }
        pushUndoSnapshot()
        val cutIds = unlocked.map { it.id }.toSet()
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                cutIds.forEach { AstaNativeBridge.nativeDeleteEntity(it) }
            }
        } else {
            _uiState.update { cur ->
                val remaining = cur.entities.filterNot { it.id in cutIds || it.parentId in cutIds }
                val nextSel = remaining.firstOrNull()?.id ?: 0
                cur.copy(entities = remaining, selectedEntityId = nextSel, multiSelectIds = if (nextSel > 0) setOf(nextSel) else emptySet())
            }
        }
        setStatus("Cut ${unlocked.size} actor(s)")
    }

    fun pasteEntities() {
        val st = _uiState.value
        if (st.clipboardEntities.isEmpty()) {
            setStatus("Clipboard is empty")
            return
        }
        pushUndoSnapshot()
        val pastedList = st.clipboardEntities
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                pastedList.forEach { src ->
                    val newId = AstaNativeBridge.nativeCreateEntity("${src.name}_Paste", src.type.nativeValue, src.parentId)
                    if (newId > 0) {
                        val ox = if (st.clipboardIsCut) src.position.x else src.position.x + 0.6f
                        val oz = if (st.clipboardIsCut) src.position.z else src.position.z + 0.6f
                        AstaNativeBridge.nativeSetEntityTransform(
                            newId, ox, src.position.y, oz,
                            src.rotation.x, src.rotation.y, src.rotation.z,
                            src.scale.x, src.scale.y, src.scale.z,
                        )
                        AstaNativeBridge.nativeSetEntityMaterial(newId, src.materialId)
                    }
                }
            }
        } else {
            var nextId = (st.entities.maxOfOrNull { it.id } ?: 0) + 1
            val clones = pastedList.map { src ->
                src.copy(
                    id = nextId++,
                    name = if (st.clipboardIsCut) src.name else "${src.name}_Paste",
                    position = Vec3Data(
                        if (st.clipboardIsCut) src.position.x else src.position.x + 0.6f,
                        src.position.y,
                        if (st.clipboardIsCut) src.position.z else src.position.z + 0.6f,
                    ),
                )
            }
            val newIds = clones.map { it.id }.toSet()
            _uiState.update { cur ->
                cur.copy(
                    entities = cur.entities + clones,
                    selectedEntityId = newIds.firstOrNull() ?: cur.selectedEntityId,
                    multiSelectIds = newIds,
                    clipboardIsCut = false,
                )
            }
        }
        appendLog("INFO", "Edit", "Pasted ${pastedList.size} actor(s)")
        setStatus("Pasted ${pastedList.size} actor(s)")
    }

    fun toggleEntityLocked(id: Int) {
        val target = _uiState.value.entities.firstOrNull { it.id == id } ?: return
        val next = !target.locked
        _uiState.update { st ->
            st.copy(
                entities = st.entities.map { if (it.id == id) it.copy(locked = next) else it },
                isDirty = true,
                statusMessage = "${target.name}: ${if (next) "Locked" else "Unlocked"}",
            )
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetEntityLocked(id, next) }
    }

    fun updateEntityMobility(entityId: Int, mobility: ActorMobility) {
        val target = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        pushUndoSnapshot()
        val isStatic = mobility == ActorMobility.STATIC
        val isKinematic = mobility == ActorMobility.STATIONARY
        val updated = target.copy(mobility = mobility, isStatic = isStatic, isKinematic = isKinematic)
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) updated else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetEntityPhysics(
                updated.id, updated.physicsEnabled, updated.mass, updated.gravityEnabled,
                updated.isStatic, updated.isKinematic, updated.collisionEnabled, updated.collisionShape.nativeValue,
            )
        }
        setStatus("${target.name} mobility -> ${mobility.label}")
    }

    fun requestDeleteEntities(ids: List<Int>) {
        val st = _uiState.value
        val valid = st.entities.filter { it.id in ids && !it.locked }.map { it.id }
        val lockedCount = st.entities.count { it.id in ids && it.locked }
        if (valid.isEmpty()) {
            setStatus(if (lockedCount > 0) "Selected actor(s) are locked — unlock before deleting" else "No actor selected")
            return
        }
        _uiState.update {
            it.copy(
                pendingDeleteEntityIds = valid,
                activeDialog = EditorDialogType.CONFIRM_DELETE_ENTITY,
            )
        }
    }

    fun requestDeleteSelectedEntity() {
        val st = _uiState.value
        val selIds = st.multiSelectIds.ifEmpty {
            st.selectedEntityId.takeIf { it > 0 }?.let { setOf(it) } ?: emptySet()
        }.toList()
        requestDeleteEntities(selIds)
    }

    fun confirmDeletePendingEntities() {
        val ids = _uiState.value.pendingDeleteEntityIds
        _uiState.update { it.copy(pendingDeleteEntityIds = emptyList(), activeDialog = EditorDialogType.NONE) }
        if (ids.isEmpty()) return
        pushUndoSnapshot()
        val idSet = ids.toSet()
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                ids.forEach { AstaNativeBridge.nativeDeleteEntity(it) }
            }
        } else {
            _uiState.update { st ->
                val remaining = st.entities.filterNot { it.id in idSet || it.parentId in idSet }
                val nextSel = remaining.firstOrNull()?.id ?: 0
                st.copy(
                    entities = remaining,
                    selectedEntityId = nextSel,
                    multiSelectIds = if (nextSel > 0) setOf(nextSel) else emptySet(),
                )
            }
        }
        appendLog("INFO", "Outliner", "Deleted ${ids.size} actor(s)")
        setStatus("Deleted ${ids.size} actor(s)")
    }

    fun cancelPendingDelete() {
        _uiState.update {
            it.copy(
                pendingDeleteEntityIds = emptyList(),
                pendingDeleteAssetPath = null,
                activeDialog = EditorDialogType.NONE,
            )
        }
    }

    fun createEntity(type: EntityType, parentId: Int = 0) {
        pushUndoSnapshot()
        val existing = _uiState.value.entities
        val count = existing.count { it.type == type } + 1
        val name = when (type) {
            EntityType.SKY_ATMOSPHERE,
            EntityType.VOLUMETRIC_CLOUD,
            EntityType.EXPONENTIAL_HEIGHT_FOG,
            EntityType.SKY_LIGHT,
            EntityType.PLAYER_START,
            -> if (count == 1) type.label else "${type.label}_$count"
            else -> "${type.label.replace(" ", "_")}_$count"
        }
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                AstaNativeBridge.nativeCreateEntity(name, type.nativeValue, parentId)
            }
        } else {
            val nextId = (existing.maxOfOrNull { it.id } ?: 0) + 1
            val created = SceneEntityUi(
                id = nextId,
                parentId = parentId,
                name = name,
                type = type,
                lightColor = if (type == EntityType.SKY_LIGHT) Vec3Data(0.58f, 0.72f, 0.90f) else Vec3Data(1f, 0.96f, 0.9f),
                lightIntensity = if (type == EntityType.SKY_LIGHT) 0.68f else 2.4f,
            )
            _uiState.update {
                it.copy(entities = it.entities + created, selectedEntityId = nextId, multiSelectIds = setOf(nextId))
            }
        }
        appendLog("INFO", "Outliner", "Spawned $name")
        setStatus("Created $name")
    }

    fun duplicateSelected() {
        val selIds = _uiState.value.multiSelectIds.ifEmpty {
            _uiState.value.selectedEntityId.takeIf { it > 0 }?.let { setOf(it) } ?: emptySet()
        }
        if (selIds.isEmpty()) return
        pushUndoSnapshot()
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                if (selIds.size > 1) AstaNativeBridge.nativeDuplicateSelected()
                else AstaNativeBridge.nativeDuplicateEntity(selIds.first())
            }
        } else {
            var nextId = (_uiState.value.entities.maxOfOrNull { it.id } ?: 0) + 1
            val clones = _uiState.value.entities.filter { it.id in selIds }.map { src ->
                src.copy(
                    id = nextId++,
                    name = "${src.name}_Copy",
                    position = Vec3Data(src.position.x + 0.6f, src.position.y, src.position.z + 0.6f),
                )
            }
            val newIds = clones.map { it.id }.toSet()
            _uiState.update {
                it.copy(
                    entities = it.entities + clones,
                    selectedEntityId = newIds.firstOrNull() ?: it.selectedEntityId,
                    multiSelectIds = newIds,
                )
            }
        }
        setStatus("Duplicated ${selIds.size} actor(s)")
    }

    fun deleteSelected() {
        val selIds = _uiState.value.multiSelectIds.ifEmpty {
            _uiState.value.selectedEntityId.takeIf { it > 0 }?.let { setOf(it) } ?: emptySet()
        }
        if (selIds.isEmpty()) return
        pushUndoSnapshot()
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                if (selIds.size > 1) AstaNativeBridge.nativeDeleteSelected()
                else AstaNativeBridge.nativeDeleteEntity(selIds.first())
            }
        } else {
            _uiState.update { st ->
                val remaining = st.entities.filterNot { it.id in selIds || it.parentId in selIds }
                val nextSel = remaining.firstOrNull()?.id ?: 0
                st.copy(
                    entities = remaining,
                    selectedEntityId = nextSel,
                    multiSelectIds = if (nextSel > 0) setOf(nextSel) else emptySet(),
                )
            }
        }
        setStatus("Deleted ${selIds.size} actor(s)")
    }

    fun hideSelected() {
        val selIds = _uiState.value.multiSelectIds.ifEmpty {
            _uiState.value.selectedEntityId.takeIf { it > 0 }?.let { setOf(it) } ?: emptySet()
        }
        if (selIds.isEmpty()) return
        pushUndoSnapshot()
        val anyVisible = _uiState.value.entities.any { it.id in selIds && it.visible }
        val nextVis = !anyVisible
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id in selIds) it.copy(visible = nextVis) else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            selIds.forEach { AstaNativeBridge.nativeSetEntityVisible(it, nextVis) }
        }
        setStatus(if (nextVis) "Shown ${selIds.size} actor(s)" else "Hidden ${selIds.size} actor(s)")
    }

    fun deleteEntity(id: Int) {
        pushUndoSnapshot()
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                AstaNativeBridge.nativeDeleteEntity(id)
            }
        } else {
            _uiState.update { st ->
                val remaining = st.entities.filterNot { it.id == id || it.parentId == id }
                val nextSel = remaining.firstOrNull()?.id ?: 0
                st.copy(
                    entities = remaining,
                    selectedEntityId = nextSel,
                    multiSelectIds = if (nextSel > 0) setOf(nextSel) else emptySet(),
                )
            }
        }
        setStatus("Deleted actor")
    }

    fun renameSelectedEntity(newName: String) {
        val sel = _uiState.value.selectedEntity ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == sel.id) it.copy(name = clean) else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeRenameEntity(sel.id, clean)
        }
        closeDialog()
        setStatus("Renamed to $clean")
    }

    fun moveEntityToGroup(entityId: Int, groupId: Int) {
        pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) it.copy(parentId = groupId) else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeReparentEntity(entityId, groupId)
        }
    }

    fun toggleEntityVisible(id: Int, currentVisible: Boolean) {
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == id) it.copy(visible = !currentVisible) else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetEntityVisible(id, !currentVisible)
        }
    }

    fun updateEntityTransform(entity: SceneEntityUi, pos: Vec3Data, rot: Vec3Data, scale: Vec3Data, recordUndo: Boolean = false) {
        if (entity.locked) {
            setStatus("${entity.name} is locked — unlock to transform")
            return
        }
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { state ->
            state.copy(
                isDirty = true,
                entities = state.entities.map {
                    if (it.id == entity.id) it.copy(position = pos, rotation = rot, scale = scale) else it
                },
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetEntityTransform(
                entity.id, pos.x, pos.y, pos.z, rot.x, rot.y, rot.z, scale.x, scale.y, scale.z
            )
        }
    }

    fun assignEntityMaterial(entityId: Int, materialId: Int) {
        pushUndoSnapshot()
        _uiState.update { state ->
            state.copy(entities = state.entities.map {
                if (it.id == entityId) it.copy(materialId = materialId) else it
            })
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetEntityMaterial(entityId, materialId) }
    }

    fun updateEntityShadows(entityId: Int, castShadows: Boolean, receiveShadows: Boolean) {
        _uiState.update { state ->
            state.copy(entities = state.entities.map {
                if (it.id == entityId) it.copy(castShadows = castShadows, receiveShadows = receiveShadows) else it
            })
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetEntityShadows(entityId, castShadows, receiveShadows) }
    }

    fun toggleEntityAutoRotate(entityId: Int, enabled: Boolean) {
        _uiState.update { state ->
            state.copy(entities = state.entities.map {
                if (it.id == entityId) it.copy(autoRotate = enabled) else it
            })
        }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetEntityAutoRotate(entityId, enabled) }
    }

    fun updateEntityLight(entity: SceneEntityUi) {
        _uiState.update { state ->
            state.copy(entities = state.entities.map { if (it.id == entity.id) entity else it })
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetEntityLight(
                entity.id,
                entity.lightColor.x, entity.lightColor.y, entity.lightColor.z,
                entity.lightIntensity, entity.lightRange,
                entity.lightInnerCone, entity.lightOuterCone, entity.lightCastShadows,
            )
        }
    }

    fun updateEntityPhysics(entity: SceneEntityUi, recordUndo: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { state ->
            state.copy(entities = state.entities.map { if (it.id == entity.id) entity else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetEntityPhysics(
                entity.id,
                entity.physicsEnabled,
                entity.mass,
                entity.gravityEnabled,
                entity.isStatic,
                entity.isKinematic,
                entity.collisionEnabled,
                entity.collisionShape.nativeValue,
            )
        }
    }

    // ======================== Dynamic Component System & Playable Character ========================
    fun addComponentToEntity(entityId: Int, compType: ComponentTypeUi) {
        val ent = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        pushUndoSnapshot()
        val updated = when (compType) {
            ComponentTypeUi.STATIC_MESH -> ent.copy(hasStaticMeshComponent = true)
            ComponentTypeUi.CAMERA -> ent.copy(cameraEnabled = true)
            ComponentTypeUi.LIGHT -> ent.copy(hasLightComponent = true)
            ComponentTypeUi.AUDIO -> ent.copy(audioEnabled = true)
            ComponentTypeUi.COLLISION -> ent.copy(collisionEnabled = true)
            ComponentTypeUi.PHYSICS -> ent.copy(physicsEnabled = true, collisionEnabled = true)
            ComponentTypeUi.CHARACTER -> ent.copy(
                characterEnabled = true,
                physicsEnabled = true,
                collisionEnabled = true,
                animEnabled = true,
                animUseStateMachine = true,
                animPlaying = true,
            )
            ComponentTypeUi.MOVEMENT -> ent.copy(movementEnabled = true)
        }
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) updated else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeAddComponent(entityId, compType.nativeValue)
        }
        appendLog("INFO", "Components", "Added ${compType.label} to ${ent.name}")
        setStatus("Added ${compType.label} to ${ent.name}")
    }

    fun removeComponentFromEntity(entityId: Int, compType: ComponentTypeUi) {
        val ent = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        pushUndoSnapshot()
        val updated = when (compType) {
            ComponentTypeUi.STATIC_MESH -> ent.copy(hasStaticMeshComponent = false)
            ComponentTypeUi.CAMERA -> ent.copy(cameraEnabled = false, cameraActivePreview = false)
            ComponentTypeUi.LIGHT -> ent.copy(hasLightComponent = false)
            ComponentTypeUi.AUDIO -> ent.copy(audioEnabled = false, audioPlaying = false)
            ComponentTypeUi.COLLISION -> ent.copy(collisionEnabled = false)
            ComponentTypeUi.PHYSICS -> ent.copy(physicsEnabled = false)
            ComponentTypeUi.CHARACTER -> ent.copy(characterEnabled = false)
            ComponentTypeUi.MOVEMENT -> ent.copy(movementEnabled = false)
        }
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) updated else it })
        }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeRemoveComponent(entityId, compType.nativeValue)
        }
        appendLog("INFO", "Components", "Removed ${compType.label} from ${ent.name}")
        setStatus("Removed ${compType.label} from ${ent.name}")
    }

    fun updateCameraComponent(entity: SceneEntityUi, recordUndo: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(entities = st.entities.map {
                when {
                    it.id == entity.id -> entity
                    entity.cameraActivePreview && it.cameraActivePreview -> it.copy(cameraActivePreview = false)
                    else -> it
                }
            })
        }
        glView?.runOnGlThread(syncAfter = recordUndo) {
            AstaNativeBridge.nativeSetEntityCameraComponent(
                entity.id, entity.cameraEnabled, entity.cameraFovDeg, entity.cameraActivePreview
            )
        }
    }

    fun updateAudioComponent(entity: SceneEntityUi, recordUndo: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entity.id) entity else it })
        }
        glView?.runOnGlThread(syncAfter = recordUndo) {
            AstaNativeBridge.nativeSetEntityAudioComponent(
                entity.id, entity.audioEnabled, entity.audioClipPath,
                entity.audioVolume, entity.audioLoop, entity.audioSpatial3D,
                entity.audioMaxDistance, entity.audioPlaying,
            )
        }
    }

    fun updateCharacterComponent(entity: SceneEntityUi, recordUndo: Boolean = true) {
        val synced = entity.copy(
            characterFollowCam = entity.characterCameraMode != CharacterCameraModeUi.FREE,
            characterCrouchHeight = entity.characterCrouchHeight.coerceIn(0.65f, (entity.characterCapsuleHeight - 0.15f).coerceAtLeast(0.7f)),
        )
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == synced.id) synced else it })
        }
        glView?.runOnGlThread(syncAfter = recordUndo) {
            AstaNativeBridge.nativeSetEntityCharacterSettings(
                synced.id,
                synced.characterEnabled,
                synced.characterMoveSpeed,
                synced.characterRunMult,
                synced.characterCrouchSpeedMult,
                synced.characterJumpVel,
                synced.characterCapsuleRadius,
                synced.characterCapsuleHeight,
                synced.characterCrouchHeight,
                synced.characterGravityScale,
                synced.characterCameraMode.nativeValue,
                synced.characterCameraCollision,
                synced.characterFollowDistance,
                synced.characterFollowHeight,
            )
        }
    }

    fun setCharacterCameraMode(entityId: Int, mode: CharacterCameraModeUi) {
        val target = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        val updated = target.copy(
            characterCameraMode = mode,
            characterFollowCam = mode != CharacterCameraModeUi.FREE,
        )
        updateCharacterComponent(updated, recordUndo = false)
        setStatus("Character Camera: ${mode.label}")
    }

    fun cycleCharacterCameraMode() {
        val active = _uiState.value.entities.firstOrNull { it.characterEnabled } ?: return
        val next = when (active.characterCameraMode) {
            CharacterCameraModeUi.THIRD_PERSON -> CharacterCameraModeUi.FIRST_PERSON
            CharacterCameraModeUi.FIRST_PERSON -> CharacterCameraModeUi.FREE
            CharacterCameraModeUi.FREE -> CharacterCameraModeUi.THIRD_PERSON
        }
        setCharacterCameraMode(active.id, next)
    }

    fun updateMobileControlsConfig(config: MobileControlsConfig, persist: Boolean = true) {
        val clamped = config.copy(
            joystickOffsetX = config.joystickOffsetX.coerceIn(-120f, 180f),
            joystickOffsetY = config.joystickOffsetY.coerceIn(-180f, 60f),
            joystickScale = config.joystickScale.coerceIn(0.7f, 1.5f),
            actionsOffsetX = config.actionsOffsetX.coerceIn(-180f, 120f),
            actionsOffsetY = config.actionsOffsetY.coerceIn(-180f, 60f),
            actionsScale = config.actionsScale.coerceIn(0.7f, 1.5f),
            opacity = config.opacity.coerceIn(0.35f, 1.0f),
        )
        _uiState.update { it.copy(mobileControlsConfig = clamped) }
        if (persist) {
            val r = repo
            if (r != null) {
                viewModelScope.launch(Dispatchers.IO) { r.saveMobileControlsConfig(clamped) }
            }
        }
    }

    fun setEditingMobileControls(editing: Boolean) {
        val allowed = editing && _uiState.value.isPlaying
        _uiState.update { it.copy(editingMobileControls = allowed) }
        if (allowed) {
            setStatus("HUD Edit Mode: Drag controls to reposition · Adjust scale & opacity")
        }
    }

    fun resetMobileControlsConfig() {
        updateMobileControlsConfig(MobileControlsConfig(), persist = true)
        setStatus("Mobile controls reset to defaults")
    }

    fun updateMovementComponent(entity: SceneEntityUi, recordUndo: Boolean = true) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entity.id) entity else it })
        }
        glView?.runOnGlThread(syncAfter = recordUndo) {
            AstaNativeBridge.nativeSetEntityMovementComponent(
                entity.id, entity.movementEnabled, entity.movementLinearSpeed,
                0f, 1f, 0f, 0.5f, 0f, entity.movementRotateY, 0f,
            )
        }
    }

    fun createPlayableCharacter() {
        pushUndoSnapshot()
        val count = _uiState.value.entities.count { it.characterEnabled } + 1
        val name = "Player_Character_$count"
        if (glView != null && AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                AstaNativeBridge.nativeCreatePlayableCharacter(name, 0)
            }
        } else {
            val nextId = (_uiState.value.entities.maxOfOrNull { it.id } ?: 0) + 1
            val created = SceneEntityUi(
                id = nextId,
                parentId = 0,
                name = name,
                type = EntityType.SKINNED_MESH,
                position = Vec3Data(0f, 0.25f, 2f),
                physicsEnabled = true,
                collisionEnabled = true,
                animEnabled = true,
                animUseStateMachine = true,
                animPlaying = true,
                characterEnabled = true,
                cameraEnabled = true,
            )
            _uiState.update {
                it.copy(entities = it.entities + created, selectedEntityId = nextId, multiSelectIds = setOf(nextId))
            }
        }
        appendLog("INFO", "Character", "Spawned $name (12-Bone Rig + Physics Capsule + 3rd-Person Follow Cam)")
        setStatus("Created Playable Character $name (Press Play & move via HUD or WASD)")
    }

    fun setCharacterTouchInput(moveX: Float, moveY: Float, sprint: Boolean, jump: Boolean, crouch: Boolean = false) {
        if (!AstaNativeBridge.isLoaded()) return
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetCharacterTouchInputV2(moveX, moveY, sprint, jump, crouch)
        }
    }

    fun setCharacterKeyboardInput(
        forward: Boolean, backward: Boolean, left: Boolean, right: Boolean, sprint: Boolean, jump: Boolean, crouch: Boolean = false,
    ) {
        if (!AstaNativeBridge.isLoaded()) return
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetCharacterKeyboardInputV2(forward, backward, left, right, sprint, jump, crouch)
        }
    }

    fun runCharacterSelfTests() {
        if (!AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = "Native character self-tests require libasta_engine.so loaded.\nOpen the viewport on an Android device/emulator first.",
                    statusMessage = "Character self-tests unavailable (native library not loaded)",
                )
            }
            return
        }
        val report = runCatching { AstaNativeBridge.nativeRunCharacterSelfTests() }
            .getOrElse { "Error executing native character self-tests: ${it.message}" }
        _uiState.update {
            it.copy(
                activeDialog = EditorDialogType.BUILD_REPORT,
                buildReportText = report,
                statusMessage = if (report.contains("[FAIL]")) "Character self-tests reported failures" else "All native C++ character self-tests passed",
            )
        }
    }

    fun applyPhysicsImpulse(entityId: Int, impulse: Vec3Data) {
        glView?.runOnGlThread {
            AstaNativeBridge.nativeApplyPhysicsImpulse(entityId, impulse.x, impulse.y, impulse.z)
        }
        setStatus("Applied physics impulse (${impulse.x}, ${impulse.y}, ${impulse.z})")
    }

    fun raycastEntityDown(entityId: Int) {
        val view = glView
        if (view == null || !AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    lastRaycastInfo = "Viewport not active",
                    statusMessage = "Raycast skipped: viewport not initialized",
                )
            }
            return
        }
        view.runOnGlThread(syncAfter = false) {
            val raw = AstaNativeBridge.nativeRaycastEntityDown(entityId)
            val parts = raw.split('|')
            val hit = parts.getOrNull(0) == "1"
            val summary = if (hit && parts.size >= 10) {
                val dist = parts[1]
                val py = parts[3]
                val ny = parts[6]
                val hitId = parts[8]
                val isGnd = parts[9] == "1"
                "Hit #${hitId} · dist=${dist}m · y=${py} · nY=${ny}" + if (isGnd) " (GROUND)" else ""
            } else {
                "No physics surface below"
            }
            _uiState.update {
                it.copy(
                    physicsDebugVisible = true,
                    lastRaycastInfo = summary,
                    statusMessage = "Physics Raycast: $summary",
                )
            }
            AstaNativeBridge.nativeSetPhysicsDebugVisible(true)
        }
    }

    // ======================== Material & Texture CRUD ========================
    fun createMaterial(name: String, baseColor: Vec3Data = Vec3Data(0.32f, 0.72f, 0.94f), metallic: Float = 0.5f, roughness: Float = 0.3f) {
        val clean = name.trim().ifEmpty { "M_Custom_${_uiState.value.materials.size + 1}" }
        glView?.runOnGlThread(syncAfter = true) {
            val matId = AstaNativeBridge.nativeCreateMaterial(clean, baseColor.x, baseColor.y, baseColor.z, metallic, roughness)
            val selId = _uiState.value.selectedEntityId
            if (selId > 0 && matId > 0) {
                AstaNativeBridge.nativeSetEntityMaterial(selId, matId)
            }
        }
        repo?.writeMaterialDescriptor(clean, MaterialUi(0, clean, baseColor, metallic, roughness))
        refreshAssets()
        closeDialog()
        setStatus("Created material $clean")
    }

    fun updateMaterial(mat: MaterialUi) {
        _uiState.update { state ->
            state.copy(materials = state.materials.map { if (it.id == mat.id) mat else it })
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeUpdateMaterial(
                mat.id,
                mat.baseColor.x, mat.baseColor.y, mat.baseColor.z,
                mat.metallic, mat.roughness, mat.normalStrength,
                mat.emissive.x, mat.emissive.y, mat.emissive.z,
                mat.uvTiling, mat.useCheckerPattern, mat.alpha,
            )
            AstaNativeBridge.nativeSetMaterialPbrExtras(mat.id, mat.alphaCutoff, mat.doubleSided)
        }
    }

    fun assignTextureToSelectedMaterial(texId: Int, isNormalMap: Boolean) {
        val mat = _uiState.value.selectedMaterial ?: return
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeAssignMaterialTexture(mat.id, texId, isNormalMap)
        }
        setStatus(if (isNormalMap) "Applied Normal Map to ${mat.name}" else "Applied Base Color Map to ${mat.name}")
    }

    // ======================== Scene Save / Load / New ========================
    fun newEmptyScene() {
        pushUndoSnapshot()
        val defaultEnv = EnvironmentStateUi()
        if (glView != null && AstaNativeBridge.isLoaded()) {
            _uiState.update {
                it.copy(
                    currentSceneName = "Untitled",
                    isPlaying = false,
                    ambientColor = Vec3Data(0.58f, 0.72f, 0.90f),
                    ambientIntensity = 0.62f,
                    savedAmbientIntensityBeforeMute = 0.62f,
                    lightingEnabled = true,
                    environment = defaultEnv,
                    isDirty = false,
                )
            }
            glView?.runOnGlThread(syncAfter = true) {
                AstaNativeBridge.nativeResetDefaultScene()
            }
        } else {
            val lightingId = 1
            val defaultEntities = listOf(
                SceneEntityUi(id = lightingId, parentId = 0, name = "Lighting", type = EntityType.GROUP),
                SceneEntityUi(
                    id = 2,
                    parentId = lightingId,
                    name = "DirectionalLight",
                    type = EntityType.DIRECTIONAL_LIGHT,
                    position = Vec3Data(0f, 3.35f, -3.5f),
                    rotation = Vec3Data(-26f, 166f, 0f),
                    lightColor = Vec3Data(1.0f, 0.97f, 0.92f),
                    lightIntensity = 4.5f,
                    lightCastShadows = true,
                ),
                SceneEntityUi(
                    id = 3,
                    parentId = lightingId,
                    name = "ExponentialHeightFog",
                    type = EntityType.EXPONENTIAL_HEIGHT_FOG,
                    position = Vec3Data(0f, 3.35f, -2.5f),
                ),
                SceneEntityUi(
                    id = 4,
                    parentId = lightingId,
                    name = "SkyAtmosphere",
                    type = EntityType.SKY_ATMOSPHERE,
                    position = Vec3Data(0f, 3.35f, -2.0f),
                ),
                SceneEntityUi(
                    id = 5,
                    parentId = lightingId,
                    name = "SkyLight",
                    type = EntityType.SKY_LIGHT,
                    position = Vec3Data(0f, 4.95f, -3.5f),
                    lightColor = Vec3Data(0.58f, 0.72f, 0.90f),
                    lightIntensity = 0.68f,
                ),
                SceneEntityUi(
                    id = 6,
                    parentId = lightingId,
                    name = "VolumetricCloud",
                    type = EntityType.VOLUMETRIC_CLOUD,
                    position = Vec3Data(0f, 6.25f, -3.5f),
                ),
                SceneEntityUi(
                    id = 7,
                    parentId = 0,
                    name = "Floor",
                    type = EntityType.PLANE,
                    materialId = 3,
                    castShadows = false,
                    receiveShadows = true,
                    position = Vec3Data(0f, 0f, 0f),
                    scale = Vec3Data(140f, 1f, 140f),
                    physicsEnabled = true,
                    isStatic = true,
                    mobility = ActorMobility.STATIC,
                ),
                SceneEntityUi(
                    id = 8,
                    parentId = 0,
                    name = "PlayerStart",
                    type = EntityType.PLAYER_START,
                    position = Vec3Data(0f, 0.90f, 0f),
                ),
            )
            _uiState.update {
                it.copy(
                    currentSceneName = "Untitled",
                    isPlaying = false,
                    entities = defaultEntities,
                    selectedEntityId = 8,
                    multiSelectIds = setOf(8),
                    ambientColor = Vec3Data(0.58f, 0.72f, 0.90f),
                    ambientIntensity = 0.62f,
                    savedAmbientIntensityBeforeMute = 0.62f,
                    lightingEnabled = true,
                    environment = defaultEnv,
                    isDirty = false,
                )
            }
        }
        setStatus("Created default level")
    }

    fun resetShowcaseScene() {
        pushUndoSnapshot()
        _uiState.update {
            it.copy(
                currentSceneName = "Untitled",
                isPlaying = false,
                environment = EnvironmentStateUi(),
                ambientColor = Vec3Data(0.58f, 0.72f, 0.90f),
                ambientIntensity = 0.62f,
                lightingEnabled = true,
            )
        }
        glView?.runOnGlThread(syncAfter = true) { AstaNativeBridge.nativeResetDefaultScene() }
        setStatus("Loaded Default Level")
    }

    fun saveScene(sceneName: String) {
        val s = _uiState.value
        val clean = sceneName.trim().ifEmpty { s.currentSceneName }
        val (clips, clipNames) = captureCustomClipState(s.entities)
        var landscapeCsv = ""
        var foliageCsv = ""
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                landscapeCsv = AstaNativeBridge.nativeExportTerrainCsv()
                foliageCsv = AstaNativeBridge.nativeExportFoliageCsv()
            }
        }
        val json = SceneSerializer.toJson(
            sceneName = clean,
            entities = s.entities,
            materials = s.materials,
            ambientColor = s.ambientColor,
            ambientIntensity = s.ambientIntensity,
            shadowQuality = s.shadowQuality,
            customClips = clips,
            entityCustomClipNames = clipNames,
            environment = s.environment,
            waterState = s.waterState,
            envLighting = s.envLighting,
            worldPartition = s.worldPartition,
            landscapeEnabled = s.terrainEnabled || s.landscapeState.enabled,
            landscapeCsv = landscapeCsv,
            foliageCsv = foliageCsv,
        )
        val ok = repo?.saveSceneJson(clean, json) == true
        if (ok) {
            val nextRecent = (listOf(clean) + s.recentSceneFiles).distinct().take(12)
            repo?.saveRecentScenes(nextRecent)
            _uiState.update {
                it.copy(
                    currentSceneName = clean,
                    activeDialog = EditorDialogType.NONE,
                    isDirty = false,
                    recentSceneFiles = nextRecent,
                )
            }
            refreshAssets()
            appendLog("INFO", "Scene", "Saved scene $clean.asta (v10)")
            setStatus("Saved scene: $clean.asta (v10)")
        } else {
            setStatus("Failed to save scene")
        }
    }

    fun saveAllProjectAssets() {
        val s = _uiState.value
        val clean = s.currentSceneName.trim().ifEmpty { "Untitled" }
        val (clips, clipNames) = captureCustomClipState(s.entities)
        var landscapeCsv = ""
        var foliageCsv = ""
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                landscapeCsv = AstaNativeBridge.nativeExportTerrainCsv()
                foliageCsv = AstaNativeBridge.nativeExportFoliageCsv()
            }
        }
        val json = SceneSerializer.toJson(
            sceneName = clean,
            entities = s.entities,
            materials = s.materials,
            ambientColor = s.ambientColor,
            ambientIntensity = s.ambientIntensity,
            shadowQuality = s.shadowQuality,
            customClips = clips,
            entityCustomClipNames = clipNames,
            environment = s.environment,
            waterState = s.waterState,
            envLighting = s.envLighting,
            worldPartition = s.worldPartition,
            landscapeEnabled = s.terrainEnabled || s.landscapeState.enabled,
            landscapeCsv = landscapeCsv,
            foliageCsv = foliageCsv,
        )
        val r = repo
        val sceneOk = r?.saveSceneJson(clean, json) == true
        s.blueprintAssets.forEach { bp -> r?.saveBlueprint(bp) }
        s.materials.forEach { mat -> r?.writeMaterialDescriptor(mat.name, mat) }
        r?.saveProjectSettingsJson(Asta10Serializers.projectSettingsToJson(s.projectSettings))
        if (landscapeCsv.isNotBlank()) r?.saveWorldAssetCsv("Landscape", "${clean}_heightmap", landscapeCsv)
        if (foliageCsv.isNotBlank()) r?.saveWorldAssetCsv("Foliage", "${clean}_foliage", foliageCsv)
        r?.saveEditorLayout(s.windowConfigs, s.floatingWindowId)
        val nextRecent = (listOf(clean) + s.recentSceneFiles).distinct().take(12)
        r?.saveRecentScenes(nextRecent)
        if (sceneOk) {
            _uiState.update { it.copy(isDirty = false, recentSceneFiles = nextRecent) }
            refreshAssets()
            appendLog("INFO", "SaveAll", "Saved v10 scene, ${s.blueprintAssets.size} blueprints, ${s.materials.size} materials, settings & layout")
            setStatus("All Saved ($clean · v10)")
        } else {
            setStatus("Save All failed — storage unavailable")
        }
    }

    fun setAutoSaveEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoSaveEnabled = enabled, statusMessage = "Auto-Save: ${if (enabled) "ON" else "OFF"}") }
    }

    fun triggerAutoSaveIfDirty() {
        val s = _uiState.value
        if (!s.autoSaveEnabled || !s.isDirty || s.isPlaying) return
        val (clips, clipNames) = captureCustomClipState(s.entities)
        val json = SceneSerializer.toJson(
            sceneName = s.currentSceneName,
            entities = s.entities,
            materials = s.materials,
            ambientColor = s.ambientColor,
            ambientIntensity = s.ambientIntensity,
            shadowQuality = s.shadowQuality,
            customClips = clips,
            entityCustomClipNames = clipNames,
            environment = s.environment,
        )
        if (repo?.saveAutoSave(s.currentSceneName, json) == true) {
            _uiState.update { it.copy(lastAutoSaveTimeMs = System.currentTimeMillis()) }
            appendLog("INFO", "AutoSave", "Auto-saved ${s.currentSceneName}")
        }
    }

    fun createProjectBackup() {
        val s = _uiState.value
        val (clips, clipNames) = captureCustomClipState(s.entities)
        val json = SceneSerializer.toJson(
            sceneName = s.currentSceneName,
            entities = s.entities,
            materials = s.materials,
            ambientColor = s.ambientColor,
            ambientIntensity = s.ambientIntensity,
            shadowQuality = s.shadowQuality,
            customClips = clips,
            entityCustomClipNames = clipNames,
            environment = s.environment,
        )
        val fileName = repo?.createBackup(s.currentSceneName, json)
        if (fileName != null) {
            val backups = repo?.listBackups().orEmpty()
            _uiState.update { it.copy(projectBackups = backups) }
            appendLog("INFO", "Backup", "Created backup: $fileName")
            setStatus("Backup created: $fileName")
        } else {
            setStatus("Backup failed")
        }
    }

    fun refreshProjectBackups() {
        _uiState.update { it.copy(projectBackups = repo?.listBackups().orEmpty()) }
    }

    fun recoverFromAutoSave() {
        val raw = repo?.loadAutoSave(_uiState.value.currentSceneName)
        if (raw == null) {
            setStatus("No auto-save found to recover")
            appendLog("WARN", "Recover", "No auto-save snapshot found")
            return
        }
        applyLoadedSceneJson(raw, "Recovered auto-save")
    }

    fun restoreProjectBackup(backupFileName: String) {
        val raw = repo?.loadBackup(backupFileName)
        if (raw == null) {
            setStatus("Could not load backup: $backupFileName")
            return
        }
        applyLoadedSceneJson(raw, "Restored backup: $backupFileName")
    }

    private fun applyLoadedSceneJson(raw: String, statusPrefix: String) {
        val loaded = SceneSerializer.fromJson(raw)
        if (loaded == null || loaded.entities.isEmpty()) {
            setStatus("Snapshot is empty or corrupt")
            return
        }
        pushUndoSnapshot()
        customClipsCache.clear()
        loaded.customClips.forEach { customClipsCache[it.name] = it }
        entityCustomClipNames.clear()
        entityCustomClipNames.putAll(loaded.entityCustomClipNames)
        val firstEnt = loaded.entities.first()
        val firstKeys = loaded.entityCustomClipNames[firstEnt.id]?.let { customClipsCache[it]?.keyframes } ?: emptyList()
        _uiState.update {
            it.copy(
                currentSceneName = loaded.sceneName,
                entities = loaded.entities,
                materials = loaded.materials,
                selectedEntityId = firstEnt.id,
                multiSelectIds = setOf(firstEnt.id),
                ambientColor = loaded.ambientColor,
                ambientIntensity = loaded.ambientIntensity,
                shadowQuality = loaded.shadowQuality,
                environment = loaded.environment,
                entityKeyframes = firstKeys,
                activeDialog = EditorDialogType.NONE,
                isPlaying = false,
                isDirty = false,
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetShadowQuality(loaded.shadowQuality.resolution)
            AstaNativeBridge.nativeSetAmbientLighting(
                loaded.ambientColor.x, loaded.ambientColor.y, loaded.ambientColor.z, loaded.ambientIntensity
            )
        }
        applySnapshotToNative(
            SceneUndoSnapshot(
                entities = loaded.entities,
                materials = loaded.materials,
                selectedEntityId = firstEnt.id,
                customClips = loaded.customClips,
                entityCustomClipNames = loaded.entityCustomClipNames,
                environment = loaded.environment,
            )
        )
        appendLog("INFO", "Recover", "$statusPrefix (${loaded.entities.size} actors)")
        setStatus("$statusPrefix (${loaded.sceneName})")
    }

    fun listSavedScenes(): List<String> = repo?.listSavedScenes() ?: emptyList()

    fun openScene(sceneName: String) {
        val raw = repo?.loadSceneJson(sceneName)
        if (raw == null) {
            setStatus("Could not read $sceneName.asta")
            return
        }
        val loaded = SceneSerializer.fromJson(raw)
        if (loaded == null || loaded.entities.isEmpty()) {
            val msg = "Error: invalid or corrupt scene file '$sceneName.asta' — current scene preserved"
            appendLog("ERR", "Scene", msg)
            _uiState.update { it.copy(statusMessage = msg, activeDialog = EditorDialogType.NONE) }
            return
        }
        if (loaded.schemaVersion < 10) {
            val bak = repo?.backupLegacySceneBeforeUpgrade(loaded.sceneName, loaded.schemaVersion, raw)
            if (bak != null) {
                appendLog("INFO", "Migration", "Backed up v${loaded.schemaVersion} scene to Saved/Backups/${bak.name} before v10 upgrade")
            }
        }
        pushUndoSnapshot()
        customClipsCache.clear()
        loaded.customClips.forEach { customClipsCache[it.name] = it }
        entityCustomClipNames.clear()
        entityCustomClipNames.putAll(loaded.entityCustomClipNames)
        val firstEnt = loaded.entities.first()
        val firstKeys = loaded.entityCustomClipNames[firstEnt.id]?.let { customClipsCache[it]?.keyframes } ?: emptyList()
        _uiState.update {
            it.copy(
                currentSceneName = loaded.sceneName,
                entities = loaded.entities,
                materials = loaded.materials,
                selectedEntityId = firstEnt.id,
                ambientColor = loaded.ambientColor,
                ambientIntensity = loaded.ambientIntensity,
                shadowQuality = loaded.shadowQuality,
                environment = loaded.environment,
                waterState = loaded.waterState,
                envLighting = loaded.envLighting,
                worldPartition = loaded.worldPartition,
                terrainEnabled = loaded.landscapeEnabled || it.terrainEnabled,
                landscapeState = it.landscapeState.copy(enabled = loaded.landscapeEnabled),
                entityKeyframes = firstKeys,
                activeDialog = EditorDialogType.NONE,
                isPlaying = false,
            )
        }
        glView?.runOnGlThread {
            AstaNativeBridge.nativeSetShadowQuality(loaded.shadowQuality.resolution)
            AstaNativeBridge.nativeSetAmbientLighting(
                loaded.ambientColor.x, loaded.ambientColor.y, loaded.ambientColor.z, loaded.ambientIntensity
            )
            AstaNativeBridge.nativeSetTerrainEnabled(loaded.landscapeEnabled)
            if (loaded.landscapeCsv.isNotBlank()) {
                AstaNativeBridge.nativeImportTerrainCsv(loaded.landscapeCsv)
            }
            if (loaded.foliageCsv.isNotBlank()) {
                AstaNativeBridge.nativeImportFoliageCsv(loaded.foliageCsv)
            }
            val w = loaded.waterState
            AstaNativeBridge.nativeSetWaterSettings(
                w.enabled, w.levelY, w.extent,
                w.shallowColor.x, w.shallowColor.y, w.shallowColor.z,
                w.deepColor.x, w.deepColor.y, w.deepColor.z,
                w.opacity, w.waveHeight, w.waveSpeed, w.reflectionStrength, w.collisionEnabled,
            )
            AstaNativeBridge.nativeSetExposureEV(loaded.envLighting.exposureEV)
        }
        applySnapshotToNative(
            SceneUndoSnapshot(
                entities = loaded.entities,
                materials = loaded.materials,
                selectedEntityId = firstEnt.id,
                customClips = loaded.customClips,
                entityCustomClipNames = loaded.entityCustomClipNames,
                environment = loaded.environment,
            )
        )
        val nextRecent = (listOf(loaded.sceneName) + _uiState.value.recentSceneFiles).distinct().take(12)
        repo?.saveRecentScenes(nextRecent)
        _uiState.update { it.copy(recentSceneFiles = nextRecent, isDirty = false) }
        val verNote = if (loaded.schemaVersion < 10) " (migrated v${loaded.schemaVersion}->v10)" else " (v10)"
        setStatus("Opened scene: ${loaded.sceneName}$verNote")
    }

    fun reloadScene() {
        val name = _uiState.value.currentSceneName.trim()
        if (name.isEmpty()) {
            setStatus("Reload failed: no active scene name")
            return
        }
        val raw = repo?.loadSceneJson(name)
        if (raw == null) {
            val msg = "Cannot reload '$name.asta' — save the scene first"
            appendLog("WARN", "Scene", msg)
            setStatus(msg)
            return
        }
        val loaded = SceneSerializer.fromJson(raw)
        if (loaded == null || loaded.entities.isEmpty()) {
            val msg = "Error: invalid or corrupt scene file '$name.asta' — current scene preserved"
            appendLog("ERR", "Scene", msg)
            setStatus(msg)
            return
        }
        applyLoadedSceneJson(raw, "Reloaded scene")
    }

    // ======================== Content Browser, AssetDatabase & Drag-Drop ========================
    private fun filterEntries(
        repository: ContentBrowserRepository,
        folder: String,
        query: String,
        typeFilter: String,
    ): List<com.example.engine.AssetEntry> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty() && typeFilter == "All") {
            repository.listEntries(folder)
        } else {
            repository.assetDatabase.search(trimmed, typeFilter).map { rec ->
                com.example.engine.AssetEntry(
                    path = rec.path,
                    name = rec.name,
                    isDirectory = false,
                    extension = rec.name.substringAfterLast('.', "").lowercase(),
                    sizeBytes = rec.sizeBytes,
                )
            }
        }
    }

    fun openFolder(folder: String) {
        _uiState.update { st ->
            if (st.currentFolder == folder) st
            else st.copy(
                folderNavBackStack = (st.folderNavBackStack + st.currentFolder).takeLast(20),
                folderNavForwardStack = emptyList(),
                currentFolder = folder,
                selectedAssetPath = null,
                selectedAssetMeta = null,
            )
        }
        refreshAssets()
    }

    fun navigateFolderBack() {
        val st = _uiState.value
        val prev = st.folderNavBackStack.lastOrNull() ?: run {
            if (st.currentFolder.contains('/')) {
                val parent = st.currentFolder.substringBeforeLast('/')
                _uiState.update { it.copy(currentFolder = parent, folderNavForwardStack = (it.folderNavForwardStack + it.currentFolder).takeLast(20), selectedAssetPath = null, selectedAssetMeta = null) }
                refreshAssets()
            }
            return
        }
        _uiState.update {
            it.copy(
                folderNavBackStack = it.folderNavBackStack.dropLast(1),
                folderNavForwardStack = (it.folderNavForwardStack + it.currentFolder).takeLast(20),
                currentFolder = prev,
                selectedAssetPath = null,
                selectedAssetMeta = null,
            )
        }
        refreshAssets()
    }

    fun navigateFolderForward() {
        val st = _uiState.value
        val next = st.folderNavForwardStack.lastOrNull() ?: return
        _uiState.update {
            it.copy(
                folderNavForwardStack = it.folderNavForwardStack.dropLast(1),
                folderNavBackStack = (it.folderNavBackStack + it.currentFolder).takeLast(20),
                currentFolder = next,
                selectedAssetPath = null,
                selectedAssetMeta = null,
            )
        }
        refreshAssets()
    }

    fun setAssetSearch(query: String) {
        _uiState.update { it.copy(assetSearchQuery = query) }
        refreshAssets()
    }

    fun setAssetTypeFilter(typeFilter: String) {
        _uiState.update { it.copy(assetTypeFilter = typeFilter) }
        refreshAssets()
    }

    fun selectAsset(path: String?) {
        val meta = if (path != null) repo?.assetDatabase?.findByPath(path) else null
        _uiState.update { it.copy(selectedAssetPath = path, selectedAssetMeta = meta) }
    }

    fun refreshAssets() {
        val r = repo ?: return
        val st = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            val folders = r.listFolders()
            val entries = filterEntries(r, st.currentFolder, st.assetSearchQuery, st.assetTypeFilter)
            val records = r.assetDatabase.getAll()
            val meta = st.selectedAssetPath?.let { r.assetDatabase.findByPath(it) }
            _uiState.update {
                it.copy(
                    assetFolders = folders,
                    assetEntries = entries,
                    assetRegistryRecords = records,
                    selectedAssetMeta = meta,
                )
            }
        }
    }

    fun refreshContentBrowserFull() {
        val r = repo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val count = r.refreshAssetIndex()
            withContext(Dispatchers.Main) {
                refreshAssets()
                setStatus("Refreshed Content Browser ($count assets indexed)")
            }
        }
    }

    fun createFolder(name: String) {
        val ok = repo?.createFolder(_uiState.value.currentFolder, name) == true
        refreshAssets()
        closeDialog()
        if (ok) appendLog("INFO", "Content", "Created folder: ${_uiState.value.currentFolder}/$name")
        setStatus(if (ok) "Created folder: $name" else "Folder already exists or invalid")
    }

    fun renameSelectedAsset(newName: String) {
        val path = _uiState.value.selectedAssetPath ?: return
        val ok = repo?.renameAsset(path, newName) == true
        refreshAssets()
        closeDialog()
        if (ok) appendLog("INFO", "AssetDB", "Renamed & updated refs: $path -> $newName")
        setStatus(if (ok) "Renamed asset & updated references" else "Rename failed")
    }

    fun duplicateSelectedAsset() {
        val path = _uiState.value.selectedAssetPath ?: return
        val dup = repo?.duplicateAsset(path)
        refreshAssets()
        if (dup != null) {
            selectAsset(dup.path)
            appendLog("INFO", "Content", "Duplicated asset: ${dup.name}")
            setStatus("Duplicated: ${dup.name}")
        } else {
            setStatus("Could not duplicate selected asset")
        }
    }

    fun copyAssetToClipboard(path: String) {
        _uiState.update { it.copy(clipboardAssetPath = path, clipboardAssetIsCut = false) }
        setStatus("Copied asset: ${path.substringAfterLast('/')}")
    }

    fun cutAssetToClipboard(path: String) {
        _uiState.update { it.copy(clipboardAssetPath = path, clipboardAssetIsCut = true) }
        setStatus("Cut asset: ${path.substringAfterLast('/')}")
    }

    fun pasteAssetToCurrentFolder() {
        val st = _uiState.value
        val src = st.clipboardAssetPath ?: run {
            setStatus("No asset in clipboard")
            return
        }
        val result = if (st.clipboardAssetIsCut) {
            repo?.moveAsset(src, st.currentFolder)
        } else {
            repo?.copyAssetToFolder(src, st.currentFolder)
        }
        if (result != null) {
            _uiState.update {
                it.copy(
                    clipboardAssetPath = if (st.clipboardAssetIsCut) null else src,
                    clipboardAssetIsCut = false,
                    selectedAssetPath = result.path,
                )
            }
            refreshAssets()
            appendLog("INFO", "Content", "${if (st.clipboardAssetIsCut) "Moved" else "Copied"} -> ${result.path}")
            setStatus("${if (st.clipboardAssetIsCut) "Moved" else "Pasted"} ${result.name}")
        } else {
            setStatus("Paste failed for ${src.substringAfterLast('/')}")
        }
    }

    fun moveAssetToFolder(srcPath: String, destFolder: String) {
        val moved = repo?.moveAsset(srcPath, destFolder)
        if (moved != null) {
            _uiState.update { it.copy(selectedAssetPath = moved.path) }
            refreshAssets()
            appendLog("INFO", "Content", "Moved $srcPath -> $destFolder")
            setStatus("Moved ${moved.name} to $destFolder")
        } else {
            setStatus("Could not move asset to $destFolder")
        }
    }

    fun requestDeleteAsset(path: String) {
        _uiState.update {
            it.copy(
                pendingDeleteAssetPath = path,
                activeDialog = EditorDialogType.CONFIRM_DELETE_ASSET,
            )
        }
    }

    fun confirmDeletePendingAsset() {
        val path = _uiState.value.pendingDeleteAssetPath ?: return
        val ok = repo?.deleteAsset(path) == true
        _uiState.update {
            it.copy(
                pendingDeleteAssetPath = null,
                selectedAssetPath = if (it.selectedAssetPath == path) null else it.selectedAssetPath,
                selectedAssetMeta = if (it.selectedAssetPath == path) null else it.selectedAssetMeta,
                activeDialog = EditorDialogType.NONE,
            )
        }
        refreshAssets()
        appendLog(if (ok) "INFO" else "ERR", "Content", if (ok) "Deleted asset: $path" else "Delete failed: $path")
        setStatus(if (ok) "Deleted ${path.substringAfterLast('/')}" else "Delete failed")
    }

    fun openAssetPreview(entry: com.example.engine.AssetEntry) {
        val textPreview = if (!entry.isDirectory && entry.extension !in listOf("png", "jpg", "jpeg", "webp", "wav", "mp3", "ogg", "fbx", "glb")) {
            repo?.readFileText(entry.path)?.take(2500).orEmpty()
        } else {
            ""
        }
        _uiState.update {
            it.copy(
                previewAssetEntry = entry,
                previewAssetText = textPreview,
                activeDialog = EditorDialogType.ASSET_PREVIEW,
            )
        }
    }

    fun deleteSelectedAsset() {
        val path = _uiState.value.selectedAssetPath ?: return
        val ok = repo?.deleteAsset(path) == true
        _uiState.update { it.copy(selectedAssetPath = null, selectedAssetMeta = null) }
        refreshAssets()
        setStatus(if (ok) "Deleted asset" else "Delete failed")
    }

    fun exportAssetToUri(relativePath: String, destinationUri: Uri) {
        val r = repo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val ok = r.exportAssetToUri(relativePath, destinationUri)
            withContext(Dispatchers.Main) {
                if (ok) {
                    appendLog("INFO", "Content", "Exported $relativePath via SAF")
                    setStatus("Exported ${relativePath.substringAfterLast('/')}")
                } else {
                    appendLog("WARN", "Content", "Export failed for $relativePath")
                    setStatus("Export failed")
                }
            }
        }
    }

    fun startAssetDrag(path: String?) {
        _uiState.update {
            it.copy(
                draggingAssetPath = path,
                statusMessage = if (path != null) "Drop '${path.substringAfterLast('/')}' into Viewport or Details" else it.statusMessage,
            )
        }
    }

    fun cancelAssetDrag() {
        _uiState.update { it.copy(draggingAssetPath = null) }
    }

    fun dropAssetIntoViewport() {
        val path = _uiState.value.draggingAssetPath ?: return
        _uiState.update { it.copy(draggingAssetPath = null) }
        val entry = _uiState.value.assetEntries.firstOrNull { it.path == path }
            ?: repo?.assetDatabase?.findByPath(path)?.let {
                com.example.engine.AssetEntry(
                    path = it.path,
                    name = it.name,
                    isDirectory = false,
                    extension = it.name.substringAfterLast('.', "").lowercase(),
                    sizeBytes = it.sizeBytes,
                )
            }
            ?: return
        activateAsset(entry)
        appendLog("INFO", "Viewport", "Dropped asset into viewport: ${entry.name}")
    }

    // ======================== Blueprint Editor & Runtime ========================
    fun selectBlueprint(id: String) {
        _uiState.update { it.copy(selectedBlueprintId = id) }
    }

    fun createNewBlueprint(name: String) {
        val r = repo ?: return
        val clean = name.trim().replace(Regex("[^A-Za-z0-9_]"), "_").ifEmpty {
            "BP_Actor_${_uiState.value.blueprintAssets.size + 1}"
        }
        val sel = _uiState.value.selectedEntity
        val bp = BlueprintAssetUi(
            id = clean,
            name = clean,
            filePath = "Content/Blueprints/$clean.abp",
            targetEntityName = sel?.name.orEmpty(),
            targetEntityId = sel?.id ?: 0,
            enabled = true,
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_MANUAL_TRIGGER),
                BlueprintNodeUi(2, BlueprintNodeType.ACTION_ROTATE_ACTOR, vecParam = Vec3Data(0f, 30f, 0f)),
                BlueprintNodeUi(3, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "$clean triggered"),
            ),
        )
        r.saveBlueprint(bp)
        val updated = r.loadBlueprints()
        _uiState.update { it.copy(blueprintAssets = updated, selectedBlueprintId = bp.id) }
        refreshAssets()
        appendLog("INFO", "Blueprint", "Created Blueprint: $clean.abp")
        setStatus("Created Blueprint $clean")
    }

    private fun updateAndSaveBlueprint(bpId: String, transform: (BlueprintAssetUi) -> BlueprintAssetUi) {
        val target = _uiState.value.blueprintAssets.firstOrNull { it.id == bpId } ?: return
        val updatedBp = transform(target)
        repo?.saveBlueprint(updatedBp)
        _uiState.update { st ->
            st.copy(blueprintAssets = st.blueprintAssets.map { if (it.id == bpId) updatedBp else it })
        }
    }

    fun toggleBlueprintEnabled(bpId: String) {
        updateAndSaveBlueprint(bpId) { it.copy(enabled = !it.enabled) }
    }

    fun assignBlueprintTarget(bpId: String, entityId: Int, entityName: String) {
        updateAndSaveBlueprint(bpId) { it.copy(targetEntityId = entityId, targetEntityName = entityName) }
        setStatus("Blueprint $bpId target -> $entityName")
    }

    fun addBlueprintNode(bpId: String, nodeType: BlueprintNodeType) {
        updateAndSaveBlueprint(bpId) { bp ->
            val nextId = (bp.nodes.maxOfOrNull { it.id } ?: 0) + 1
            val defaultVec = when (nodeType) {
                BlueprintNodeType.ACTION_MOVE_ACTOR -> Vec3Data(0f, 0.25f, 0f)
                BlueprintNodeType.ACTION_ROTATE_ACTOR -> Vec3Data(0f, 35f, 0f)
                BlueprintNodeType.ACTION_APPLY_IMPULSE -> Vec3Data(0f, 4.5f, 0f)
                else -> Vec3Data()
            }
            val defaultStr = if (nodeType == BlueprintNodeType.ACTION_LOG_MESSAGE) "${bp.name} node #$nextId" else ""
            bp.copy(
                nodes = bp.nodes + BlueprintNodeUi(
                    id = nextId,
                    type = nodeType,
                    enabled = true,
                    vecParam = defaultVec,
                    floatParam = 1f,
                    floatParamB = 0f,
                    boolParam = true,
                    stringParam = defaultStr,
                )
            )
        }
        appendLog("INFO", "Blueprint", "Added node ${nodeType.label} to $bpId")
    }

    fun removeBlueprintNode(bpId: String, nodeId: Int) {
        updateAndSaveBlueprint(bpId) { bp ->
            bp.copy(nodes = bp.nodes.filterNot { it.id == nodeId })
        }
    }

    fun toggleBlueprintNode(bpId: String, nodeId: Int) {
        updateAndSaveBlueprint(bpId) { bp ->
            bp.copy(nodes = bp.nodes.map { if (it.id == nodeId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun updateBlueprintNode(bpId: String, node: BlueprintNodeUi) {
        updateAndSaveBlueprint(bpId) { bp ->
            bp.copy(nodes = bp.nodes.map { if (it.id == node.id) node else it })
        }
    }

    fun triggerBlueprint(bpId: String) {
        val st = _uiState.value
        val bp = st.blueprintAssets.firstOrNull { it.id == bpId } ?: return
        val cmds = buildList {
            addAll(BlueprintRuntime.evaluate(listOf(bp), st.entities, BlueprintNodeType.EVENT_MANUAL_TRIGGER, 1f, bpId))
            addAll(BlueprintRuntime.evaluate(listOf(bp), st.entities, BlueprintNodeType.EVENT_BEGIN_PLAY, 1f, bpId))
            addAll(BlueprintRuntime.evaluate(listOf(bp), st.entities, BlueprintNodeType.EVENT_ON_TICK, 0.25f, bpId))
        }
        executeBlueprintCommands(cmds)
        appendLog("INFO", "Blueprint", "Executed ${bp.name} (${cmds.size} command(s))")
        setStatus("Executed ${bp.name} -> ${cmds.size} actions")
    }

    fun tickBlueprints(deltaSec: Float) {
        val st = _uiState.value
        if (st.blueprintAssets.isEmpty() || st.entities.isEmpty()) return
        val cmds = BlueprintRuntime.evaluate(st.blueprintAssets, st.entities, BlueprintNodeType.EVENT_ON_TICK, deltaSec)
        if (cmds.isNotEmpty()) executeBlueprintCommands(cmds)
    }

    private fun executeBlueprintCommands(commands: List<BlueprintActionCommand>) {
        commands.forEach { cmd ->
            when (cmd) {
                is BlueprintActionCommand.MoveActor -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    val nextPos = Vec3Data(
                        ent.position.x + cmd.delta.x,
                        ent.position.y + cmd.delta.y,
                        ent.position.z + cmd.delta.z,
                    )
                    updateEntityTransform(ent, nextPos, ent.rotation, ent.scale, recordUndo = false)
                }
                is BlueprintActionCommand.RotateActor -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    val nextRot = Vec3Data(
                        ent.rotation.x + cmd.deltaDeg.x,
                        ent.rotation.y + cmd.deltaDeg.y,
                        ent.rotation.z + cmd.deltaDeg.z,
                    )
                    updateEntityTransform(ent, ent.position, nextRot, ent.scale, recordUndo = false)
                }
                is BlueprintActionCommand.SetVisible -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    if (ent.visible != cmd.visible) toggleEntityVisible(ent.id, ent.visible)
                }
                is BlueprintActionCommand.PlayAnimation -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    updateEntityAnimation(ent.copy(animEnabled = true, animClipId = cmd.clipId, animPlaying = true), recordUndo = false)
                }
                is BlueprintActionCommand.ApplyImpulse -> {
                    applyPhysicsImpulse(cmd.entityId, cmd.impulse)
                }
                is BlueprintActionCommand.LogMessage -> {
                    appendLog("INFO", cmd.source, cmd.message)
                }
                is BlueprintActionCommand.SpawnActor -> {
                    val t = EntityType.entries.firstOrNull { it.name.equals(cmd.typeName, ignoreCase = true) } ?: EntityType.CUBE
                    createEntity(t)
                }
                is BlueprintActionCommand.DestroyActor -> {
                    deleteEntity(cmd.entityId)
                }
                is BlueprintActionCommand.SetLocation -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    updateEntityTransform(ent, cmd.location, ent.rotation, ent.scale, recordUndo = false)
                }
                is BlueprintActionCommand.SetRotation -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    updateEntityTransform(ent, ent.position, cmd.rotationDeg, ent.scale, recordUndo = false)
                }
                is BlueprintActionCommand.SetScale -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    updateEntityTransform(ent, ent.position, ent.rotation, cmd.scale, recordUndo = false)
                }
                is BlueprintActionCommand.CharacterMove -> {
                    val ent = _uiState.value.entities.firstOrNull { it.id == cmd.entityId } ?: return@forEach
                    val nextPos = Vec3Data(
                        ent.position.x + cmd.direction.x * cmd.speed * 0.1f,
                        ent.position.y + cmd.direction.y * cmd.speed * 0.1f,
                        ent.position.z + cmd.direction.z * cmd.speed * 0.1f,
                    )
                    updateEntityTransform(ent, nextPos, ent.rotation, ent.scale, recordUndo = false)
                }
                is BlueprintActionCommand.CharacterJump -> {
                    applyPhysicsImpulse(cmd.entityId, Vec3Data(0f, 5.8f, 0f))
                }
                is BlueprintActionCommand.CharacterSetSpeed -> {
                    _uiState.update { st ->
                        st.copy(
                            entities = st.entities.map {
                                if (it.id == cmd.entityId) it.copy(characterMoveSpeed = cmd.speed.coerceAtLeast(0f)) else it
                            }
                        )
                    }
                }
                is BlueprintActionCommand.DelayMarker -> {
                    appendLog("INFO", cmd.source, "Delay marker: %.2fs".format(cmd.seconds))
                }
            }
        }
    }

    // ======================== Output Log & Interactive Console ========================
    fun appendLog(level: String, source: String, message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = OutputLogEntryUi(++logSequence, ts, level, source, message)
        _uiState.update { st ->
            st.copy(outputLogs = (st.outputLogs + entry).takeLast(250))
        }
        repo?.appendSavedLogLine("[$ts][$level][$source] $message")
    }

    fun clearLogs() {
        _uiState.update { it.copy(outputLogs = emptyList(), statusMessage = "Output Log cleared") }
    }

    fun executeConsoleCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        appendLog("CMD", "Console", "> $cmd")
        val parts = cmd.split(Regex("\\s+"))
        val head = parts[0].lowercase()
        val arg1 = parts.getOrNull(1)?.lowercase().orEmpty()

        var isError = false
        val reply = when (head) {
            "help" -> "Commands: help | stat fps|unit | spawn cube|sphere|cylinder|cone|capsule|plane|light|camera|character|vehicle|empty | select all|none|invert|<id|name> | copy | cut | paste | duplicate | delete | save | saveall | backup | recover | lighting on|off | grid on|off | axes on|off | wireframe | lit | unlit | play | pause | step | stop | snap <m> | focus | resetcam | list | test physics|vehicle|animation|character | clear"
            "clear" -> {
                _uiState.update { it.copy(outputLogs = emptyList(), consoleHistory = emptyList()) }
                return
            }
            "stat" -> {
                val t = _uiState.value.telemetry
                when (arg1) {
                    "unit" -> "CPU=${"%.2f".format(t.cpuFrameTimeMs)}ms | Frame=${"%.2f".format(t.frameTimeMs)}ms | Phys=${"%.2f".format(t.physicsStepMs)}ms | Veh=${"%.2f".format(t.vehicleStepMs)}ms | Anim=${"%.2f".format(t.animStepMs)}ms"
                    "", "fps" -> "FPS=${"%.1f".format(t.fps)} (${"%.2f".format(t.frameTimeMs)}ms) | Draws=${t.drawCalls} | Tris=${t.triangles} | Vis=${t.visibleObjects}/${t.culledObjects} | GPU=${t.gpuMemoryKb}KB"
                    else -> { isError = true; "[ERR] Unsupported stat mode '$arg1'. Try: stat fps | stat unit" }
                }
            }
            "spawn" -> when (arg1) {
                "cube" -> { createEntity(EntityType.CUBE); "Spawned Cube" }
                "sphere" -> { createEntity(EntityType.SPHERE); "Spawned Sphere" }
                "cylinder" -> { createEntity(EntityType.CYLINDER); "Spawned Cylinder" }
                "cone" -> { createEntity(EntityType.CONE); "Spawned Cone" }
                "capsule" -> { createEntity(EntityType.CAPSULE); "Spawned Capsule" }
                "plane" -> { createEntity(EntityType.PLANE); "Spawned Plane" }
                "light" -> { createEntity(EntityType.POINT_LIGHT); "Spawned Point Light" }
                "camera", "cam" -> { createCameraActor(); "Spawned Camera" }
                "character", "player" -> { createPlayableCharacter(); "Spawned Playable Character" }
                "vehicle", "car" -> { createVehicleActor(); "Spawned Vehicle" }
                "empty", "group", "folder" -> { createEntity(EntityType.GROUP); "Spawned Empty Actor / Folder" }
                else -> { isError = true; "[ERR] Unknown spawn type '$arg1'. Try: cube|sphere|cylinder|cone|capsule|plane|light|camera|character|vehicle|empty" }
            }
            "select" -> when (arg1) {
                "all" -> { selectAllMeshActors(); "Selected all actors" }
                "none", "clear" -> { selectNone(); "Selection cleared" }
                "invert" -> { invertSelection(); "Inverted selection" }
                else -> {
                    val idNum = parts.getOrNull(1)?.toIntOrNull()
                    val match = _uiState.value.entities.firstOrNull {
                        (idNum != null && it.id == idNum) || it.name.equals(parts.getOrNull(1) ?: "", ignoreCase = true)
                    }
                    if (match != null) {
                        selectEntity(match.id)
                        "Selected #${match.id} (${match.name})"
                    } else {
                        isError = true
                        "[ERR] Actor not found: ${parts.getOrNull(1).orEmpty()}"
                    }
                }
            }
            "copy" -> { copySelectedEntities(); "Copied ${_uiState.value.clipboardEntities.size} actor(s)" }
            "cut" -> { cutSelectedEntities(); "Cut executed" }
            "paste" -> { pasteEntities(); "Paste executed" }
            "delete" -> { requestDeleteSelectedEntity(); "Delete confirmation requested" }
            "duplicate" -> { duplicateSelected(); "Duplicated selection" }
            "save" -> { saveScene(_uiState.value.currentSceneName); "Saved ${_uiState.value.currentSceneName}.asta" }
            "saveall" -> { saveAllProjectAssets(); "Saved all project assets" }
            "backup" -> { createProjectBackup(); _uiState.value.statusMessage }
            "recover" -> { recoverFromAutoSave(); _uiState.value.statusMessage }
            "lighting" -> when (arg1) {
                "on", "1", "true" -> { if (!_uiState.value.lightingEnabled) toggleLightingEnabled(); "Lighting ON" }
                "off", "0", "false" -> { if (_uiState.value.lightingEnabled) toggleLightingEnabled(); "Lighting OFF" }
                else -> { toggleLightingEnabled(); "Lighting ${if (_uiState.value.lightingEnabled) "ON" else "OFF"}" }
            }
            "wireframe" -> { setRenderMode(RenderMode.WIREFRAME); "View mode: Wireframe" }
            "lit" -> { setRenderMode(RenderMode.LIT); "View mode: Lit" }
            "unlit" -> { setRenderMode(RenderMode.UNLIT); "View mode: Unlit" }
            "play" -> { if (!_uiState.value.isPlaying) togglePlayStop(); "PIE Playing" }
            "pause" -> { togglePauseSimulation(); "Toggled Pause" }
            "step" -> { stepSimulationFrame(); _uiState.value.statusMessage }
            "stop" -> { if (_uiState.value.isPlaying) togglePlayStop(); "PIE Stopped" }
            "focus" -> { focusSelected(); "Focused camera on selection" }
            "resetcam" -> { resetCamera(); "Camera reset" }
            "grid" -> {
                if (arg1 !in listOf("on", "off", "1", "0", "true", "false", "")) {
                    isError = true; "[ERR] Usage: grid on|off"
                } else {
                    val on = if (arg1.isEmpty()) !_uiState.value.showGrid else arg1 in listOf("on", "1", "true")
                    if (_uiState.value.showGrid != on) toggleGrid()
                    "Grid ${if (on) "ON" else "OFF"}"
                }
            }
            "axes" -> {
                val on = if (arg1.isEmpty()) !_uiState.value.showAxes else arg1 in listOf("on", "1", "true")
                if (_uiState.value.showAxes != on) toggleAxes()
                "World Axes ${if (on) "ON" else "OFF"}"
            }
            "snap" -> {
                val valF = parts.getOrNull(1)?.toFloatOrNull()
                if (valF != null) {
                    setGridSnap(valF > 0f, valF.coerceAtLeast(0.1f))
                    "Grid snap set to ${valF}m"
                } else if (arg1.isEmpty()) {
                    setGridSnap(!_uiState.value.snapSettings.gridSnapEnabled)
                    "Toggled grid snap"
                } else {
                    isError = true
                    "[ERR] Invalid snap value '$arg1'. Usage: snap <meters>"
                }
            }
            "list" -> {
                val actors = _uiState.value.entities.joinToString(", ") { "#${it.id}:${it.name}" }
                "Actors (${_uiState.value.entities.size}): $actors"
            }
            "test" -> when (arg1) {
                "physics" -> { runPhysicsSelfTests(); "Executed Physics Self-Tests" }
                "vehicle" -> { runVehicleSelfTests(); "Executed Vehicle Self-Tests" }
                "animation" -> { runAnimationSelfTests(); "Executed Animation Self-Tests" }
                "character" -> { runCharacterSelfTests(); "Executed Character Self-Tests" }
                else -> { isError = true; "[ERR] Specify test: physics|vehicle|animation|character" }
            }
            else -> {
                isError = true
                "[ERR] Unsupported command '$cmd'. Type 'help' for supported commands."
            }
        }
        appendLog(if (isError) "ERR" else "INFO", "Console", reply)
        _uiState.update { st ->
            st.copy(
                consoleHistory = (st.consoleHistory + "> $cmd" + "  $reply").takeLast(120),
                consoleCommandHistory = (st.consoleCommandHistory.filterNot { it == cmd } + cmd).takeLast(40),
                statusMessage = reply,
            )
        }
    }

    fun importExternalFile(uri: Uri, displayName: String) {
        val r = repo ?: run {
            setStatus("Import failed: project storage unavailable")
            return
        }
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val destFolder = when (ext) {
            "png", "jpg", "jpeg", "webp" -> "Content/Textures"
            "obj", "gltf", "glb" -> "Content/Models"
            "mp3", "wav", "ogg" -> "Content/Audio"
            "asta" -> "Content/Maps"
            "abp" -> "Content/Blueprints"
            else -> _uiState.value.currentFolder
        }
        viewModelScope.launch(Dispatchers.IO) {
            val file = r.importFileToCurrentFolder(uri, displayName, destFolder)
            if (file == null) {
                withContext(Dispatchers.Main) {
                    setStatus("Import error: could not copy '$displayName' via SAF")
                }
                return@launch
            }

            if (ext in listOf("png", "jpg", "jpeg", "webp")) {
                val decoded = r.decodeImageToRgba(file)
                if (decoded != null) {
                    val isNormal = displayName.contains("norm", ignoreCase = true)
                    withContext(Dispatchers.Main) {
                        val view = glView
                        if (view == null || !AstaNativeBridge.isLoaded()) {
                            setStatus("Saved '${file.name}', but GPU viewport is not ready to upload texture")
                            openFolder(destFolder)
                            return@withContext
                        }
                        view.runOnGlThread(syncAfter = true) {
                            val texId = AstaNativeBridge.nativeUploadTextureRGBA(
                                decoded.name, decoded.rgbaBytes, decoded.width, decoded.height, isNormal
                            )
                            if (texId > 0) {
                                _uiState.update { st ->
                                    st.copy(
                                        uploadedTextures = st.uploadedTextures + (texId to decoded.name),
                                        statusMessage = "Imported & bound texture: ${file.name} (${decoded.width}x${decoded.height})",
                                    )
                                }
                                val mat = _uiState.value.selectedMaterial
                                if (mat != null) {
                                    AstaNativeBridge.nativeAssignMaterialTexture(mat.id, texId, isNormal)
                                }
                            } else {
                                _uiState.update { st ->
                                    st.copy(statusMessage = "GPU texture upload failed for '${file.name}' (${decoded.width}x${decoded.height})")
                                }
                            }
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        setStatus("Import error: corrupt or unsupported image '${file.name}'")
                    }
                }
            } else if (ext in listOf("glb", "gltf")) {
                val importer = GltfImporter(r)
                val (parsed, parseErr) = importer.parseModelWithError(file)
                if (parsed != null) {
                    val importResult = importer.processAndImport(parsed)
                    if (importResult.success) {
                        withContext(Dispatchers.Main) {
                            spawnGltfImportResult(r, file.name, importResult)
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            val err = importResult.errorMessage ?: "could not parse GLB/glTF"
                            appendLog("ERR", "Import", err)
                            setStatus("Import error: $err")
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        val err = parseErr ?: "invalid or unsupported glTF/GLB in '${file.name}'"
                        appendLog("ERR", "Import", err)
                        setStatus("Import error: $err")
                    }
                }
            } else if (ext == "obj") {
                val objText = runCatching { file.readText() }.getOrNull()
                if (!objText.isNullOrBlank()) {
                    val hasBoneWeights = objText.contains("\nbw ") || objText.startsWith("bw ")
                    withContext(Dispatchers.Main) {
                        val view = glView
                        if (view == null || !AstaNativeBridge.isLoaded()) {
                            setStatus("Saved '${file.name}', but GPU viewport is not ready to spawn OBJ")
                            openFolder(destFolder)
                            return@withContext
                        }
                        pushUndoSnapshot()
                        view.runOnGlThread(syncAfter = true) {
                            val entityId = if (hasBoneWeights) {
                                AstaNativeBridge.nativeImportSkeletalObjEntity(file.nameWithoutExtension, objText)
                            } else {
                                AstaNativeBridge.nativeImportObjEntity(file.nameWithoutExtension, objText)
                            }
                            _uiState.update { st ->
                                st.copy(
                                    statusMessage = if (entityId > 0) {
                                        if (hasBoneWeights) {
                                            "Imported Skeletal OBJ: ${file.name} (Character #$entityId)"
                                        } else {
                                            "Imported OBJ model: ${file.name} (Actor #$entityId)"
                                        }
                                    } else {
                                        "OBJ parse/upload failed for '${file.name}' — check vertex/face syntax"
                                    }
                                )
                            }
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        setStatus("Import error: empty or unreadable OBJ '${file.name}'")
                    }
                }
            } else if (ext == "fbx") {
                withContext(Dispatchers.Main) {
                    val msg = "Saved '${file.name}' — FBX 3D parsing is not supported yet (use OBJ, glTF, or GLB)"
                    appendLog("WARN", "Import", msg)
                    setStatus(msg)
                }
            } else {
                withContext(Dispatchers.Main) {
                    setStatus("Imported file: ${file.name} (stored in $destFolder)")
                }
            }
            withContext(Dispatchers.Main) {
                openFolder(destFolder)
            }
        }
    }

    private data class ImportedEntityMeta(
        val meshAssetRef: String = "",
        val meshPartRole: String = "",
        val isImportedAsset: Boolean = false,
        val characterMeshRef: String? = null,
        val characterSkeletonRef: String? = null,
        val availableParts: List<String> = emptyList(),
        val characterBodyType: String? = null,
        val morphTargetNames: List<String> = emptyList(),
        val hasRootMotion: Boolean? = null,
        val thumbnailPath: String = "",
    )

    private data class ImportedMaterialPbrMeta(
        val metallicRoughnessTextureId: Int = 0,
        val occlusionTextureId: Int = 0,
        val emissiveTextureId: Int = 0,
        val alphaCutoff: Float = 0f,
        val doubleSided: Boolean = false,
    )

    private val importedEntityMetaCache = java.util.concurrent.ConcurrentHashMap<Int, ImportedEntityMeta>()
    private val importedMaterialPbrCache = java.util.concurrent.ConcurrentHashMap<Int, ImportedMaterialPbrMeta>()

    private fun spawnGltfImportResult(
        r: ContentBrowserRepository,
        sourceFileName: String,
        importResult: GltfImporter.ImportResult,
    ) {
        val view = glView
        if (view == null || !AstaNativeBridge.isLoaded()) {
            setStatus(
                "Saved '${sourceFileName}' (${importResult.assetKind.label}, " +
                    "${importResult.vertexCount} verts, ${importResult.triangleCount} tris, " +
                    "${importResult.boneCount} bones, ${importResult.animationCount} clips) — open 3D viewport to spawn"
            )
            return
        }
        pushUndoSnapshot()
        view.runOnGlThread(syncAfter = true) {
            val uploadedTexNames = mutableMapOf<Int, String>()
            val slotToNativeMatId = mutableMapOf<Int, Int>()

            // 1. Create native materials for every glTF material slot and upload all PBR texture maps
            importResult.importedMaterials.forEachIndexed { idx, matUi ->
                val nativeMatId = AstaNativeBridge.nativeCreateMaterial(
                    matUi.name,
                    matUi.baseColor.x, matUi.baseColor.y, matUi.baseColor.z,
                    matUi.metallic, matUi.roughness,
                )
                if (nativeMatId > 0) {
                    slotToNativeMatId[idx] = nativeMatId
                    AstaNativeBridge.nativeUpdateMaterial(
                        nativeMatId,
                        matUi.baseColor.x, matUi.baseColor.y, matUi.baseColor.z,
                        matUi.metallic, matUi.roughness, matUi.normalStrength,
                        matUi.emissive.x, matUi.emissive.y, matUi.emissive.z,
                        matUi.uvTiling, matUi.useCheckerPattern, matUi.alpha,
                    )
                    AstaNativeBridge.nativeSetMaterialPbrExtras(nativeMatId, matUi.alphaCutoff, matUi.doubleSided)

                    var mrTexId = 0
                    var aoTexId = 0
                    var emTexId = 0
                    val texBundle = importResult.materialTextures.firstOrNull { it.materialIndex == idx }
                    fun uploadSlot(file: java.io.File?, slot: Int, isNormal: Boolean): Int {
                        if (file == null || !file.exists()) return 0
                        val decoded = r.decodeImageToRgba(file) ?: return 0
                        val texId = AstaNativeBridge.nativeUploadTextureRGBA(
                            decoded.name, decoded.rgbaBytes, decoded.width, decoded.height, isNormal
                        )
                        if (texId > 0) {
                            AstaNativeBridge.nativeAssignMaterialTextureSlot(nativeMatId, texId, slot)
                            uploadedTexNames[texId] = decoded.name
                        }
                        return texId
                    }
                    if (texBundle != null) {
                        uploadSlot(texBundle.albedoFile, 0, false)
                        uploadSlot(texBundle.normalFile, 1, true)
                        mrTexId = uploadSlot(texBundle.metallicRoughnessFile, 2, false)
                        aoTexId = uploadSlot(texBundle.occlusionFile, 3, false)
                        emTexId = uploadSlot(texBundle.emissiveFile, 4, false)
                    } else if (idx == 0 && importResult.textureFile != null) {
                        uploadSlot(importResult.textureFile, 0, false)
                    }

                    importedMaterialPbrCache[nativeMatId] = ImportedMaterialPbrMeta(
                        metallicRoughnessTextureId = mrTexId,
                        occlusionTextureId = aoTexId,
                        emissiveTextureId = emTexId,
                        alphaCutoff = matUi.alphaCutoff,
                        doubleSided = matUi.doubleSided,
                    )
                }
            }

            // 2. Register real skeleton if present
            var registeredSkel = importResult.skeletonAsset
            var nativeSkelId = 0
            if (registeredSkel != null && registeredSkel.bones.isNotEmpty()) {
                nativeSkelId = AstaNativeBridge.nativeRegisterSkeletonFromPayload(
                    registeredSkel.name, registeredSkel.toNativePayload()
                )
                if (nativeSkelId > 0) {
                    registeredSkel = registeredSkel.copy(nativeId = nativeSkelId)
                }
            }

            // 3. Register real skeletal animation clips decoded from glTF channels/samplers
            val registeredClipIds = mutableListOf<Int>()
            importResult.animations.forEach { clip ->
                if (clip.nativeBoneTracksPayload.isNotBlank()) {
                    val clipId = AstaNativeBridge.nativeRegisterBoneAnimationClip(
                        clip.name, clip.durationSec, true, clip.nativeBoneTracksPayload
                    )
                    if (clipId > 0) registeredClipIds.add(clipId)
                }
            }

            // 4. Spawn asset hierarchy preserving multi-primitive material slots & node transforms
            val assetRef = when (importResult.assetKind) {
                ImportedAssetKind.CHARACTER -> "Content/Characters/${importResult.modelName}.achar"
                ImportedAssetKind.VEHICLE -> "Content/Vehicles/${importResult.modelName}.aveh"
                ImportedAssetKind.STATIC_MESH -> "Content/StaticMeshes/${importResult.modelName}.obj"
            }

            var rootEntityId = 0
            val bundles = importResult.primitiveBundles
            if (bundles.isNotEmpty()) {
                if (importResult.isVehicle) {
                    rootEntityId = AstaNativeBridge.nativeCreateEntity(
                        importResult.modelName, EntityType.GROUP.nativeValue, 0
                    )
                    if (rootEntityId > 0) {
                        AstaNativeBridge.nativeSetEntityVehicle(
                            rootEntityId, true, 1250f, 5600f, 8500f, 32f, 120f, 5, 0.36f, 28000f, 4200f
                        )
                        importedEntityMetaCache[rootEntityId] = ImportedEntityMeta(
                            meshAssetRef = assetRef,
                            meshPartRole = "VEHICLE_ROOT",
                            isImportedAsset = true,
                            availableParts = importResult.meshParts,
                        )
                        val wheelBound = BooleanArray(4)
                        bundles.forEach { part ->
                            val matId = slotToNativeMatId[part.materialSlotIndex] ?: 1
                            val partId = AstaNativeBridge.nativeImportGltfPartEntity(
                                part.name,
                                rootEntityId,
                                part.objPayload,
                                part.isSkinned && nativeSkelId > 0,
                                matId,
                                part.localPosition.x, part.localPosition.y, part.localPosition.z,
                                part.localRotationDeg.x, part.localRotationDeg.y, part.localRotationDeg.z,
                                part.localScale.x, part.localScale.y, part.localScale.z,
                                if (part.isSkinned) nativeSkelId else 0,
                            )
                            if (partId > 0) {
                                importedEntityMetaCache[partId] = ImportedEntityMeta(
                                    meshAssetRef = assetRef,
                                    meshPartRole = part.vehiclePartRole.name,
                                    isImportedAsset = true,
                                )
                                val wheelIdx = when (part.vehiclePartRole) {
                                    VehiclePartRole.WHEEL_FL -> 0
                                    VehiclePartRole.WHEEL_FR -> 1
                                    VehiclePartRole.WHEEL_RL -> 2
                                    VehiclePartRole.WHEEL_RR -> 3
                                    VehiclePartRole.WHEEL_OTHER -> wheelBound.indexOfFirst { !it }
                                    else -> -1
                                }
                                if (wheelIdx in 0..3 && !wheelBound[wheelIdx]) {
                                    AstaNativeBridge.nativeBindVehicleWheelEntity(rootEntityId, wheelIdx, partId)
                                    wheelBound[wheelIdx] = true
                                }
                            }
                        }
                    }
                } else if (bundles.size > 1) {
                    rootEntityId = AstaNativeBridge.nativeCreateEntity(
                        importResult.modelName, EntityType.GROUP.nativeValue, 0
                    )
                    if (rootEntityId > 0) {
                        importedEntityMetaCache[rootEntityId] = ImportedEntityMeta(
                            meshAssetRef = assetRef,
                            meshPartRole = if (importResult.isCharacter) "CHARACTER_ROOT" else "MODEL_ROOT",
                            isImportedAsset = true,
                            characterMeshRef = if (importResult.isCharacter) assetRef else null,
                            characterSkeletonRef = registeredSkel?.id,
                            availableParts = importResult.meshParts,
                        )
                        if (importResult.isCharacter) {
                            AstaNativeBridge.nativeSetEntityCharacterComponent(
                                rootEntityId, true, 4.4f, 1.65f, 5.8f, true
                            )
                        }
                        bundles.forEach { part ->
                            val matId = slotToNativeMatId[part.materialSlotIndex] ?: 1
                            val partId = AstaNativeBridge.nativeImportGltfPartEntity(
                                part.name,
                                rootEntityId,
                                part.objPayload,
                                part.isSkinned && nativeSkelId > 0,
                                matId,
                                part.localPosition.x, part.localPosition.y, part.localPosition.z,
                                part.localRotationDeg.x, part.localRotationDeg.y, part.localRotationDeg.z,
                                part.localScale.x, part.localScale.y, part.localScale.z,
                                if (part.isSkinned) nativeSkelId else 0,
                            )
                            if (partId > 0) {
                                importedEntityMetaCache[partId] = ImportedEntityMeta(
                                    meshAssetRef = assetRef,
                                    meshPartRole = part.vehiclePartRole.name,
                                    isImportedAsset = true,
                                    characterMeshRef = if (importResult.isCharacter) assetRef else null,
                                    characterSkeletonRef = registeredSkel?.id,
                                )
                                if (part.isSkinned && nativeSkelId > 0 && registeredClipIds.isNotEmpty()) {
                                    AstaNativeBridge.nativeSetEntityAnimation(
                                        partId, true, nativeSkelId, registeredClipIds.first(),
                                        0, 0f, 1f, true, true, false, 0f, false,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val only = bundles.first()
                    val matId = slotToNativeMatId[only.materialSlotIndex] ?: 1
                    rootEntityId = AstaNativeBridge.nativeImportGltfPartEntity(
                        importResult.modelName,
                        0,
                        only.objPayload,
                        only.isSkinned && nativeSkelId > 0,
                        matId,
                        only.localPosition.x, only.localPosition.y, only.localPosition.z,
                        only.localRotationDeg.x, only.localRotationDeg.y, only.localRotationDeg.z,
                        only.localScale.x, only.localScale.y, only.localScale.z,
                        if (only.isSkinned) nativeSkelId else 0,
                    )
                    if (rootEntityId > 0) {
                        importedEntityMetaCache[rootEntityId] = ImportedEntityMeta(
                            meshAssetRef = assetRef,
                            meshPartRole = only.vehiclePartRole.name,
                            isImportedAsset = true,
                            characterMeshRef = if (importResult.isCharacter) assetRef else null,
                            characterSkeletonRef = registeredSkel?.id,
                            availableParts = importResult.meshParts,
                            characterBodyType = if (importResult.isCharacter) importResult.characterBodyType.name else null,
                            morphTargetNames = importResult.morphTargetNames,
                            hasRootMotion = if (importResult.isCharacter) importResult.hasRootMotionClips else null,
                            thumbnailPath = importResult.thumbnailFile?.let { "Content/Characters/${it.name}" }.orEmpty(),
                        )
                        if (importResult.isCharacter) {
                            AstaNativeBridge.nativeSetEntityCharacterComponent(
                                rootEntityId, true, 4.4f, 1.65f, 5.8f, true
                            )
                        }
                        if (only.isSkinned && nativeSkelId > 0 && registeredClipIds.isNotEmpty()) {
                            AstaNativeBridge.nativeSetEntityAnimation(
                                rootEntityId, true, nativeSkelId, registeredClipIds.first(),
                                0, 0f, 1f, true, true, false, 0f, false,
                            )
                        }
                    }
                }
            } else {
                // Legacy single-payload fallback
                val fallbackMatId = slotToNativeMatId[0] ?: 1
                rootEntityId = if (importResult.isCharacter && !importResult.skeletalMeshPayload.isNullOrBlank()) {
                    AstaNativeBridge.nativeImportSkeletalObjEntity(importResult.modelName, importResult.skeletalMeshPayload)
                } else {
                    AstaNativeBridge.nativeImportObjEntity(
                        importResult.modelName,
                        importResult.staticMeshPayload ?: importResult.skeletalMeshPayload ?: ""
                    )
                }
                if (rootEntityId > 0) {
                    AstaNativeBridge.nativeSetEntityMaterial(rootEntityId, fallbackMatId)
                    importedEntityMetaCache[rootEntityId] = ImportedEntityMeta(
                        meshAssetRef = assetRef,
                        isImportedAsset = true,
                        characterMeshRef = if (importResult.isCharacter) assetRef else null,
                        characterSkeletonRef = registeredSkel?.id,
                        availableParts = importResult.meshParts,
                    )
                    if (importResult.isCharacter) {
                        AstaNativeBridge.nativeSetEntityCharacterComponent(
                            rootEntityId, true, 4.4f, 1.65f, 5.8f, true
                        )
                    }
                }
            }

            if (rootEntityId > 0) {
                AstaNativeBridge.nativeSelectEntity(rootEntityId)
            }

            val warningSummary = buildList {
                if (importResult.skeletonValidationSummary.isNotBlank()) add(importResult.skeletonValidationSummary)
                addAll(importResult.warnings)
            }.joinToString(" · ")

            val importedCharAsset = if (importResult.isCharacter && rootEntityId > 0) {
                CharacterAssetDef(
                    id = importResult.modelName,
                    name = importResult.modelName,
                    meshRef = assetRef,
                    skeletonRef = registeredSkel?.id.orEmpty(),
                    availableMeshParts = importResult.meshParts,
                    boneCount = importResult.boneCount,
                    sourceFormat = "GLTF/GLB",
                    bodyType = importResult.characterBodyType,
                    partCategory = importResult.characterPartCategory,
                    morphTargetNames = importResult.morphTargetNames,
                    rootMotionEnabled = importResult.hasRootMotionClips,
                    thumbnailPath = importResult.thumbnailFile?.let { "Content/Characters/${it.name}" }.orEmpty(),
                    isImportedAsset = true,
                )
            } else null

            _uiState.update { st ->
                val updatedSkels = if (registeredSkel != null) {
                    st.skeletonAssets.filterNot { it.id == registeredSkel.id } + registeredSkel
                } else st.skeletonAssets
                val updatedChars = if (importedCharAsset != null) {
                    st.characterAssets.filterNot { it.id == importedCharAsset.id } + importedCharAsset
                } else st.characterAssets
                val statusMsg = if (rootEntityId > 0) {
                    "Imported ${importResult.assetKind.label}: $sourceFileName (#$rootEntityId, " +
                        "${importResult.vertexCount} verts, ${importResult.triangleCount} tris, " +
                        "${importResult.materialCount} mats, ${bundles.size} parts, " +
                        "${importResult.boneCount} bones, ${registeredClipIds.size} clips, " +
                        "${importResult.morphTargetNames.size} morphs)"
                } else {
                    "Failed uploading 3D geometry from '$sourceFileName'"
                }
                st.copy(
                    skeletonAssets = updatedSkels,
                    characterAssets = updatedChars,
                    uploadedTextures = st.uploadedTextures + uploadedTexNames,
                    studioLastError = warningSummary,
                    statusMessage = statusMsg,
                )
            }
            appendLog(
                if (rootEntityId > 0) "INFO" else "ERR",
                "Import",
                if (rootEntityId > 0) {
                    "Spawned '${importResult.modelName}' (${importResult.assetKind.label}) parts=${bundles.size} mats=${slotToNativeMatId.size} clips=${registeredClipIds.size}"
                } else {
                    "Failed to upload GLB/glTF geometry for '$sourceFileName'"
                }
            )
        }
    }

    fun activateAsset(entry: com.example.engine.AssetEntry) {
        if (entry.isDirectory) {
            openFolder(entry.path)
            return
        }
        when (entry.extension) {
            "asta" -> openScene(entry.name.removeSuffix(".asta"))
            "amesh" -> {
                val p = entry.name.lowercase()
                when {
                    p.contains("cube") -> createEntity(EntityType.CUBE)
                    p.contains("sphere") -> createEntity(EntityType.SPHERE)
                    p.contains("cylinder") -> createEntity(EntityType.CYLINDER)
                    p.contains("cone") -> createEntity(EntityType.CONE)
                    p.contains("capsule") -> createEntity(EntityType.CAPSULE)
                    p.contains("plane") -> createEntity(EntityType.PLANE)
                    else -> createEntity(EntityType.CUBE)
                }
            }
            "glb", "gltf" -> {
                val r = repo ?: return
                viewModelScope.launch(Dispatchers.IO) {
                    val file = r.resolveFile(entry.path)
                    val importer = GltfImporter(r)
                    val (parsed, parseErr) = importer.parseModelWithError(file)
                    if (parsed != null) {
                        val res = importer.processAndImport(parsed)
                        if (res.success) {
                            withContext(Dispatchers.Main) {
                                spawnGltfImportResult(r, entry.name, res)
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                setStatus("Import error: ${res.errorMessage ?: "could not decode '${entry.name}'"}")
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            setStatus("Import error: ${parseErr ?: "invalid glTF/GLB '${entry.name}'"}")
                        }
                    }
                }
            }
            "amat" -> {
                val matName = entry.name.removeSuffix(".amat")
                val mat = _uiState.value.materials.firstOrNull { it.name == matName }
                val sel = _uiState.value.selectedEntity
                if (mat != null && sel != null && sel.type.isMesh) {
                    assignEntityMaterial(sel.id, mat.id)
                    setStatus("Applied ${mat.name} to ${sel.name}")
                }
            }
            "achar" -> {
                createPlayableCharacter()
            }
            "askel" -> {
                createSkinnedCharacter()
                focusOrOpenWindow(EditorWindowId.SKELETON_EDITOR)
            }
            "abp" -> {
                val bpId = entry.name.removeSuffix(".abp")
                selectBlueprint(bpId)
                focusOrOpenWindow(EditorWindowId.BLUEPRINT_EDITOR)
                setStatus("Opened Blueprint $bpId")
            }
            "aveh" -> {
                createVehicleActor()
            }
            "wav", "ogg", "mp3" -> {
                val sel = _uiState.value.selectedEntity
                if (sel != null) {
                    updateAudioComponent(sel.copy(audioEnabled = true, audioClipPath = entry.path, audioPlaying = true))
                    setStatus("Attached audio ${entry.name} to ${sel.name}")
                } else {
                    setStatus("Select an actor to attach ${entry.name}")
                }
            }
            "aanim" -> {
                val r = repo ?: return
                val desc = r.readFileText(entry.path)?.trim().orEmpty()
                val clipId = desc.substringAfterLast(':', "").toIntOrNull() ?: 1
                val sel = _uiState.value.selectedEntity
                if (sel != null) {
                    updateEntityAnimation(
                        sel.copy(
                            animEnabled = true,
                            animClipId = clipId,
                            animPlaying = true,
                            animUseStateMachine = false,
                        )
                    )
                    setBottomDockTab(1)
                    setStatus("Assigned clip ${entry.name.removeSuffix(".aanim")} to ${sel.name}")
                } else {
                    setStatus("Select an actor to apply ${entry.name}")
                }
            }
            "obj" -> {
                val r = repo ?: return
                viewModelScope.launch(Dispatchers.IO) {
                    val text = r.readFileText(entry.path)
                    if (text.isNullOrBlank()) {
                        withContext(Dispatchers.Main) {
                            setStatus("OBJ error: '${entry.name}' is missing or empty")
                        }
                        return@launch
                    }
                    val hasBoneWeights = text.contains("\nbw ") || text.startsWith("bw ")
                    withContext(Dispatchers.Main) {
                        val view = glView
                        if (view == null || !AstaNativeBridge.isLoaded()) {
                            setStatus("GPU viewport not ready to load '${entry.name}'")
                            return@withContext
                        }
                        pushUndoSnapshot()
                        view.runOnGlThread(syncAfter = true) {
                            val entityId = if (hasBoneWeights) {
                                AstaNativeBridge.nativeImportSkeletalObjEntity(entry.name.removeSuffix(".obj"), text)
                            } else {
                                AstaNativeBridge.nativeImportObjEntity(entry.name.removeSuffix(".obj"), text)
                            }
                            _uiState.update { st ->
                                st.copy(
                                    statusMessage = if (entityId > 0) {
                                        "Spawned model ${entry.name} (Actor #$entityId)"
                                    } else {
                                        "OBJ parse/upload failed for '${entry.name}'"
                                    }
                                )
                            }
                        }
                    }
                }
            }
            "png", "jpg", "jpeg", "webp" -> {
                val r = repo ?: return
                viewModelScope.launch(Dispatchers.IO) {
                    val file = r.resolveFile(entry.path)
                    val decoded = r.decodeImageToRgba(file)
                    if (decoded == null) {
                        withContext(Dispatchers.Main) {
                            setStatus("Texture error: failed to decode '${entry.name}'")
                        }
                        return@launch
                    }
                    val isNormal = entry.name.contains("norm", ignoreCase = true)
                    withContext(Dispatchers.Main) {
                        val view = glView
                        if (view == null || !AstaNativeBridge.isLoaded()) {
                            setStatus("GPU viewport not ready to upload '${entry.name}'")
                            return@withContext
                        }
                        view.runOnGlThread(syncAfter = true) {
                            val texId = AstaNativeBridge.nativeUploadTextureRGBA(
                                decoded.name, decoded.rgbaBytes, decoded.width, decoded.height, isNormal
                            )
                            if (texId > 0) {
                                _uiState.update { st ->
                                    st.copy(
                                        uploadedTextures = st.uploadedTextures + (texId to decoded.name),
                                        statusMessage = "Applied texture ${entry.name} (${decoded.width}x${decoded.height})",
                                    )
                                }
                                val mat = _uiState.value.selectedMaterial
                                if (mat != null) {
                                    AstaNativeBridge.nativeAssignMaterialTexture(mat.id, texId, isNormal)
                                }
                            } else {
                                _uiState.update { st ->
                                    st.copy(statusMessage = "GPU texture upload failed for '${entry.name}'")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ======================== GPU Stress Validation ========================
    private fun readHeapMb(): Pair<Float, Float> {
        val rt = Runtime.getRuntime()
        val javaUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
        val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024f * 1024f)
        return javaUsedMb to nativeMb
    }

    fun startStressMatrix() {
        val view = glView
        if (view == null || !AstaNativeBridge.isLoaded()) {
            setStatus("Stress test blocked: GPU viewport not initialized yet")
            return
        }
        stressJob?.cancel()
        val specs = GpuStressTestSuite.defaultMatrixSpecs()
        val initialResults = specs.map { StressStageResult(it) }
        _uiState.update {
            it.copy(
                activeDialog = EditorDialogType.STRESS_VALIDATION,
                stressState = it.stressState.copy(
                    status = StressRunStatus.RUNNING_MATRIX,
                    results = initialResults,
                    totalStages = specs.size,
                    stageIndex = 0,
                    activeStageId = specs.first().id,
                    activeStageLabel = specs.first().label,
                    stageElapsedSec = 0f,
                    stageTotalSec = (specs.first().warmupSec + specs.first().measureSec).toFloat(),
                    isWarmingUp = true,
                ),
                statusMessage = "GPU Stress Matrix started (${specs.size} tests)",
            )
        }

        stressJob = viewModelScope.launch {
            val workingResults = initialResults.toMutableList()
            try {
                specs.forEachIndexed { idx, spec ->
                    val result = runSingleStressStage(view, idx, specs.size, spec)
                    workingResults[idx] = result
                    _uiState.update { st ->
                        st.copy(stressState = st.stressState.copy(results = workingResults.toList()))
                    }
                }
                view.runOnGlThread { AstaNativeBridge.nativeSetPlaying(false) }
                _uiState.update { st ->
                    st.copy(
                        isPlaying = false,
                        stressState = st.stressState.copy(
                            status = StressRunStatus.COMPLETED,
                            activeStageId = null,
                            activeStageLabel = "Completed",
                            stageIndex = specs.size,
                            isWarmingUp = false,
                        ),
                        statusMessage = "GPU Stress Matrix completed — exporting comparative report",
                    )
                }
                exportStressReport()
            } catch (_: CancellationException) {
                view.runOnGlThread { AstaNativeBridge.nativeSetPlaying(false) }
                _uiState.update { st ->
                    st.copy(
                        isPlaying = false,
                        stressState = st.stressState.copy(
                            status = StressRunStatus.CANCELLED,
                            activeStageId = null,
                            activeStageLabel = "Cancelled",
                            isWarmingUp = false,
                        ),
                        statusMessage = "GPU Stress Matrix cancelled (captured results preserved)",
                    )
                }
            }
        }
    }

    private suspend fun runSingleStressStage(
        view: AstaGLTextureView,
        index: Int,
        total: Int,
        spec: StressStageSpec,
    ): StressStageResult {
        val sceneName = if (spec.kind == StressStageKind.VALIDATION_PBR) {
            "GraphicsValidationScene"
        } else {
            "Stress_${spec.meshCount}"
        }
        _uiState.update { st ->
            st.copy(
                currentSceneName = sceneName,
                shadowQuality = spec.shadowQuality,
                isPlaying = spec.animatePlay,
                stressState = st.stressState.copy(
                    stageIndex = index,
                    totalStages = total,
                    activeStageId = spec.id,
                    activeStageLabel = spec.label,
                    stageElapsedSec = 0f,
                    stageTotalSec = (spec.warmupSec + spec.measureSec).toFloat(),
                    isWarmingUp = true,
                ),
            )
        }
        view.runOnGlThread(syncAfter = false) {
            if (spec.kind == StressStageKind.VALIDATION_PBR) {
                AstaNativeBridge.nativeLoadValidationScene()
            } else {
                AstaNativeBridge.nativeLoadStressTestScene(spec.meshCount)
            }
            AstaNativeBridge.nativeSetShadowQuality(spec.shadowQuality.resolution)
            AstaNativeBridge.nativeSetPlaying(spec.animatePlay)
        }

        val startTimeMs = System.currentTimeMillis()
        val warmupMs = spec.warmupSec * 1000L
        while (System.currentTimeMillis() - startTimeMs < warmupMs) {
            val elapsed = (System.currentTimeMillis() - startTimeMs) / 1000f
            _uiState.update { st ->
                st.copy(stressState = st.stressState.copy(stageElapsedSec = elapsed, isWarmingUp = true))
            }
            delay(200L)
        }

        val (javaStart, nativeStart) = readHeapMb()
        val startSnap = AstaNativeBridge.readTelemetrySnapshot()
        val eglStart = view.getEglErrorCount()

        var fpsSum = 0.0
        var frameMsSum = 0.0
        var minFps = Float.POSITIVE_INFINITY
        var peakFps = 0f
        var samples = 0
        var lastSnap = startSnap

        val measureStartMs = System.currentTimeMillis()
        val measureMs = spec.measureSec * 1000L
        try {
            while (System.currentTimeMillis() - measureStartMs < measureMs) {
                val snap = AstaNativeBridge.readTelemetrySnapshot()
                lastSnap = snap
                if (snap.fps > 0f && snap.fps.isFinite()) {
                    fpsSum += snap.fps.toDouble()
                    frameMsSum += snap.frameTimeMs.toDouble()
                    if (snap.fps < minFps) minFps = snap.fps
                    if (snap.fps > peakFps) peakFps = snap.fps
                    samples++
                }
                val totalElapsed = spec.warmupSec + (System.currentTimeMillis() - measureStartMs) / 1000f
                _uiState.update { st ->
                    st.copy(
                        telemetry = snap,
                        stressState = st.stressState.copy(stageElapsedSec = totalElapsed, isWarmingUp = false),
                    )
                }
                delay(200L)
            }
        } catch (ce: CancellationException) {
            if (samples > 0) {
                val (javaEnd, nativeEnd) = readHeapMb()
                val partial = StressStageResult(
                    spec = spec,
                    measured = true,
                    partial = true,
                    avgFps = (fpsSum / samples).toFloat(),
                    minFps = if (minFps.isFinite()) minFps else 0f,
                    peakFps = peakFps,
                    avgFrameTimeMs = (frameMsSum / samples).toFloat(),
                    sampleCount = samples,
                    durationSec = (System.currentTimeMillis() - measureStartMs) / 1000f,
                    drawCalls = lastSnap.drawCalls,
                    triangles = lastSnap.triangles,
                    lightCount = lastSnap.lightCount,
                    javaHeapStartMb = javaStart,
                    javaHeapEndMb = javaEnd,
                    nativeHeapStartMb = nativeStart,
                    nativeHeapEndMb = nativeEnd,
                    glErrorDelta = (lastSnap.glErrorCount - startSnap.glErrorCount).coerceAtLeast(0),
                    eglErrorDelta = (view.getEglErrorCount() - eglStart).coerceAtLeast(0),
                    visibleObjects = lastSnap.visibleObjects,
                    culledObjects = lastSnap.culledObjects,
                    batchCount = lastSnap.batchCount,
                    instancedObjects = lastSnap.instancedObjects,
                    gpuMemoryKb = lastSnap.gpuMemoryKb,
                )
                _uiState.update { st ->
                    val updated = st.stressState.results.map { if (it.spec.id == spec.id) partial else it }
                    st.copy(stressState = st.stressState.copy(results = updated))
                }
            }
            throw ce
        }

        val (javaEnd, nativeEnd) = readHeapMb()
        return StressStageResult(
            spec = spec,
            measured = samples > 0,
            partial = false,
            avgFps = if (samples > 0) (fpsSum / samples).toFloat() else 0f,
            minFps = if (samples > 0 && minFps.isFinite()) minFps else 0f,
            peakFps = if (samples > 0) peakFps else 0f,
            avgFrameTimeMs = if (samples > 0) (frameMsSum / samples).toFloat() else 0f,
            sampleCount = samples,
            durationSec = (System.currentTimeMillis() - measureStartMs) / 1000f,
            drawCalls = lastSnap.drawCalls,
            triangles = lastSnap.triangles,
            lightCount = lastSnap.lightCount,
            javaHeapStartMb = javaStart,
            javaHeapEndMb = javaEnd,
            nativeHeapStartMb = nativeStart,
            nativeHeapEndMb = nativeEnd,
            glErrorDelta = (lastSnap.glErrorCount - startSnap.glErrorCount).coerceAtLeast(0),
            eglErrorDelta = (view.getEglErrorCount() - eglStart).coerceAtLeast(0),
            visibleObjects = lastSnap.visibleObjects,
            culledObjects = lastSnap.culledObjects,
            batchCount = lastSnap.batchCount,
            instancedObjects = lastSnap.instancedObjects,
            gpuMemoryKb = lastSnap.gpuMemoryKb,
        )
    }

    fun startSoakTest(
        meshCount: Int = 500,
        shadowQuality: ShadowQuality = ShadowQuality.MEDIUM,
        durationSec: Int = GpuStressTestSuite.SOAK_DURATION_SEC,
    ) {
        val view = glView
        if (view == null || !AstaNativeBridge.isLoaded()) {
            setStatus("Soak test blocked: GPU viewport not initialized yet")
            return
        }
        stressJob?.cancel()
        _uiState.update { st ->
            st.copy(
                activeDialog = EditorDialogType.STRESS_VALIDATION,
                currentSceneName = "Soak_${meshCount}",
                shadowQuality = shadowQuality,
                isPlaying = true,
                stressState = st.stressState.copy(
                    status = StressRunStatus.RUNNING_SOAK,
                    activeStageId = "soak_10m",
                    activeStageLabel = "10-Min Soak ($meshCount obj · ${shadowQuality.resolution}px)",
                    soakCheckpoints = emptyList(),
                    soakTargetSec = durationSec,
                    soakElapsedSec = 0,
                    soakMeshCount = meshCount,
                    soakShadowQuality = shadowQuality,
                    isWarmingUp = true,
                ),
                statusMessage = "10-minute thermal & memory soak test started",
            )
        }

        stressJob = viewModelScope.launch {
            view.runOnGlThread(syncAfter = false) {
                AstaNativeBridge.nativeLoadStressTestScene(meshCount)
                AstaNativeBridge.nativeSetShadowQuality(shadowQuality.resolution)
                AstaNativeBridge.nativeSetPlaying(true)
            }
            val checkpoints = mutableListOf<SoakCheckpoint>()
            var winFpsSum = 0.0
            var winFrameMsSum = 0.0
            var winMinFps = Float.POSITIVE_INFINITY
            var winSamples = 0
            var lastSnap = AstaNativeBridge.readTelemetrySnapshot()
            var nextCheckpointSec = GpuStressTestSuite.SOAK_CHECKPOINT_INTERVAL_SEC

            try {
                delay(3000L) // Warm-up before baseline heap snapshot
                val (startJava, startNative) = readHeapMb()
                _uiState.update { st ->
                    st.copy(
                        stressState = st.stressState.copy(
                            soakStartJavaMb = startJava,
                            soakStartNativeMb = startNative,
                            isWarmingUp = false,
                        )
                    )
                }

                val soakStartMs = System.currentTimeMillis()
                while (true) {
                    val elapsedSec = ((System.currentTimeMillis() - soakStartMs) / 1000L).toInt()
                    val snap = AstaNativeBridge.readTelemetrySnapshot()
                    lastSnap = snap
                    if (snap.fps > 0f && snap.fps.isFinite()) {
                        winFpsSum += snap.fps.toDouble()
                        winFrameMsSum += snap.frameTimeMs.toDouble()
                        if (snap.fps < winMinFps) winMinFps = snap.fps
                        winSamples++
                    }

                    if (elapsedSec >= nextCheckpointSec || elapsedSec >= durationSec) {
                        if (winSamples > 0) {
                            val (jMb, nMb) = readHeapMb()
                            checkpoints.add(
                                SoakCheckpoint(
                                    elapsedSec = elapsedSec.coerceAtMost(durationSec),
                                    avgFpsWindow = (winFpsSum / winSamples).toFloat(),
                                    minFpsWindow = if (winMinFps.isFinite()) winMinFps else 0f,
                                    avgFrameTimeMsWindow = (winFrameMsSum / winSamples).toFloat(),
                                    javaHeapMb = jMb,
                                    nativeHeapMb = nMb,
                                    glErrorTotal = lastSnap.glErrorCount,
                                    eglErrorTotal = view.getEglErrorCount(),
                                )
                            )
                            winFpsSum = 0.0
                            winFrameMsSum = 0.0
                            winMinFps = Float.POSITIVE_INFINITY
                            winSamples = 0
                        }
                        nextCheckpointSec += GpuStressTestSuite.SOAK_CHECKPOINT_INTERVAL_SEC
                    }

                    _uiState.update { st ->
                        st.copy(
                            telemetry = snap,
                            stressState = st.stressState.copy(
                                soakElapsedSec = elapsedSec.coerceAtMost(durationSec),
                                soakCheckpoints = checkpoints.toList(),
                            ),
                        )
                    }

                    if (elapsedSec >= durationSec) break
                    delay(200L)
                }

                view.runOnGlThread { AstaNativeBridge.nativeSetPlaying(false) }
                _uiState.update { st ->
                    st.copy(
                        isPlaying = false,
                        stressState = st.stressState.copy(
                            status = StressRunStatus.COMPLETED,
                            activeStageId = null,
                            activeStageLabel = "Soak Completed",
                            soakCheckpoints = checkpoints.toList(),
                        ),
                        statusMessage = "10-min soak completed — exporting report",
                    )
                }
                exportStressReport()
            } catch (_: CancellationException) {
                if (winSamples > 0) {
                    val (jMb, nMb) = readHeapMb()
                    checkpoints.add(
                        SoakCheckpoint(
                            elapsedSec = _uiState.value.stressState.soakElapsedSec,
                            avgFpsWindow = (winFpsSum / winSamples).toFloat(),
                            minFpsWindow = if (winMinFps.isFinite()) winMinFps else 0f,
                            avgFrameTimeMsWindow = (winFrameMsSum / winSamples).toFloat(),
                            javaHeapMb = jMb,
                            nativeHeapMb = nMb,
                            glErrorTotal = lastSnap.glErrorCount,
                            eglErrorTotal = view.getEglErrorCount(),
                        )
                    )
                }
                view.runOnGlThread { AstaNativeBridge.nativeSetPlaying(false) }
                _uiState.update { st ->
                    st.copy(
                        isPlaying = false,
                        stressState = st.stressState.copy(
                            status = StressRunStatus.CANCELLED,
                            activeStageId = null,
                            activeStageLabel = "Soak Stopped",
                            soakCheckpoints = checkpoints.toList(),
                            isWarmingUp = false,
                        ),
                        statusMessage = "Soak test stopped (checkpoints preserved)",
                    )
                }
            }
        }
    }

    fun stopStressValidation() {
        stressJob?.cancel()
        stressJob = null
    }

    fun exportStressReport() {
        val r = repo ?: run {
            setStatus("Storage repository unavailable — stress report not saved")
            return
        }
        val stateSnapshot = _uiState.value
        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"
        val report = GpuStressTestSuite.buildComparativeReport(
            state = stateSnapshot.stressState,
            telemetry = stateSnapshot.telemetry,
            deviceLabel = deviceLabel,
        )
        val fileName = "asta_gpu_stress_${System.currentTimeMillis()}.md"
        viewModelScope.launch(Dispatchers.IO) {
            val saved = r.savePerformanceReport(fileName, report)
            withContext(Dispatchers.Main) {
                if (saved != null) {
                    _uiState.update { st ->
                        st.copy(
                            stressState = st.stressState.copy(lastReportPath = saved.absolutePath),
                            statusMessage = "Stress report saved: Assets/Reports/${saved.name}",
                        )
                    }
                    refreshAssets()
                } else {
                    setStatus("Failed to save GPU stress report")
                }
            }
        }
    }

    // ==================== ASTA ENGINE 0.9 Character Creator & Animation Studio ====================

    fun openCharacterStudio(mode: CharacterStudioMode) {
        _uiState.update {
            it.copy(
                characterStudioMode = mode,
                studioLastError = "",
                skeletonDebugVisible = if (mode == CharacterStudioMode.SKELETON_EDITOR) true else it.skeletonDebugVisible,
            )
        }
        if (mode == CharacterStudioMode.SKELETON_EDITOR) {
            glView?.runOnGlThread { AstaNativeBridge.nativeSetSkeletonDebugVisible(true) }
        }
        // Ensure a character is selected if entering editor/skeleton/blueprint mode
        if (mode != CharacterStudioMode.NONE && mode != CharacterStudioMode.CREATE_CHARACTER) {
            val active = _uiState.value.selectedEntity
            if (active == null || (!active.characterEnabled && active.type != EntityType.SKINNED_MESH)) {
                val firstChar = _uiState.value.entities.firstOrNull { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
                if (firstChar != null) selectEntity(firstChar.id)
            }
        }
    }

    fun closeCharacterStudio() {
        _uiState.update { it.copy(characterStudioMode = CharacterStudioMode.NONE, studioLastError = "") }
    }

    fun createCharacterFromCreator(
        name: String,
        scale: Vec3Data,
        location: Vec3Data,
        rotationDeg: Vec3Data,
        skeletonRef: String,
        animBlueprintRef: String,
        materialId: Int,
        addToScene: Boolean,
        saveAsset: Boolean,
    ): CharacterAssetDef {
        val cleanName = name.trim().ifBlank { "Character_${_uiState.value.characterAssets.size + 1}" }
        val skel = _uiState.value.skeletonAssets.firstOrNull { it.id == skeletonRef || it.name == skeletonRef }
            ?: SkeletonAssetDef.defaultHumanoid12()
        val def = CharacterAssetDef(
            id = cleanName.replace(Regex("[^A-Za-z0-9_\\-]"), "_"),
            name = cleanName,
            meshRef = "Content/Characters/${cleanName}.achar",
            skeletonRef = skel.id,
            animBlueprintRef = animBlueprintRef.ifBlank { "ABP_Humanoid_Default" },
            scale = Vec3Data(
                scale.x.coerceIn(0.1f, 10f),
                scale.y.coerceIn(0.1f, 10f),
                scale.z.coerceIn(0.1f, 10f),
            ),
            location = location,
            rotationDeg = rotationDeg,
            boneCount = skel.bones.size,
            sourceFormat = skel.sourceFormat,
        )
        if (saveAsset) {
            _uiState.update { st ->
                val list = st.characterAssets.filterNot { it.id == def.id } + def
                st.copy(characterAssets = list)
            }
            repo?.let { r ->
                viewModelScope.launch(Dispatchers.IO) {
                    r.saveCharacterAsset(def)
                    r.refreshAssetIndex()
                }
            }
        }
        if (addToScene) {
            pushUndoSnapshot()
            val bp = _uiState.value.animBlueprints.firstOrNull { it.id == def.animBlueprintRef }
            if (glView != null && AstaNativeBridge.isLoaded()) {
                glView?.runOnGlThread(syncAfter = true) {
                    val eid = AstaNativeBridge.nativeCreatePlayableCharacter(def.name, 0)
                    if (eid > 0) {
                        AstaNativeBridge.nativeSetEntityTransform(
                            eid,
                            def.location.x, def.location.y, def.location.z,
                            def.rotationDeg.x, def.rotationDeg.y, def.rotationDeg.z,
                            def.scale.x, def.scale.y, def.scale.z,
                        )
                        if (materialId > 0) AstaNativeBridge.nativeSetEntityMaterial(eid, materialId)
                        if (bp != null) {
                            AstaNativeBridge.nativeSetEntityAnimStateMachineConfig(
                                eid,
                                bp.resolvedRuntimeWalkThreshold(),
                                bp.resolvedRuntimeRunThreshold(),
                                bp.transitionDurationSec,
                                bp.allowJump,
                                bp.allowCrouch,
                                bp.defaultStateNativeIndex(),
                            )
                        }
                    }
                }
            } else {
                val nextId = (_uiState.value.entities.maxOfOrNull { it.id } ?: 0) + 1
                val entity = SceneEntityUi(
                    id = nextId,
                    parentId = 0,
                    name = def.name,
                    type = EntityType.SKINNED_MESH,
                    materialId = materialId.coerceAtLeast(1),
                    position = def.location,
                    rotation = def.rotationDeg,
                    scale = def.scale,
                    physicsEnabled = true,
                    collisionEnabled = true,
                    animEnabled = true,
                    animUseStateMachine = true,
                    animPlaying = true,
                    characterEnabled = true,
                    cameraEnabled = true,
                    characterMeshRef = def.meshRef,
                    characterSkeletonRef = def.skeletonRef,
                    characterAnimBlueprintRef = def.animBlueprintRef,
                    characterAvailableParts = def.availableMeshParts,
                    characterHiddenParts = def.hiddenMeshParts,
                    characterMaterialSlotRefs = def.materialSlotRefs,
                )
                _uiState.update {
                    it.copy(entities = it.entities + entity, selectedEntityId = nextId, multiSelectIds = setOf(nextId), isDirty = true)
                }
            }
        }
        appendLog("INFO", "CharacterCreator", "Created character '${def.name}' (skel=${def.skeletonRef}, abp=${def.animBlueprintRef})")
        setStatus("Created character '${def.name}'")
        return def
    }

    fun saveSelectedCharacterAsset() {
        val sel = _uiState.value.selectedEntity ?: return
        val def = CharacterAssetDef(
            id = sel.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "Character_${sel.id}" },
            name = sel.name,
            meshRef = sel.characterMeshRef.ifBlank { "Content/Characters/${sel.name}.achar" },
            skeletonRef = sel.characterSkeletonRef,
            animBlueprintRef = sel.characterAnimBlueprintRef,
            scale = sel.scale,
            location = sel.position,
            rotationDeg = sel.rotation,
            walkSpeed = sel.characterMoveSpeed,
            runMult = sel.characterRunMult,
            crouchSpeedMult = sel.characterCrouchSpeedMult,
            jumpVelocity = sel.characterJumpVel,
            gravityScale = sel.characterGravityScale,
            cameraMode = sel.characterCameraMode,
            hiddenMeshParts = sel.characterHiddenParts,
            availableMeshParts = sel.characterAvailableParts,
            materialSlotRefs = sel.characterMaterialSlotRefs,
            bodyType = runCatching { CharacterBodyType.valueOf(sel.characterBodyType) }.getOrDefault(CharacterBodyType.UNSPECIFIED),
            clothingRef = sel.characterClothingRef,
            hairRef = sel.characterHairRef,
            headRef = sel.characterHeadRef,
            bodyRef = sel.characterBodyRef,
            morphTargetNames = sel.characterMorphTargetNames,
            morphTargetWeights = sel.characterMorphTargetWeights,
            rootMotionEnabled = sel.characterRootMotion,
            lodLevel = sel.characterLodLevel,
            thumbnailPath = sel.characterThumbnailPath,
            isImportedAsset = sel.isImportedAsset,
        )
        _uiState.update { st ->
            st.copy(characterAssets = st.characterAssets.filterNot { it.id == def.id } + def)
        }
        repo?.let { r ->
            viewModelScope.launch(Dispatchers.IO) {
                r.saveCharacterAsset(def)
                r.refreshAssetIndex()
            }
        }
        setStatus("Saved character asset '${def.name}.achar.json'")
    }

    // ==================== ASTA 0.11 Realistic Human Character Actions ====================
    fun exportSelectedCharacterAsset() {
        val sel = _uiState.value.selectedEntity ?: run {
            setStatus("Select a character before exporting")
            return
        }
        val r = repo ?: run {
            setStatus("Storage repository unavailable — export cancelled")
            return
        }
        val def = CharacterAssetDef(
            id = sel.name.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "Character_${sel.id}" },
            name = sel.name,
            meshRef = sel.characterMeshRef,
            skeletonRef = sel.characterSkeletonRef,
            animBlueprintRef = sel.characterAnimBlueprintRef,
            scale = sel.scale,
            location = sel.position,
            rotationDeg = sel.rotation,
            walkSpeed = sel.characterMoveSpeed,
            runMult = sel.characterRunMult,
            crouchSpeedMult = sel.characterCrouchSpeedMult,
            jumpVelocity = sel.characterJumpVel,
            gravityScale = sel.characterGravityScale,
            cameraMode = sel.characterCameraMode,
            hiddenMeshParts = sel.characterHiddenParts,
            availableMeshParts = sel.characterAvailableParts,
            materialSlotRefs = sel.characterMaterialSlotRefs,
            bodyType = runCatching { CharacterBodyType.valueOf(sel.characterBodyType) }.getOrDefault(CharacterBodyType.UNSPECIFIED),
            clothingRef = sel.characterClothingRef,
            hairRef = sel.characterHairRef,
            headRef = sel.characterHeadRef,
            bodyRef = sel.characterBodyRef,
            morphTargetNames = sel.characterMorphTargetNames,
            morphTargetWeights = sel.characterMorphTargetWeights,
            rootMotionEnabled = sel.characterRootMotion,
            lodLevel = sel.characterLodLevel,
            thumbnailPath = sel.characterThumbnailPath,
            isImportedAsset = sel.isImportedAsset,
        )
        viewModelScope.launch(Dispatchers.IO) {
            val outFile = r.exportCharacterBundle(def)
            withContext(Dispatchers.Main) {
                if (outFile != null) {
                    appendLog("INFO", "CharacterStudio", "Exported '${def.name}' -> Saved/Exports/${outFile.name}")
                    setStatus("Exported character -> Saved/Exports/${outFile.name}")
                } else {
                    setStatus("Export error: failed writing '${def.name}'")
                }
            }
        }
    }

    fun resetCharacterToDefaults(entityId: Int) {
        val ent = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        resetSkeletonPose(entityId)
        val resetEnt = ent.copy(
            scale = Vec3Data(1f, 1f, 1f),
            characterHiddenParts = emptySet(),
            characterMorphTargetWeights = emptyMap(),
            characterLodLevel = 0,
            characterMoveSpeed = 4.4f,
            characterRunMult = 1.65f,
            characterJumpVel = 5.8f,
            characterGravityScale = 1.0f,
        )
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) resetEnt else it })
        }
        updateEntityTransform(resetEnt, resetEnt.position, resetEnt.rotation, resetEnt.scale, recordUndo = true)
        updateCharacterComponent(resetEnt, recordUndo = false)
        setStatus("Reset character '${ent.name}' to default pose, scale, visibility, and movement")
    }

    fun updateCharacterMorphWeight(entityId: Int, morphName: String, weight: Float) {
        val w = weight.coerceIn(0f, 1f)
        _uiState.update { st ->
            st.copy(
                entities = st.entities.map { ent ->
                    if (ent.id == entityId) {
                        ent.copy(characterMorphTargetWeights = ent.characterMorphTargetWeights + (morphName to w))
                    } else ent
                }
            )
        }
    }

    fun updateCharacterLodLevel(entityId: Int, lod: Int) {
        val clamped = lod.coerceIn(0, 3)
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) it.copy(characterLodLevel = clamped) else it })
        }
        setStatus("Character LOD set to LOD$clamped")
    }

    fun toggleCharacterRootMotion(entityId: Int) {
        val cur = _uiState.value.entities.firstOrNull { it.id == entityId } ?: return
        val next = !cur.characterRootMotion
        _uiState.update { st ->
            st.copy(entities = st.entities.map { if (it.id == entityId) it.copy(characterRootMotion = next) else it })
        }
        setStatus("Root Motion ${if (next) "enabled" else "disabled"} for ${cur.name}")
    }

    fun updateCharacterCustomization(
        entityId: Int,
        bodyType: String? = null,
        clothingRef: String? = null,
        hairRef: String? = null,
        headRef: String? = null,
        bodyRef: String? = null,
    ) {
        _uiState.update { st ->
            st.copy(
                entities = st.entities.map { ent ->
                    if (ent.id == entityId) ent.copy(
                        characterBodyType = bodyType ?: ent.characterBodyType,
                        characterClothingRef = clothingRef ?: ent.characterClothingRef,
                        characterHairRef = hairRef ?: ent.characterHairRef,
                        characterHeadRef = headRef ?: ent.characterHeadRef,
                        characterBodyRef = bodyRef ?: ent.characterBodyRef,
                    ) else ent
                }
            )
        }
    }

    fun toggleCharacterPreviewMode() {
        _uiState.update { it.copy(characterPreviewMode = !it.characterPreviewMode) }
    }

    fun loadAssetThumbnailBitmap(path: String): android.graphics.Bitmap? =
        repo?.loadAssetThumbnail(path)

    fun assignSkeletonToEntity(entityId: Int, skeletonId: String) {
        val skel = _uiState.value.skeletonAssets.firstOrNull { it.id == skeletonId } ?: return
        _uiState.update { st ->
            st.copy(
                entities = st.entities.map {
                    if (it.id == entityId) it.copy(characterSkeletonRef = skel.id) else it
                },
                selectedSkeletonAssetId = skel.id,
                isDirty = true,
            )
        }
        if (AstaNativeBridge.isLoaded() && skel.nativeId == 0) {
            glView?.runOnGlThread(syncAfter = true) {
                val nativeId = AstaNativeBridge.nativeRegisterSkeletonFromPayload(skel.name, skel.toNativePayload())
                if (nativeId > 0) {
                    _uiState.update { st ->
                        st.copy(
                            skeletonAssets = st.skeletonAssets.map { if (it.id == skel.id) it.copy(nativeId = nativeId) else it },
                        )
                    }
                }
            }
        }
        setStatus("Assigned skeleton '${skel.name}' (${skel.bones.size} bones)")
    }

    fun createNewSkeletonAsset(name: String): SkeletonAssetDef {
        val clean = name.trim().ifBlank { "Skel_Custom_${_uiState.value.skeletonAssets.size + 1}" }
        val base = SkeletonAssetDef.defaultHumanoid12().copy(
            id = clean.replace(Regex("[^A-Za-z0-9_\\-]"), "_"),
            name = clean,
            sourceFormat = "Custom",
            nativeId = 0,
        )
        _uiState.update { st ->
            st.copy(
                skeletonAssets = st.skeletonAssets.filterNot { it.id == base.id } + base,
                selectedSkeletonAssetId = base.id,
            )
        }
        repo?.let { r ->
            viewModelScope.launch(Dispatchers.IO) {
                r.saveSkeletonAsset(base)
                r.refreshAssetIndex()
            }
        }
        setStatus("Created skeleton asset '${base.name}.askel'")
        return base
    }

    fun toggleCharacterMeshPart(entityId: Int, partName: String) {
        _uiState.update { st ->
            st.copy(
                entities = st.entities.map { e ->
                    if (e.id != entityId) e
                    else {
                        val nextHidden = if (partName in e.characterHiddenParts) e.characterHiddenParts - partName
                        else e.characterHiddenParts + partName
                        e.copy(characterHiddenParts = nextHidden)
                    }
                },
                isDirty = true,
            )
        }
    }

    fun selectSkeletonBone(entityId: Int, boneIndex: Int) {
        _uiState.update { it.copy(selectedBoneIndex = boneIndex) }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetEntitySelectedBone(entityId, boneIndex)
            }
        }
    }

    fun setBoneTransformOverride(
        entityId: Int,
        boneIndex: Int,
        posOffset: Vec3Data,
        rotOffsetDeg: Vec3Data,
        scaleMul: Vec3Data,
    ) {
        val ov = BoneTransformOverrideUi(
            boneIndex = boneIndex,
            posOffset = posOffset,
            rotOffsetDeg = rotOffsetDeg,
            scaleMul = Vec3Data(
                scaleMul.x.coerceIn(0.1f, 4f),
                scaleMul.y.coerceIn(0.1f, 4f),
                scaleMul.z.coerceIn(0.1f, 4f),
            ),
        )
        _uiState.update { st ->
            val entityMap = st.boneOverridesByEntity[entityId].orEmpty().toMutableMap()
            entityMap[boneIndex] = ov
            st.copy(
                selectedBoneIndex = boneIndex,
                boneOverridesByEntity = st.boneOverridesByEntity + (entityId to entityMap),
            )
        }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetEntityBoneOverride(
                    entityId, boneIndex,
                    ov.posOffset.x, ov.posOffset.y, ov.posOffset.z,
                    ov.rotOffsetDeg.x, ov.rotOffsetDeg.y, ov.rotOffsetDeg.z,
                    ov.scaleMul.x, ov.scaleMul.y, ov.scaleMul.z,
                )
            }
        }
    }

    fun resetBoneOverride(entityId: Int, boneIndex: Int) {
        _uiState.update { st ->
            val entityMap = st.boneOverridesByEntity[entityId].orEmpty() - boneIndex
            st.copy(boneOverridesByEntity = st.boneOverridesByEntity + (entityId to entityMap))
        }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetEntityBoneOverride(entityId, boneIndex, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f)
            }
        }
    }

    fun resetSkeletonPose(entityId: Int) {
        _uiState.update { st ->
            st.copy(boneOverridesByEntity = st.boneOverridesByEntity - entityId)
        }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeResetEntityBoneOverrides(entityId)
            }
        }
        setStatus("Skeleton pose reset to rest pose (source asset unchanged)")
    }

    // ---------- Animation Blueprint (State Machine) ----------
    fun selectAnimBlueprint(bpId: String) {
        _uiState.update { it.copy(selectedAnimBlueprintId = bpId) }
    }

    fun createAnimBlueprint(name: String): AnimBlueprintDef {
        val clean = name.trim().ifBlank { "ABP_Character_${_uiState.value.animBlueprints.size + 1}" }
        val bp = AnimBlueprintDef.defaultHumanoid().copy(
            id = clean.replace(Regex("[^A-Za-z0-9_\\-]"), "_"),
            name = clean,
        )
        _uiState.update { st ->
            st.copy(animBlueprints = st.animBlueprints + bp, selectedAnimBlueprintId = bp.id)
        }
        repo?.let { r ->
            viewModelScope.launch(Dispatchers.IO) {
                r.saveAnimBlueprint(bp)
                r.refreshAssetIndex()
            }
        }
        setStatus("Created Animation Blueprint '${bp.name}'")
        return bp
    }

    fun updateAnimBlueprint(bp: AnimBlueprintDef, saveDisk: Boolean = true) {
        _uiState.update { st ->
            st.copy(animBlueprints = st.animBlueprints.map { if (it.id == bp.id) bp else it })
        }
        if (saveDisk) {
            repo?.let { r ->
                viewModelScope.launch(Dispatchers.IO) { r.saveAnimBlueprint(bp) }
            }
        }
        // Push live rules to any scene character referencing this Animation Blueprint
        val walkT = bp.resolvedRuntimeWalkThreshold()
        val runT = bp.resolvedRuntimeRunThreshold()
        val defState = bp.defaultStateNativeIndex()
        _uiState.value.entities.filter { it.characterAnimBlueprintRef == bp.id }.forEach { ent ->
            if (AstaNativeBridge.isLoaded()) {
                glView?.runOnGlThread {
                    AstaNativeBridge.nativeSetEntityAnimStateMachineConfig(
                        ent.id, walkT, runT, bp.transitionDurationSec, bp.allowJump, bp.allowCrouch, defState
                    )
                }
            }
        }
    }

    fun assignAnimBlueprintToEntity(entityId: Int, bpId: String) {
        val bp = _uiState.value.animBlueprints.firstOrNull { it.id == bpId } ?: return
        _uiState.update { st ->
            st.copy(
                entities = st.entities.map {
                    if (it.id == entityId) it.copy(characterAnimBlueprintRef = bp.id, animUseStateMachine = true) else it
                },
                selectedAnimBlueprintId = bp.id,
                isDirty = true,
            )
        }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetEntityAnimStateMachineConfig(
                    entityId,
                    bp.resolvedRuntimeWalkThreshold(),
                    bp.resolvedRuntimeRunThreshold(),
                    bp.transitionDurationSec,
                    bp.allowJump,
                    bp.allowCrouch,
                    bp.defaultStateNativeIndex(),
                )
            }
        }
        setStatus("Assigned Animation Blueprint '${bp.name}'")
    }

    fun addAnimState(bpId: String, stateName: String, clipName: String = "") {
        val bp = _uiState.value.animBlueprints.firstOrNull { it.id == bpId } ?: return
        val newId = "state_${stateName.lowercase().replace(Regex("[^a-z0-9]"), "_")}_${bp.states.size}"
        val node = AnimStateNodeDef(
            id = newId,
            name = stateName.ifBlank { "State_${bp.states.size}" },
            clipName = clipName,
            posX = (0.20f + (bp.states.size % 4) * 0.18f).coerceIn(0.08f, 0.85f),
            posY = (0.25f + (bp.states.size / 4) * 0.25f).coerceIn(0.10f, 0.80f),
        )
        updateAnimBlueprint(bp.copy(states = bp.states + node))
    }

    fun deleteAnimState(bpId: String, stateId: String) {
        val bp = _uiState.value.animBlueprints.firstOrNull { it.id == bpId } ?: return
        if (bp.states.size <= 1) return
        val remaining = bp.states.filterNot { it.id == stateId }
        val newDefault = if (bp.defaultStateId == stateId) remaining.first().id else bp.defaultStateId
        val updatedTransitions = bp.transitions.filter { it.fromStateId != stateId && it.toStateId != stateId }
        updateAnimBlueprint(bp.copy(defaultStateId = newDefault, states = remaining, transitions = updatedTransitions))
    }

    fun connectAnimStates(
        bpId: String, fromStateId: String, toStateId: String,
        param: AnimCondParam, op: AnimCondOp, threshold: Float, blendSec: Float = 0.20f,
    ) {
        val bp = _uiState.value.animBlueprints.firstOrNull { it.id == bpId } ?: return
        if (fromStateId == toStateId) return
        val tr = AnimTransitionDef(
            id = "tr_${System.currentTimeMillis()}_${bp.transitions.size}",
            fromStateId = fromStateId,
            toStateId = toStateId,
            param = param,
            op = op,
            threshold = threshold,
            blendDurationSec = blendSec.coerceIn(0.05f, 2f),
        )
        updateAnimBlueprint(bp.copy(transitions = bp.transitions + tr))
    }

    fun setDefaultAnimState(bpId: String, stateId: String) {
        val bp = _uiState.value.animBlueprints.firstOrNull { it.id == bpId } ?: return
        updateAnimBlueprint(
            bp.copy(
                defaultStateId = stateId,
                states = bp.states.map { it.copy(isDefault = it.id == stateId) },
            )
        )
    }

    // ---------- Animation Retargeting ----------
    fun analyzeRetargetCompatibility(
        srcSkeletonId: String,
        dstSkeletonId: String,
        overrides: Map<String, String> = emptyMap(),
    ): RetargetValidationReport {
        val src = _uiState.value.skeletonAssets.firstOrNull { it.id == srcSkeletonId } ?: SkeletonAssetDef.defaultHumanoid12()
        val dst = _uiState.value.skeletonAssets.firstOrNull { it.id == dstSkeletonId } ?: SkeletonAssetDef.defaultHumanoid12()
        return SkeletonRetargetValidator.analyze(src, dst, overrides)
    }

    fun executeRetargetAnimation(
        srcSkeletonId: String,
        dstSkeletonId: String,
        clipId: Int,
        clipName: String,
        newClipName: String,
        customMappings: Map<String, String> = emptyMap(),
    ): String {
        val src = _uiState.value.skeletonAssets.firstOrNull { it.id == srcSkeletonId }
        val dst = _uiState.value.skeletonAssets.firstOrNull { it.id == dstSkeletonId }
        if (src == null || dst == null) return "ERROR: Select both source and target skeletons."
        val report = SkeletonRetargetValidator.analyze(src, dst, customMappings)
        if (!report.isCompatible) {
            val msg = "Incompatible skeletons (${report.compatibilityPercent}% match). Missing target bones: ${report.missingTargetBones.joinToString(", ")}"
            _uiState.update { it.copy(studioLastError = msg) }
            return msg
        }
        val cfg = RetargetConfigDef(
            id = "RT_${src.id}_to_${dst.id}",
            name = newClipName.ifBlank { "${clipName}_Retargeted" },
            sourceSkeletonName = src.name,
            targetSkeletonName = dst.name,
            clipName = clipName,
            mappings = report.mappings,
        )
        _uiState.update { st ->
            st.copy(
                retargetConfigs = st.retargetConfigs.filterNot { it.id == cfg.id } + cfg,
                studioLastError = "",
            )
        }
        repo?.let { r ->
            viewModelScope.launch(Dispatchers.IO) {
                r.saveRetargetConfig(cfg)
                r.refreshAssetIndex()
            }
        }
        if (AstaNativeBridge.isLoaded() && src.nativeId > 0 && dst.nativeId > 0) {
            var res = ""
            glView?.runOnGlThread(syncAfter = true) {
                res = AstaNativeBridge.nativeRetargetAnimationClip(
                    src.nativeId, dst.nativeId, clipId, cfg.name, report.toNativeMapPayload()
                )
            }
            return res.ifBlank { "Saved retargeting config '${cfg.id}' (${report.compatibilityPercent}% compatible)" }
        }
        return "Saved retargeting config '${cfg.id}' (${report.mappings.size} bones mapped, ${report.compatibilityPercent}%)"
    }

    fun openDialog(type: EditorDialogType) = _uiState.update { it.copy(activeDialog = type) }
    fun closeDialog() = _uiState.update { it.copy(activeDialog = EditorDialogType.NONE) }

    // ======================== ASTA ENGINE 1.0 World, Tools, Audio, Settings & Build ========================

    fun openWorldStudio(mode: WorldStudioMode) {
        _uiState.update { it.copy(worldStudioMode = mode, characterStudioMode = CharacterStudioMode.NONE) }
        if (mode == WorldStudioMode.PROJECT_SETTINGS) {
            repo?.loadProjectSettingsJson()?.let { raw ->
                val loaded = Asta10Serializers.projectSettingsFromJson(raw)
                _uiState.update { it.copy(projectSettings = loaded, audioMasterVolume = loaded.masterVolume) }
            }
        }
    }

    fun closeWorldStudio() {
        _uiState.update { it.copy(worldStudioMode = WorldStudioMode.NONE) }
    }

    fun frameAllEntities() {
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread { AstaNativeBridge.nativeFrameAllEntities() }
        }
        setStatus("Framed all actors in viewport")
    }

    fun setCameraSpeedMultiplier(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _uiState.update { it.copy(cameraSpeedMultiplier = clamped) }
        setStatus("Camera speed: %.2fx".format(clamped))
    }

    // ---------- Landscape Editor ----------
    fun setLandscapeEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                terrainEnabled = enabled,
                landscapeState = it.landscapeState.copy(enabled = enabled),
                isDirty = true,
            )
        }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread { AstaNativeBridge.nativeSetTerrainEnabled(enabled) }
        }
        setStatus("Landscape ${if (enabled) "enabled" else "disabled"}")
    }

    fun updateLandscapeState(transform: (LandscapeStateUi) -> LandscapeStateUi) {
        _uiState.update { it.copy(landscapeState = transform(it.landscapeState)) }
    }

    fun applyTerrainBrush(worldX: Float? = null, worldZ: Float? = null, pushUndo: Boolean = true) {
        val ls = _uiState.value.landscapeState
        val tx = worldX ?: ls.lastCursorX
        val tz = worldZ ?: ls.lastCursorZ
        if (!ls.enabled) setLandscapeEnabled(true)
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeApplyTerrainBrush(
                    ls.brushMode.nativeValue, tx, tz,
                    ls.brushRadius, ls.brushStrength, ls.targetFlattenHeight,
                    ls.paintLayer.nativeValue, pushUndo,
                )
            }
        }
        _uiState.update {
            it.copy(
                landscapeState = it.landscapeState.copy(
                    enabled = true,
                    lastCursorX = tx,
                    lastCursorZ = tz,
                    canUndo = true,
                ),
                isDirty = true,
            )
        }
        setStatus("Landscape ${ls.brushMode.label} @ (%.1f, %.1f)".format(tx, tz))
    }

    fun terrainUndo() {
        var ok = false
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) { ok = AstaNativeBridge.nativeTerrainUndo() }
        }
        _uiState.update {
            it.copy(landscapeState = it.landscapeState.copy(canUndo = ok, canRedo = it.landscapeState.canRedo || ok))
        }
        setStatus(if (ok) "Landscape Undo" else "Nothing to undo on Landscape")
    }

    fun terrainRedo() {
        var ok = false
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) { ok = AstaNativeBridge.nativeTerrainRedo() }
        }
        _uiState.update {
            it.copy(landscapeState = it.landscapeState.copy(canRedo = ok, canUndo = it.landscapeState.canUndo || ok))
        }
        setStatus(if (ok) "Landscape Redo" else "Nothing to redo on Landscape")
    }

    fun flattenTerrain(height: Float = 0f) {
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread { AstaNativeBridge.nativeFlattenTerrain(height) }
        }
        _uiState.update { it.copy(landscapeState = it.landscapeState.copy(canUndo = true), isDirty = true) }
        setStatus("Landscape flattened to y=%.2f".format(height))
    }

    fun resetTerrainProcedural() {
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread { AstaNativeBridge.nativeResetTerrainProcedural() }
        }
        _uiState.update { it.copy(landscapeState = it.landscapeState.copy(canUndo = true), isDirty = true) }
        setStatus("Landscape reset to procedural terrain")
    }

    fun saveLandscapeAsset(name: String = _uiState.value.currentSceneName) {
        var csv = ""
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) { csv = AstaNativeBridge.nativeExportTerrainCsv() }
        }
        if (csv.isBlank()) {
            setStatus("Landscape CSV export empty")
            return
        }
        val ok = repo?.saveWorldAssetCsv("Landscape", "${name}_heightmap", csv) == true
        setStatus(if (ok) "Saved Landscape heightmap CSV" else "Failed to save Landscape CSV")
    }

    // ---------- Foliage Editor ----------
    fun updateFoliageState(transform: (FoliageStateUi) -> FoliageStateUi) {
        _uiState.update { it.copy(foliageState = transform(it.foliageState)) }
    }

    fun paintFoliageBrush(worldX: Float? = null, worldZ: Float? = null) {
        val fs = _uiState.value.foliageState
        val tx = worldX ?: fs.lastCursorX
        val tz = worldZ ?: fs.lastCursorZ
        var count = fs.instanceCount
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) {
                count = if (fs.eraseMode) {
                    AstaNativeBridge.nativeEraseFoliageBrush(tx, tz, fs.brushRadius)
                } else {
                    AstaNativeBridge.nativePaintFoliageBrush(
                        fs.selectedType.nativeValue, tx, tz, fs.brushRadius,
                        fs.density, fs.minScale, fs.maxScale, fs.randomRotation,
                    )
                }
            }
        }
        _uiState.update {
            it.copy(
                foliageState = it.foliageState.copy(lastCursorX = tx, lastCursorZ = tz, instanceCount = count),
                isDirty = true,
            )
        }
        setStatus(if (fs.eraseMode) "Erased foliage ($count total)" else "Painted ${fs.selectedType.label} ($count total)")
    }

    fun clearAllFoliage() {
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread { AstaNativeBridge.nativeClearFoliage() }
        }
        _uiState.update { it.copy(foliageState = it.foliageState.copy(instanceCount = 0), isDirty = true) }
        setStatus("Cleared all foliage instances")
    }

    fun saveFoliageAsset(name: String = _uiState.value.currentSceneName) {
        var csv = ""
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread(syncAfter = true) { csv = AstaNativeBridge.nativeExportFoliageCsv() }
        }
        val ok = repo?.saveWorldAssetCsv("Foliage", "${name}_foliage", csv) == true
        setStatus(if (ok) "Saved Foliage CSV" else "Failed to save Foliage CSV")
    }

    // ---------- Water System ----------
    fun updateWaterSettings(transform: (WaterStateUi) -> WaterStateUi) {
        val next = transform(_uiState.value.waterState).clamped()
        _uiState.update { it.copy(waterState = next, isDirty = true) }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetWaterSettings(
                    next.enabled, next.levelY, next.extent,
                    next.shallowColor.x, next.shallowColor.y, next.shallowColor.z,
                    next.deepColor.x, next.deepColor.y, next.deepColor.z,
                    next.opacity, next.waveHeight, next.waveSpeed, next.reflectionStrength, next.collisionEnabled,
                )
            }
        }
    }

    // ---------- Advanced Lighting & Environment (Time of Day + Exposure EV) ----------
    fun setTimeOfDay(hours: Float, preset: EnvironmentPresetUi = _uiState.value.envLighting.preset) {
        val h = ((hours % 24f) + 24f) % 24f
        val solar = EnvironmentLightingUi.computeSolarState(h, overcast = preset == EnvironmentPresetUi.OVERCAST)
        val env = _uiState.value.environment
        val updatedEnv = env.copy(
            sky = env.sky.copy(zenithColor = solar.zenithColor, horizonColor = solar.horizonColor),
            fog = env.fog.copy(fogColor = solar.fogColor),
        )
        _uiState.update {
            it.copy(
                environment = updatedEnv,
                envLighting = it.envLighting.copy(
                    timeOfDayHours = h,
                    preset = preset,
                    moonVisible = solar.isMoonLit,
                ),
                isDirty = true,
            )
        }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetAtmosphereSettings(
                    updatedEnv.sky.zenithColor.x, updatedEnv.sky.zenithColor.y, updatedEnv.sky.zenithColor.z,
                    updatedEnv.sky.horizonColor.x, updatedEnv.sky.horizonColor.y, updatedEnv.sky.horizonColor.z,
                    updatedEnv.sky.rayleighScatter, updatedEnv.sky.mieScatter,
                    updatedEnv.sky.sunDiscSize, updatedEnv.sky.sunGlowIntensity,
                )
                AstaNativeBridge.nativeSetFogSettings(
                    updatedEnv.fog.fogColor.x, updatedEnv.fog.fogColor.y, updatedEnv.fog.fogColor.z,
                    updatedEnv.fog.density, updatedEnv.fog.startDistance, updatedEnv.fog.horizonFalloff,
                )
                _uiState.value.entities.firstOrNull { it.type == EntityType.DIRECTIONAL_LIGHT }?.let { sun ->
                    AstaNativeBridge.nativeSetEntityTransform(
                        sun.id,
                        sun.position.x, sun.position.y, sun.position.z,
                        solar.sunElevationDeg, solar.sunAzimuthDeg, 0f,
                        sun.scale.x, sun.scale.y, sun.scale.z,
                    )
                    AstaNativeBridge.nativeSetEntityLight(
                        sun.id,
                        solar.sunColor.x, solar.sunColor.y, solar.sunColor.z,
                        solar.sunIntensity, sun.lightRange, sun.lightInnerCone, sun.lightOuterCone, sun.lightCastShadows,
                    )
                }
            }
        }
        setStatus("Time of Day: ${EnvironmentLightingUi.formatTimeOfDay(h)} (${preset.label})")
    }

    fun applyEnvironmentPreset(preset: EnvironmentPresetUi) {
        setTimeOfDay(preset.timeOfDayHours, preset)
    }

    fun setExposureEV(ev: Float) {
        val clamped = ev.coerceIn(-3f, 3f)
        _uiState.update { it.copy(envLighting = it.envLighting.copy(exposureEV = clamped), isDirty = true) }
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread { AstaNativeBridge.nativeSetExposureEV(clamped) }
        }
    }

    // ---------- World Editor & World Partition ----------
    fun updateWorldPartition(transform: (WorldPartitionConfigUi) -> WorldPartitionConfigUi) {
        _uiState.update { it.copy(worldPartition = transform(it.worldPartition), isDirty = true) }
    }

    fun createNewWorld(worldName: String) {
        val clean = worldName.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "World_${_uiState.value.worldPartition.availableWorlds.size + 1}" }
        _uiState.update { st ->
            st.copy(
                worldPartition = st.worldPartition.copy(
                    activeWorldName = clean,
                    availableWorlds = (st.worldPartition.availableWorlds + clean).distinct(),
                ),
                currentSceneName = clean,
                isDirty = true,
            )
        }
        saveScene(clean)
    }

    fun switchWorld(worldName: String) {
        _uiState.update { it.copy(worldPartition = it.worldPartition.copy(activeWorldName = worldName)) }
        openScene(worldName)
    }

    // ---------- Project Settings ----------
    fun updateProjectSettings(transform: (ProjectSettingsUi) -> ProjectSettingsUi) {
        val next = transform(_uiState.value.projectSettings)
        _uiState.update {
            it.copy(
                projectSettings = next,
                audioMasterVolume = next.masterVolume,
                shadowQuality = next.shadowQuality,
                frustumCullingEnabled = next.frustumCulling,
                batchingEnabled = next.instancedBatching,
            )
        }
        audioEngine.setMasterVolume(next.masterVolume)
        if (AstaNativeBridge.isLoaded()) {
            glView?.runOnGlThread {
                AstaNativeBridge.nativeSetShadowQuality(next.shadowQuality.resolution)
                AstaNativeBridge.nativeSetFrustumCullingEnabled(next.frustumCulling)
                AstaNativeBridge.nativeSetBatchingEnabled(next.instancedBatching)
                AstaNativeBridge.nativeSetExposureEV(next.defaultExposureEV)
            }
        }
        repo?.saveProjectSettingsJson(Asta10Serializers.projectSettingsToJson(next))
    }

    // ---------- Build & Export System (honest validation vs standalone APK) ----------
    fun runBuildProjectValidation() {
        val s = _uiState.value
        val report = BuildManager.validateProject(
            sceneName = s.currentSceneName,
            entities = s.entities,
            materials = s.materials,
            skeletons = s.skeletonAssets,
            animBlueprints = s.animBlueprints,
            blueprints = s.blueprintAssets,
            gles3Supported = s.gles3Supported,
            waterEnabled = s.waterState.enabled,
            foliageCount = s.foliageState.instanceCount,
        )
        _uiState.update { it.copy(lastBuildReport = report, statusMessage = report.summary) }
        report.logs.forEach { entry ->
            val lvl = when (entry.severity) {
                com.example.engine.BuildLogSeverity.ERROR -> "ERR"
                com.example.engine.BuildLogSeverity.WARNING -> "WARN"
                com.example.engine.BuildLogSeverity.INFO -> "INFO"
            }
            appendLog(lvl, "Build:${entry.stage}", entry.message)
        }
    }

    fun requestStandaloneGameExport() {
        val report = BuildManager.buildStandaloneApkStatusReport()
        _uiState.update { it.copy(lastBuildReport = report, statusMessage = report.summary) }
        appendLog("WARN", "Export", report.summary)
    }

    // ---------- Audio Engine ----------
    fun setAudioMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1.5f)
        audioEngine.setMasterVolume(clamped)
        _uiState.update {
            it.copy(
                audioMasterVolume = clamped,
                projectSettings = it.projectSettings.copy(masterVolume = clamped),
            )
        }
    }

    fun playAudioClip(sourceId: String, clipPath: String, volume: Float = 1f, pitch: Float = 1f, loop: Boolean = false, spatial3D: Boolean = false) {
        val res = audioEngine.play(
            sourceId = sourceId,
            clipPath = clipPath,
            volume = volume,
            pitch = pitch,
            loop = loop,
            spatial3D = spatial3D,
        )
        _uiState.update { it.copy(activeAudioSourceIds = audioEngine.activeSourceIds()) }
        res.onSuccess {
            appendLog("INFO", "Audio", "Playing '$clipPath' (vol=%.2f, pitch=%.2f)".format(volume, pitch))
            setStatus("Playing audio: ${clipPath.substringAfterLast('/')}")
        }.onFailure { err ->
            appendLog("WARN", "Audio", err.message ?: "Playback unavailable")
            setStatus("Audio: ${err.message ?: "File unavailable"}")
        }
    }

    fun stopAudioClip(sourceId: String) {
        audioEngine.stop(sourceId)
        _uiState.update { it.copy(activeAudioSourceIds = audioEngine.activeSourceIds()) }
    }

    fun stopAllAudio() {
        audioEngine.stopAll()
        _uiState.update { it.copy(activeAudioSourceIds = emptySet()) }
        setStatus("Stopped all audio sources")
    }

    // ---------- Gameplay Blueprint Compiler ----------
    fun compileSelectedBlueprint(): com.example.engine.BlueprintCompileResult {
        val s = _uiState.value
        val bp = s.blueprintAssets.firstOrNull { it.id == s.selectedBlueprintId } ?: s.blueprintAssets.firstOrNull()
        if (bp == null) {
            val empty = com.example.engine.BlueprintCompileResult(false, listOf("No blueprint selected."), emptyList())
            _uiState.update { it.copy(lastBlueprintCompileResult = empty) }
            return empty
        }
        val res = BlueprintCompiler.compile(bp)
        _uiState.update { it.copy(lastBlueprintCompileResult = res) }
        val status = if (res.success) {
            "Blueprint '${bp.name}' compiled OK (${res.warnings.size} warning(s))"
        } else {
            "Blueprint '${bp.name}' failed: ${res.errors.first()}"
        }
        appendLog(if (res.success) "INFO" else "ERR", "BlueprintCompiler", status)
        setStatus(status)
        return res
    }

    override fun onCleared() {
        super.onCleared()
        stressJob?.cancel()
        audioEngine.stopAll()
    }
}
