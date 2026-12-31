package com.example.engine

/**
 * ASTA ENGINE 0.11 – Professional Project Browser models, templates, validation, and metadata format.
 * Only templates backed by real engine subsystems are marked [ProjectTemplateDef.isAvailable] = true.
 */
const val ASTA_CURRENT_ENGINE_VERSION = "0.11.0"
const val ASTA_PROJECT_SCHEMA_VERSION = 1
const val ASTA_PROJECT_FILE_NAME = "Project.astaproj"

enum class ProjectBrowserCategory(
    val title: String,
    val subtitle: String,
    val projectTypeLabel: String,
) {
    RECENT("Recent Projects", "Open an existing ASTA project", "Existing"),
    GAMES("Games", "Real-time interactive game templates", "Games"),
    ARCHITECTURE("Architecture", "Visualization & spatial design", "Architecture"),
    FILM_VIDEO("Film & Video", "Cinematics & lighting stages", "Film & Video"),
    OTHER("Other", "Minimal or custom project setups", "Custom"),
}

enum class ProjectTemplateId(val code: String) {
    // Games
    BLANK("BLANK"),
    THIRD_PERSON("THIRD_PERSON"),
    FIRST_PERSON("FIRST_PERSON"),
    TOP_DOWN("TOP_DOWN"),
    SIDE_SCROLLER("SIDE_SCROLLER"),
    VEHICLE("VEHICLE"),
    OPEN_WORLD("OPEN_WORLD"),
    // Architecture
    ARCH_VIZ("ARCH_VIZ"),
    INTERIOR_VIZ("INTERIOR_VIZ"),
    EXTERIOR_VIZ("EXTERIOR_VIZ"),
    // Film & Video
    CINEMATIC("CINEMATIC"),
    VIRTUAL_PRODUCTION("VIRTUAL_PRODUCTION"),
    // Other
    EMPTY_PROJECT("EMPTY_PROJECT"),
    CUSTOM_TEMPLATE("CUSTOM_TEMPLATE"),
}

enum class GraphicsQualityPreset(
    val label: String,
    val shadowQuality: ShadowQuality,
    val renderScale: Float,
    val targetFps: Int,
) {
    LOW("Low (Performance)", ShadowQuality.LOW, 0.75f, 60),
    MEDIUM("Medium (Balanced)", ShadowQuality.MEDIUM, 0.90f, 60),
    HIGH("High (Recommended)", ShadowQuality.HIGH, 1.0f, 60),
    ULTRA("Ultra (Tablet / Max)", ShadowQuality.HIGH, 1.0f, 60),
}

enum class TargetPlatformOption(val label: String, val abiSummary: String) {
    ANDROID_MOBILE("Android Mobile", "arm64-v8a / armeabi-v7a"),
    ANDROID_TABLET("Android Tablet", "arm64-v8a / x86_64"),
    DESKTOP_GLES3("Desktop (OpenGL ES 3.0)", "x86_64 Preview"),
}

enum class ProjectTypeOption(val label: String) {
    GAMES("Games"),
    ARCHITECTURE("Architecture"),
    FILM_VIDEO("Film & Video"),
    CUSTOM("Custom"),
}

enum class ProjectSortMode(val label: String) {
    DATE_NEWEST("Date (Newest)"),
    DATE_OLDEST("Date (Oldest)"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
}

enum class ProjectViewMode(val label: String) {
    GRID("Grid"),
    LIST("List"),
}

data class ProjectTemplateDef(
    val id: ProjectTemplateId,
    val category: ProjectBrowserCategory,
    val name: String,
    val shortDescription: String,
    val fullDescription: String,
    val supportedFeatures: List<String>,
    val compatibility: String,
    val isAvailable: Boolean,
    val unavailableReason: String? = null,
    val previewKey: String,
    val defaultMapName: String = "MainLevel",
    val defaultProjectType: ProjectTypeOption = ProjectTypeOption.GAMES,
    val defaultBlueprintSupport: Boolean = true,
    val defaultCppSupport: Boolean = false,
    val defaultStarterContent: Boolean = true,
    val defaultLighting: Boolean = true,
    val defaultCharacter: Boolean = false,
    val defaultEnvironment: Boolean = true,
    val supportsCharacterToggle: Boolean = true,
    val supportsEnvironmentToggle: Boolean = true,
    val nativeScenePreset: String = "default",
)

data class ProjectOptionsConfig(
    val blueprintSupport: Boolean = true,
    val cppSupport: Boolean = false,
    val starterContent: Boolean = true,
    val defaultLighting: Boolean = true,
    val defaultCharacter: Boolean = false,
    val defaultEnvironment: Boolean = true,
    val mobileRendering: Boolean = true,
    val graphicsQuality: GraphicsQualityPreset = GraphicsQualityPreset.HIGH,
    val targetPlatform: TargetPlatformOption = TargetPlatformOption.ANDROID_TABLET,
)

data class ProjectBrowserDraft(
    val category: ProjectBrowserCategory = ProjectBrowserCategory.GAMES,
    val selectedTemplateId: ProjectTemplateId = ProjectTemplateId.BLANK,
    val projectName: String = "MyAstaProject",
    val projectLocation: String = "",
    val projectDescription: String = "",
    val projectType: ProjectTypeOption = ProjectTypeOption.GAMES,
    val options: ProjectOptionsConfig = ProjectOptionsConfig(),
)

data class ProjectValidationResult(
    val isValid: Boolean,
    val nameError: String? = null,
    val locationError: String? = null,
    val duplicateError: String? = null,
    val templateError: String? = null,
    val normalizedFolderName: String = "",
    val resolvedProjectPath: String = "",
)

data class AstaProjectMetadata(
    val schemaVersion: Int = ASTA_PROJECT_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val projectVersion: String = "1.0.0",
    val engineVersion: String = ASTA_CURRENT_ENGINE_VERSION,
    val projectType: String = ProjectTypeOption.GAMES.label,
    val templateId: String = ProjectTemplateId.BLANK.code,
    val templateName: String = "Blank Project",
    val description: String = "",
    val defaultMap: String = "MainLevel",
    val renderingBackend: String = "OpenGL ES 3.0",
    val mobileRendering: Boolean = true,
    val graphicsQuality: String = GraphicsQualityPreset.HIGH.label,
    val targetPlatform: String = TargetPlatformOption.ANDROID_TABLET.label,
    val blueprintSupport: Boolean = true,
    val cppSupport: Boolean = false,
    val starterContent: Boolean = true,
    val defaultLighting: Boolean = true,
    val defaultCharacter: Boolean = false,
    val defaultEnvironment: Boolean = true,
    val contentFolders: List<String> = emptyList(),
    val thumbnailName: String = "blank",
    val createdAt: Long = System.currentTimeMillis(),
    val lastModified: Long = System.currentTimeMillis(),
)

sealed class ProjectCreationResult {
    data class Success(
        val projectItem: ProjectItem,
        val metadata: AstaProjectMetadata,
        val projectDirPath: String,
        val sceneFilePath: String,
        val createdFolders: List<String>,
        val sceneSnapshot: TemplateSceneSnapshot,
    ) : ProjectCreationResult()

    data class Failure(
        val errorMessage: String,
        val validation: ProjectValidationResult? = null,
    ) : ProjectCreationResult()
}

data class TemplateSceneSnapshot(
    val sceneName: String,
    val entities: List<SceneEntityUi>,
    val materials: List<MaterialUi>,
    val ambientColor: Vec3Data,
    val ambientIntensity: Float,
    val shadowQuality: ShadowQuality,
    val environment: EnvironmentStateUi = EnvironmentStateUi(),
    val waterState: WaterStateUi = WaterStateUi(),
    val envLighting: EnvironmentLightingUi = EnvironmentLightingUi(),
    val worldPartition: WorldPartitionConfigUi = WorldPartitionConfigUi(),
    val landscapeEnabled: Boolean = false,
    val vehicleCameraMode: VehicleCameraModeUi = VehicleCameraModeUi.THIRD_PERSON,
    val cameraPreset: CameraViewPreset = CameraViewPreset.PERSPECTIVE,
    val sceneJson: String = "",
)

/**
 * Single source of truth for all project categories and templates.
 * Only templates wired to real ASTA ENGINE subsystems are enabled.
 */
object ProjectTemplates {

    val all: List<ProjectTemplateDef> = listOf(
        // ==================== GAMES ====================
        ProjectTemplateDef(
            id = ProjectTemplateId.BLANK,
            category = ProjectBrowserCategory.GAMES,
            name = "Blank Project",
            shortDescription = "Clean empty 3D level with real OpenGL ES 3.0 rendering and default lighting.",
            fullDescription = "Starts with a clean level containing the OpenGL ES 3.0 viewport, directional sun light, sky atmosphere, volumetric cloud layer, height fog, ground plane, and PlayerStart marker.",
            supportedFeatures = listOf("OpenGL ES 3.0", "Default Lighting", "SceneSerializer v10", "AssetDatabase"),
            compatibility = "ASTA 0.11 · v9/v10 Scenes · Android API 24+",
            isAvailable = true,
            previewKey = "blank",
            defaultMapName = "MainLevel",
            defaultProjectType = ProjectTypeOption.GAMES,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = false,
            defaultEnvironment = true,
            nativeScenePreset = "default",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.THIRD_PERSON,
            category = ProjectBrowserCategory.GAMES,
            name = "Third Person",
            shortDescription = "Playable humanoid character with 3rd-person CharacterController and test arena.",
            fullDescription = "Provisions a real CharacterController configured for Third Person camera follow, a 12-bone skinned humanoid character rig, PlayerStart spawn, ground plane, and modular cover/ramp blocks.",
            supportedFeatures = listOf("CharacterController", "3rd-Person Camera", "12-Bone Humanoid", "PlayerStart"),
            compatibility = "ASTA 0.11 · Character System · OpenGL ES 3.0",
            isAvailable = true,
            previewKey = "third_person",
            defaultMapName = "ThirdPersonMap",
            defaultProjectType = ProjectTypeOption.GAMES,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = true,
            defaultEnvironment = true,
            nativeScenePreset = "third_person",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.FIRST_PERSON,
            category = ProjectBrowserCategory.GAMES,
            name = "First Person",
            shortDescription = "Eye-level First Person CharacterController and architectural test corridor.",
            fullDescription = "Configures the real CharacterController in First Person camera mode with eye-height offset, PlayerStart, directional sun shafts, and modular greybox blocks for spatial prototyping.",
            supportedFeatures = listOf("CharacterController", "1st-Person Camera", "Collision Blocks", "Mobile Input"),
            compatibility = "ASTA 0.11 · Character System · OpenGL ES 3.0",
            isAvailable = true,
            previewKey = "first_person",
            defaultMapName = "FirstPersonMap",
            defaultProjectType = ProjectTypeOption.GAMES,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = true,
            defaultEnvironment = true,
            nativeScenePreset = "first_person",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.TOP_DOWN,
            category = ProjectBrowserCategory.GAMES,
            name = "Top Down",
            shortDescription = "Elevated camera rig with CharacterController setup and grid arena.",
            fullDescription = "Creates a playable scene pairing an elevated overhead camera preset and CAMERA actor with the existing CharacterController, PlayerStart marker, and floor reference blocks.",
            supportedFeatures = listOf("Top Camera Rig", "CharacterController", "PlayerStart", "Reference Grid"),
            compatibility = "ASTA 0.11 · Camera + Character · OpenGL ES 3.0",
            isAvailable = true,
            previewKey = "top_down",
            defaultMapName = "TopDownMap",
            defaultProjectType = ProjectTypeOption.GAMES,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = true,
            defaultEnvironment = true,
            nativeScenePreset = "top_down",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.VEHICLE,
            category = ProjectBrowserCategory.GAMES,
            name = "Vehicle",
            shortDescription = "Drivable vehicle chassis powered by the native C++ VehiclePhysics subsystem.",
            fullDescription = "Initializes a proving ground with a real VehicleController actor, 4-wheel suspension physics, chase camera mode, lane markers, and barrier obstacles using the existing native vehicle engine.",
            supportedFeatures = listOf("C++ VehiclePhysics", "Chase/Hood Camera", "Suspension Rig", "Touch & WASD"),
            compatibility = "ASTA 0.11 · Vehicle 0.5+ · arm64-v8a / x86_64",
            isAvailable = true,
            previewKey = "vehicle",
            defaultMapName = "VehicleTrack",
            defaultProjectType = ProjectTypeOption.GAMES,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = false,
            defaultEnvironment = true,
            supportsCharacterToggle = false,
            nativeScenePreset = "vehicle",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.OPEN_WORLD,
            category = ProjectBrowserCategory.GAMES,
            name = "Open World",
            shortDescription = "Scalable World Partition layout with terrain, water plane, and sky atmosphere.",
            fullDescription = "Configures WorldPartitionConfigUi (64m streaming cells, 160m load radius), terrain heightmap flag, water plane settings, volumetric clouds, exponential height fog, and atmospheric lighting.",
            supportedFeatures = listOf("World Partition", "Terrain System", "Water Plane", "Volumetric Clouds"),
            compatibility = "ASTA 0.11 · World Studio · OpenGL ES 3.0",
            isAvailable = true,
            previewKey = "open_world",
            defaultMapName = "OpenWorldMain",
            defaultProjectType = ProjectTypeOption.GAMES,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = true,
            defaultEnvironment = true,
            nativeScenePreset = "open_world",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.SIDE_SCROLLER,
            category = ProjectBrowserCategory.GAMES,
            name = "Side Scroller",
            shortDescription = "2.5D side-view template with plane-locked movement (not yet available).",
            fullDescription = "Requires a dedicated 2D/2.5D lateral axis constraint mode and side-scrolling spring arm camera, which are not yet implemented in the current CharacterController.",
            supportedFeatures = listOf("Planned Feature"),
            compatibility = "Unavailable in ASTA 0.11",
            isAvailable = false,
            unavailableReason = "Plane-locked 2.5D movement constraint and side-scrolling camera controller are not yet implemented in CharacterController.",
            previewKey = "side_scroller",
            defaultProjectType = ProjectTypeOption.GAMES,
        ),

        // ==================== ARCHITECTURE ====================
        ProjectTemplateDef(
            id = ProjectTemplateId.ARCH_VIZ,
            category = ProjectBrowserCategory.ARCHITECTURE,
            name = "Architectural Visualization",
            shortDescription = "CAD/BIM showcase preset with high-precision lighting (not yet available).",
            fullDescription = "Full architectural visualization requires CAD/BIM/Datasmith importing and baked global illumination lightmaps not currently supported in ASTA's OpenGL ES 3.0 renderer.",
            supportedFeatures = listOf("Planned Feature"),
            compatibility = "Unavailable in ASTA 0.11",
            isAvailable = false,
            unavailableReason = "Dedicated CAD/BIM importer and baked GI lightmap pipeline are not yet implemented in the OpenGL ES 3.0 mobile renderer.",
            previewKey = "arch_viz",
            defaultProjectType = ProjectTypeOption.ARCHITECTURE,
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.INTERIOR_VIZ,
            category = ProjectBrowserCategory.ARCHITECTURE,
            name = "Interior Visualization",
            shortDescription = "Interior lighting & reflection probe template (not yet available).",
            fullDescription = "Requires baked interior GI lightmaps and box-projected reflection probes, which are not yet implemented in the native renderer.",
            supportedFeatures = listOf("Planned Feature"),
            compatibility = "Unavailable in ASTA 0.11",
            isAvailable = false,
            unavailableReason = "Interior lightmap baking and reflection capture probes are not yet implemented.",
            previewKey = "interior_viz",
            defaultProjectType = ProjectTypeOption.ARCHITECTURE,
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.EXTERIOR_VIZ,
            category = ProjectBrowserCategory.ARCHITECTURE,
            name = "Exterior Visualization",
            shortDescription = "Daylight site & GIS landscape preset (not yet available).",
            fullDescription = "Requires GIS/photogrammetry terrain ingestion and calibrated architectural sun-study presets, not yet available in ASTA 0.11.",
            supportedFeatures = listOf("Planned Feature"),
            compatibility = "Unavailable in ASTA 0.11",
            isAvailable = false,
            unavailableReason = "GIS terrain import and calibrated architectural sun-study presets are not yet implemented.",
            previewKey = "exterior_viz",
            defaultProjectType = ProjectTypeOption.ARCHITECTURE,
        ),

        // ==================== FILM & VIDEO ====================
        ProjectTemplateDef(
            id = ProjectTemplateId.CINEMATIC,
            category = ProjectBrowserCategory.FILM_VIDEO,
            name = "Cinematic",
            shortDescription = "Lighting stage with three-point rig, camera actor, and animation timeline.",
            fullDescription = "Creates a studio-style lighting stage with a dedicated CAMERA actor, Directional Key light, Point Fill light, Spot Rim light, Sky Atmosphere, Height Fog, and hero staging geometry ready for keyframe animation.",
            supportedFeatures = listOf("3-Point Lighting", "Camera Actor", "Shadow Mapping", "Keyframe Timeline"),
            compatibility = "ASTA 0.11 · Renderer + Anim 0.6 · OpenGL ES 3.0",
            isAvailable = true,
            previewKey = "cinematic",
            defaultMapName = "CinematicStage",
            defaultProjectType = ProjectTypeOption.FILM_VIDEO,
            defaultStarterContent = true,
            defaultLighting = true,
            defaultCharacter = false,
            defaultEnvironment = true,
            nativeScenePreset = "cinematic",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.VIRTUAL_PRODUCTION,
            category = ProjectBrowserCategory.FILM_VIDEO,
            name = "Virtual Production",
            shortDescription = "ICVFX LED volume & Live Link camera tracking (not yet available).",
            fullDescription = "Requires DMX lighting control, Live Link real-time camera tracking, and nDisplay multi-frustum synchronization, which are not implemented on Android.",
            supportedFeatures = listOf("Planned Feature"),
            compatibility = "Unavailable in ASTA 0.11",
            isAvailable = false,
            unavailableReason = "DMX control, Live Link camera tracking, and LED volume synchronization are not implemented.",
            previewKey = "virtual_prod",
            defaultProjectType = ProjectTypeOption.FILM_VIDEO,
        ),

        // ==================== OTHER ====================
        ProjectTemplateDef(
            id = ProjectTemplateId.EMPTY_PROJECT,
            category = ProjectBrowserCategory.OTHER,
            name = "Empty Project",
            shortDescription = "Bare minimum project with only a floor plane and directional light.",
            fullDescription = "Creates the smallest valid ASTA project without starter content, extra props, or character rigs — ideal for building scenes from scratch or importing GLB/GLTF assets.",
            supportedFeatures = listOf("Minimal Scene", "GLTF/GLB Ready", "OpenGL ES 3.0", "Fast Init"),
            compatibility = "ASTA 0.11 · v9/v10 Scenes · Android API 24+",
            isAvailable = true,
            previewKey = "empty",
            defaultMapName = "EmptyLevel",
            defaultProjectType = ProjectTypeOption.CUSTOM,
            defaultBlueprintSupport = false,
            defaultCppSupport = false,
            defaultStarterContent = false,
            defaultLighting = true,
            defaultCharacter = false,
            defaultEnvironment = false,
            supportsCharacterToggle = false,
            supportsEnvironmentToggle = true,
            nativeScenePreset = "empty",
        ),
        ProjectTemplateDef(
            id = ProjectTemplateId.CUSTOM_TEMPLATE,
            category = ProjectBrowserCategory.OTHER,
            name = "Custom Template",
            shortDescription = "Load a user-authored .astatpl package (not yet available).",
            fullDescription = "Custom template packaging and importing (.astatpl archive format) is scheduled for a future release.",
            supportedFeatures = listOf("Planned Feature"),
            compatibility = "Unavailable in ASTA 0.11",
            isAvailable = false,
            unavailableReason = "User-authored project template packaging (.astatpl) is not yet implemented.",
            previewKey = "custom",
            defaultProjectType = ProjectTypeOption.CUSTOM,
        ),
    )

    fun byId(id: ProjectTemplateId): ProjectTemplateDef =
        all.firstOrNull { it.id == id } ?: all.first()

    fun byIdCode(code: String): ProjectTemplateDef =
        all.firstOrNull { it.id.code.equals(code, ignoreCase = true) } ?: all.first()

    fun forCategory(category: ProjectBrowserCategory): List<ProjectTemplateDef> =
        if (category == ProjectBrowserCategory.RECENT) emptyList()
        else all.filter { it.category == category }

    fun availableTemplates(): List<ProjectTemplateDef> = all.filter { it.isAvailable }
    fun unavailableTemplates(): List<ProjectTemplateDef> = all.filter { !it.isAvailable }
}
