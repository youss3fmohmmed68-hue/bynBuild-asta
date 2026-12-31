package com.example.engine

/**
 * Kotlin JNI bridge for the native C++ ASTA ENGINE shared library (`libasta_engine.so`).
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
    external fun nativeOnSurfaceDestroyed()
    external fun nativeOnDrawFrame()
    external fun nativeOnPause()
    external fun nativeOnResume()
    external fun nativeOnDestroy()

    external fun nativeOnTouchDrag(deltaX: Float, deltaY: Float)
    external fun nativeOnTwoFingerPan(deltaX: Float, deltaY: Float)
    external fun nativeOnPinchZoom(scaleFactor: Float)
    external fun nativeOnTapSelect(screenX: Float, screenY: Float): Int
    external fun nativeOnTapSelectEx(screenX: Float, screenY: Float, additive: Boolean): Int

    external fun nativeSetProjectionMode(mode: Int)
    external fun nativeSetCameraViewPreset(preset: Int)
    external fun nativeSetTransformTool(tool: Int)
    external fun nativeSetGizmoAxisLock(axis: Int)
    external fun nativeSetRenderMode(mode: Int)
    external fun nativeSetShadowQuality(resolution: Int)
    external fun nativeSetGridVisible(visible: Boolean)
    external fun nativeSetAxesVisible(visible: Boolean)
    external fun nativeSetGizmosVisible(visible: Boolean)
    external fun nativeSetFrustumCullingEnabled(enabled: Boolean)
    external fun nativeSetBatchingEnabled(enabled: Boolean)
    external fun nativeSetSnapSettings(
        gridSnap: Boolean,
        gridSize: Float,
        rotSnap: Boolean,
        rotDeg: Float,
        scaleSnap: Boolean,
        scaleStep: Float,
        localSpace: Boolean,
    )
    external fun nativeReleaseUnusedAssets(): Int
    external fun nativeFocusSelected()
    external fun nativeResetCamera()
    external fun nativeRecompileShaders(): Boolean
    external fun nativeSetPlaying(playing: Boolean)
    external fun nativeSetSimPaused(paused: Boolean)

    external fun nativeCreateEntity(name: String, type: Int, parentId: Int): Int
    external fun nativeDeleteEntity(id: Int): Boolean
    external fun nativeDuplicateEntity(id: Int): Int
    external fun nativeDuplicateSelected(): Int
    external fun nativeDeleteSelected(): Int
    external fun nativeRenameEntity(id: Int, name: String): Boolean
    external fun nativeReparentEntity(id: Int, parentId: Int): Boolean
    external fun nativeSelectEntity(id: Int)
    external fun nativeSelectEntityEx(id: Int, additive: Boolean)
    external fun nativeToggleSelectEntity(id: Int)
    external fun nativeSetEntityVisible(id: Int, visible: Boolean)
    external fun nativeSetEntityLocked(id: Int, locked: Boolean)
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
    external fun nativeSetAtmosphereSettings(
        zr: Float, zg: Float, zb: Float,
        hr: Float, hg: Float, hb: Float,
        rayleigh: Float, mie: Float, sunSize: Float, sunGlow: Float,
    )
    external fun nativeSetCloudSettings(
        coverage: Float, density: Float, altitude: Float, scale: Float, windSpeed: Float,
    )
    external fun nativeSetFogSettings(
        r: Float, g: Float, b: Float,
        density: Float, startDist: Float, falloff: Float,
    )

    // Dynamic Component System & Playable Character (UE Overhaul)
    external fun nativeAddComponent(id: Int, compType: Int): Boolean
    external fun nativeRemoveComponent(id: Int, compType: Int): Boolean
    external fun nativeSetEntityCameraComponent(id: Int, enabled: Boolean, fovDeg: Float, activePreview: Boolean)
    external fun nativeSetEntityAudioComponent(
        id: Int, enabled: Boolean, clipPath: String, volume: Float,
        loop: Boolean, spatial3D: Boolean, maxDistance: Float, playing: Boolean,
    )
    external fun nativeSetEntityCharacterComponent(
        id: Int, enabled: Boolean, moveSpeed: Float, runMult: Float, jumpVel: Float, followCam: Boolean,
    )
    external fun nativeSetEntityCharacterSettings(
        id: Int,
        enabled: Boolean,
        moveSpeed: Float,
        runMult: Float,
        crouchSpeedMult: Float,
        jumpVel: Float,
        capsuleRadius: Float,
        capsuleHeight: Float,
        crouchHeight: Float,
        gravityScale: Float,
        cameraMode: Int,
        cameraCollision: Boolean,
        followDistance: Float,
        followHeight: Float,
    )
    external fun nativeSetEntityMovementComponent(
        id: Int, enabled: Boolean, linearSpeed: Float,
        ax: Float, ay: Float, az: Float, patrolAmp: Float,
        rx: Float, ry: Float, rz: Float,
    )
    external fun nativeCreatePlayableCharacter(name: String, parentId: Int): Int
    external fun nativeSetCharacterTouchInput(moveX: Float, moveY: Float, sprint: Boolean, jump: Boolean)
    external fun nativeSetCharacterTouchInputV2(moveX: Float, moveY: Float, sprint: Boolean, jump: Boolean, crouch: Boolean)
    external fun nativeSetCharacterKeyboardInput(
        forward: Boolean, backward: Boolean, left: Boolean, right: Boolean, sprint: Boolean, jump: Boolean,
    )
    external fun nativeSetCharacterKeyboardInputV2(
        forward: Boolean, backward: Boolean, left: Boolean, right: Boolean, sprint: Boolean, jump: Boolean, crouch: Boolean,
    )
    external fun nativeRunCharacterSelfTests(): String

    // ASTA 0.4 Physics & World Systems
    external fun nativeSetEntityPhysics(
        id: Int,
        enabled: Boolean,
        mass: Float,
        gravityEnabled: Boolean,
        isStatic: Boolean,
        isKinematic: Boolean,
        collisionEnabled: Boolean,
        shape: Int,
    )
    external fun nativeApplyPhysicsImpulse(id: Int, ix: Float, iy: Float, iz: Float)
    external fun nativeRaycastEntityDown(id: Int): String
    external fun nativeSetPhysicsDebugVisible(visible: Boolean)
    external fun nativeSetTerrainEnabled(enabled: Boolean)
    external fun nativeLoadPhysicsValidationScene()
    external fun nativeRunPhysicsSelfTests(): String

    // ASTA 0.5 Vehicle Physics & Driving Systems
    external fun nativeCreateVehicleActor(name: String, parentId: Int): Int
    external fun nativeAttachVehicleWheels(id: Int): Boolean
    external fun nativeSetEntityVehicle(
        id: Int,
        enabled: Boolean,
        mass: Float,
        engineForce: Float,
        brakeForce: Float,
        maxSteerAngleDeg: Float,
        maxSpeedKmh: Float,
        gearCount: Int,
        wheelRadius: Float,
        suspensionStrength: Float,
        suspensionDamping: Float,
    )
    external fun nativeSetVehicleTouchInput(throttle: Float, brakeOrReverse: Float, steer: Float, handbrake: Boolean)
    external fun nativeSetVehicleKeyboardInput(forward: Boolean, backward: Boolean, left: Boolean, right: Boolean, handbrake: Boolean)
    external fun nativeResetVehicle(id: Int): Boolean
    external fun nativeSetVehicleCameraMode(mode: Int)
    external fun nativeSetVehicleCameraConfig(distance: Float, height: Float, smoothness: Float)
    external fun nativeSetVehicleDebugVisible(visible: Boolean)
    external fun nativeLoadVehicleValidationScene()
    external fun nativeRunVehicleSelfTests(): String

    // ASTA 0.6 Advanced Animation Systems
    external fun nativeCreateSkinnedCharacter(name: String, parentId: Int): Int
    external fun nativeImportSkeletalObjEntity(name: String, objSource: String): Int
    external fun nativeSetEntityAnimation(
        id: Int,
        enabled: Boolean,
        skeletonId: Int,
        clipId: Int,
        secondaryClipId: Int,
        blendWeight: Float,
        playbackSpeed: Float,
        playing: Boolean,
        loop: Boolean,
        useStateMachine: Boolean,
        stateSpeedParam: Float,
        bindToVehicle: Boolean,
    )
    external fun nativeTriggerEntityAnimationAction(id: Int)
    external fun nativeSeekEntityAnimation(id: Int, timeSec: Float)
    external fun nativeAddOrUpdateEntityKeyframe(id: Int, timeSec: Float, interpMode: Int): Int
    external fun nativeRemoveEntityKeyframe(id: Int, timeSec: Float): Boolean
    external fun nativeCreateCustomAnimationClip(pipeSerializedClip: String): Int
    external fun nativeSetSkeletonDebugVisible(visible: Boolean)
    external fun nativeLoadAnimationValidationScene()
    external fun nativeRunAnimationSelfTests(): String
    external fun nativeGetAnimClipsState(): String
    external fun nativeGetSkeletonState(skeletonId: Int): String
    external fun nativeGetEntityKeyframes(entityId: Int): String
    external fun nativeGetAnimEvents(): String

    // ASTA 0.9 Skeleton Editor, State Machine Config, Skeleton Import & Retargeting
    external fun nativeSetEntitySelectedBone(entityId: Int, boneIndex: Int)
    external fun nativeSetEntityBoneOverride(
        entityId: Int, boneIndex: Int,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
    ): Boolean
    external fun nativeResetEntityBoneOverrides(entityId: Int)
    external fun nativeSetEntityAnimStateMachineConfig(
        entityId: Int,
        walkThresh: Float, runThresh: Float, transitionDur: Float,
        allowJump: Boolean, allowCrouch: Boolean, defaultState: Int,
    )
    external fun nativeRegisterSkeletonFromPayload(name: String, payload: String): Int
    external fun nativeRetargetAnimationClip(
        srcSkelId: Int, dstSkelId: Int, srcClipId: Int,
        newClipName: String, boneMapPayload: String,
    ): String
    external fun nativeGetSkeletonsList(): String

    // ASTA 1.0 Landscape Sculpting/Painting, Foliage, Water, Exposure & Frame All
    external fun nativeApplyTerrainBrush(
        mode: Int, worldX: Float, worldZ: Float, radius: Float,
        strength: Float, targetHeight: Float, paintLayer: Int, pushUndo: Boolean,
    ): Boolean
    external fun nativeTerrainUndo(): Boolean
    external fun nativeTerrainRedo(): Boolean
    external fun nativeFlattenTerrain(height: Float)
    external fun nativeResetTerrainProcedural()
    external fun nativeExportTerrainCsv(): String
    external fun nativeImportTerrainCsv(csv: String): Boolean

    external fun nativePaintFoliageBrush(
        type: Int, worldX: Float, worldZ: Float, radius: Float,
        count: Int, minScale: Float, maxScale: Float, randomRot: Boolean,
    ): Int
    external fun nativeEraseFoliageBrush(worldX: Float, worldZ: Float, radius: Float): Int
    external fun nativeClearFoliage()
    external fun nativeExportFoliageCsv(): String
    external fun nativeImportFoliageCsv(csv: String): Boolean

    external fun nativeSetWaterSettings(
        enabled: Boolean, levelY: Float, extent: Float,
        shallowR: Float, shallowG: Float, shallowB: Float,
        deepR: Float, deepG: Float, deepB: Float,
        opacity: Float, waveHeight: Float, waveSpeed: Float,
        reflectionStrength: Float, collisionEnabled: Boolean,
    )
    external fun nativeSetExposureEV(ev: Float)
    external fun nativeFrameAllEntities()

    external fun nativeCreateMaterial(name: String, r: Float, g: Float, b: Float, metallic: Float, roughness: Float): Int
    external fun nativeUpdateMaterial(
        id: Int, r: Float, g: Float, b: Float,
        metallic: Float, roughness: Float, normalStrength: Float,
        er: Float, eg: Float, eb: Float, uvTiling: Float, useChecker: Boolean, alpha: Float,
    ): Boolean
    external fun nativeAssignMaterialTexture(matId: Int, texId: Int, isNormalMap: Boolean): Boolean
    external fun nativeAssignMaterialTextureSlot(matId: Int, texId: Int, slot: Int): Boolean
    external fun nativeSetMaterialPbrExtras(matId: Int, alphaCutoff: Float, doubleSided: Boolean): Boolean
    external fun nativeRegisterBoneAnimationClip(name: String, durationSec: Float, loop: Boolean, boneTracksPayload: String): Int
    external fun nativeImportGltfPartEntity(
        name: String,
        parentId: Int,
        objSource: String,
        isSkinned: Boolean,
        materialId: Int,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
        skeletonId: Int,
    ): Int
    external fun nativeBindVehicleWheelEntity(vehicleId: Int, wheelIndex: Int, wheelEntityId: Int): Boolean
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
    external fun nativeGetEnvironmentState(): String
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
            visibleObjects = if (raw.size >= 36) raw[27].toInt() else 0,
            culledObjects = if (raw.size >= 36) raw[28].toInt() else 0,
            batchCount = if (raw.size >= 36) raw[29].toInt() else 0,
            instancedObjects = if (raw.size >= 36) raw[30].toInt() else 0,
            cpuFrameTimeMs = if (raw.size >= 36) raw[31] else 0f,
            gpuFrameTimeMs = if (raw.size >= 36) raw[32] else -1f,
            gpuMemoryKb = if (raw.size >= 36) raw[33].toInt() else 0,
            assetCacheHits = if (raw.size >= 36) raw[34].toInt() else 0,
            dirtyTransformUpdates = if (raw.size >= 36) raw[35].toInt() else 0,
            physicsBodies = if (raw.size >= 43) raw[36].toInt() else 0,
            activePhysicsBodies = if (raw.size >= 43) raw[37].toInt() else 0,
            collisionCount = if (raw.size >= 43) raw[38].toInt() else 0,
            physicsSubsteps = if (raw.size >= 43) raw[39].toInt() else 0,
            physicsStepMs = if (raw.size >= 43) raw[40] else 0f,
            spatialCells = if (raw.size >= 43) raw[41].toInt() else 0,
            terrainEnabled = if (raw.size >= 43) raw[42] > 0.5f else false,
            vehicleCount = if (raw.size >= 52) raw[43].toInt() else 0,
            activeVehicleId = if (raw.size >= 52) raw[44].toInt() else 0,
            vehicleSpeedKmh = if (raw.size >= 52) raw[45] else 0f,
            vehicleGear = if (raw.size >= 52) raw[46].toInt() else 1,
            vehicleRpm = if (raw.size >= 52) raw[47] else 850f,
            vehicleSteerDeg = if (raw.size >= 52) raw[48] else 0f,
            vehicleGroundedWheels = if (raw.size >= 52) raw[49].toInt() else 0,
            vehicleCameraMode = if (raw.size >= 52) VehicleCameraModeUi.fromNative(raw[50].toInt()) else VehicleCameraModeUi.EDITOR_ORBIT,
            vehicleStepMs = if (raw.size >= 52) raw[51] else 0f,
            animatedEntities = if (raw.size >= 62) raw[52].toInt() else 0,
            skinnedMeshes = if (raw.size >= 62) raw[53].toInt() else 0,
            animClipCount = if (raw.size >= 62) raw[54].toInt() else 0,
            animSkeletonCount = if (raw.size >= 62) raw[55].toInt() else 0,
            activeAnimBones = if (raw.size >= 62) raw[56].toInt() else 0,
            animPlayheadSec = if (raw.size >= 62) raw[57] else 0f,
            animDurationSec = if (raw.size >= 62) raw[58] else 1f,
            animStateId = if (raw.size >= 62) AnimStateUi.fromNative(raw[59].toInt()) else AnimStateUi.IDLE,
            animBlendWeight = if (raw.size >= 62) raw[60] else 0f,
            animStepMs = if (raw.size >= 62) raw[61] else 0f,
            simPaused = if (raw.size >= 68) raw[62] > 0.5f else false,
            multiSelectCount = if (raw.size >= 68) raw[63].toInt() else 0,
            activeCharSpeed = if (raw.size >= 68) raw[64] else 0f,
            activeCharGrounded = if (raw.size >= 68) raw[65] > 0.5f else false,
            activeCharCrouching = if (raw.size >= 70) raw[68] > 0.5f else false,
            activeCharCameraMode = if (raw.size >= 70) CharacterCameraModeUi.fromNative(raw[69].toInt()) else CharacterCameraModeUi.THIRD_PERSON,
            cameraComponentCount = if (raw.size >= 68) raw[66].toInt() else 0,
            audioComponentCount = if (raw.size >= 68) raw[67].toInt() else 0,
            waterEnabled = if (raw.size >= 73) raw[70] > 0.5f else false,
            foliageInstanceCount = if (raw.size >= 73) raw[71].toInt() else 0,
            exposureEV = if (raw.size >= 73) raw[72] else 0f,
        )
    }

    fun parseSceneState(raw: String): List<SceneEntityUi> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 26) return@mapNotNull null
            runCatching {
                val type = EntityType.fromNative(p[3].toInt())
                val hasPhysics = p.size >= 35
                val hasVehicle = p.size >= 46
                val hasAnim = p.size >= 58
                val hasComponents = p.size >= 78
                SceneEntityUi(
                    id = p[0].toInt(),
                    parentId = p[1].toInt(),
                    name = p[2],
                    type = type,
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
                    physicsEnabled = if (hasPhysics) p[26] == "1" else false,
                    mass = if (hasPhysics) p[27].toFloat() else 1.0f,
                    density = if (hasPhysics) p[28].toFloat() else 1.0f,
                    gravityEnabled = if (hasPhysics) p[29] == "1" else true,
                    isStatic = if (hasPhysics) p[30] == "1" else false,
                    isKinematic = if (hasPhysics) p[31] == "1" else false,
                    collisionEnabled = if (hasPhysics) p[32] == "1" else true,
                    collisionShape = if (hasPhysics) CollisionShapeUi.fromNative(p[33].toInt()) else CollisionShapeUi.BOX,
                    isGrounded = if (hasPhysics) p[34] == "1" else false,
                    vehicleEnabled = if (hasVehicle) p[35] == "1" else false,
                    vehicleMass = if (hasVehicle) p[36].toFloat() else 1250.0f,
                    engineForce = if (hasVehicle) p[37].toFloat() else 5600.0f,
                    brakeForce = if (hasVehicle) p[38].toFloat() else 8500.0f,
                    maxSteerAngleDeg = if (hasVehicle) p[39].toFloat() else 32.0f,
                    maxSpeedKmh = if (hasVehicle) p[40].toFloat() else 120.0f,
                    gearCount = if (hasVehicle) p[41].toInt() else 5,
                    wheelRadius = if (hasVehicle) p[42].toFloat() else 0.36f,
                    suspensionStrength = if (hasVehicle) p[43].toFloat() else 28000.0f,
                    suspensionDamping = if (hasVehicle) p[44].toFloat() else 4200.0f,
                    vehicleGear = if (hasVehicle) p[45].toInt() else 1,
                    animEnabled = if (hasAnim) p[46] == "1" else false,
                    animSkeletonId = if (hasAnim) p[47].toInt() else 0,
                    animClipId = if (hasAnim) p[48].toInt() else 0,
                    animSecondaryClipId = if (hasAnim) p[49].toInt() else 0,
                    animBlendWeight = if (hasAnim) p[50].toFloat() else 0f,
                    animPlaybackSpeed = if (hasAnim) p[51].toFloat() else 1f,
                    animTimeSec = if (hasAnim) p[52].toFloat() else 0f,
                    animPlaying = if (hasAnim) p[53] == "1" else false,
                    animLoop = if (hasAnim) p[54] == "1" else true,
                    animUseStateMachine = if (hasAnim) p[55] == "1" else false,
                    animStateSpeedParam = if (hasAnim) p[56].toFloat() else 0f,
                    animBindToVehicle = if (hasAnim) p[57] == "1" else false,
                    hasStaticMeshComponent = if (hasComponents) p[58] == "1" else type.isMesh,
                    hasLightComponent = if (hasComponents) p[59] == "1" else type.isLight,
                    lightKind = if (hasComponents) LightKindUi.fromNative(p[60].toInt()) else when (type) {
                        EntityType.DIRECTIONAL_LIGHT -> LightKindUi.DIRECTIONAL
                        EntityType.SPOT_LIGHT -> LightKindUi.SPOT
                        else -> LightKindUi.POINT
                    },
                    cameraEnabled = if (hasComponents) p[61] == "1" else false,
                    cameraFovDeg = if (hasComponents) p[62].toFloat() else 60f,
                    cameraActivePreview = if (hasComponents) p[63] == "1" else false,
                    audioEnabled = if (hasComponents) p[64] == "1" else false,
                    audioVolume = if (hasComponents) p[65].toFloat() else 1f,
                    audioLoop = if (hasComponents) p[66] == "1" else true,
                    audioSpatial3D = if (hasComponents) p[67] == "1" else true,
                    audioMaxDistance = if (hasComponents) p[68].toFloat() else 18f,
                    audioPlaying = if (hasComponents) p[69] == "1" else false,
                    characterEnabled = if (hasComponents) p[70] == "1" else false,
                    characterMoveSpeed = if (hasComponents) p[71].toFloat() else 4.4f,
                    characterRunMult = if (hasComponents) p[72].toFloat() else 1.65f,
                    characterCrouchSpeedMult = if (p.size >= 89) p[79].toFloat() else 0.55f,
                    characterJumpVel = if (hasComponents) p[73].toFloat() else 5.8f,
                    characterCapsuleRadius = if (p.size >= 89) p[83].toFloat() else 0.38f,
                    characterCapsuleHeight = if (p.size >= 89) p[84].toFloat() else 1.78f,
                    characterCrouchHeight = if (p.size >= 89) p[80].toFloat() else 1.05f,
                    characterGravityScale = if (p.size >= 89) p[85].toFloat() else 1.0f,
                    characterFollowCam = if (hasComponents) p[74] == "1" else true,
                    characterCameraMode = if (p.size >= 89) CharacterCameraModeUi.fromNative(p[81].toInt()) else CharacterCameraModeUi.THIRD_PERSON,
                    characterCameraCollision = if (p.size >= 89) p[82] == "1" else true,
                    characterFollowDistance = if (p.size >= 89) p[86].toFloat() else 4.4f,
                    characterFollowHeight = if (p.size >= 89) p[87].toFloat() else 1.75f,
                    characterCrouching = if (p.size >= 89) p[88] == "1" else false,
                    movementEnabled = if (hasComponents) p[75] == "1" else false,
                    movementLinearSpeed = if (hasComponents) p[76].toFloat() else 2f,
                    movementRotateY = if (hasComponents) p[77].toFloat() else 25f,
                    locked = p.size >= 79 && p[78] == "1",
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
                    alpha = if (p.size >= 16) (p[15].toFloatOrNull() ?: 1f).coerceIn(0.05f, 1f) else 1f,
                )
            }.getOrNull()
        }.toList()
    }

    fun parseAnimClips(raw: String): List<AnimClipUi> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 8) return@mapNotNull null
            runCatching {
                AnimClipUi(
                    id = p[0].toInt(),
                    name = p[1],
                    durationSec = p[2].toFloat(),
                    loop = p[3] == "1",
                    isObjectClip = p[4] == "1",
                    boneChannels = p[5].toInt(),
                    keyframeCount = p[6].toInt(),
                    eventCount = p[7].toInt(),
                )
            }.getOrNull()
        }.toList()
    }

    fun parseSkeletonBones(raw: String): List<BoneUi> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 6) return@mapNotNull null
            runCatching {
                BoneUi(
                    index = p[0].toInt(),
                    parentIndex = p[1].toInt(),
                    name = p[2],
                    bindPosition = Vec3Data(p[3].toFloat(), p[4].toFloat(), p[5].toFloat()),
                )
            }.getOrNull()
        }.toList()
    }

    fun parseEntityKeyframes(raw: String): List<KeyframeUi> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 11) return@mapNotNull null
            runCatching {
                KeyframeUi(
                    timeSec = p[0].toFloat(),
                    interp = AnimInterpModeUi.fromNative(p[1].toInt()),
                    position = Vec3Data(p[2].toFloat(), p[3].toFloat(), p[4].toFloat()),
                    rotation = Vec3Data(p[5].toFloat(), p[6].toFloat(), p[7].toFloat()),
                    scale = Vec3Data(p[8].toFloat(), p[9].toFloat(), p[10].toFloat()),
                )
            }.getOrNull()
        }.toList()
    }

    fun serializeCustomClipPayload(clip: CustomAnimClipData): String {
        val safeName = clip.name.replace('|', '_').replace(';', '_')
        val keys = clip.keyframes.joinToString(";") { kf ->
            "${kf.timeSec},${kf.position.x},${kf.position.y},${kf.position.z}," +
                "${kf.rotation.x},${kf.rotation.y},${kf.rotation.z}," +
                "${kf.scale.x},${kf.scale.y},${kf.scale.z},${kf.interp.nativeValue}"
        }
        return "$safeName|${clip.durationSec}|${if (clip.loop) 1 else 0}|$keys"
    }

    fun parseEnvironmentState(raw: String): EnvironmentStateUi? {
        if (raw.isBlank()) return null
        val p = raw.trim().split('|')
        if (p.size < 21) return null
        return runCatching {
            EnvironmentStateUi(
                sky = SkyAtmosphereUi(
                    zenithColor = Vec3Data(p[0].toFloat(), p[1].toFloat(), p[2].toFloat()),
                    horizonColor = Vec3Data(p[3].toFloat(), p[4].toFloat(), p[5].toFloat()),
                    rayleighScatter = p[6].toFloat(),
                    mieScatter = p[7].toFloat(),
                    sunDiscSize = p[8].toFloat(),
                    sunGlowIntensity = p[9].toFloat(),
                ),
                clouds = VolumetricCloudUi(
                    coverage = p[10].toFloat(),
                    density = p[11].toFloat(),
                    altitude = p[12].toFloat(),
                    cloudScale = p[13].toFloat(),
                    windSpeed = p[14].toFloat(),
                ),
                fog = ExponentialHeightFogUi(
                    fogColor = Vec3Data(p[15].toFloat(), p[16].toFloat(), p[17].toFloat()),
                    density = p[18].toFloat(),
                    startDistance = p[19].toFloat(),
                    horizonFalloff = p[20].toFloat(),
                ),
            )
        }.getOrNull()
    }

    fun clearCachedInfo() {
        cachedGpuInfo = null
        cachedGlVersion = null
    }
}
