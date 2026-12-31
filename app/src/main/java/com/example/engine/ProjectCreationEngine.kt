package com.example.engine

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Real project creation, validation, metadata serialization, duplication, rename, import, and rollback engine
 * for ASTA ENGINE 0.11 Professional Project Browser.
 *
 * All generated projects use SceneSerializer v10 (backward-compatible with v1–v9 scenes),
 * initialize AssetDatabase (`Saved/AssetRegistry.json`), and write versioned `Project.astaproj`.
 */
object ProjectCreationEngine {

    private val INVALID_NAME_REGEX = Regex("[/\\\\:*?\"<>|\\x00-\\x1F]")
    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    fun defaultProjectsRoot(filesDir: File?): File {
        val base = filesDir ?: File(System.getProperty("java.io.tmpdir") ?: ".", "asta_files")
        return File(base, "ASTAProjects")
    }

    fun normalizeFolderName(rawName: String): String =
        rawName.trim().replace(Regex("\\s+"), "_")

    fun validateProject(
        name: String,
        parentLocation: String,
        existingProjects: List<ProjectItem>,
        template: ProjectTemplateDef,
    ): ProjectValidationResult {
        val trimmedName = name.trim()
        val trimmedLoc = parentLocation.trim()

        val templateError = if (!template.isAvailable) {
            template.unavailableReason ?: "Selected template is not available in ASTA $ASTA_CURRENT_ENGINE_VERSION."
        } else null

        val nameError = when {
            trimmedName.isEmpty() -> "Project name cannot be empty."
            trimmedName.length < 2 -> "Project name must be at least 2 characters."
            trimmedName.length > 48 -> "Project name must be 48 characters or fewer."
            trimmedName.contains("..") -> "Project name cannot contain '..'."
            trimmedName.startsWith(".") || trimmedName.endsWith(".") ->
                "Project name cannot start or end with a period."
            INVALID_NAME_REGEX.containsMatchIn(trimmedName) ->
                "Invalid characters detected. Avoid / \\ : * ? \" < > |."
            trimmedName.uppercase() in RESERVED_NAMES ->
                "'$trimmedName' is a reserved system name."
            else -> null
        }

        val locationError = when {
            trimmedLoc.isEmpty() -> "Please select a valid project location folder."
            trimmedLoc.contains('\u0000') -> "Project location contains invalid characters."
            else -> null
        }

        val folderName = if (nameError == null) normalizeFolderName(trimmedName) else ""
        val resolvedDir = if (folderName.isNotEmpty() && locationError == null) {
            File(trimmedLoc, folderName)
        } else null

        val duplicateOnDisk = resolvedDir?.exists() == true
        val duplicateInLibrary = nameError == null && existingProjects.any { p ->
            p.name.equals(trimmedName, ignoreCase = true) &&
                sameParentDir(p.path, trimmedLoc)
        }
        val duplicateError = when {
            duplicateOnDisk -> "A folder named '$folderName' already exists at this location."
            duplicateInLibrary -> "A project named '$trimmedName' already exists in this location."
            else -> null
        }

        val isValid = templateError == null &&
            nameError == null &&
            locationError == null &&
            duplicateError == null

        return ProjectValidationResult(
            isValid = isValid,
            nameError = nameError,
            locationError = locationError,
            duplicateError = duplicateError,
            templateError = templateError,
            normalizedFolderName = folderName,
            resolvedProjectPath = resolvedDir?.path ?: "",
        )
    }

    private fun sameParentDir(projectPath: String, parentLocation: String): Boolean {
        if (projectPath.isBlank() || parentLocation.isBlank()) return false
        val normProj = File(projectPath).let { f ->
            if (f.name.equals(ASTA_PROJECT_FILE_NAME, ignoreCase = true) || f.extension.equals("asta", ignoreCase = true)) {
                f.parentFile?.parentFile?.path ?: f.parent ?: ""
            } else {
                f.parent ?: ""
            }
        }
        val a = normProj.trimEnd('/', '\\').replace('\\', '/')
        val b = parentLocation.trimEnd('/', '\\').replace('\\', '/')
        return a.equals(b, ignoreCase = true) ||
            File(projectPath).parentFile?.path?.replace('\\', '/')?.equals(b, ignoreCase = true) == true
    }

    /**
     * Generates a genuine scene snapshot wired to real ASTA ENGINE entities, components, and systems.
     */
    fun buildTemplateScene(
        template: ProjectTemplateDef,
        projectName: String,
        options: ProjectOptionsConfig,
    ): TemplateSceneSnapshot {
        val mapName = template.defaultMapName.ifBlank { "MainLevel" }
        val baseMaterials = listOf(
            MaterialUi(id = 1, name = "M_AstaSlate", baseColor = Vec3Data(0.28f, 0.31f, 0.36f), metallic = 0.25f, roughness = 0.55f),
            MaterialUi(id = 2, name = "M_GoldAlloy", baseColor = Vec3Data(0.95f, 0.72f, 0.04f), metallic = 0.85f, roughness = 0.24f),
            MaterialUi(id = 3, name = "M_FloorGrid", baseColor = Vec3Data(0.46f, 0.48f, 0.52f), metallic = 0.05f, roughness = 0.72f, useCheckerPattern = true, uvTiling = 12f),
            MaterialUi(id = 4, name = "M_GreyboxBlock", baseColor = Vec3Data(0.62f, 0.64f, 0.68f), metallic = 0.08f, roughness = 0.64f),
            MaterialUi(id = 5, name = "M_AsphaltTrack", baseColor = Vec3Data(0.16f, 0.17f, 0.19f), metallic = 0.05f, roughness = 0.88f, uvTiling = 16f),
        )

        val entities = mutableListOf<SceneEntityUi>()
        var nextId = 1
        fun allocId() = nextId++

        // Lighting & Environment Hierarchy
        val lightingGroupId = if (options.defaultLighting || options.defaultEnvironment) allocId() else 0
        if (lightingGroupId > 0) {
            entities += SceneEntityUi(id = lightingGroupId, parentId = 0, name = "Lighting", type = EntityType.GROUP)
        }
        if (options.defaultLighting) {
            entities += SceneEntityUi(
                id = allocId(),
                parentId = lightingGroupId,
                name = "DirectionalLight",
                type = EntityType.DIRECTIONAL_LIGHT,
                position = Vec3Data(0f, 5.5f, -4.5f),
                rotation = Vec3Data(-32f, 152f, 0f),
                lightColor = Vec3Data(1.0f, 0.96f, 0.90f),
                lightIntensity = if (template.id == ProjectTemplateId.CINEMATIC) 5.2f else 4.2f,
                lightCastShadows = true,
            )
            entities += SceneEntityUi(
                id = allocId(),
                parentId = lightingGroupId,
                name = "SkyLight",
                type = EntityType.SKY_LIGHT,
                position = Vec3Data(0f, 6.0f, -2.0f),
                lightColor = Vec3Data(0.58f, 0.72f, 0.90f),
                lightIntensity = if (template.id == ProjectTemplateId.CINEMATIC) 0.45f else 0.70f,
            )
        }
        if (options.defaultEnvironment) {
            entities += SceneEntityUi(
                id = allocId(),
                parentId = lightingGroupId,
                name = "SkyAtmosphere",
                type = EntityType.SKY_ATMOSPHERE,
                position = Vec3Data(0f, 4.0f, -2.0f),
            )
            entities += SceneEntityUi(
                id = allocId(),
                parentId = lightingGroupId,
                name = "ExponentialHeightFog",
                type = EntityType.EXPONENTIAL_HEIGHT_FOG,
                position = Vec3Data(0f, 3.0f, -2.5f),
            )
            entities += SceneEntityUi(
                id = allocId(),
                parentId = lightingGroupId,
                name = "VolumetricCloud",
                type = EntityType.VOLUMETRIC_CLOUD,
                position = Vec3Data(0f, 7.5f, -3.5f),
            )
        }

        // Ground Plane
        val floorScale = when (template.id) {
            ProjectTemplateId.OPEN_WORLD -> 320f
            ProjectTemplateId.VEHICLE -> 220f
            ProjectTemplateId.EMPTY_PROJECT -> 60f
            else -> 140f
        }
        val floorMat = if (template.id == ProjectTemplateId.VEHICLE) 5 else 3
        entities += SceneEntityUi(
            id = allocId(),
            parentId = 0,
            name = "Floor",
            type = EntityType.PLANE,
            materialId = floorMat,
            castShadows = false,
            receiveShadows = true,
            position = Vec3Data(0f, 0f, 0f),
            scale = Vec3Data(floorScale, 1f, floorScale),
            physicsEnabled = true,
            isStatic = true,
            mobility = ActorMobility.STATIC,
        )

        var cameraPreset = CameraViewPreset.PERSPECTIVE
        var waterState = WaterStateUi()
        var worldPartition = WorldPartitionConfigUi()
        var landscapeEnabled = false
        var vehicleCamMode = VehicleCameraModeUi.THIRD_PERSON
        var envState = EnvironmentStateUi()

        when (template.id) {
            ProjectTemplateId.BLANK -> {
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 0.90f, 0f),
                )
                if (options.defaultCharacter) {
                    entities += makeCharacterEntity(allocId(), "PlayableCharacter", CharacterCameraModeUi.THIRD_PERSON, Vec3Data(0f, 0.89f, 2f))
                }
            }

            ProjectTemplateId.THIRD_PERSON -> {
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 0.90f, 0f),
                )
                entities += makeCharacterEntity(
                    id = allocId(),
                    name = "${projectName}_Hero",
                    mode = CharacterCameraModeUi.THIRD_PERSON,
                    pos = Vec3Data(0f, 0.89f, 0f),
                )
                val geoGroup = allocId()
                entities += SceneEntityUi(id = geoGroup, parentId = 0, name = "ArenaGeometry", type = EntityType.GROUP)
                entities += greyboxBlock(allocId(), geoGroup, "CoverBlock_North", Vec3Data(0f, 0.75f, -7f), Vec3Data(4.5f, 1.5f, 1.2f))
                entities += greyboxBlock(allocId(), geoGroup, "Platform_East", Vec3Data(6.5f, 0.6f, -2f), Vec3Data(3.8f, 1.2f, 5.0f))
                entities += greyboxBlock(allocId(), geoGroup, "Pillar_West", Vec3Data(-5.5f, 1.6f, -4f), Vec3Data(1.2f, 3.2f, 1.2f))
            }

            ProjectTemplateId.FIRST_PERSON -> {
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 0.90f, 3f),
                )
                entities += makeCharacterEntity(
                    id = allocId(),
                    name = "FirstPersonPlayer",
                    mode = CharacterCameraModeUi.FIRST_PERSON,
                    pos = Vec3Data(0f, 0.89f, 3f),
                )
                val roomGroup = allocId()
                entities += SceneEntityUi(id = roomGroup, parentId = 0, name = "TestCorridor", type = EntityType.GROUP)
                entities += greyboxBlock(allocId(), roomGroup, "Wall_Left", Vec3Data(-4.5f, 2.0f, -4f), Vec3Data(0.6f, 4.0f, 16f))
                entities += greyboxBlock(allocId(), roomGroup, "Wall_Right", Vec3Data(4.5f, 2.0f, -4f), Vec3Data(0.6f, 4.0f, 16f))
                entities += greyboxBlock(allocId(), roomGroup, "Wall_Back", Vec3Data(0f, 2.0f, -12f), Vec3Data(9.6f, 4.0f, 0.6f))
                entities += SceneEntityUi(
                    id = allocId(), parentId = roomGroup, name = "TargetCube",
                    type = EntityType.CUBE, materialId = 2,
                    position = Vec3Data(0f, 0.7f, -6.5f), scale = Vec3Data(1.1f, 1.4f, 1.1f),
                    physicsEnabled = true, isStatic = false,
                )
            }

            ProjectTemplateId.TOP_DOWN -> {
                cameraPreset = CameraViewPreset.TOP
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 0.90f, 0f),
                )
                entities += makeCharacterEntity(
                    id = allocId(),
                    name = "TopDownPawn",
                    mode = CharacterCameraModeUi.FREE,
                    pos = Vec3Data(0f, 0.89f, 0f),
                    followDist = 11f,
                    followHeight = 10f,
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "TopDownCameraRig",
                    type = EntityType.GROUP,
                    position = Vec3Data(0f, 14f, 7f),
                    rotation = Vec3Data(-62f, 0f, 0f),
                    cameraEnabled = true,
                    cameraFovDeg = 52f,
                    cameraActivePreview = true,
                )
                entities += greyboxBlock(allocId(), 0, "Marker_NW", Vec3Data(-6f, 0.6f, -6f), Vec3Data(1.4f, 1.2f, 1.4f), matId = 2)
                entities += greyboxBlock(allocId(), 0, "Marker_NE", Vec3Data(6f, 0.6f, -6f), Vec3Data(1.4f, 1.2f, 1.4f), matId = 4)
                entities += greyboxBlock(allocId(), 0, "Marker_SE", Vec3Data(6f, 0.6f, 6f), Vec3Data(1.4f, 1.2f, 1.4f), matId = 4)
                entities += greyboxBlock(allocId(), 0, "Marker_SW", Vec3Data(-6f, 0.6f, 6f), Vec3Data(1.4f, 1.2f, 1.4f), matId = 4)
            }

            ProjectTemplateId.VEHICLE -> {
                vehicleCamMode = VehicleCameraModeUi.THIRD_PERSON
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 1.0f, 6f),
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "ASTA_Vehicle_Coupe",
                    type = EntityType.CUBE, materialId = 2,
                    position = Vec3Data(0f, 0.85f, 0f),
                    scale = Vec3Data(1.9f, 0.9f, 4.2f),
                    physicsEnabled = true, mass = 1250f,
                    vehicleEnabled = true,
                    vehicleMass = 1250f,
                    engineForce = 5800f,
                    brakeForce = 8500f,
                    maxSteerAngleDeg = 32f,
                    maxSpeedKmh = 135f,
                    gearCount = 5,
                    animBindToVehicle = true,
                )
                val trackGroup = allocId()
                entities += SceneEntityUi(id = trackGroup, parentId = 0, name = "ProvingGround", type = EntityType.GROUP)
                entities += greyboxBlock(allocId(), trackGroup, "Barrier_Left", Vec3Data(-9f, 0.65f, -10f), Vec3Data(0.9f, 1.3f, 28f))
                entities += greyboxBlock(allocId(), trackGroup, "Barrier_Right", Vec3Data(9f, 0.65f, -10f), Vec3Data(0.9f, 1.3f, 28f))
                entities += greyboxBlock(allocId(), trackGroup, "Ramp_Test", Vec3Data(0f, 0.35f, -18f), Vec3Data(5.0f, 0.7f, 6.0f), matId = 4)
            }

            ProjectTemplateId.OPEN_WORLD -> {
                landscapeEnabled = true
                worldPartition = WorldPartitionConfigUi(
                    activeWorldName = mapName,
                    enableStreaming = true,
                    cellSizeMeters = 64f,
                    loadingRadiusMeters = 160f,
                    availableWorlds = listOf(mapName),
                )
                waterState = WaterStateUi(
                    enabled = true,
                    levelY = -0.35f,
                    extent = 160f,
                )
                envState = EnvironmentStateUi(
                    clouds = VolumetricCloudUi(coverage = 0.58f, density = 0.95f),
                    fog = ExponentialHeightFogUi(density = 0.0028f, startDistance = 24f),
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 1.2f, 0f),
                )
                if (options.defaultCharacter) {
                    entities += makeCharacterEntity(allocId(), "Explorer_Hero", CharacterCameraModeUi.THIRD_PERSON, Vec3Data(0f, 1.0f, 0f))
                }
            }

            ProjectTemplateId.CINEMATIC -> {
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "MainCineCamera",
                    type = EntityType.GROUP,
                    position = Vec3Data(4.2f, 2.1f, 5.8f),
                    rotation = Vec3Data(-10f, 34f, 0f),
                    cameraEnabled = true,
                    cameraFovDeg = 35f,
                    cameraActivePreview = true,
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = lightingGroupId, name = "FillLight_Point",
                    type = EntityType.POINT_LIGHT,
                    position = Vec3Data(-4.5f, 3.0f, 3.5f),
                    lightColor = Vec3Data(0.68f, 0.80f, 1.0f),
                    lightIntensity = 2.8f,
                    lightRange = 14f,
                    lightCastShadows = false,
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = lightingGroupId, name = "RimLight_Spot",
                    type = EntityType.SPOT_LIGHT,
                    position = Vec3Data(0f, 4.8f, -5.5f),
                    rotation = Vec3Data(-35f, 0f, 0f),
                    lightColor = Vec3Data(1.0f, 0.82f, 0.42f),
                    lightIntensity = 6.5f,
                    lightRange = 18f,
                    lightInnerCone = 18f,
                    lightOuterCone = 36f,
                    lightCastShadows = true,
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "StagePedestal",
                    type = EntityType.CYLINDER, materialId = 1,
                    position = Vec3Data(0f, 0.25f, 0f), scale = Vec3Data(2.8f, 0.5f, 2.8f),
                    isStatic = true, mobility = ActorMobility.STATIC,
                )
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "HeroSubject",
                    type = EntityType.SPHERE, materialId = 2,
                    position = Vec3Data(0f, 1.35f, 0f), scale = Vec3Data(1.4f, 1.4f, 1.4f),
                    autoRotate = true,
                    animEnabled = true,
                )
            }

            else -> {
                // EMPTY_PROJECT (and safe fallback)
                entities += SceneEntityUi(
                    id = allocId(), parentId = 0, name = "PlayerStart",
                    type = EntityType.PLAYER_START, position = Vec3Data(0f, 0.90f, 0f),
                )
            }
        }

        val ambientColor = if (template.id == ProjectTemplateId.CINEMATIC) {
            Vec3Data(0.28f, 0.34f, 0.44f)
        } else {
            Vec3Data(0.58f, 0.72f, 0.90f)
        }
        val ambientIntensity = if (template.id == ProjectTemplateId.CINEMATIC) 0.36f else 0.62f

        val sceneJson = SceneSerializer.toJson(
            sceneName = mapName,
            entities = entities,
            materials = baseMaterials,
            ambientColor = ambientColor,
            ambientIntensity = ambientIntensity,
            shadowQuality = options.graphicsQuality.shadowQuality,
            environment = envState,
            waterState = waterState,
            worldPartition = worldPartition,
            landscapeEnabled = landscapeEnabled,
        )

        return TemplateSceneSnapshot(
            sceneName = mapName,
            entities = entities,
            materials = baseMaterials,
            ambientColor = ambientColor,
            ambientIntensity = ambientIntensity,
            shadowQuality = options.graphicsQuality.shadowQuality,
            environment = envState,
            waterState = waterState,
            worldPartition = worldPartition,
            landscapeEnabled = landscapeEnabled,
            vehicleCameraMode = vehicleCamMode,
            cameraPreset = cameraPreset,
            sceneJson = sceneJson,
        )
    }

    private fun makeCharacterEntity(
        id: Int,
        name: String,
        mode: CharacterCameraModeUi,
        pos: Vec3Data,
        followDist: Float = 4.4f,
        followHeight: Float = 1.75f,
    ): SceneEntityUi = SceneEntityUi(
        id = id,
        parentId = 0,
        name = name,
        type = EntityType.SKINNED_MESH,
        materialId = 1,
        position = pos,
        physicsEnabled = true,
        collisionEnabled = true,
        collisionShape = CollisionShapeUi.BOX,
        characterEnabled = true,
        characterCameraMode = mode,
        characterFollowCam = true,
        characterFollowDistance = followDist,
        characterFollowHeight = followHeight,
        animEnabled = true,
        animUseStateMachine = true,
        animLoop = true,
    )

    private fun greyboxBlock(
        id: Int,
        parentId: Int,
        name: String,
        pos: Vec3Data,
        scale: Vec3Data,
        matId: Int = 4,
    ): SceneEntityUi = SceneEntityUi(
        id = id,
        parentId = parentId,
        name = name,
        type = EntityType.CUBE,
        materialId = matId,
        position = pos,
        scale = scale,
        physicsEnabled = true,
        isStatic = true,
        mobility = ActorMobility.STATIC,
    )

    /**
     * Atomically creates a real ASTA ENGINE project directory with full rollback on error.
     */
    fun createProject(
        draft: ProjectBrowserDraft,
        template: ProjectTemplateDef,
        existingProjects: List<ProjectItem>,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): ProjectCreationResult {
        onProgress(0.08f, "Validating project information...")
        val validation = validateProject(draft.projectName, draft.projectLocation, existingProjects, template)
        if (!validation.isValid) {
            val msg = validation.templateError
                ?: validation.nameError
                ?: validation.locationError
                ?: validation.duplicateError
                ?: "Project validation failed."
            return ProjectCreationResult.Failure(msg, validation)
        }

        val parentDir = File(draft.projectLocation.trim())
        val projectDir = File(parentDir, validation.normalizedFolderName)
        if (projectDir.exists()) {
            return ProjectCreationResult.Failure(
                "Refusing to overwrite existing directory: ${projectDir.path}",
                validation,
            )
        }

        var createdRoot = false
        try {
            onProgress(0.20f, "Creating project directory structure...")
            if (!parentDir.exists() && !parentDir.mkdirs()) {
                return ProjectCreationResult.Failure("Unable to create parent folder: ${parentDir.path}")
            }
            if (!projectDir.mkdirs()) {
                return ProjectCreationResult.Failure("Unable to create project folder: ${projectDir.path}")
            }
            createdRoot = true

            // Determine integrated folders based on template & options (no empty decorative folders)
            val createdFolders = mutableListOf<String>()
            fun mkDir(rel: String): File {
                val f = File(projectDir, rel)
                if (!f.exists() && !f.mkdirs()) {
                    throw IllegalStateException("Failed to create folder: $rel")
                }
                createdFolders += rel
                return f
            }

            val configDir = mkDir("Config")
            val contentDir = mkDir("Content")
            val mapsDir = mkDir("Content/Maps")
            val materialsDir = mkDir("Content/Materials")
            val savedDir = mkDir("Saved")
            mkDir("Saved/Config")
            mkDir("Saved/Logs")
            mkDir("Saved/Backups")
            val legacyScenesDir = mkDir("Assets/Scenes")

            val options = draft.options
            val hasCharacters = options.defaultCharacter ||
                template.id in setOf(ProjectTemplateId.THIRD_PERSON, ProjectTemplateId.FIRST_PERSON, ProjectTemplateId.TOP_DOWN)
            val hasVehicle = template.id == ProjectTemplateId.VEHICLE
            val hasAnims = hasCharacters || template.id == ProjectTemplateId.CINEMATIC

            val charactersDir = if (hasCharacters) mkDir("Content/Characters") else null
            val vehiclesDir = if (hasVehicle) mkDir("Content/Vehicles") else null
            val blueprintsDir = if (options.blueprintSupport) mkDir("Content/Blueprints") else null
            val animationsDir = if (hasAnims) mkDir("Content/Animations") else null
            val meshesDir = if (options.starterContent || hasCharacters || hasVehicle) mkDir("Content/Meshes") else null
            val texturesDir = if (options.starterContent) mkDir("Content/Textures") else null
            val audioDir = if (options.starterContent) mkDir("Content/Audio") else null
            val sourceDir = if (options.cppSupport) mkDir("Source") else null

            // Step 4: Generate project configuration files
            onProgress(0.38f, "Generating engine configuration...")
            val mapFileName = "${template.defaultMapName}.asta"
            File(configDir, "Engine.ini").writeText(
                buildString {
                    appendLine("[AstaEngine]")
                    appendLine("Version=$ASTA_CURRENT_ENGINE_VERSION")
                    appendLine("Renderer=OpenGLES3.0")
                    appendLine("MobileRendering=${options.mobileRendering}")
                    appendLine("GraphicsQuality=${options.graphicsQuality.name}")
                    appendLine("TargetPlatform=${options.targetPlatform.name}")
                    appendLine("DefaultMap=Content/Maps/$mapFileName")
                }
            )
            File(configDir, "Rendering.ini").writeText(
                buildString {
                    appendLine("[Rendering]")
                    appendLine("Backend=OpenGLES3.0")
                    appendLine("ShadowResolution=${options.graphicsQuality.shadowQuality.resolution}")
                    appendLine("RenderScale=${options.graphicsQuality.renderScale}")
                    appendLine("TargetFPS=${options.graphicsQuality.targetFps}")
                }
            )
            val projSettings = ProjectSettingsUi(
                projectName = draft.projectName.trim(),
                engineVersion = ASTA_CURRENT_ENGINE_VERSION,
                defaultWorldName = template.defaultMapName,
                targetFps = options.graphicsQuality.targetFps,
                renderScale = options.graphicsQuality.renderScale,
                shadowQuality = options.graphicsQuality.shadowQuality,
            )
            val projSettingsJson = Asta10Serializers.projectSettingsToJson(projSettings)
            File(configDir, "ProjectSettings.json").writeText(projSettingsJson)
            File(File(savedDir, "Config"), "project_settings.json").writeText(projSettingsJson)

            // Step 5: Generate initial scene via SceneSerializer v10
            onProgress(0.55f, "Generating initial scene via SceneSerializer...")
            val snapshot = buildTemplateScene(template, draft.projectName.trim(), options)
            val sceneFile = File(mapsDir, mapFileName)
            sceneFile.writeText(snapshot.sceneJson)
            // Mirror inside legacy Assets/Scenes/ for full backward compatibility
            File(legacyScenesDir, mapFileName).writeText(snapshot.sceneJson)

            // Step 6: Populate integrated content descriptors
            onProgress(0.70f, "Populating template assets & content folders...")
            snapshot.materials.forEach { mat ->
                File(materialsDir, "${mat.name}.amat").writeText(
                    JSONObject()
                        .put("name", mat.name)
                        .put("metallic", mat.metallic.toDouble())
                        .put("roughness", mat.roughness.toDouble())
                        .put("useCheckerPattern", mat.useCheckerPattern)
                        .toString(2)
                )
            }
            if (charactersDir != null) {
                File(charactersDir, "Char_Humanoid12.achar").writeText("character:Playable_Humanoid12:bones=12")
                File(charactersDir, "Skel_Humanoid12.askel").writeText("skeleton:Skel_Humanoid12:bones=12")
            }
            if (vehiclesDir != null) {
                File(vehiclesDir, "VP_SportCoupe.aveh").writeText("vehicle:ASTA_Vehicle:mass=1250:gears=5")
            }
            if (blueprintsDir != null) {
                BlueprintRuntime.starterBlueprints().take(2).forEach { bp ->
                    File(blueprintsDir, "${bp.id}.abp").writeText(BlueprintSerializer.toJson(bp))
                }
            }
            if (animationsDir != null) {
                File(animationsDir, "Skel_Humanoid12.askel").writeText("skeleton:Skel_Humanoid12:bones=12")
                File(animationsDir, "Clip_Idle.aanim").writeText("clip:Clip_Idle:1")
                File(animationsDir, "Clip_Walk.aanim").writeText("clip:Clip_Walk:2")
                File(animationsDir, "Clip_Run.aanim").writeText("clip:Clip_Run:3")
            }
            if (meshesDir != null) {
                File(meshesDir, "PR_Cube.amesh").writeText("primitive:Cube")
                File(meshesDir, "PR_Plane.amesh").writeText("primitive:Plane")
            }
            if (texturesDir != null) {
                File(texturesDir, "Textures_Manifest.json").writeText(
                    JSONObject().put("note", "Place PNG/JPG/WEBP PBR maps in Content/Textures").put("version", 1).toString(2)
                )
            }
            if (audioDir != null) {
                File(audioDir, "Audio_Manifest.json").writeText(
                    JSONObject().put("note", "Place WAV/OGG/MP3 clips in Content/Audio").put("version", 1).toString(2)
                )
            }
            if (sourceDir != null) {
                File(sourceDir, "GameModule.h").writeText(
                    "#pragma once\n// ASTA ENGINE $ASTA_CURRENT_ENGINE_VERSION C++17 Module Hook for ${draft.projectName.trim()}\n"
                )
                File(sourceDir, "GameModule.cpp").writeText(
                    "#include \"GameModule.h\"\n// Attach custom native subsystems here.\n"
                )
            }

            // Step 7: Write versioned Project.astaproj metadata
            onProgress(0.84f, "Writing Project.astaproj metadata...")
            val now = System.currentTimeMillis()
            val projId = "proj_${UUID.randomUUID().toString().take(8)}_$now"
            val metadata = AstaProjectMetadata(
                schemaVersion = ASTA_PROJECT_SCHEMA_VERSION,
                id = projId,
                name = draft.projectName.trim(),
                projectVersion = "1.0.0",
                engineVersion = ASTA_CURRENT_ENGINE_VERSION,
                projectType = draft.projectType.label,
                templateId = template.id.code,
                templateName = template.name,
                description = draft.projectDescription.trim().ifBlank { template.shortDescription },
                defaultMap = template.defaultMapName,
                renderingBackend = "OpenGL ES 3.0",
                mobileRendering = options.mobileRendering,
                graphicsQuality = options.graphicsQuality.label,
                targetPlatform = options.targetPlatform.label,
                blueprintSupport = options.blueprintSupport,
                cppSupport = options.cppSupport,
                starterContent = options.starterContent,
                defaultLighting = options.defaultLighting,
                defaultCharacter = hasCharacters,
                defaultEnvironment = options.defaultEnvironment,
                contentFolders = createdFolders,
                thumbnailName = template.previewKey,
                createdAt = now,
                lastModified = now,
            )
            saveProjectMetadata(metadata, projectDir)

            // Step 8: Initialize AssetDatabase index
            onProgress(0.94f, "Initializing AssetDatabase registry...")
            val assetDb = AssetDatabase(projectDir)
            assetDb.rebuildIndex(listOf("Content", "Config", "Source", "Assets"))

            val projectItem = metadataToProjectItem(metadata, projectDir)
            onProgress(1.0f, "Project ready.")
            return ProjectCreationResult.Success(
                projectItem = projectItem,
                metadata = metadata,
                projectDirPath = projectDir.path,
                sceneFilePath = sceneFile.path,
                createdFolders = createdFolders,
                sceneSnapshot = snapshot,
            )
        } catch (t: Throwable) {
            // Safe rollback: clean up only the folder created in this call
            if (createdRoot && projectDir.exists()) {
                runCatching { projectDir.deleteRecursively() }
            }
            return ProjectCreationResult.Failure("Project creation failed and was rolled back: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun metadataToJson(meta: AstaProjectMetadata): String = JSONObject().apply {
        put("schemaVersion", meta.schemaVersion)
        put("id", meta.id)
        put("name", meta.name)
        put("projectVersion", meta.projectVersion)
        put("engineVersion", meta.engineVersion)
        put("projectType", meta.projectType)
        put("templateId", meta.templateId)
        put("templateName", meta.templateName)
        put("description", meta.description)
        put("defaultMap", meta.defaultMap)
        put("renderingBackend", meta.renderingBackend)
        put("mobileRendering", meta.mobileRendering)
        put("graphicsQuality", meta.graphicsQuality)
        put("targetPlatform", meta.targetPlatform)
        put("blueprintSupport", meta.blueprintSupport)
        put("cppSupport", meta.cppSupport)
        put("starterContent", meta.starterContent)
        put("defaultLighting", meta.defaultLighting)
        put("defaultCharacter", meta.defaultCharacter)
        put("defaultEnvironment", meta.defaultEnvironment)
        put("contentFolders", JSONArray(meta.contentFolders))
        put("thumbnailName", meta.thumbnailName)
        put("createdAt", meta.createdAt)
        put("lastModified", meta.lastModified)
    }.toString(2)

    fun parseMetadataJson(raw: String): AstaProjectMetadata? = runCatching {
        val obj = JSONObject(raw)
        val schema = obj.optInt("schemaVersion", 1)
        if (schema < 1) return@runCatching null
        val name = obj.optString("name", "").trim()
        if (name.isEmpty()) return@runCatching null
        val foldersArr = obj.optJSONArray("contentFolders")
        val folders = if (foldersArr != null) {
            List(foldersArr.length()) { i -> foldersArr.optString(i) }.filter { it.isNotBlank() }
        } else emptyList()
        val now = System.currentTimeMillis()
        AstaProjectMetadata(
            schemaVersion = schema,
            id = obj.optString("id", "proj_${UUID.randomUUID().toString().take(8)}"),
            name = name,
            projectVersion = obj.optString("projectVersion", "1.0.0"),
            engineVersion = obj.optString("engineVersion", "0.6.5"),
            projectType = obj.optString("projectType", ProjectTypeOption.GAMES.label),
            templateId = obj.optString("templateId", ProjectTemplateId.BLANK.code),
            templateName = obj.optString("templateName", "Blank Project"),
            description = obj.optString("description", ""),
            defaultMap = obj.optString("defaultMap", "MainLevel"),
            renderingBackend = obj.optString("renderingBackend", "OpenGL ES 3.0"),
            mobileRendering = obj.optBoolean("mobileRendering", true),
            graphicsQuality = obj.optString("graphicsQuality", GraphicsQualityPreset.HIGH.label),
            targetPlatform = obj.optString("targetPlatform", TargetPlatformOption.ANDROID_TABLET.label),
            blueprintSupport = obj.optBoolean("blueprintSupport", true),
            cppSupport = obj.optBoolean("cppSupport", false),
            starterContent = obj.optBoolean("starterContent", true),
            defaultLighting = obj.optBoolean("defaultLighting", true),
            defaultCharacter = obj.optBoolean("defaultCharacter", false),
            defaultEnvironment = obj.optBoolean("defaultEnvironment", true),
            contentFolders = folders,
            thumbnailName = obj.optString("thumbnailName", "blank"),
            createdAt = obj.optLong("createdAt", now),
            lastModified = obj.optLong("lastModified", now),
        )
    }.getOrNull()

    fun saveProjectMetadata(meta: AstaProjectMetadata, projectDir: File): Boolean = runCatching {
        if (!projectDir.exists()) projectDir.mkdirs()
        File(projectDir, ASTA_PROJECT_FILE_NAME).writeText(metadataToJson(meta), Charsets.UTF_8)
        true
    }.getOrDefault(false)

    fun readProjectMetadata(projectDirOrFile: File): AstaProjectMetadata? {
        val file = if (projectDirOrFile.isDirectory) {
            File(projectDirOrFile, ASTA_PROJECT_FILE_NAME)
        } else projectDirOrFile
        if (!file.exists() || !file.isFile) return null
        return runCatching { parseMetadataJson(file.readText(Charsets.UTF_8)) }.getOrNull()
    }

    fun metadataToProjectItem(meta: AstaProjectMetadata, projectDir: File): ProjectItem {
        val status = if (projectDir.exists() && File(projectDir, ASTA_PROJECT_FILE_NAME).exists()) {
            "Ready"
        } else if (projectDir.exists()) {
            "Legacy"
        } else {
            "Missing"
        }
        return ProjectItem(
            id = meta.id,
            name = meta.name,
            path = projectDir.path,
            engineVersion = meta.engineVersion,
            lastModified = meta.lastModified,
            templateType = meta.templateName,
            thumbnailName = meta.thumbnailName,
            description = meta.description,
            projectVersion = meta.projectVersion,
            defaultMap = meta.defaultMap,
            renderingBackend = meta.renderingBackend,
            targetPlatform = meta.targetPlatform,
            graphicsQuality = meta.graphicsQuality,
            templateId = meta.templateId,
            createdAt = meta.createdAt,
            status = status,
            schemaVersion = meta.schemaVersion,
        )
    }

    fun scanProjectsDirectory(rootDir: File): List<ProjectItem> {
        if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
        return rootDir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir ->
                val meta = readProjectMetadata(dir) ?: return@mapNotNull null
                metadataToProjectItem(meta, dir)
            }
            ?.sortedByDescending { it.lastModified }
            .orEmpty()
    }

    fun renameProject(
        project: ProjectItem,
        newName: String,
        existingProjects: List<ProjectItem>,
    ): Result<ProjectItem> {
        val trimmed = newName.trim()
        val oldDir = File(project.path)
        val parentDir = oldDir.parent ?: ""
        val validation = validateProject(
            name = trimmed,
            parentLocation = parentDir.ifBlank { "/tmp" },
            existingProjects = existingProjects.filter { it.id != project.id },
            template = ProjectTemplates.byIdCode(project.templateId).copy(isAvailable = true),
        )
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.nameError ?: validation.duplicateError ?: "Invalid name"))
        }

        val now = System.currentTimeMillis()
        val updatedDir = if (oldDir.exists() && oldDir.isDirectory && oldDir.parentFile != null) {
            val target = File(oldDir.parentFile, validation.normalizedFolderName)
            if (target.exists() && target.path != oldDir.path) {
                return Result.failure(IllegalStateException("A folder named '${target.name}' already exists."))
            }
            if (target.path != oldDir.path && !oldDir.renameTo(target)) {
                return Result.failure(IllegalStateException("Failed to rename project folder on disk."))
            }
            target
        } else {
            oldDir
        }

        val existingMeta = readProjectMetadata(updatedDir)
        if (existingMeta != null) {
            saveProjectMetadata(existingMeta.copy(name = trimmed, lastModified = now), updatedDir)
            runCatching { AssetDatabase(updatedDir).rebuildIndex(listOf("Content", "Config", "Source", "Assets")) }
        }
        return Result.success(
            project.copy(
                name = trimmed,
                path = updatedDir.path,
                lastModified = now,
            )
        )
    }

    fun duplicateProject(
        source: ProjectItem,
        newName: String,
        existingProjects: List<ProjectItem>,
    ): Result<ProjectItem> {
        val trimmed = newName.trim()
        val srcDir = File(source.path)
        val parentDir = srcDir.parentFile ?: return Result.failure(IllegalStateException("Source project location unavailable."))
        val validation = validateProject(
            name = trimmed,
            parentLocation = parentDir.path,
            existingProjects = existingProjects,
            template = ProjectTemplates.byIdCode(source.templateId).copy(isAvailable = true),
        )
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.nameError ?: validation.duplicateError ?: "Invalid duplicate name"))
        }

        val destDir = File(parentDir, validation.normalizedFolderName)
        if (destDir.exists()) {
            return Result.failure(IllegalStateException("Destination folder already exists: ${destDir.name}"))
        }

        val now = System.currentTimeMillis()
        val newId = "proj_${UUID.randomUUID().toString().take(8)}_$now"
        return try {
            if (srcDir.exists() && srcDir.isDirectory) {
                srcDir.copyRecursively(destDir, overwrite = false)
                val meta = readProjectMetadata(destDir) ?: AstaProjectMetadata(
                    id = newId,
                    name = trimmed,
                    projectVersion = source.projectVersion,
                    engineVersion = source.engineVersion,
                    templateId = source.templateId,
                    templateName = source.templateType,
                    description = source.description,
                    defaultMap = source.defaultMap,
                    thumbnailName = source.thumbnailName,
                    createdAt = now,
                    lastModified = now,
                )
                val updatedMeta = meta.copy(id = newId, name = trimmed, createdAt = now, lastModified = now)
                saveProjectMetadata(updatedMeta, destDir)
                AssetDatabase(destDir).rebuildIndex(listOf("Content", "Config", "Source", "Assets"))
                Result.success(metadataToProjectItem(updatedMeta, destDir))
            } else {
                // Source folder missing on disk (legacy record) — duplicate metadata entry only
                Result.success(
                    source.copy(
                        id = newId,
                        name = trimmed,
                        path = destDir.path,
                        createdAt = now,
                        lastModified = now,
                        status = "Legacy",
                    )
                )
            }
        } catch (t: Throwable) {
            if (destDir.exists()) runCatching { destDir.deleteRecursively() }
            Result.failure(t)
        }
    }

    fun deleteProjectFromDisk(project: ProjectItem, managedRoot: File): Boolean {
        val dir = File(project.path)
        if (!dir.exists() || !dir.isDirectory) return true
        val rootCanonical = runCatching { managedRoot.canonicalPath }.getOrNull() ?: return false
        val dirCanonical = runCatching { dir.canonicalPath }.getOrNull() ?: return false
        if (!dirCanonical.startsWith(rootCanonical + File.separator)) return false
        return runCatching { dir.deleteRecursively() }.getOrDefault(false)
    }

    fun updateProjectSettings(project: ProjectItem, updated: ProjectItem): Result<ProjectItem> {
        val dir = File(project.path)
        val now = System.currentTimeMillis()
        val finalItem = updated.copy(lastModified = now)
        if (dir.exists() && dir.isDirectory) {
            val existing = readProjectMetadata(dir)
            val meta = (existing ?: AstaProjectMetadata(
                id = finalItem.id,
                name = finalItem.name,
                templateId = finalItem.templateId,
                templateName = finalItem.templateType,
                thumbnailName = finalItem.thumbnailName,
                createdAt = finalItem.createdAt,
            )).copy(
                name = finalItem.name,
                projectVersion = finalItem.projectVersion,
                engineVersion = finalItem.engineVersion,
                defaultMap = finalItem.defaultMap,
                renderingBackend = finalItem.renderingBackend,
                targetPlatform = finalItem.targetPlatform,
                description = finalItem.description,
                lastModified = now,
            )
            if (!saveProjectMetadata(meta, dir)) {
                return Result.failure(IllegalStateException("Could not write Project.astaproj"))
            }
            val settingsJson = Asta10Serializers.projectSettingsToJson(
                ProjectSettingsUi(
                    projectName = finalItem.name,
                    engineVersion = finalItem.engineVersion,
                    defaultWorldName = finalItem.defaultMap,
                )
            )
            runCatching {
                File(File(dir, "Config").apply { mkdirs() }, "ProjectSettings.json").writeText(settingsJson)
                File(File(dir, "Saved/Config").apply { mkdirs() }, "project_settings.json").writeText(settingsJson)
            }
        }
        return Result.success(finalItem)
    }

    fun importFromRawFile(
        displayName: String,
        rawText: String,
        projectsRoot: File,
        existingProjects: List<ProjectItem>,
    ): ProjectCreationResult {
        val trimmed = displayName.trim()
        if (trimmed.isEmpty()) {
            return ProjectCreationResult.Failure("Imported file name is empty.")
        }
        val baseName = trimmed.substringBeforeLast('.').ifBlank { "ImportedProject" }
        val uniqueName = generateUniqueName(baseName, projectsRoot, existingProjects)
        return when {
            trimmed.endsWith(".astaproj", ignoreCase = true) -> {
                val parsed = parseMetadataJson(rawText)
                    ?: return ProjectCreationResult.Failure("Invalid or unsupported Project.astaproj file.")
                val targetName = generateUniqueName(parsed.name, projectsRoot, existingProjects)
                val destDir = File(projectsRoot, normalizeFolderName(targetName))
                if (!destDir.mkdirs()) {
                    return ProjectCreationResult.Failure("Could not create project folder: ${destDir.path}")
                }
                val now = System.currentTimeMillis()
                val importedMeta = parsed.copy(
                    id = "proj_${UUID.randomUUID().toString().take(8)}_$now",
                    name = targetName,
                    lastModified = now,
                )
                saveProjectMetadata(importedMeta, destDir)
                File(destDir, "Content/Maps").mkdirs()
                File(destDir, "Config").mkdirs()
                File(destDir, "Saved").mkdirs()
                AssetDatabase(destDir).rebuildIndex(listOf("Content", "Config", "Source", "Assets"))
                ProjectCreationResult.Success(
                    projectItem = metadataToProjectItem(importedMeta, destDir),
                    metadata = importedMeta,
                    projectDirPath = destDir.path,
                    sceneFilePath = File(destDir, "Content/Maps/${importedMeta.defaultMap}.asta").path,
                    createdFolders = importedMeta.contentFolders,
                    sceneSnapshot = buildTemplateScene(
                        ProjectTemplates.byIdCode(importedMeta.templateId),
                        targetName,
                        ProjectOptionsConfig(),
                    ),
                )
            }
            trimmed.endsWith(".asta", ignoreCase = true) -> {
                val parsedScene = SceneSerializer.fromJson(rawText)
                    ?: return ProjectCreationResult.Failure("Invalid .asta scene file.")
                val draft = ProjectBrowserDraft(
                    projectName = uniqueName,
                    projectLocation = projectsRoot.path,
                    projectDescription = "Imported from $trimmed (Scene schema v${parsedScene.schemaVersion})",
                )
                val res = createProject(draft, ProjectTemplates.byId(ProjectTemplateId.BLANK), existingProjects)
                if (res is ProjectCreationResult.Success) {
                    val mapFile = File(res.projectDirPath, "Content/Maps/${res.metadata.defaultMap}.asta")
                    runCatching { mapFile.writeText(rawText) }
                    runCatching {
                        File(res.projectDirPath, "Assets/Scenes/${res.metadata.defaultMap}.asta").writeText(rawText)
                        AssetDatabase(File(res.projectDirPath)).rebuildIndex(listOf("Content", "Config", "Source", "Assets"))
                    }
                    res.copy(
                        sceneFilePath = mapFile.path,
                        sceneSnapshot = res.sceneSnapshot.copy(
                            sceneName = parsedScene.sceneName,
                            entities = parsedScene.entities,
                            materials = parsedScene.materials,
                            ambientColor = parsedScene.ambientColor,
                            ambientIntensity = parsedScene.ambientIntensity,
                            shadowQuality = parsedScene.shadowQuality,
                            environment = parsedScene.environment,
                            waterState = parsedScene.waterState,
                            envLighting = parsedScene.envLighting,
                            worldPartition = parsedScene.worldPartition,
                            landscapeEnabled = parsedScene.landscapeEnabled,
                            sceneJson = rawText,
                        ),
                    )
                } else res
            }
            else -> ProjectCreationResult.Failure("Unsupported file type '$trimmed'. Select a .astaproj or .asta file.")
        }
    }

    fun importFromUri(
        context: Context,
        uri: Uri,
        displayName: String,
        projectsRoot: File,
        existingProjects: List<ProjectItem>,
    ): ProjectCreationResult {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
        }.getOrNull() ?: return ProjectCreationResult.Failure("Could not read selected file.")
        return importFromRawFile(displayName, text, projectsRoot, existingProjects)
    }

    fun loadProjectScene(project: ProjectItem): TemplateSceneSnapshot? {
        val dir = File(project.path)
        if (!dir.exists() || !dir.isDirectory) return null
        val mapName = project.defaultMap.ifBlank { "MainLevel" }
        val candidates = listOf(
            File(dir, "Content/Maps/$mapName.asta"),
            File(dir, "Assets/Scenes/$mapName.asta"),
        )
        val file = candidates.firstOrNull { it.exists() && it.isFile }
            ?: File(dir, "Content/Maps").listFiles()?.firstOrNull { it.extension.equals("asta", ignoreCase = true) }
            ?: return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val loaded = SceneSerializer.fromJson(raw) ?: return null
        return TemplateSceneSnapshot(
            sceneName = loaded.sceneName,
            entities = loaded.entities,
            materials = loaded.materials,
            ambientColor = loaded.ambientColor,
            ambientIntensity = loaded.ambientIntensity,
            shadowQuality = loaded.shadowQuality,
            environment = loaded.environment,
            waterState = loaded.waterState,
            envLighting = loaded.envLighting,
            worldPartition = loaded.worldPartition,
            landscapeEnabled = loaded.landscapeEnabled,
            sceneJson = raw,
        )
    }

    fun readProjectDirectoryTree(project: ProjectItem): List<String> {
        val dir = File(project.path)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.walkTopDown()
            .maxDepth(3)
            .filter { it != dir }
            .map { it.relativeTo(dir).path.replace('\\', '/') + if (it.isDirectory) "/" else "" }
            .sorted()
            .toList()
    }

    private fun generateUniqueName(base: String, root: File, existing: List<ProjectItem>): String {
        val clean = base.replace(INVALID_NAME_REGEX, "_").trim().ifBlank { "ImportedProject" }
        var candidate = clean
        var idx = 1
        while (
            File(root, normalizeFolderName(candidate)).exists() ||
            existing.any { it.name.equals(candidate, ignoreCase = true) }
        ) {
            candidate = "${clean}_$idx"
            idx++
        }
        return candidate
    }
}
