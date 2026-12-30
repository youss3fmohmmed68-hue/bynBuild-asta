package com.example.engine

enum class ProjectionMode(val nativeValue: Int, val label: String) {
    PERSPECTIVE(0, "Perspective"),
    ORTHOGRAPHIC(1, "Ortho"),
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
}

enum class ShadowQuality(val resolution: Int, val label: String) {
    OFF(0, "Off"),
    LOW(512, "Low"),
    MEDIUM(1024, "Med"),
    HIGH(2048, "High"),
}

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
    SPOT_LIGHT(9, "Spot Light");

    val isLight: Boolean
        get() = this == DIRECTIONAL_LIGHT || this == POINT_LIGHT || this == SPOT_LIGHT

    val isMesh: Boolean
        get() = this == CUBE || this == SPHERE || this == PLANE || this == CYLINDER || this == CONE || this == CUSTOM_MESH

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
)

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
    val useCheckerPattern: Boolean = false,
    val uvTiling: Float = 1f,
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

data class SceneUndoSnapshot(
    val entities: List<SceneEntityUi>,
    val materials: List<MaterialUi>,
    val selectedEntityId: Int,
)

enum class EditorDialogType {
    NONE,
    SETTINGS,
    SAVE_SCENE,
    OPEN_SCENE,
    CREATE_FOLDER,
    CREATE_MATERIAL,
    RENAME_ASSET,
    RENAME_ENTITY,
    BUILD_REPORT,
    PERF_MONITOR,
    DIAGNOSTICS,
    STRESS_VALIDATION,
    HELP,
}

data class EditorUiState(
    val telemetry: EngineTelemetrySnapshot = EngineTelemetrySnapshot(),
    val entities: List<SceneEntityUi> = emptyList(),
    val materials: List<MaterialUi> = emptyList(),
    val selectedEntityId: Int = 0,
    val outlinerSearch: String = "",
    val projectionMode: ProjectionMode = ProjectionMode.PERSPECTIVE,
    val transformTool: TransformTool = TransformTool.SELECT,
    val renderMode: RenderMode = RenderMode.LIT,
    val shadowQuality: ShadowQuality = ShadowQuality.MEDIUM,
    val ambientColor: Vec3Data = Vec3Data(0.58f, 0.68f, 0.84f),
    val ambientIntensity: Float = 0.28f,
    val showGrid: Boolean = true,
    val showAxes: Boolean = true,
    val showGizmos: Boolean = true,
    val showRightPanel: Boolean = true,
    val showBottomPanel: Boolean = true,
    val showStatsOverlay: Boolean = true,
    val isViewportMaximized: Boolean = false,
    val isPlaying: Boolean = false,
    val currentSceneName: String = "ShowcaseScene",
    val rightPanelWidthDp: Float = 300f,
    val bottomPanelHeightDp: Float = 178f,
    val outlinerWeight: Float = 0.42f,
    val detailsTab: Int = 0, // 0=Object, 1=Material, 2=Lighting
    val currentFolder: String = "Assets",
    val assetFolders: List<String> = emptyList(),
    val assetEntries: List<AssetEntry> = emptyList(),
    val selectedAssetPath: String? = null,
    val uploadedTextures: Map<Int, String> = emptyMap(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusMessage: String = "ASTA ENGINE Phase 2 Ready",
    val activeDialog: EditorDialogType = EditorDialogType.NONE,
    val buildReportText: String = "",
    val diagnosticsText: String = "",
    val perfStats: PerformanceStatsUi = PerformanceStatsUi(),
    val stressState: StressValidationState = StressValidationState(),
    val gles3Supported: Boolean = true,
) {
    val selectedEntity: SceneEntityUi?
        get() = entities.firstOrNull { it.id == selectedEntityId }

    val selectedMaterial: MaterialUi?
        get() {
            val matId = selectedEntity?.materialId ?: return materials.firstOrNull()
            return materials.firstOrNull { it.id == matId } ?: materials.firstOrNull()
        }
}
