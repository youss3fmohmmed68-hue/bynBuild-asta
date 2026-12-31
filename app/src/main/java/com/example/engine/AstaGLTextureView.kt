package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Hardware-accelerated OpenGL ES 3.0 editor viewport built on TextureView + EGL14.
 * Supports tap-to-pick raycasting, single-finger orbit/gizmo transform, two-finger pan & zoom,
 * and race-free GL-thread scene synchronization.
 */
class AstaGLTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    var onSceneSync: ((entities: List<SceneEntityUi>, materials: List<MaterialUi>, selectedId: Int) -> Unit)? = null
    var onAnimationStateSync: ((clips: List<AnimClipUi>, bones: List<BoneUi>, keyframes: List<KeyframeUi>, events: String) -> Unit)? = null
    var onEnvironmentSync: ((env: EnvironmentStateUi) -> Unit)? = null
    var onEntityPicked: ((entityId: Int) -> Unit)? = null
    var onTransformEditBegin: (() -> Unit)? = null
    var onTransformEdited: (() -> Unit)? = null
    @Volatile var isMultiSelectMode: Boolean = false

    private var renderThread: AstaRenderThread? = null
    private var pendingStartRunnable: Runnable? = null
    private var latestSurfaceWidth: Int = 0
    private var latestSurfaceHeight: Int = 0
    private val pendingEvents = ConcurrentLinkedQueue<() -> Unit>()

    private var isActivityPaused: Boolean = false
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f
    private var lastFocusX: Float = 0f
    private var lastFocusY: Float = 0f
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var isTwoFinger: Boolean = false
    private var draggedDuringGesture: Boolean = false
    private var notifiedDragBegin: Boolean = false
    private var activeMouseButtons: Int = 0
    private val surfaceCreatedCounter = AtomicInteger(0)
    private val surfaceDestroyedCounter = AtomicInteger(0)
    private val eglErrorCounter = AtomicInteger(0)

    fun getSurfaceCreatedCount(): Int = surfaceCreatedCounter.get()
    fun getSurfaceDestroyedCount(): Int = surfaceDestroyedCounter.get()
    fun getEglErrorCount(): Int = eglErrorCounter.get()
    fun hasActiveContext(): Boolean = renderThread?.hasActiveContext() == true

    private val tapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val tx = e.x
                val ty = e.y
                val additive = isMultiSelectMode ||
                    (e.metaState and android.view.KeyEvent.META_SHIFT_ON) != 0 ||
                    (e.metaState and android.view.KeyEvent.META_CTRL_ON) != 0
                enqueue {
                    val hitId = AstaNativeBridge.nativeOnTapSelectEx(tx, ty, additive)
                    post { onEntityPicked?.invoke(hitId) }
                    dispatchSceneSyncFromGlThread(hitId)
                }
                return true
            }
        }
    )

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isTwoFinger = true
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                val panDx = detector.focusX - lastFocusX
                val panDy = detector.focusY - lastFocusY
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                enqueue {
                    AstaNativeBridge.nativeOnPinchZoom(factor)
                    if (panDx != 0f || panDy != 0f) {
                        AstaNativeBridge.nativeOnTwoFingerPan(panDx, panDy)
                    }
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isTwoFinger = false
            }
        }
    )

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        cancelPendingStart()
        stopRenderThread()
        latestSurfaceWidth = width
        latestSurfaceHeight = height
        val createdNum = surfaceCreatedCounter.incrementAndGet()
        Log.i(TAG, "SurfaceTexture available (#$createdNum): ${width}x${height}")
        // Defer native library loading and EGL14 shader compilation until after HWUI commits
        // frame #1, preventing SurfaceSyncGroup 1000ms timeouts on cold launch.
        val startTask = Runnable {
            pendingStartRunnable = null
            if (!isAvailable || surfaceTexture !== surface) return@Runnable
            val startWidth = latestSurfaceWidth.coerceAtLeast(1)
            val startHeight = latestSurfaceHeight.coerceAtLeast(1)
            val thread = AstaRenderThread(
                surfaceTexture = surface,
                initialWidth = startWidth,
                initialHeight = startHeight,
                events = pendingEvents,
                initiallyPaused = isActivityPaused,
                eglErrorCounter = eglErrorCounter,
                isRecreation = createdNum > 1,
                onReadySync = { dispatchSceneSyncFromGlThread(-1) },
            )
            renderThread = thread
            thread.start()
        }
        pendingStartRunnable = startTask
        post {
            if (pendingStartRunnable === startTask) {
                postDelayed(startTask, INITIAL_START_DELAY_MS)
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        latestSurfaceWidth = width
        latestSurfaceHeight = height
        renderThread?.onResize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val destroyedNum = surfaceDestroyedCounter.incrementAndGet()
        Log.i(TAG, "SurfaceTexture destroyed (#$destroyedNum)")
        cancelPendingStart()
        stopRenderThread()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (vScroll != 0f) {
                // Smooth scroll-wheel zoom compatible with mouse and trackpad on tablets.
                val scaleFactor = (1f + vScroll * 0.14f).coerceIn(0.65f, 1.45f)
                enqueue { AstaNativeBridge.nativeOnPinchZoom(scaleFactor) }
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val isMouse = event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE
        val isStylus = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
        val buttonState = event.buttonState

        if (!isMouse || (buttonState and MotionEvent.BUTTON_SECONDARY) == 0 && (buttonState and MotionEvent.BUTTON_TERTIARY) == 0) {
            tapDetector.onTouchEvent(event)
        }
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                activeMouseButtons = buttonState
                lastTouchX = event.x
                lastTouchY = event.y
                draggedDuringGesture = false
                notifiedDragBegin = false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                isTwoFinger = true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isTwoFinger && !scaleDetector.isInProgress && event.pointerCount == 1) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx != -1) {
                        val x = event.getX(idx)
                        val y = event.getY(idx)
                        val rawDx = x - lastTouchX
                        val rawDy = y - lastTouchY
                        lastTouchX = x
                        lastTouchY = y
                        if (rawDx != 0f || rawDy != 0f) {
                            val precision = when {
                                isStylus -> 0.85f
                                isMouse -> 0.90f
                                else -> 1.0f
                            }
                            val dx = rawDx * precision
                            val dy = rawDy * precision
                            val currentButtons = if (buttonState != 0) buttonState else activeMouseButtons
                            val middlePan = isMouse && (currentButtons and MotionEvent.BUTTON_TERTIARY) != 0
                            val rightOrbit = isMouse && (currentButtons and MotionEvent.BUTTON_SECONDARY) != 0
                            draggedDuringGesture = true
                            when {
                                middlePan -> enqueue { AstaNativeBridge.nativeOnTwoFingerPan(dx, dy) }
                                rightOrbit -> enqueue {
                                    // Pan/orbit without mutating selected actor transforms
                                    AstaNativeBridge.nativeOnTwoFingerPan(dx * 0.65f, dy * 0.65f)
                                }
                                else -> {
                                    if (!notifiedDragBegin) {
                                        notifiedDragBegin = true
                                        onTransformEditBegin?.invoke()
                                    }
                                    enqueue { AstaNativeBridge.nativeOnTouchDrag(dx, dy) }
                                }
                            }
                        }
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val pi = event.actionIndex
                val pid = event.getPointerId(pi)
                if (pid == activePointerId) {
                    val ni = if (pi == 0) 1 else 0
                    if (ni < event.pointerCount) {
                        lastTouchX = event.getX(ni)
                        lastTouchY = event.getY(ni)
                        activePointerId = event.getPointerId(ni)
                    }
                }
                if (event.pointerCount <= 2) isTwoFinger = false
            }

            MotionEvent.ACTION_UP -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                activeMouseButtons = 0
                isTwoFinger = false
                notifiedDragBegin = false
                if (draggedDuringGesture) {
                    draggedDuringGesture = false
                    enqueue {
                        dispatchSceneSyncFromGlThread(-1)
                        post { onTransformEdited?.invoke() }
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                // Palm rejection or interrupted gesture: clear all flags cleanly without committing phantom taps.
                activePointerId = MotionEvent.INVALID_POINTER_ID
                activeMouseButtons = 0
                isTwoFinger = false
                draggedDuringGesture = false
                notifiedDragBegin = false
            }
        }
        return true
    }

    /** Executes an action on the GL thread and optionally pushes a fresh scene/material snapshot to Compose. */
    fun runOnGlThread(syncAfter: Boolean = false, action: () -> Unit) {
        enqueue {
            action()
            if (syncAfter) {
                dispatchSceneSyncFromGlThread(-1)
            }
        }
    }

    fun requestSceneSync() {
        enqueue { dispatchSceneSyncFromGlThread(-1) }
    }

    fun onPause() {
        if (isActivityPaused) return
        isActivityPaused = true
        if (AstaNativeBridge.isLoaded()) {
            AstaNativeBridge.nativeOnPause()
        }
        renderThread?.setPaused(true)
    }

    fun onResume() {
        if (!isActivityPaused) return
        isActivityPaused = false
        if (AstaNativeBridge.isLoaded()) {
            enqueue { AstaNativeBridge.nativeOnResume() }
        }
        renderThread?.setPaused(false)
    }

    fun release() {
        cancelPendingStart()
        stopRenderThread()
        pendingEvents.clear()
    }

    private fun cancelPendingStart() {
        pendingStartRunnable?.let { removeCallbacks(it) }
        pendingStartRunnable = null
    }

    private fun dispatchSceneSyncFromGlThread(overrideSelectedId: Int) {
        val entities = AstaNativeBridge.parseSceneState(AstaNativeBridge.nativeGetSceneState())
        val materials = AstaNativeBridge.parseMaterialsState(AstaNativeBridge.nativeGetMaterialsState())
        val selected = if (overrideSelectedId >= 0) {
            overrideSelectedId
        } else {
            AstaNativeBridge.readTelemetrySnapshot().selectedEntityId
        }
        val selectedEnt = entities.firstOrNull { it.id == selected }
            ?: entities.firstOrNull { it.animEnabled }
        val clips = AstaNativeBridge.parseAnimClips(AstaNativeBridge.nativeGetAnimClipsState())
        val skelId = selectedEnt?.animSkeletonId?.takeIf { it > 0 } ?: 1
        val bones = AstaNativeBridge.parseSkeletonBones(AstaNativeBridge.nativeGetSkeletonState(skelId))
        val keyframes = if (selectedEnt != null) {
            AstaNativeBridge.parseEntityKeyframes(AstaNativeBridge.nativeGetEntityKeyframes(selectedEnt.id))
        } else {
            emptyList()
        }
        val events = AstaNativeBridge.nativeGetAnimEvents()
        val envState = AstaNativeBridge.parseEnvironmentState(AstaNativeBridge.nativeGetEnvironmentState())
        post {
            onSceneSync?.invoke(entities, materials, selected)
            onAnimationStateSync?.invoke(clips, bones, keyframes, events)
            if (envState != null) {
                onEnvironmentSync?.invoke(envState)
            }
        }
    }

    private fun enqueue(action: () -> Unit) {
        pendingEvents.offer(action)
        renderThread?.wakeUp()
    }

    private fun stopRenderThread() {
        val thread = renderThread ?: return
        renderThread = null
        thread.requestExit()
        try {
            thread.join(1500L)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private class AstaRenderThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int,
        private val events: ConcurrentLinkedQueue<() -> Unit>,
        initiallyPaused: Boolean,
        private val eglErrorCounter: AtomicInteger,
        private val isRecreation: Boolean,
        private val onReadySync: () -> Unit,
    ) : Thread("ASTA-GL-Thread") {

        private val lock = ReentrantLock()
        private val condition = lock.newCondition()
        @Volatile private var shouldExit = false
        @Volatile private var contextActive = false
        private var paused = initiallyPaused
        private var sizeChanged = true
        private var pendingWidth = initialWidth.coerceAtLeast(1)
        private var pendingHeight = initialHeight.coerceAtLeast(1)

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        fun hasActiveContext(): Boolean = contextActive && !shouldExit && isAlive

        fun onResize(width: Int, height: Int) {
            lock.withLock {
                pendingWidth = width.coerceAtLeast(1)
                pendingHeight = height.coerceAtLeast(1)
                sizeChanged = true
                condition.signalAll()
            }
        }

        fun setPaused(isPaused: Boolean) {
            lock.withLock {
                paused = isPaused
                condition.signalAll()
            }
        }

        fun wakeUp() {
            lock.withLock { condition.signalAll() }
        }

        fun requestExit() {
            lock.withLock {
                shouldExit = true
                condition.signalAll()
            }
        }

        override fun run() {
            // Load libasta_engine.so and initialize core engine state off the UI thread.
            AstaNativeBridge.ensureLoaded()
            AstaNativeBridge.nativeInit()
            lock.withLock {
                if (shouldExit) return
            }

            if (!initEgl()) {
                val err = EGL14.eglGetError()
                eglErrorCounter.incrementAndGet()
                Log.e(TAG, "EGL14 init failed (err=0x${err.toString(16)}); aborting render thread.")
                cleanupEgl()
                return
            }

            var surfaceCreated = false
            try {
                if (EGL14.eglGetCurrentContext() == EGL14.EGL_NO_CONTEXT) {
                    eglErrorCounter.incrementAndGet()
                    Log.e(TAG, "EGL context is not current after initEgl(); aborting surface creation.")
                    return
                }
                if (isRecreation) {
                    Log.i(TAG, "Surface recreated -> re-initializing GPU resources safely.")
                }
                AstaNativeBridge.nativeOnSurfaceCreated()
                surfaceCreated = true
                contextActive = true
                onReadySync()

                while (true) {
                    var widthToApply = 0
                    var heightToApply = 0
                    var shouldRender: Boolean

                    lock.withLock {
                        while (!shouldExit && paused && events.isEmpty()) {
                            try {
                                condition.await()
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                        if (shouldExit) return
                        if (sizeChanged) {
                            widthToApply = pendingWidth
                            heightToApply = pendingHeight
                            sizeChanged = false
                        }
                        shouldRender = !paused
                    }

                    while (true) {
                        val action = events.poll() ?: break
                        action()
                    }

                    if (widthToApply > 0 && heightToApply > 0) {
                        AstaNativeBridge.nativeOnSurfaceChanged(widthToApply, heightToApply)
                    }

                    if (shouldRender) {
                        AstaNativeBridge.nativeOnDrawFrame()
                        if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                            val err = EGL14.eglGetError()
                            eglErrorCounter.incrementAndGet()
                            if (err == EGL14.EGL_BAD_SURFACE || err == EGL14.EGL_CONTEXT_LOST) {
                                Log.w(TAG, "EGL surface/context lost (0x${err.toString(16)})")
                                return
                            } else {
                                Log.w(TAG, "eglSwapBuffers returned false (0x${err.toString(16)})")
                            }
                        }
                    }
                }
            } finally {
                contextActive = false
                if (surfaceCreated && AstaNativeBridge.isLoaded()) {
                    if (EGL14.eglGetCurrentContext() == EGL14.EGL_NO_CONTEXT &&
                        eglDisplay != EGL14.EGL_NO_DISPLAY &&
                        eglSurface != EGL14.EGL_NO_SURFACE &&
                        eglContext != EGL14.EGL_NO_CONTEXT
                    ) {
                        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    }
                    if (EGL14.eglGetCurrentContext() != EGL14.EGL_NO_CONTEXT) {
                        AstaNativeBridge.nativeOnSurfaceDestroyed()
                    }
                }
                cleanupEgl()
            }
        }

        private fun initEgl(): Boolean {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false

            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

            val config = chooseConfig(eglDisplay) ?: return false
            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return false

            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, intArrayOf(EGL14.EGL_NONE), 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) return false

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return false
            if (EGL14.eglGetCurrentContext() == EGL14.EGL_NO_CONTEXT ||
                EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW) == EGL14.EGL_NO_SURFACE
            ) {
                return false
            }
            EGL14.eglSwapInterval(eglDisplay, 1)
            Log.i(TAG, "EGL14 initialized (v${version[0]}.${version[1]}, GLES 3.0 context ready).")
            return true
        }

        private fun chooseConfig(display: EGLDisplay): EGLConfig? {
            val candidates = arrayOf(
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 0, EGL14.EGL_DEPTH_SIZE, 24, EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 0, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 0, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 5, EGL14.EGL_GREEN_SIZE, 6, EGL14.EGL_BLUE_SIZE, 5,
                    EGL14.EGL_ALPHA_SIZE, 0, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_STENCIL_SIZE, 0,
                    EGL14.EGL_NONE
                ),
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            for (c in candidates) {
                if (EGL14.eglChooseConfig(display, c, 0, configs, 0, 1, num, 0) && num[0] > 0 && configs[0] != null) {
                    return configs[0]
                }
            }
            return null
        }

        private fun cleanupEgl() {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    eglSurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
            }
            EGL14.eglReleaseThread()
        }

        companion object {
            private const val TAG = "ASTA_EGL"
            private const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        }
    }

    companion object {
        private const val TAG = "ASTA_EGL"
        private const val INITIAL_START_DELAY_MS = 160L
    }
}
