package com.example.engine

enum class ProjectionMode(val nativeValue: Int, val label: String) {
    PERSPECTIVE(0, "Perspective"),
    ORTHOGRAPHIC(1, "Ortho"),
}

enum class CameraViewPreset(val nativeValue: Int, val label: String) {
    PERSPECTIVE(0, "Persp"),
    TOP(1, "Top"),
    FRONT(2, "Front"),
    SIDE(3, "Side"),
}

enum class GizmoAxisLock(val nativeValue: Int, val label: String) {
    FREE(0, "All"),
    X(1, "X"),
    Y(2, "Y"),
    Z(3, "Z"),
}

enum class TransformTool(val nativeValue: Int, val label: String) {
    SELECT(0, "Select"),
    TRANSLATE(1, "Move"),
    ROTATE(2, "Rotate"),
    SCALE(3, "Scale"),
}

enum class RenderMode(val nativeValue: Int, val label: String) {
    LIT(0, "Lit"),
    UNLIT(1, "Unlit"),
    WIREFRAME(2, "Wire"),
    LIT_WIRE(3, "Lit+Wire"),
    DETAIL_LIGHTING(4, "Detail"),
    MATERIAL_PREVIEW(5, "Mat Preview"),
}

enum class ShadowQuality(val resolution: Int, val label: String) {
    OFF(0, "Off"),
    LOW(512, "Low"),
    MEDIUM(1024, "Med"),
    HIGH(2048, "High"),
}

enum class CollisionShapeUi(val nativeValue: Int, val label: String) {
    BOX(0, "Box"),
    SPHERE(1, "Sphere"),
    AABB(2, "AABB");

    companion object {
        fun fromNative(value: Int): CollisionShapeUi = entries.firstOrNull { it.nativeValue == value } ?: BOX
    }
}

enum class VehicleCameraModeUi(val nativeValue: Int, val label: String) {
    EDITOR_ORBIT(0, "Orbit"),
    THIRD_PERSON(1, "Chase"),
    FIRST_PERSON(2, "Hood");

    companion object {
        fun fromNative(value: Int): VehicleCameraModeUi =
            entries.firstOrNull { it.nativeValue == value } ?: EDITOR_ORBIT
    }
}

enum class CharacterCameraModeUi(val nativeValue: Int, val label: String) {
    THIRD_PERSON(0, "3rd Person"),
    FIRST_PERSON(1, "1st Person"),
    FREE(2, "Free");

    companion object {
        fun fromNative(value: Int): CharacterCameraModeUi =
            entries.firstOrNull { it.nativeValue == value } ?: THIRD_PERSON
    }
}

data class MobileControlsConfig(
    val joystickOffsetX: Float = 0f,
    val joystickOffsetY: Float = 0f,
    val joystickScale: Float = 1.0f,
    val actionsOffsetX: Float = 0f,
    val actionsOffsetY: Float = 0f,
    val actionsScale: Float = 1.0f,
    val opacity: Float = 0.90f,
)

enum class AnimInterpModeUi(val nativeValue: Int, val label: String) {
    LINEAR(0, "Linear"),
    STEP(1, "Step"),
    CUBIC(2, "Cubic");

    companion object {
        fun fromNative(value: Int): AnimInterpModeUi =
            entries.firstOrNull { it.nativeValue == value } ?: LINEAR
    }
}

enum class AnimStateUi(val nativeValue: Int, val label: String) {
    IDLE(0, "Idle"),
    WALK(1, "Walk"),
    RUN(2, "Run"),
    ACTION(3, "Action");

    companion object {
        fun fromNative(value: Int): AnimStateUi =
            entries.firstOrNull { it.nativeValue == value } ?: IDLE
    }
}

enum class ComponentTypeUi(val nativeValue: Int, val label: String, val badge: String) {
    STATIC_MESH(0, "Static Mesh", "Mesh"),
    CAMERA(1, "Camera", "Cam"),
    LIGHT(2, "Light", "Light"),
    AUDIO(3, "Audio", "Audio"),
    COLLISION(4, "Collision", "Col"),
    PHYSICS(5, "Physics", "Phys"),
    CHARACTER(6, "Character", "Char"),
    MOVEMENT(7, "Movement", "Move");

    companion object {
        fun fromNative(value: Int): ComponentTypeUi =
            entries.firstOrNull { it.nativeValue == value } ?: STATIC_MESH
    }
}

enum class LightKindUi(val nativeValue: Int, val label: String) {
    DIRECTIONAL(0, "Directional"),
    POINT(1, "Point"),
    SPOT(2, "Spot");

    companion object {
        fun fromNative(value: Int): LightKindUi =
            entries.firstOrNull { it.nativeValue == value } ?: POINT
    }
}

enum class ActorMobility(val label: String) {
    STATIC("Static"),
    STATIONARY("Stationary"),
    MOVABLE("Movable");

    companion object {
        fun fromName(raw: String?): ActorMobility =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) } ?: MOVABLE
    }
}

enum class EditorWindowId(val title: String, val defaultDock: DockSlot) {
    VIEWPORT("Viewport", DockSlot.CENTER),
    WORLD_OUTLINER("World Outliner", DockSlot.RIGHT_TOP),
    DETAILS("Details", DockSlot.RIGHT_BOTTOM),
    CONTENT_BROWSER("Content Browser", DockSlot.BOTTOM),
    MATERIAL_EDITOR("Material Editor", DockSlot.BOTTOM),
    BLUEPRINT_EDITOR("Blueprint Editor", DockSlot.BOTTOM),
    ANIMATION_EDITOR("Animation", DockSlot.BOTTOM),
    SKELETON_EDITOR("Skeleton", DockSlot.BOTTOM),
    OUTPUT_LOG("Output Log", DockSlot.BOTTOM),
    CONSOLE("Console", DockSlot.BOTTOM),
}

enum class DockSlot {
    CENTER,
    RIGHT_TOP,
    RIGHT_BOTTOM,
    BOTTOM,
    FLOAT,
}

data class WindowConfigUi(
    val windowId: EditorWindowId,
    val isOpen: Boolean = true,
    val dockSlot: DockSlot = windowId.defaultDock,
    val order: Int = windowId.ordinal,
)

data class SnapSettingsUi(
    val gridSnapEnabled: Boolean = false,
    val gridSnapSize: Float = 0.5f,
    val rotSnapEnabled: Boolean = false,
    val rotSnapDeg: Float = 15f,
    val scaleSnapEnabled: Boolean = false,
    val scaleSnapStep: Float = 0.25f,
    val localSpace: Boolean = false,
)

enum class EntityType(val nativeValue: Int, val label: String) {
    GROUP(0, "Folder"),
    CUBE(1, "Cube"),
    SPHERE(2, "Sphere"),
    PLANE(3, "Plane"),
    CYLINDER(4, "Cylinder"),
    CONE(5, "Cone"),
    CUSTOM_MESH(6, "Mesh"),
    DIRECTIONAL_LIGHT(7, "Directional"),
    POINT_LIGHT(8, "Point Light"),
    SPOT_LIGHT(9, "Spot Light"),
    SKINNED_MESH(10, "Character"),
    SKY_ATMOSPHERE(11, "SkyAtmosphere"),
    VOLUMETRIC_CLOUD(12, "VolumetricCloud"),
    EXPONENTIAL_HEIGHT_FOG(13, "ExponentialHeightFog"),
    SKY_LIGHT(14, "SkyLight"),
    PLAYER_START(15, "PlayerStart"),
    CAPSULE(16, "Capsule");

    val isLight: Boolean
        get() = this == DIRECTIONAL_LIGHT || this == POINT_LIGHT || this == SPOT_LIGHT

    val isMesh: Boolean
        get() = this == CUBE || this == SPHERE || this == PLANE ||
            this == CYLINDER || this == CONE || this == CAPSULE ||
            this == CUSTOM_MESH || this == SKINNED_MESH

    val isEnvironment: Boolean
        get() = this == SKY_ATMOSPHERE || this == VOLUMETRIC_CLOUD ||
            this == EXPONENTIAL_HEIGHT_FOG || this == SKY_LIGHT || this == PLAYER_START

    companion object {
        fun fromNative(value: Int): EntityType = entries.firstOrNull { it.nativeValue == value } ?: CUBE
    }
}

enum class EngineLifecycleState(val nativeValue: Int) {
    UNINITIALIZED(0),
    INITIALIZED(1),
    RUNNING(2),
    PAUSED(3),
    DESTROYED(4);

    companion object {
        fun fromNative(value: Int): EngineLifecycleState = entries.firstOrNull { it.nativeValue == value } ?: UNINITIALIZED
    }
}

data class Vec3Data(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f)

data class SkyAtmosphereUi(
    val zenithColor: Vec3Data = Vec3Data(0.13f, 0.35f, 0.74f),
    val horizonColor: Vec3Data = Vec3Data(0.48f, 0.67f, 0.89f),
    val rayleighScatter: Float = 1.0f,
    val mieScatter: Float = 0.95f,
    val sunDiscSize: Float = 1.0f,
    val sunGlowIntensity: Float = 1.35f,
)

data class VolumetricCloudUi(
    val coverage: Float = 0.52f,
    val density: Float = 0.92f,
    val altitude: Float = 1.80f,
    val cloudScale: Float = 1.0f,
    val windSpeed: Float = 0.016f,
)

data class ExponentialHeightFogUi(
    val fogColor: Vec3Data = Vec3Data(0.54f, 0.71f, 0.90f),
    val density: Float = 0.0022f,
    val startDistance: Float = 16.0f,
    val horizonFalloff: Float = 0.42f,
)

data class EnvironmentStateUi(
    val sky: SkyAtmosphereUi = SkyAtmosphereUi(),
    val clouds: VolumetricCloudUi = VolumetricCloudUi(),
    val fog: ExponentialHeightFogUi = ExponentialHeightFogUi(),
)

data class AnimClipUi(
    val id: Int,
    val name: String,
    val durationSec: Float = 1f,
    val loop: Boolean = true,
    val isObjectClip: Boolean = false,
    val boneChannels: Int = 0,
    val keyframeCount: Int = 0,
    val eventCount: Int = 0,
)

data class BoneUi(
    val index: Int,
    val parentIndex: Int,
    val name: String,
    val bindPosition: Vec3Data = Vec3Data(),
)

data class KeyframeUi(
    val timeSec: Float,
    val interp: AnimInterpModeUi = AnimInterpModeUi.LINEAR,
    val position: Vec3Data = Vec3Data(),
    val rotation: Vec3Data = Vec3Data(),
    val scale: Vec3Data = Vec3Data(1f, 1f, 1f),
)

data class CustomAnimClipData(
    val name: String,
    val durationSec: Float,
    val loop: Boolean = true,
    val keyframes: List<KeyframeUi> = emptyList(),
)

data class SceneEntityUi(
    val id: Int,
    val parentId: Int,
    val name: String,
    val type: EntityType,
    val visible: Boolean = true,
    val castShadows: Boolean = true,
    val receiveShadows: Boolean = true,
    val materialId: Int = 1,
    val autoRotate: Boolean = false,
    val position: Vec3Data = Vec3Data(),
    val rotation: Vec3Data = Vec3Data(),
    val scale: Vec3Data = Vec3Data(1f, 1f, 1f),
    val lightColor: Vec3Data = Vec3Data(1f, 0.96f, 0.9f),
    val lightIntensity: Float = 2.4f,
    val lightRange: Float = 10f,
    val lightInnerCone: Float = 18f,
    val lightOuterCone: Float = 32f,
    val lightCastShadows: Boolean = true,
    // ASTA 0.4 Physics & Collision fields
    val physicsEnabled: Boolean = false,
    val mass: Float = 1.0f,
    val density: Float = 1.0f,
    val gravityEnabled: Boolean = true,
    val isStatic: Boolean = false,
    val isKinematic: Boolean = false,
    val collisionEnabled: Boolean = true,
    val collisionShape: CollisionShapeUi = CollisionShapeUi.BOX,
    val isGrounded: Boolean = false,
    // ASTA 0.5 Vehicle Physics & Driving fields
    val vehicleEnabled: Boolean = false,
    val vehicleMass: Float = 1250.0f,
    val engineForce: Float = 5600.0f,
    val brakeForce: Float = 8500.0f,
    val maxSteerAngleDeg: Float = 32.0f,
    val maxSpeedKmh: Float = 120.0f,
    val gearCount: Int = 5,
    val wheelRadius: Float = 0.36f,
    val suspensionStrength: Float = 28000.0f,
    val suspensionDamping: Float = 4200.0f,
    val vehicleGear: Int = 1,
    // ASTA 0.6 Advanced Animation fields
    val animEnabled: Boolean = false,
    val animSkeletonId: Int = 0,
    val animClipId: Int = 0,
    val animSecondaryClipId: Int = 0,
    val animBlendWeight: Float = 0f,
    val animPlaybackSpeed: Float = 1f,
    val animTimeSec: Float = 0f,
    val animPlaying: Boolean = false,
    val animLoop: Boolean = true,
    val animUseStateMachine: Boolean = false,
    val animStateSpeedParam: Float = 0f,
    val animBindToVehicle: Boolean = false,
    // UE Editor Overhaul Dynamic Components & Character Controller
    val hasStaticMeshComponent: Boolean = type.isMesh,
    val hasLightComponent: Boolean = type.isLight,
    val lightKind: LightKindUi = when (type) {
        EntityType.DIRECTIONAL_LIGHT -> LightKindUi.DIRECTIONAL
        EntityType.SPOT_LIGHT -> LightKindUi.SPOT
        else -> LightKindUi.POINT
    },
    val cameraEnabled: Boolean = false,
    val cameraFovDeg: Float = 60f,
    val cameraActivePreview: Boolean = false,
    val audioEnabled: Boolean = false,
    val audioClipPath: String = "Content/Audio/Ambient_Wind.wav",
    val audioVolume: Float = 1f,
    val audioLoop: Boolean = true,
    val audioSpatial3D: Boolean = true,
    val audioMaxDistance: Float = 18f,
    val audioPlaying: Boolean = false,
    val characterEnabled: Boolean = false,
    val characterMoveSpeed: Float = 4.4f,
    val characterRunMult: Float = 1.65f,
    val characterCrouchSpeedMult: Float = 0.55f,
    val characterJumpVel: Float = 5.8f,
    val characterCapsuleRadius: Float = 0.38f,
    val characterCapsuleHeight: Float = 1.78f,
    val characterCrouchHeight: Float = 1.05f,
    val characterGravityScale: Float = 1.0f,
    val characterFollowCam: Boolean = true,
    val characterCameraMode: CharacterCameraModeUi = CharacterCameraModeUi.THIRD_PERSON,
    val characterCameraCollision: Boolean = true,
    val characterFollowDistance: Float = 4.4f,
    val characterFollowHeight: Float = 1.75f,
    val characterCrouching: Boolean = false,
    // ASTA 0.9 Character Creator & Customization Refs
    val characterMeshRef: String = "",
    val characterSkeletonRef: String = "Skel_Humanoid12",
    val characterAnimBlueprintRef: String = "ABP_Humanoid_Default",
    val characterHiddenParts: Set<String> = emptySet(),
    val characterAvailableParts: List<String> = emptyList(),
    val characterMaterialSlotRefs: Map<String, String> = emptyMap(),
    // ASTA 0.11 Realistic Human Character System
    val characterBodyType: String = "UNSPECIFIED",
    val characterClothingRef: String = "",
    val characterHairRef: String = "",
    val characterHeadRef: String = "",
    val characterBodyRef: String = "",
    val characterMorphTargetNames: List<String> = emptyList(),
    val characterMorphTargetWeights: Map<String, Float> = emptyMap(),
    val characterRootMotion: Boolean = false,
    val characterLodLevel: Int = 0,
    val characterThumbnailPath: String = "",
    val movementEnabled: Boolean = false,
    val movementLinearSpeed: Float = 2.0f,
    val movementRotateY: Float = 25f,
    // Editor Upgrade: lock state & actor mobility
    val locked: Boolean = false,
    val mobility: ActorMobility = ActorMobility.MOVABLE,
    // ASTA 0.11 Imported GLB/GLTF Asset Metadata
    val meshAssetRef: String = "",
    val meshPartRole: String = "",
    val isImportedAsset: Boolean = false,
) {
    fun effectiveMobility(): ActorMobility = when {
        isStatic -> ActorMobility.STATIC
        isKinematic -> ActorMobility.STATIONARY
        else -> mobility
    }

    fun attachedComponents(): List<ComponentTypeUi> = buildList {
        if (hasStaticMeshComponent) add(ComponentTypeUi.STATIC_MESH)
        if (cameraEnabled) add(ComponentTypeUi.CAMERA)
        if (hasLightComponent) add(ComponentTypeUi.LIGHT)
        if (audioEnabled) add(ComponentTypeUi.AUDIO)
        if (collisionEnabled && (physicsEnabled || type.isMesh || characterEnabled)) add(ComponentTypeUi.COLLISION)
        if (physicsEnabled) add(ComponentTypeUi.PHYSICS)
        if (characterEnabled) add(ComponentTypeUi.CHARACTER)
        if (movementEnabled) add(ComponentTypeUi.MOVEMENT)
    }
}

data class MaterialUi(
    val id: Int,
    val name: String,
    val baseColor: Vec3Data = Vec3Data(0.75f, 0.8f, 0.88f),
    val metallic: Float = 0.25f,
    val roughness: Float = 0.42f,
    val normalStrength: Float = 1f,
    val emissive: Vec3Data = Vec3Data(0f, 0f, 0f),
    val albedoTextureId: Int = 0,
    val normalTextureId: Int = 0,
    val metallicRoughnessTextureId: Int = 0,
    val occlusionTextureId: Int = 0,
    val emissiveTextureId: Int = 0,
    val useCheckerPattern: Boolean = false,
    val uvTiling: Float = 1f,
    val alpha: Float = 1f,
    val alphaCutoff: Float = 0f,
    val doubleSided: Boolean = false,
)

data class EngineTelemetrySnapshot(
    val fps: Float = 0f,
    val frameTimeMs: Float = 0f,
    val drawCalls: Int = 0,
    val triangles: Int = 0,
    val lines: Int = 0,
    val lightCount: Int = 0,
    val shadowMapSize: Int = 1024,
    val selectedEntityId: Int = 0,
    val isPlaying: Boolean = false,
    val viewportWidth: Int = 0,
    val viewportHeight: Int = 0,
    val engineState: EngineLifecycleState = EngineLifecycleState.UNINITIALIZED,
    val cameraYawDeg: Float = 38f,
    val cameraPitchDeg: Float = 26f,
    val cameraDistance: Float = 8.4f,
    val gpuRenderer: String = "OpenGL ES 3.0",
    val glVersion: String = "OpenGL ES 3.0",
    val glErrorCount: Int = 0,
    val lastGlError: Int = 0,
    val textureCount: Int = 0,
    // ASTA 0.3 Advanced Engine Core metrics
    val visibleObjects: Int = 0,
    val culledObjects: Int = 0,
    val batchCount: Int = 0,
    val instancedObjects: Int = 0,
    val cpuFrameTimeMs: Float = 0f,
    val gpuFrameTimeMs: Float = -1f, // -1f = GL_EXT_disjoint_timer_query unsupported or disjoint
    val gpuMemoryKb: Int = 0,
    val assetCacheHits: Int = 0,
    val dirtyTransformUpdates: Int = 0,
    // ASTA 0.4 Physics & World metrics
    val physicsBodies: Int = 0,
    val activePhysicsBodies: Int = 0,
    val collisionCount: Int = 0,
    val physicsSubsteps: Int = 0,
    val physicsStepMs: Float = 0f,
    val spatialCells: Int = 0,
    val terrainEnabled: Boolean = false,
    // ASTA 0.5 Vehicle Physics & Driving metrics
    val vehicleCount: Int = 0,
    val activeVehicleId: Int = 0,
    val vehicleSpeedKmh: Float = 0f,
    val vehicleGear: Int = 1,
    val vehicleRpm: Float = 850f,
    val vehicleSteerDeg: Float = 0f,
    val vehicleGroundedWheels: Int = 0,
    val vehicleCameraMode: VehicleCameraModeUi = VehicleCameraModeUi.EDITOR_ORBIT,
    val vehicleStepMs: Float = 0f,
    // ASTA 0.6 Advanced Animation metrics
    val animatedEntities: Int = 0,
    val skinnedMeshes: Int = 0,
    val animClipCount: Int = 0,
    val animSkeletonCount: Int = 0,
    val activeAnimBones: Int = 0,
    val animPlayheadSec: Float = 0f,
    val animDurationSec: Float = 1f,
    val animStateId: AnimStateUi = AnimStateUi.IDLE,
    val animBlendWeight: Float = 0f,
    val animStepMs: Float = 0f,
    // UE Overhaul Telemetry
    val simPaused: Boolean = false,
    val multiSelectCount: Int = 0,
    val activeCharSpeed: Float = 0f,
    val activeCharGrounded: Boolean = false,
    val activeCharCrouching: Boolean = false,
    val activeCharCameraMode: CharacterCameraModeUi = CharacterCameraModeUi.THIRD_PERSON,
    val cameraComponentCount: Int = 0,
    val audioComponentCount: Int = 0,
    // ASTA 1.0 Telemetry
    val waterEnabled: Boolean = false,
    val foliageInstanceCount: Int = 0,
    val exposureEV: Float = 0f,
)

data class PerformanceStatsUi(
    val liveFps: Float = 0f,
    val liveFrameTimeMs: Float = 0f,
    val avgFps: Float = 0f,
    val minFps: Float = 0f,
    val peakFps: Float = 0f,
    val sampleCount: Int = 0,
    val elapsedSec: Float = 0f,
    val javaHeapUsedMb: Float = 0f,
    val javaHeapMaxMb: Float = 0f,
    val nativeHeapMb: Float = 0f,
    val surfaceCreatedCount: Int = 0,
    val surfaceDestroyedCount: Int = 0,
    val eglErrorCount: Int = 0,
    val lastReportPath: String? = null,
)

enum class AssetCategory(val folderName: String) {
    ASSETS("Assets"),
    MESHES("Meshes"),
    MATERIALS("Materials"),
    TEXTURES("Textures"),
    MODELS("Models"),
    ANIMATIONS("Animations"),
    AUDIO("Audio"),
    BLUEPRINTS("Blueprints"),
    SCENES("Scenes"),
}

data class AssetEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val extension: String,
    val sizeBytes: Long,
)

data class OutputLogEntryUi(
    val id: Long,
    val timestamp: String,
    val level: String, // INFO, WARN, ERR, CMD
    val source: String,
    val message: String,
)

data class SceneUndoSnapshot(
    val entities: List<SceneEntityUi>,
    val materials: List<MaterialUi>,
    val selectedEntityId: Int,
    val multiSelectIds: Set<Int> = emptySet(),
    val customClips: List<CustomAnimClipData> = emptyList(),
    val entityCustomClipNames: Map<Int, String> = emptyMap(),
    val environment: EnvironmentStateUi = EnvironmentStateUi(),
)

enum class EditorDialogType {
    NONE,
    SETTINGS,
    EDITOR_PREFERENCES,
    SAVE_SCENE,
    OPEN_SCENE,
    CREATE_FOLDER,
    CREATE_MATERIAL,
    RENAME_ASSET,
    RENAME_ENTITY,
    CONFIRM_DELETE_ENTITY,
    CONFIRM_DELETE_ASSET,
    ASSET_PREVIEW,
    PROJECT_BACKUP_RECOVER,
    BUILD_REPORT,
    PERF_MONITOR,
    DIAGNOSTICS,
    STRESS_VALIDATION,
    DOCUMENTATION,
    TUTORIALS,
    ABOUT_ENGINE,
    HELP,
}

enum class GameResolutionProfile(val label: String, val width: Int, val height: Int, val aspectDesc: String) {
    PC_1080P("PC Desktop (1920x1080)", 1920, 1080, "16:9"),
    PC_4K("PC High-End (3840x2160)", 3840, 2160, "16:9"),
    TABLET_LANDSCAPE("Tablet Landscape (1280x800)", 1280, 800, "16:10"),
    MOBILE_PORTRAIT("Mobile Portrait (1080x2340)", 1080, 2340, "19.5:9"),
    RETRO_4_3("Retro Display (1024x768)", 1024, 768, "4:3"),
    CUSTOM_HD("Custom HD (1280x720)", 1280, 720, "16:9");
}

data class EditorUiState(
    val telemetry: EngineTelemetrySnapshot = EngineTelemetrySnapshot(),
    val entities: List<SceneEntityUi> = emptyList(),
    val materials: List<MaterialUi> = emptyList(),
    val selectedEntityId: Int = 0,
    val multiSelectIds: Set<Int> = emptySet(),
    val multiSelectMode: Boolean = false,
    val outlinerSearch: String = "",
    val projectionMode: ProjectionMode = ProjectionMode.PERSPECTIVE,
    val cameraPreset: CameraViewPreset = CameraViewPreset.PERSPECTIVE,
    val transformTool: TransformTool = TransformTool.SELECT,
    val gizmoAxisLock: GizmoAxisLock = GizmoAxisLock.FREE,
    val renderMode: RenderMode = RenderMode.LIT,
    val shadowQuality: ShadowQuality = ShadowQuality.MEDIUM,
    val snapSettings: SnapSettingsUi = SnapSettingsUi(),
    val ambientColor: Vec3Data = Vec3Data(0.58f, 0.72f, 0.90f),
    val ambientIntensity: Float = 0.62f,
    val environment: EnvironmentStateUi = EnvironmentStateUi(),
    val showGrid: Boolean = true,
    val showAxes: Boolean = true,
    val showGizmos: Boolean = true,
    val showRightPanel: Boolean = true,
    val showBottomPanel: Boolean = true,
    val showStatsOverlay: Boolean = true,
    val frustumCullingEnabled: Boolean = true,
    val batchingEnabled: Boolean = true,
    val physicsDebugVisible: Boolean = false,
    val vehicleDebugVisible: Boolean = false,
    val skeletonDebugVisible: Boolean = true,
    val terrainEnabled: Boolean = false,
    val vehicleCameraMode: VehicleCameraModeUi = VehicleCameraModeUi.THIRD_PERSON,
    val vehicleCameraDistance: Float = 6.2f,
    val vehicleCameraHeight: Float = 2.15f,
    val lastRaycastInfo: String = "",
    val isViewportMaximized: Boolean = false,
    val isPlaying: Boolean = false,
    val simPaused: Boolean = false,
    val currentSceneName: String = "Untitled",
    val rightPanelWidthDp: Float = 300f,
    val bottomPanelHeightDp: Float = 178f,
    val outlinerWeight: Float = 0.42f,
    val detailsTab: Int = 0, // 0=Object, 1=Material, 2=Lighting
    val bottomDockTab: Int = 0, // 0=Content Browser, 1=Animation, 2=Skeleton, 3=Material Editor, 4=Blueprint Editor, 5=Output Log, 6=Console
    val currentFolder: String = "Content",
    val assetFolders: List<String> = emptyList(),
    val assetEntries: List<AssetEntry> = emptyList(),
    val assetSearchQuery: String = "",
    val assetTypeFilter: String = "All",
    val selectedAssetPath: String? = null,
    val selectedAssetMeta: AssetRecordUi? = null,
    val assetRegistryRecords: List<AssetRecordUi> = emptyList(),
    val draggingAssetPath: String? = null,
    val uploadedTextures: Map<Int, String> = emptyMap(),
    val animClips: List<AnimClipUi> = emptyList(),
    val skeletonBones: List<BoneUi> = emptyList(),
    val entityKeyframes: List<KeyframeUi> = emptyList(),
    val recentAnimEvents: String = "",
    val selectedInterpMode: AnimInterpModeUi = AnimInterpModeUi.LINEAR,
    val blueprintAssets: List<BlueprintAssetUi> = emptyList(),
    val selectedBlueprintId: String = "",
    val outputLogs: List<OutputLogEntryUi> = emptyList(),
    val consoleHistory: List<String> = emptyList(),
    val windowConfigs: List<WindowConfigUi> = EditorWindowId.entries.map { WindowConfigUi(it) },
    val floatingWindowId: EditorWindowId? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusMessage: String = "ASTA ENGINE 1.0 Ready",
    val activeDialog: EditorDialogType = EditorDialogType.NONE,
    val buildReportText: String = "",
    val diagnosticsText: String = "",
    val perfStats: PerformanceStatsUi = PerformanceStatsUi(),
    val stressState: StressValidationState = StressValidationState(),
    val gles3Supported: Boolean = true,
    val isInLauncher: Boolean = true,
    val launcherTab: LauncherTab = LauncherTab.LIBRARY,
    val projects: List<ProjectItem> = emptyList(),
    val newsItems: List<NewsItemUi> = emptyList(),
    val selectedNewsItem: NewsItemUi? = null,
    val showAllNewsView: Boolean = false,
    val showNewsEditorDialog: Boolean = false,
    val editingNewsItem: NewsItemUi? = null,
    val deletingNewsItem: NewsItemUi? = null,
    val selectedNewsCategoryFilter: NewsCategory? = null,
    val newsSyncStatus: String = "Local · Firebase Ready",
    val isSyncingNews: Boolean = false,
    val samplesList: List<SampleProjectItem> = emptyList(),
    val sampleDownloadStates: Map<String, SampleDownloadState> = emptyMap(),
    val selectedSampleDetail: SampleProjectItem? = null,
    val sampleSearchQuery: String = "",
    val selectedSampleCategory: SampleCategory? = null,
    val createProjectFromSampleTarget: SampleProjectItem? = null,
    val isCreatingSampleProject: Boolean = false,
    val marketplaceItems: List<MarketplaceItemUi> = emptyList(),
    val downloadsList: List<DownloadItemUi> = emptyList(),
    val launcherSettings: LauncherSettingsUi = LauncherSettingsUi(),
    val activeSettingsSection: SettingsSection = SettingsSection.GENERAL,
    val downloadCacheBytes: Long = 0L,
    val storageStats: StorageStatsInfo = StorageStatsInfo(0L, 0L),
    val isCheckingEngineUpdates: Boolean = false,
    val activeToastNotification: LauncherNotificationUi? = null,
    val notificationHistory: List<LauncherNotificationUi> = emptyList(),
    val showExitConfirmationDialog: Boolean = false,
    val showNewProjectDialog: Boolean = false,
    val showImportProjectDialog: Boolean = false,
    val deletingProject: ProjectItem? = null,
    // ASTA 0.11 Professional Project Browser
    val showProjectBrowser: Boolean = false,
    val showOpenProjectDialog: Boolean = false,
    val projectBrowserDraft: ProjectBrowserDraft = ProjectBrowserDraft(),
    val projectBrowserValidation: ProjectValidationResult = ProjectValidationResult(isValid = false),
    val projectBrowserHistoryStack: List<ProjectBrowserCategory> = emptyList(),
    val isCreatingProject: Boolean = false,
    val projectCreationProgress: Float = 0f,
    val projectCreationStage: String = "",
    val projectBrowserError: String? = null,
    val projectsRootPath: String = "",
    val selectedExistingProjectId: String? = null,
    val editingProjectSettingsTarget: ProjectItem? = null,
    val renamingProjectTarget: ProjectItem? = null,
    val duplicatingProjectTarget: ProjectItem? = null,
    val inspectingProjectFolderTarget: ProjectItem? = null,
    val inspectedProjectTree: List<String> = emptyList(),
    val deleteProjectFromDiskOption: Boolean = true,
    val myProjectsSearchQuery: String = "",
    val myProjectsSortMode: ProjectSortMode = ProjectSortMode.DATE_NEWEST,
    val myProjectsVersionFilter: String = "All",
    val myProjectsViewMode: ProjectViewMode = ProjectViewMode.GRID,
    val activeProjectItem: ProjectItem? = null,
    val gameResolution: GameResolutionProfile = GameResolutionProfile.PC_1080P,
    val showGameResolutionMenu: Boolean = false,
    val isGamePreviewMode: Boolean = false,
    val showOutlinerPanel: Boolean = true,
    val showDetailsPanel: Boolean = true,
    val showPlaceActorsPanel: Boolean = false,
    val placeActorsCategory: String = "Basic",
    // Editor Upgrade: clipboard, lighting toggle, save/backup/autosave, delete confirmation, preview & history
    val clipboardEntities: List<SceneEntityUi> = emptyList(),
    val clipboardIsCut: Boolean = false,
    val clipboardAssetPath: String? = null,
    val clipboardAssetIsCut: Boolean = false,
    val lightingEnabled: Boolean = true,
    val savedAmbientIntensityBeforeMute: Float = 0.62f,
    val autoSaveEnabled: Boolean = true,
    val lastAutoSaveTimeMs: Long = 0L,
    val isDirty: Boolean = false,
    val recentSceneFiles: List<String> = emptyList(),
    val projectBackups: List<String> = emptyList(),
    val pendingDeleteEntityIds: List<Int> = emptyList(),
    val pendingDeleteAssetPath: String? = null,
    val previewAssetEntry: AssetEntry? = null,
    val previewAssetText: String = "",
    val consoleCommandHistory: List<String> = emptyList(),
    val activeLayoutPreset: String = "Default",
    val folderNavBackStack: List<String> = emptyList(),
    val folderNavForwardStack: List<String> = emptyList(),
    val mobileControlsConfig: MobileControlsConfig = MobileControlsConfig(),
    val editingMobileControls: Boolean = false,
    // ASTA 0.9 Character Creator & Animation Studio
    val characterStudioMode: CharacterStudioMode = CharacterStudioMode.NONE,
    val characterAssets: List<CharacterAssetDef> = emptyList(),
    val skeletonAssets: List<SkeletonAssetDef> = listOf(SkeletonAssetDef.defaultHumanoid12()),
    val animBlueprints: List<AnimBlueprintDef> = listOf(AnimBlueprintDef.defaultHumanoid()),
    val selectedAnimBlueprintId: String = "ABP_Humanoid_Default",
    val selectedSkeletonAssetId: String = "Skel_Humanoid12",
    val selectedBoneIndex: Int = -1,
    val boneOverridesByEntity: Map<Int, Map<Int, BoneTransformOverrideUi>> = emptyMap(),
    val retargetConfigs: List<RetargetConfigDef> = emptyList(),
    val studioLoadingMessage: String = "",
    val studioLastError: String = "",
    // ASTA 1.0 World, Landscape, Foliage, Water, Environment, Audio, Settings & Build
    val worldStudioMode: WorldStudioMode = WorldStudioMode.NONE,
    val landscapeState: LandscapeStateUi = LandscapeStateUi(),
    val foliageState: FoliageStateUi = FoliageStateUi(),
    val waterState: WaterStateUi = WaterStateUi(),
    val envLighting: EnvironmentLightingUi = EnvironmentLightingUi(),
    val worldPartition: WorldPartitionConfigUi = WorldPartitionConfigUi(),
    val projectSettings: ProjectSettingsUi = ProjectSettingsUi(),
    val lastBuildReport: BuildReport? = null,
    val cameraSpeedMultiplier: Float = 1.0f,
    val audioMasterVolume: Float = 1.0f,
    val activeAudioSourceIds: Set<String> = emptySet(),
    val lastBlueprintCompileResult: BlueprintCompileResult? = null,
    // ASTA 0.11 Vehicle Editor State
    val showVehicleEditor: Boolean = false,
    val vehiclePreviewSteerDeg: Float = 0f,
    val vehiclePreviewWheelSpinDeg: Float = 0f,
    // ASTA 0.11 Realistic Human Character Preview State
    val characterPreviewMode: Boolean = false,
    // ASTA ENGINE CLOUD (Firebase Auth, Firestore, Storage & Remote Config)
    val firebaseSignedIn: Boolean = false,
    val firebaseUid: String? = null,
    val firebaseUserName: String = "Asta Developer",
    val firebaseUserEmail: String = "",
    val isAuthenticatingCloud: Boolean = false,
    val isNetworkOnline: Boolean = true,
    val cloudRemoteConfig: CloudRemoteConfigState = CloudRemoteConfigState(),
    val isRemoteConfigSyncing: Boolean = false,
    val engineReleasesCatalog: List<EngineReleaseNoteUi> = emptyList(),
    val cloudErrorMessage: String? = null,
) {
    val selectedEntity: SceneEntityUi?
        get() = entities.firstOrNull { it.id == selectedEntityId }

    val selectedMaterial: MaterialUi?
        get() {
            val matId = selectedEntity?.materialId ?: return materials.firstOrNull()
            return materials.firstOrNull { it.id == matId } ?: materials.firstOrNull()
        }

    fun isWindowOpen(id: EditorWindowId): Boolean =
        windowConfigs.firstOrNull { it.windowId == id }?.isOpen ?: true
}
