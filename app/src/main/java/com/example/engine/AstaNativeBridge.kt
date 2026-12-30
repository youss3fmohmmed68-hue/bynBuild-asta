package com.example.engine

/**
 * Kotlin JNI bridge for the native C++ ASTA ENGINE Phase 2 shared library (`libasta_engine.so`).
 */
object AstaNativeBridge {

    @Volatile private var libraryLoaded: Boolean = false
    @Volatile private var cachedGpuInfo: String? = null
    @Volatile private var cachedGlVersion: String? = null

    fun ensureLoaded() {
        if (libraryLoaded) return
        synchronized(this) {
            if (!libraryLoaded) {
                System.loadLibrary("asta_engine")
                libraryLoaded = true
            }
        }
    }

    fun isLoaded(): Boolean = libraryLoaded

    external fun nativeInit(): Boolean
    external fun nativeOnSurfaceCreated()
    external fun nativeOnSurfaceChanged(width: Int, height: Int)
    external fun nativeOnDrawFrame()
    external fun nativeOnPause()
    external fun nativeOnResume()
    external fun nativeOnDestroy()

    external fun nativeOnTouchDrag(deltaX: Float, deltaY: Float)
    external fun nativeOnTwoFingerPan(deltaX: Float, deltaY: Float)
    external fun nativeOnPinchZoom(scaleFactor: Float)
    external fun nativeOnTapSelect(screenX: Float, screenY: Float): Int

    external fun nativeSetProjectionMode(mode: Int)
    external fun nativeSetTransformTool(tool: Int)
    external fun nativeSetRenderMode(mode: Int)
    external fun nativeSetShadowQuality(resolution: Int)
    external fun nativeSetGridVisible(visible: Boolean)
    external fun nativeSetAxesVisible(visible: Boolean)
    external fun nativeSetGizmosVisible(visible: Boolean)
    external fun nativeFocusSelected()
    external fun nativeResetCamera()
    external fun nativeRecompileShaders(): Boolean
    external fun nativeSetPlaying(playing: Boolean)

    external fun nativeCreateEntity(name: String, type: Int, parentId: Int): Int
    external fun nativeDeleteEntity(id: Int): Boolean
    external fun nativeDuplicateEntity(id: Int): Int
    external fun nativeRenameEntity(id: Int, name: String): Boolean
    external fun nativeReparentEntity(id: Int, parentId: Int): Boolean
    external fun nativeSelectEntity(id: Int)
    external fun nativeSetEntityVisible(id: Int, visible: Boolean)
    external fun nativeSetEntityTransform(
        id: Int,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
    )
    external fun nativeSetEntityMaterial(id: Int, matId: Int)
    external fun nativeSetEntityShadows(id: Int, castShadows: Boolean, receiveShadows: Boolean)
    external fun nativeSetEntityLight(
        id: Int, r: Float, g: Float, b: Float,
        intensity: Float, range: Float, innerCone: Float, outerCone: Float, castShadows: Boolean,
    )
    external fun nativeSetEntityAutoRotate(id: Int, autoRotate: Boolean)
    external fun nativeSetAmbientLighting(r: Float, g: Float, b: Float, intensity: Float)

    external fun nativeCreateMaterial(name: String, r: Float, g: Float, b: Float, metallic: Float, roughness: Float): Int
    external fun nativeUpdateMaterial(
        id: Int, r: Float, g: Float, b: Float,
        metallic: Float, roughness: Float, normalStrength: Float,
        er: Float, eg: Float, eb: Float, uvTiling: Float, useChecker: Boolean,
    ): Boolean
    external fun nativeAssignMaterialTexture(matId: Int, texId: Int, isNormalMap: Boolean): Boolean
    external fun nativeDeleteMaterial(id: Int): Boolean
    external fun nativeUploadTextureRGBA(name: String, rgbaBytes: ByteArray, width: Int, height: Int, isNormalMap: Boolean): Int
    external fun nativeImportObjEntity(name: String, objSource: String): Int

    external fun nativeResetDefaultScene()
    external fun nativeLoadValidationScene()
    external fun nativeLoadStressTestScene(meshCount: Int)
    external fun nativeClearScene()

    external fun nativeGetTelemetry(): FloatArray
    external fun nativeGetSceneState(): String
    external fun nativeGetMaterialsState(): String
    external fun nativeGetDiagnosticsReport(): String
    external fun nativeGetGpuInfo(): String
    external fun nativeGetGlVersion(): String

    fun readTelemetrySnapshot(): EngineTelemetrySnapshot {
        if (!libraryLoaded) return EngineTelemetrySnapshot()
        val raw = nativeGetTelemetry()
        if (raw.size < 24) return EngineTelemetrySnapshot()
        val state = EngineLifecycleState.fromNative(raw[11].toInt())
        if (state == EngineLifecycleState.RUNNING && cachedGpuInfo == null) {
            val gpu = nativeGetGpuInfo()
            if (gpu.isNotBlank() && gpu != "Unknown GPU") cachedGpuInfo = gpu
            val gl = nativeGetGlVersion()
            if (gl.isNotBlank()) cachedGlVersion = gl
        }
        return EngineTelemetrySnapshot(
            fps = raw[0],
            frameTimeMs = raw[1],
            drawCalls = raw[2].toInt(),
            triangles = raw[3].toInt(),
            lines = raw[4].toInt(),
            lightCount = raw[5].toInt(),
            shadowMapSize = raw[6].toInt(),
            selectedEntityId = raw[7].toInt(),
            isPlaying = raw[8] > 0.5f,
            viewportWidth = raw[9].toInt(),
            viewportHeight = raw[10].toInt(),
            engineState = state,
            cameraYawDeg = raw[12],
            cameraPitchDeg = raw[13],
            cameraDistance = raw[14],
            gpuRenderer = cachedGpuInfo ?: "OpenGL ES 3.0",
            glVersion = cachedGlVersion ?: "OpenGL ES 3.0",
            glErrorCount = if (raw.size >= 27) raw[24].toInt() else 0,
            lastGlError = if (raw.size >= 27) raw[25].toInt() else 0,
            textureCount = if (raw.size >= 27) raw[26].toInt() else 0,
        )
    }

    fun parseSceneState(raw: String): List<SceneEntityUi> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 26) return@mapNotNull null
            runCatching {
                SceneEntityUi(
                    id = p[0].toInt(),
                    parentId = p[1].toInt(),
                    name = p[2],
                    type = EntityType.fromNative(p[3].toInt()),
                    visible = p[4] == "1",
                    castShadows = p[5] == "1",
                    receiveShadows = p[6] == "1",
                    materialId = p[7].toInt(),
                    autoRotate = p[8] == "1",
                    position = Vec3Data(p[9].toFloat(), p[10].toFloat(), p[11].toFloat()),
                    rotation = Vec3Data(p[12].toFloat(), p[13].toFloat(), p[14].toFloat()),
                    scale = Vec3Data(p[15].toFloat(), p[16].toFloat(), p[17].toFloat()),
                    lightColor = Vec3Data(p[18].toFloat(), p[19].toFloat(), p[20].toFloat()),
                    lightIntensity = p[21].toFloat(),
                    lightRange = p[22].toFloat(),
                    lightInnerCone = p[23].toFloat(),
                    lightOuterCone = p[24].toFloat(),
                    lightCastShadows = p[25] == "1",
                )
            }.getOrNull()
        }.toList()
    }

    fun parseMaterialsState(raw: String): List<MaterialUi> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 15) return@mapNotNull null
            runCatching {
                MaterialUi(
                    id = p[0].toInt(),
                    name = p[1],
                    baseColor = Vec3Data(p[2].toFloat(), p[3].toFloat(), p[4].toFloat()),
                    metallic = p[5].toFloat(),
                    roughness = p[6].toFloat(),
                    normalStrength = p[7].toFloat(),
                    emissive = Vec3Data(p[8].toFloat(), p[9].toFloat(), p[10].toFloat()),
                    albedoTextureId = p[11].toInt(),
                    normalTextureId = p[12].toInt(),
                    useCheckerPattern = p[13] == "1",
                    uvTiling = p[14].toFloat(),
                )
            }.getOrNull()
        }.toList()
    }

    fun clearCachedInfo() {
        cachedGpuInfo = null
        cachedGlVersion = null
    }
}
