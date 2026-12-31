package com.example.ui

import android.net.Uri
import android.os.Build
import android.os.Debug
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.engine.AnimClipUi
import com.example.engine.AnimInterpModeUi
import com.example.engine.AstaGLTextureView
import com.example.engine.AstaNativeBridge
import com.example.engine.BoneUi
import com.example.engine.ContentBrowserRepository
import com.example.engine.CustomAnimClipData
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.GpuStressTestSuite
import com.example.engine.KeyframeUi
import com.example.engine.MaterialUi
import com.example.engine.PerformanceTracker
import com.example.engine.ProjectionMode
import com.example.engine.RenderMode
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.SceneUndoSnapshot
import com.example.engine.ShadowQuality
import com.example.engine.SoakCheckpoint
import com.example.engine.StressRunStatus
import com.example.engine.StressStageKind
import com.example.engine.StressStageResult
import com.example.engine.StressStageSpec
import com.example.engine.TransformTool
import com.example.engine.Vec3Data
import com.example.engine.VehicleCameraModeUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class EditorViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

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

    fun attachEnvironment(repository: ContentBrowserRepository, viewportView: AstaGLTextureView?) {
        repo = repository
        glView = viewportView
        viewportView?.onSceneSync = { entities, materials, selectedId ->
            _uiState.update { state ->
                val resolvedSel = if (selectedId > 0 || entities.isEmpty()) selectedId else state.selectedEntityId
                state.copy(
                    entities = entities,
                    materials = materials,
                    selectedEntityId = resolvedSel,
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
            val entries = repository.listEntries(_uiState.value.currentFolder)
            _uiState.update {
                it.copy(
                    assetFolders = folders,
                    assetEntries = entries,
                )
            }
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
        if (s.entities.isEmpty()) return
        val (clips, clipNames) = captureCustomClipState(s.entities)
        undoStack.addLast(
            SceneUndoSnapshot(
                entities = s.entities.map { it.copy() },
                materials = s.materials.map { it.copy() },
                selectedEntityId = s.selectedEntityId,
                customClips = clips,
                entityCustomClipNames = clipNames,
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
                customClips = curClips,
                entityCustomClipNames = curNames,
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
                entityKeyframes = restoredKeyframes,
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
                customClips = curClips,
                entityCustomClipNames = curNames,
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
                entityKeyframes = restoredKeyframes,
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
                if (e.type.isLight) {
                    AstaNativeBridge.nativeSetEntityLight(
                        newId, e.lightColor.x, e.lightColor.y, e.lightColor.z,
                        e.lightIntensity, e.lightRange, e.lightInnerCone, e.lightOuterCone, e.lightCastShadows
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
                    m.uvTiling, m.useCheckerPattern
                )
            }
            val selId = idMap[snapshot.selectedEntityId] ?: idMap.values.firstOrNull() ?: 0
            AstaNativeBridge.nativeSelectEntity(selId)
        }
    }

    // ======================== Viewport & Engine Controls ========================
    fun setProjectionMode(mode: ProjectionMode) {
        _uiState.update { it.copy(projectionMode = mode) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetProjectionMode(mode.nativeValue) }
        setStatus("Camera: ${mode.label}")
    }

    fun setTransformTool(tool: TransformTool) {
        _uiState.update { it.copy(transformTool = tool) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetTransformTool(tool.nativeValue) }
        setStatus("Tool: ${tool.label}")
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
        _uiState.update { it.copy(ambientColor = color, ambientIntensity = intensity) }
        glView?.runOnGlThread { AstaNativeBridge.nativeSetAmbientLighting(color.x, color.y, color.z, intensity) }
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
        glView?.runOnGlThread { AstaNativeBridge.nativeResetCamera() }
        setStatus("Camera reset")
    }

    fun togglePlayStop() {
        val next = !_uiState.value.isPlaying
        val camMode = _uiState.value.vehicleCameraMode
        _uiState.update { it.copy(isPlaying = next) }
        glView?.runOnGlThread(syncAfter = true) {
            if (next) {
                AstaNativeBridge.nativeSetVehicleCameraMode(camMode.nativeValue)
            } else {
                AstaNativeBridge.nativeSetVehicleTouchInput(0f, 0f, 0f, false)
                AstaNativeBridge.nativeSetVehicleKeyboardInput(false, false, false, false, false)
            }
            AstaNativeBridge.nativeSetPlaying(next)
        }
        setStatus(if (next) "PIE Running (Drive via HUD/WASD · Stop restores transforms)" else "Stopped · Transforms restored")
    }

    fun recompileShadersAndBuild() {
        glView?.runOnGlThread {
            val ok = AstaNativeBridge.nativeRecompileShaders()
            val stats = AstaNativeBridge.readTelemetrySnapshot()
            _uiState.update {
                it.copy(
                    activeDialog = EditorDialogType.BUILD_REPORT,
                    buildReportText = if (ok) {
                        "BUILD SUCCEEDED\n• PBR Shader (ASTA_PBRStandard): OK\n• Shadow Pass Shader (ASTA_ShadowDepth): OK\n• Gizmo/Line Shader (ASTA_DebugLine): OK\n• GPU: ${stats.gpuRenderer}\n• Shadow Map: ${stats.shadowMapSize}x${stats.shadowMapSize}\n• Draw Calls: ${stats.drawCalls} | Tris: ${stats.triangles}"
                    } else {
                        "BUILD FAILED\nShader compilation error. Check Logcat tag ASTA_ENGINE."
                    },
                    statusMessage = if (ok) "Shaders rebuilt successfully" else "Shader rebuild failed",
                )
            }
        }
    }

    // ======================== Window / Panel Layout ========================
    fun toggleRightPanel() = _uiState.update { it.copy(showRightPanel = !it.showRightPanel) }
    fun toggleBottomPanel() = _uiState.update { it.copy(showBottomPanel = !it.showBottomPanel) }
    fun toggleStatsOverlay() = _uiState.update { it.copy(showStatsOverlay = !it.showStatsOverlay) }
    fun toggleMaximizeViewport() = _uiState.update { it.copy(isViewportMaximized = !it.isViewportMaximized) }
    fun setDetailsTab(tab: Int) = _uiState.update { it.copy(detailsTab = tab) }
    fun setBottomDockTab(tab: Int) = _uiState.update {
        it.copy(bottomDockTab = tab.coerceIn(0, 2), showBottomPanel = true)
    }
    fun setOutlinerSearch(query: String) = _uiState.update { it.copy(outlinerSearch = query) }
    fun resizeRightPanel(deltaDp: Float) = _uiState.update {
        it.copy(rightPanelWidthDp = (it.rightPanelWidthDp - deltaDp).coerceIn(220f, 440f))
    }
    fun resizeBottomPanel(deltaDp: Float) = _uiState.update {
        it.copy(bottomPanelHeightDp = (it.bottomPanelHeightDp - deltaDp).coerceIn(120f, 320f))
    }
    fun resetWindowLayout() = _uiState.update {
        it.copy(
            showRightPanel = true,
            showBottomPanel = true,
            showStatsOverlay = true,
            isViewportMaximized = false,
            rightPanelWidthDp = 300f,
            bottomPanelHeightDp = 178f,
            bottomDockTab = 0,
            statusMessage = "Layout reset",
        )
    }

    // ======================== Entity CRUD ========================
    fun selectEntity(id: Int) {
        val target = _uiState.value.entities.firstOrNull { it.id == id }
        val clipName = target?.let { entityCustomClipNames[it.id] }
        val cachedKeys = if (clipName != null) customClipsCache[clipName]?.keyframes ?: emptyList() else emptyList()
        _uiState.update {
            it.copy(
                selectedEntityId = id,
                entityKeyframes = if (cachedKeys.isNotEmpty()) cachedKeys else it.entityKeyframes,
            )
        }
        glView?.runOnGlThread(syncAfter = true) { AstaNativeBridge.nativeSelectEntity(id) }
    }

    fun createEntity(type: EntityType, parentId: Int = 0) {
        pushUndoSnapshot()
        val count = _uiState.value.entities.count { it.type == type } + 1
        val name = "${type.label.replace(" ", "_")}_$count"
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeCreateEntity(name, type.nativeValue, parentId)
        }
        setStatus("Created $name")
    }

    fun duplicateSelected() {
        val sel = _uiState.value.selectedEntity ?: return
        pushUndoSnapshot()
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeDuplicateEntity(sel.id)
        }
        setStatus("Duplicated ${sel.name}")
    }

    fun deleteEntity(id: Int) {
        pushUndoSnapshot()
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeDeleteEntity(id)
        }
        setStatus("Deleted actor")
    }

    fun renameSelectedEntity(newName: String) {
        val sel = _uiState.value.selectedEntity ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        pushUndoSnapshot()
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeRenameEntity(sel.id, clean)
        }
        closeDialog()
        setStatus("Renamed to $clean")
    }

    fun moveEntityToGroup(entityId: Int, groupId: Int) {
        pushUndoSnapshot()
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeReparentEntity(entityId, groupId)
        }
    }

    fun toggleEntityVisible(id: Int, currentVisible: Boolean) {
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeSetEntityVisible(id, !currentVisible)
        }
    }

    fun updateEntityTransform(entity: SceneEntityUi, pos: Vec3Data, rot: Vec3Data, scale: Vec3Data, recordUndo: Boolean = false) {
        if (recordUndo) pushUndoSnapshot()
        _uiState.update { state ->
            state.copy(entities = state.entities.map {
                if (it.id == entity.id) it.copy(position = pos, rotation = rot, scale = scale) else it
            })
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
                mat.uvTiling, mat.useCheckerPattern,
            )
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
        _uiState.update { it.copy(currentSceneName = "UntitledScene", isPlaying = false) }
        glView?.runOnGlThread(syncAfter = true) {
            AstaNativeBridge.nativeClearScene()
            AstaNativeBridge.nativeCreateEntity("Sun_Light", EntityType.DIRECTIONAL_LIGHT.nativeValue, 0)
            AstaNativeBridge.nativeCreateEntity("Floor_Plane", EntityType.PLANE.nativeValue, 0)
            AstaNativeBridge.nativeCreateEntity("Hero_Cube", EntityType.CUBE.nativeValue, 0)
            AstaNativeBridge.nativeResetCamera()
        }
        setStatus("Created new scene")
    }

    fun resetShowcaseScene() {
        pushUndoSnapshot()
        _uiState.update { it.copy(currentSceneName = "ShowcaseScene", isPlaying = false) }
        glView?.runOnGlThread(syncAfter = true) { AstaNativeBridge.nativeResetDefaultScene() }
        setStatus("Loaded Showcase Scene")
    }

    fun saveScene(sceneName: String) {
        val s = _uiState.value
        val clean = sceneName.trim().ifEmpty { s.currentSceneName }
        val (clips, clipNames) = captureCustomClipState(s.entities)
        val json = SceneSerializer.toJson(
            sceneName = clean,
            entities = s.entities,
            materials = s.materials,
            ambientColor = s.ambientColor,
            ambientIntensity = s.ambientIntensity,
            shadowQuality = s.shadowQuality,
            customClips = clips,
            entityCustomClipNames = clipNames,
        )
        val ok = repo?.saveSceneJson(clean, json) == true
        if (ok) {
            _uiState.update { it.copy(currentSceneName = clean, activeDialog = EditorDialogType.NONE) }
            refreshAssets()
            setStatus("Saved scene: $clean.asta (v6)")
        } else {
            setStatus("Failed to save scene")
        }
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
            resetShowcaseScene()
            closeDialog()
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
                ambientColor = loaded.ambientColor,
                ambientIntensity = loaded.ambientIntensity,
                shadowQuality = loaded.shadowQuality,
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
        }
        applySnapshotToNative(
            SceneUndoSnapshot(
                entities = loaded.entities,
                materials = loaded.materials,
                selectedEntityId = firstEnt.id,
                customClips = loaded.customClips,
                entityCustomClipNames = loaded.entityCustomClipNames,
            )
        )
        setStatus("Opened scene: ${loaded.sceneName}")
    }

    // ======================== Content Browser ========================
    fun openFolder(folder: String) {
        _uiState.update { it.copy(currentFolder = folder, selectedAssetPath = null) }
        refreshAssets()
    }

    fun selectAsset(path: String?) = _uiState.update { it.copy(selectedAssetPath = path) }

    fun refreshAssets() {
        val r = repo ?: return
        val folder = _uiState.value.currentFolder
        viewModelScope.launch(Dispatchers.IO) {
            val folders = r.listFolders()
            val entries = r.listEntries(folder)
            _uiState.update {
                it.copy(
                    assetFolders = folders,
                    assetEntries = entries,
                )
            }
        }
    }

    fun createFolder(name: String) {
        val ok = repo?.createFolder(_uiState.value.currentFolder, name) == true
        refreshAssets()
        closeDialog()
        setStatus(if (ok) "Created folder: $name" else "Folder already exists or invalid")
    }

    fun renameSelectedAsset(newName: String) {
        val path = _uiState.value.selectedAssetPath ?: return
        val ok = repo?.renameAsset(path, newName) == true
        refreshAssets()
        closeDialog()
        setStatus(if (ok) "Renamed asset" else "Rename failed")
    }

    fun deleteSelectedAsset() {
        val path = _uiState.value.selectedAssetPath ?: return
        val ok = repo?.deleteAsset(path) == true
        _uiState.update { it.copy(selectedAssetPath = null) }
        refreshAssets()
        setStatus(if (ok) "Deleted asset" else "Delete failed")
    }

    fun importExternalFile(uri: Uri, displayName: String) {
        val r = repo ?: run {
            setStatus("Import failed: project storage unavailable")
            return
        }
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val destFolder = when (ext) {
            "png", "jpg", "jpeg", "webp" -> "Assets/Textures"
            "obj" -> "Assets/Models"
            "mp3", "wav", "ogg" -> "Assets/Audio"
            "asta" -> "Assets/Scenes"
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
                    p.contains("plane") -> createEntity(EntityType.PLANE)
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
            "askel" -> {
                createSkinnedCharacter()
                setBottomDockTab(2)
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

    fun openDialog(type: EditorDialogType) = _uiState.update { it.copy(activeDialog = type) }
    fun closeDialog() = _uiState.update { it.copy(activeDialog = EditorDialogType.NONE) }

    override fun onCleared() {
        super.onCleared()
        stressJob?.cancel()
    }
}
