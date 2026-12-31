#include "core/Engine.h"
#include "core/Log.h"
#include <jni.h>
#include <memory>
#include <mutex>
#include <string>

namespace {

std::mutex g_engineMutex;
std::shared_ptr<asta::Engine> g_engine;

std::shared_ptr<asta::Engine> AcquireEngine() {
    std::lock_guard<std::mutex> lock(g_engineMutex);
    return g_engine;
}

std::shared_ptr<asta::Engine> GetOrCreateEngine() {
    std::lock_guard<std::mutex> lock(g_engineMutex);
    if (!g_engine) {
        g_engine = std::make_shared<asta::Engine>();
        g_engine->Initialize();
    }
    return g_engine;
}

std::string JStringToStd(JNIEnv* env, jstring jstr) {
    if (!jstr) return {};
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

} // namespace

extern "C" {

// ===================== Lifecycle =====================
JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeInit(JNIEnv*, jobject) {
    return GetOrCreateEngine()->Initialize() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnSurfaceCreated(JNIEnv*, jobject) {
    GetOrCreateEngine()->OnSurfaceCreated();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnSurfaceChanged(JNIEnv*, jobject, jint width, jint height) {
    if (auto engine = GetOrCreateEngine()) {
        engine->OnSurfaceChanged(static_cast<asta::i32>(width), static_cast<asta::i32>(height));
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnSurfaceDestroyed(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) {
        engine->OnSurfaceDestroyed();
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnDrawFrame(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->OnDrawFrame();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnPause(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->OnPause();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnResume(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->OnResume();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnDestroy(JNIEnv*, jobject) {
    std::shared_ptr<asta::Engine> toDestroy;
    {
        std::lock_guard<std::mutex> lock(g_engineMutex);
        toDestroy = std::move(g_engine);
    }
    if (toDestroy) {
        toDestroy->OnDestroy();
        ASTA_LOGI("JNI destroyed ASTA ENGINE Phase 2 cleanly.");
    }
}

// ===================== Input & Camera =====================
JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnTouchDrag(JNIEnv*, jobject, jfloat dx, jfloat dy) {
    if (auto engine = AcquireEngine()) engine->OnTouchDrag(dx, dy);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnTwoFingerPan(JNIEnv*, jobject, jfloat dx, jfloat dy) {
    if (auto engine = AcquireEngine()) engine->OnTwoFingerPan(dx, dy);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnPinchZoom(JNIEnv*, jobject, jfloat scaleFactor) {
    if (auto engine = AcquireEngine()) engine->OnPinchZoom(scaleFactor);
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnTapSelect(JNIEnv*, jobject, jfloat x, jfloat y) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->OnTapSelect(x, y, false));
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeOnTapSelectEx(JNIEnv*, jobject, jfloat x, jfloat y, jboolean additive) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->OnTapSelect(x, y, additive == JNI_TRUE));
    return 0;
}

// ===================== Viewport & Renderer Controls =====================
JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetProjectionMode(JNIEnv*, jobject, jint mode) {
    if (auto engine = AcquireEngine()) {
        engine->SetProjectionMode(mode == 1 ? asta::ProjectionMode::Orthographic : asta::ProjectionMode::Perspective);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetCameraViewPreset(JNIEnv*, jobject, jint preset) {
    if (auto engine = AcquireEngine()) {
        asta::CameraViewPreset p = asta::CameraViewPreset::Perspective;
        if (preset == 1) p = asta::CameraViewPreset::Top;
        else if (preset == 2) p = asta::CameraViewPreset::Front;
        else if (preset == 3) p = asta::CameraViewPreset::Side;
        engine->SetCameraViewPreset(p);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetTransformTool(JNIEnv*, jobject, jint tool) {
    if (auto engine = AcquireEngine()) {
        asta::TransformTool t = asta::TransformTool::Select;
        if (tool == 1) t = asta::TransformTool::Translate;
        else if (tool == 2) t = asta::TransformTool::Rotate;
        else if (tool == 3) t = asta::TransformTool::Scale;
        engine->SetTransformTool(t);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetGizmoAxisLock(JNIEnv*, jobject, jint axis) {
    if (auto engine = AcquireEngine()) {
        asta::GizmoAxisLock a = asta::GizmoAxisLock::Free;
        if (axis == 1) a = asta::GizmoAxisLock::X;
        else if (axis == 2) a = asta::GizmoAxisLock::Y;
        else if (axis == 3) a = asta::GizmoAxisLock::Z;
        engine->SetGizmoAxisLock(a);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetRenderMode(JNIEnv*, jobject, jint mode) {
    if (auto engine = AcquireEngine()) {
        asta::RenderMode r = asta::RenderMode::Lit;
        if (mode == 1) r = asta::RenderMode::Unlit;
        else if (mode == 2) r = asta::RenderMode::Wireframe;
        else if (mode == 3) r = asta::RenderMode::LitWire;
        engine->SetRenderMode(r);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetShadowQuality(JNIEnv*, jobject, jint size) {
    if (auto engine = AcquireEngine()) {
        asta::ShadowQuality q = asta::ShadowQuality::Medium;
        if (size <= 0) q = asta::ShadowQuality::Off;
        else if (size <= 512) q = asta::ShadowQuality::Low;
        else if (size >= 2048) q = asta::ShadowQuality::High;
        engine->SetShadowQuality(q);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetGridVisible(JNIEnv*, jobject, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetGridVisible(visible == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetAxesVisible(JNIEnv*, jobject, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetAxesVisible(visible == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetGizmosVisible(JNIEnv*, jobject, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetGizmosVisible(visible == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetFrustumCullingEnabled(JNIEnv*, jobject, jboolean enabled) {
    if (auto engine = AcquireEngine()) engine->SetFrustumCullingEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetBatchingEnabled(JNIEnv*, jobject, jboolean enabled) {
    if (auto engine = AcquireEngine()) engine->SetBatchingEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetSnapSettings(
    JNIEnv*, jobject, jboolean gridSnap, jfloat gridSize, jboolean rotSnap, jfloat rotDeg,
    jboolean scaleSnap, jfloat scaleStep, jboolean localSpace
) {
    if (auto engine = AcquireEngine()) {
        engine->SetSnapSettings(
            gridSnap == JNI_TRUE, gridSize,
            rotSnap == JNI_TRUE, rotDeg,
            scaleSnap == JNI_TRUE, scaleStep,
            localSpace == JNI_TRUE
        );
    }
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeReleaseUnusedAssets(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->ReleaseUnusedAssets());
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeFocusSelected(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->FocusSelectedEntity();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeResetCamera(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->ResetCamera();
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRecompileShaders(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) return engine->RecompileShaders() ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetPlaying(JNIEnv*, jobject, jboolean playing) {
    if (auto engine = AcquireEngine()) engine->SetPlaying(playing == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetSimPaused(JNIEnv*, jobject, jboolean paused) {
    if (auto engine = AcquireEngine()) engine->SetSimPaused(paused == JNI_TRUE);
}

// ===================== Entity CRUD =====================
JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeCreateEntity(
    JNIEnv* env, jobject, jstring name, jint type, jint parentId
) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->CreateEntity(
            JStringToStd(env, name),
            static_cast<asta::EntityType>(type),
            static_cast<asta::u32>(parentId)
        ));
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeDeleteEntity(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) return engine->DeleteEntity(static_cast<asta::u32>(id)) ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeDuplicateEntity(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->DuplicateEntity(static_cast<asta::u32>(id)));
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRenameEntity(JNIEnv* env, jobject, jint id, jstring name) {
    if (auto engine = AcquireEngine()) return engine->RenameEntity(static_cast<asta::u32>(id), JStringToStd(env, name)) ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeReparentEntity(JNIEnv*, jobject, jint id, jint parentId) {
    if (auto engine = AcquireEngine()) return engine->ReparentEntity(static_cast<asta::u32>(id), static_cast<asta::u32>(parentId)) ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSelectEntity(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) engine->SelectEntity(static_cast<asta::u32>(id), false);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSelectEntityEx(JNIEnv*, jobject, jint id, jboolean additive) {
    if (auto engine = AcquireEngine()) engine->SelectEntity(static_cast<asta::u32>(id), additive == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeToggleSelectEntity(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) engine->ToggleSelectEntity(static_cast<asta::u32>(id));
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeDuplicateSelected(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->DuplicateSelected());
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeDeleteSelected(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->DeleteSelected());
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityVisible(JNIEnv*, jobject, jint id, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetEntityVisible(static_cast<asta::u32>(id), visible == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityLocked(JNIEnv*, jobject, jint id, jboolean locked) {
    if (auto engine = AcquireEngine()) engine->SetEntityLocked(static_cast<asta::u32>(id), locked == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityTransform(
    JNIEnv*, jobject, jint id,
    jfloat px, jfloat py, jfloat pz,
    jfloat rx, jfloat ry, jfloat rz,
    jfloat sx, jfloat sy, jfloat sz
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityTransform(static_cast<asta::u32>(id), {px, py, pz}, {rx, ry, rz}, {sx, sy, sz});
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityMaterial(JNIEnv*, jobject, jint id, jint matId) {
    if (auto engine = AcquireEngine()) engine->SetEntityMaterial(static_cast<asta::u32>(id), static_cast<asta::u32>(matId));
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityShadows(JNIEnv*, jobject, jint id, jboolean castS, jboolean recvS) {
    if (auto engine = AcquireEngine()) engine->SetEntityShadows(static_cast<asta::u32>(id), castS == JNI_TRUE, recvS == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityLight(
    JNIEnv*, jobject, jint id, jfloat r, jfloat g, jfloat b,
    jfloat intensity, jfloat range, jfloat innerCone, jfloat outerCone, jboolean castShadows
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityLight(static_cast<asta::u32>(id), {r, g, b}, intensity, range, innerCone, outerCone, castShadows == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityAutoRotate(JNIEnv*, jobject, jint id, jboolean autoRotate) {
    if (auto engine = AcquireEngine()) engine->SetEntityAutoRotate(static_cast<asta::u32>(id), autoRotate == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetAmbientLighting(JNIEnv*, jobject, jfloat r, jfloat g, jfloat b, jfloat intensity) {
    if (auto engine = AcquireEngine()) engine->SetAmbientLighting({r, g, b}, intensity);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetAtmosphereSettings(
    JNIEnv*, jobject,
    jfloat zr, jfloat zg, jfloat zb,
    jfloat hr, jfloat hg, jfloat hb,
    jfloat rayleigh, jfloat mie, jfloat sunSize, jfloat sunGlow
) {
    if (auto engine = AcquireEngine()) {
        asta::SkyAtmosphereSettings s{};
        s.zenithR = zr; s.zenithG = zg; s.zenithB = zb;
        s.horizonR = hr; s.horizonG = hg; s.horizonB = hb;
        s.rayleighScatter = rayleigh;
        s.mieScatter = mie;
        s.sunDiscSize = sunSize;
        s.sunGlowIntensity = sunGlow;
        engine->SetSkyAtmosphereSettings(s);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetCloudSettings(
    JNIEnv*, jobject,
    jfloat coverage, jfloat density, jfloat altitude, jfloat scale, jfloat windSpeed
) {
    if (auto engine = AcquireEngine()) {
        asta::VolumetricCloudSettings c{};
        c.coverage = coverage;
        c.density = density;
        c.altitude = altitude;
        c.cloudScale = scale;
        c.windSpeed = windSpeed;
        engine->SetVolumetricCloudSettings(c);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetFogSettings(
    JNIEnv*, jobject,
    jfloat r, jfloat g, jfloat b,
    jfloat density, jfloat startDist, jfloat falloff
) {
    if (auto engine = AcquireEngine()) {
        asta::HeightFogSettings f{};
        f.colorR = r; f.colorG = g; f.colorB = b;
        f.density = density;
        f.startDistance = startDist;
        f.horizonFalloff = falloff;
        engine->SetHeightFogSettings(f);
    }
}

// ===================== Dynamic Components & Playable Character (UE Overhaul) =====================
JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeAddComponent(JNIEnv*, jobject, jint id, jint compType) {
    if (auto engine = AcquireEngine()) {
        return engine->AddComponent(static_cast<asta::u32>(id), static_cast<asta::ComponentType>(compType)) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRemoveComponent(JNIEnv*, jobject, jint id, jint compType) {
    if (auto engine = AcquireEngine()) {
        return engine->RemoveComponent(static_cast<asta::u32>(id), static_cast<asta::ComponentType>(compType)) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityCameraComponent(
    JNIEnv*, jobject, jint id, jboolean enabled, jfloat fovDeg, jboolean activePreview
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityCameraComponent(static_cast<asta::u32>(id), enabled == JNI_TRUE, fovDeg, activePreview == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityAudioComponent(
    JNIEnv* env, jobject, jint id, jboolean enabled, jstring clipPath, jfloat volume,
    jboolean loop, jboolean spatial3D, jfloat maxDistance, jboolean playing
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityAudioComponent(
            static_cast<asta::u32>(id), enabled == JNI_TRUE, JStringToStd(env, clipPath),
            volume, loop == JNI_TRUE, spatial3D == JNI_TRUE, maxDistance, playing == JNI_TRUE
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityCharacterComponent(
    JNIEnv*, jobject, jint id, jboolean enabled, jfloat moveSpeed, jfloat runMult, jfloat jumpVel, jboolean followCam
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityCharacterComponent(
            static_cast<asta::u32>(id), enabled == JNI_TRUE, moveSpeed, runMult, jumpVel, followCam == JNI_TRUE
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityCharacterSettings(
    JNIEnv*, jobject, jint id, jboolean enabled,
    jfloat moveSpeed, jfloat runMult, jfloat crouchSpeedMult, jfloat jumpVel,
    jfloat capsuleRadius, jfloat capsuleHeight, jfloat crouchHeight, jfloat gravityScale,
    jint cameraMode, jboolean cameraCollision, jfloat followDistance, jfloat followHeight
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityCharacterSettings(
            static_cast<asta::u32>(id), enabled == JNI_TRUE,
            moveSpeed, runMult, crouchSpeedMult, jumpVel,
            capsuleRadius, capsuleHeight, crouchHeight, gravityScale,
            cameraMode, cameraCollision == JNI_TRUE, followDistance, followHeight
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityMovementComponent(
    JNIEnv*, jobject, jint id, jboolean enabled, jfloat linearSpeed,
    jfloat ax, jfloat ay, jfloat az, jfloat patrolAmp,
    jfloat rx, jfloat ry, jfloat rz
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityMovementComponent(
            static_cast<asta::u32>(id), enabled == JNI_TRUE, linearSpeed,
            {ax, ay, az}, patrolAmp, {rx, ry, rz}
        );
    }
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeCreatePlayableCharacter(JNIEnv* env, jobject, jstring name, jint parentId) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->CreatePlayableCharacter(JStringToStd(env, name), static_cast<asta::u32>(parentId)));
    }
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetCharacterTouchInput(
    JNIEnv*, jobject, jfloat moveX, jfloat moveY, jboolean sprint, jboolean jump
) {
    if (auto engine = AcquireEngine()) {
        engine->SetCharacterTouchInput(moveX, moveY, sprint == JNI_TRUE, jump == JNI_TRUE, false);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetCharacterTouchInputV2(
    JNIEnv*, jobject, jfloat moveX, jfloat moveY, jboolean sprint, jboolean jump, jboolean crouch
) {
    if (auto engine = AcquireEngine()) {
        engine->SetCharacterTouchInput(moveX, moveY, sprint == JNI_TRUE, jump == JNI_TRUE, crouch == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetCharacterKeyboardInput(
    JNIEnv*, jobject, jboolean forward, jboolean backward, jboolean left, jboolean right, jboolean sprint, jboolean jump
) {
    if (auto engine = AcquireEngine()) {
        engine->SetCharacterKeyboardInput(
            forward == JNI_TRUE, backward == JNI_TRUE, left == JNI_TRUE, right == JNI_TRUE,
            sprint == JNI_TRUE, jump == JNI_TRUE, false
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetCharacterKeyboardInputV2(
    JNIEnv*, jobject, jboolean forward, jboolean backward, jboolean left, jboolean right, jboolean sprint, jboolean jump, jboolean crouch
) {
    if (auto engine = AcquireEngine()) {
        engine->SetCharacterKeyboardInput(
            forward == JNI_TRUE, backward == JNI_TRUE, left == JNI_TRUE, right == JNI_TRUE,
            sprint == JNI_TRUE, jump == JNI_TRUE, crouch == JNI_TRUE
        );
    }
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRunCharacterSelfTests(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->RunCharacterSelfTests().c_str());
    }
    return env->NewStringUTF("Engine not initialized.");
}

// ===================== Physics & World Systems (ASTA 0.4) =====================
JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityPhysics(
    JNIEnv*, jobject, jint id,
    jboolean enabled, jfloat mass, jboolean gravityEnabled,
    jboolean isStatic, jboolean isKinematic, jboolean collisionEnabled, jint shape
) {
    if (auto engine = AcquireEngine()) {
        asta::CollisionShape cShape = asta::CollisionShape::Box;
        if (shape == 1) cShape = asta::CollisionShape::Sphere;
        else if (shape == 2) cShape = asta::CollisionShape::AABB;
        engine->SetEntityPhysics(
            static_cast<asta::u32>(id),
            enabled == JNI_TRUE,
            mass,
            gravityEnabled == JNI_TRUE,
            isStatic == JNI_TRUE,
            isKinematic == JNI_TRUE,
            collisionEnabled == JNI_TRUE,
            cShape
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeApplyPhysicsImpulse(JNIEnv*, jobject, jint id, jfloat ix, jfloat iy, jfloat iz) {
    if (auto engine = AcquireEngine()) {
        engine->ApplyPhysicsImpulse(static_cast<asta::u32>(id), {ix, iy, iz});
    }
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRaycastEntityDown(JNIEnv* env, jobject, jint id) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->RaycastEntityDown(static_cast<asta::u32>(id)).c_str());
    }
    return env->NewStringUTF("0|0|0|0|0|0|1|0|0|0");
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetPhysicsDebugVisible(JNIEnv*, jobject, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetPhysicsDebugVisible(visible == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetTerrainEnabled(JNIEnv*, jobject, jboolean enabled) {
    if (auto engine = AcquireEngine()) engine->SetTerrainEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeLoadPhysicsValidationScene(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->LoadPhysicsValidationScene();
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRunPhysicsSelfTests(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->RunPhysicsSelfTests().c_str());
    }
    return env->NewStringUTF("Engine not initialized.");
}

// ===================== Vehicle Physics & Driving Systems (ASTA 0.5) =====================
JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeCreateVehicleActor(JNIEnv* env, jobject, jstring name, jint parentId) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->CreateVehicleActor(
            JStringToStd(env, name),
            static_cast<asta::u32>(parentId)
        ));
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeAttachVehicleWheels(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) {
        return engine->AttachVehicleWheels(static_cast<asta::u32>(id)) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityVehicle(
    JNIEnv*, jobject, jint id,
    jboolean enabled, jfloat mass, jfloat engineForce, jfloat brakeForce,
    jfloat maxSteerAngleDeg, jfloat maxSpeedKmh, jint gearCount,
    jfloat wheelRadius, jfloat suspensionStrength, jfloat suspensionDamping
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityVehicle(
            static_cast<asta::u32>(id),
            enabled == JNI_TRUE,
            mass,
            engineForce,
            brakeForce,
            maxSteerAngleDeg,
            maxSpeedKmh,
            static_cast<asta::i32>(gearCount),
            wheelRadius,
            suspensionStrength,
            suspensionDamping
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetVehicleTouchInput(
    JNIEnv*, jobject, jfloat throttle, jfloat brakeOrReverse, jfloat steer, jboolean handbrake
) {
    if (auto engine = AcquireEngine()) {
        engine->SetVehicleTouchInput(throttle, brakeOrReverse, steer, handbrake == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetVehicleKeyboardInput(
    JNIEnv*, jobject, jboolean forward, jboolean backward, jboolean left, jboolean right, jboolean handbrake
) {
    if (auto engine = AcquireEngine()) {
        engine->SetVehicleKeyboardInput(
            forward == JNI_TRUE,
            backward == JNI_TRUE,
            left == JNI_TRUE,
            right == JNI_TRUE,
            handbrake == JNI_TRUE
        );
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeResetVehicle(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) {
        return engine->ResetVehicle(static_cast<asta::u32>(id)) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetVehicleCameraMode(JNIEnv*, jobject, jint mode) {
    if (auto engine = AcquireEngine()) {
        asta::VehicleCameraMode camMode = asta::VehicleCameraMode::EditorOrbit;
        if (mode == 1) camMode = asta::VehicleCameraMode::ThirdPersonFollow;
        else if (mode == 2) camMode = asta::VehicleCameraMode::FirstPersonHood;
        engine->SetVehicleCameraMode(camMode);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetVehicleCameraConfig(
    JNIEnv*, jobject, jfloat distance, jfloat height, jfloat smoothness
) {
    if (auto engine = AcquireEngine()) {
        engine->SetVehicleCameraConfig(distance, height, smoothness);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetVehicleDebugVisible(JNIEnv*, jobject, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetVehicleDebugVisible(visible == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeLoadVehicleValidationScene(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->LoadVehicleValidationScene();
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRunVehicleSelfTests(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->RunVehicleSelfTests().c_str());
    }
    return env->NewStringUTF("Engine not initialized.");
}

// ===================== Advanced Animation Systems (ASTA 0.6) =====================
JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeCreateSkinnedCharacter(JNIEnv* env, jobject, jstring name, jint parentId) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->CreateSkinnedCharacter(
            JStringToStd(env, name),
            static_cast<asta::u32>(parentId)
        ));
    }
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeImportSkeletalObjEntity(JNIEnv* env, jobject, jstring name, jstring objSource) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->ImportSkeletalObjEntity(
            JStringToStd(env, name),
            JStringToStd(env, objSource)
        ));
    }
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityAnimation(
    JNIEnv*, jobject, jint id,
    jboolean enabled, jint skeletonId, jint clipId, jint secondaryClipId,
    jfloat blendWeight, jfloat playbackSpeed, jboolean playing, jboolean loop,
    jboolean useStateMachine, jfloat stateSpeedParam, jboolean bindToVehicle
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityAnimation(
            static_cast<asta::u32>(id),
            enabled == JNI_TRUE,
            static_cast<asta::u32>(skeletonId),
            static_cast<asta::u32>(clipId),
            static_cast<asta::u32>(secondaryClipId),
            blendWeight,
            playbackSpeed,
            playing == JNI_TRUE,
            loop == JNI_TRUE,
            useStateMachine == JNI_TRUE,
            stateSpeedParam,
            bindToVehicle == JNI_TRUE
        );
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeTriggerEntityAnimationAction(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) {
        engine->TriggerEntityAnimationAction(static_cast<asta::u32>(id));
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSeekEntityAnimation(JNIEnv*, jobject, jint id, jfloat timeSec) {
    if (auto engine = AcquireEngine()) {
        engine->SeekEntityAnimation(static_cast<asta::u32>(id), timeSec);
    }
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeAddOrUpdateEntityKeyframe(JNIEnv*, jobject, jint id, jfloat timeSec, jint interpMode) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->AddOrUpdateEntityKeyframe(
            static_cast<asta::u32>(id),
            timeSec,
            static_cast<asta::i32>(interpMode)
        ));
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRemoveEntityKeyframe(JNIEnv*, jobject, jint id, jfloat timeSec) {
    if (auto engine = AcquireEngine()) {
        return engine->RemoveEntityKeyframe(static_cast<asta::u32>(id), timeSec) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeCreateCustomAnimationClip(JNIEnv* env, jobject, jstring pipeSerializedClip) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->CreateCustomAnimationClip(JStringToStd(env, pipeSerializedClip)));
    }
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetSkeletonDebugVisible(JNIEnv*, jobject, jboolean visible) {
    if (auto engine = AcquireEngine()) {
        engine->SetSkeletonDebugVisible(visible == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeLoadAnimationValidationScene(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) {
        engine->LoadAnimationValidationScene();
    }
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRunAnimationSelfTests(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->RunAnimationSelfTests().c_str());
    }
    return env->NewStringUTF("Engine not initialized.");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetAnimClipsState(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetAnimClipsStateString().c_str());
    }
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetSkeletonState(JNIEnv* env, jobject, jint skeletonId) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetSkeletonStateString(static_cast<asta::u32>(skeletonId)).c_str());
    }
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetEntityKeyframes(JNIEnv* env, jobject, jint entityId) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetEntityKeyframesString(static_cast<asta::u32>(entityId)).c_str());
    }
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetAnimEvents(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetAnimEventsString().c_str());
    }
    return env->NewStringUTF("");
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntitySelectedBone(JNIEnv*, jobject, jint entityId, jint boneIndex) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntitySelectedBone(static_cast<asta::u32>(entityId), static_cast<asta::i32>(boneIndex));
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityBoneOverride(
    JNIEnv*, jobject, jint entityId, jint boneIndex,
    jfloat px, jfloat py, jfloat pz,
    jfloat rx, jfloat ry, jfloat rz,
    jfloat sx, jfloat sy, jfloat sz
) {
    if (auto engine = AcquireEngine()) {
        return engine->SetEntityBoneOverride(
            static_cast<asta::u32>(entityId),
            static_cast<asta::i32>(boneIndex),
            {px, py, pz},
            {rx, ry, rz},
            {sx, sy, sz}
        ) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeResetEntityBoneOverrides(JNIEnv*, jobject, jint entityId) {
    if (auto engine = AcquireEngine()) {
        engine->ResetEntityBoneOverrides(static_cast<asta::u32>(entityId));
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityAnimStateMachineConfig(
    JNIEnv*, jobject, jint entityId,
    jfloat walkThresh, jfloat runThresh, jfloat transitionDur,
    jboolean allowJump, jboolean allowCrouch, jint defaultState
) {
    if (auto engine = AcquireEngine()) {
        engine->SetEntityAnimStateMachineConfig(
            static_cast<asta::u32>(entityId),
            walkThresh, runThresh, transitionDur,
            allowJump == JNI_TRUE, allowCrouch == JNI_TRUE,
            static_cast<asta::i32>(defaultState)
        );
    }
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRegisterSkeletonFromPayload(
    JNIEnv* env, jobject, jstring name, jstring payload
) {
    if (auto engine = AcquireEngine()) {
        const std::string n = JStringToStd(env, name);
        const std::string p = JStringToStd(env, payload);
        return static_cast<jint>(engine->RegisterSkeletonFromPayload(n, p));
    }
    return 0;
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRetargetAnimationClip(
    JNIEnv* env, jobject, jint srcSkelId, jint dstSkelId, jint srcClipId,
    jstring newClipName, jstring boneMapPayload
) {
    if (auto engine = AcquireEngine()) {
        const std::string n = JStringToStd(env, newClipName);
        const std::string m = JStringToStd(env, boneMapPayload);
        return env->NewStringUTF(engine->RetargetAnimationClip(
            static_cast<asta::u32>(srcSkelId),
            static_cast<asta::u32>(dstSkelId),
            static_cast<asta::u32>(srcClipId),
            n, m
        ).c_str());
    }
    return env->NewStringUTF("ERROR: Engine not initialized.");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetSkeletonsList(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetSkeletonsListString().c_str());
    }
    return env->NewStringUTF("");
}

// ===================== Material & Texture & OBJ =====================
JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeCreateMaterial(
    JNIEnv* env, jobject, jstring name, jfloat r, jfloat g, jfloat b, jfloat metallic, jfloat roughness
) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->CreateMaterial(JStringToStd(env, name), {r, g, b}, metallic, roughness));
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeUpdateMaterial(
    JNIEnv*, jobject, jint id, jfloat r, jfloat g, jfloat b,
    jfloat metallic, jfloat roughness, jfloat normalStrength,
    jfloat er, jfloat eg, jfloat eb, jfloat uvTiling, jboolean useChecker, jfloat alpha
) {
    if (auto engine = AcquireEngine()) {
        return engine->UpdateMaterial(
            static_cast<asta::u32>(id), {r, g, b}, metallic, roughness, normalStrength,
            {er, eg, eb}, uvTiling, useChecker == JNI_TRUE, alpha
        ) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeAssignMaterialTexture(
    JNIEnv*, jobject, jint matId, jint texId, jboolean isNormalMap
) {
    if (auto engine = AcquireEngine()) {
        return engine->AssignMaterialTexture(
            static_cast<asta::u32>(matId), static_cast<asta::u32>(texId), isNormalMap == JNI_TRUE
        ) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeDeleteMaterial(JNIEnv*, jobject, jint id) {
    if (auto engine = AcquireEngine()) return engine->DeleteMaterial(static_cast<asta::u32>(id)) ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeUploadTextureRGBA(
    JNIEnv* env, jobject, jstring name, jbyteArray rgbaArray, jint width, jint height, jboolean isNormalMap
) {
    if (!rgbaArray) return 0;
    auto engine = AcquireEngine();
    if (!engine) return 0;
    if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return 0;
    const jsize len = env->GetArrayLength(rgbaArray);
    const int64_t expectedBytes = static_cast<int64_t>(width) * static_cast<int64_t>(height) * 4;
    if (static_cast<int64_t>(len) < expectedBytes) return 0;
    jbyte* bytes = env->GetByteArrayElements(rgbaArray, nullptr);
    if (!bytes) return 0;
    const asta::u32 texId = engine->UploadTextureRGBA(
        JStringToStd(env, name), reinterpret_cast<const asta::u8*>(bytes), width, height, isNormalMap == JNI_TRUE
    );
    env->ReleaseByteArrayElements(rgbaArray, bytes, JNI_ABORT);
    return static_cast<jint>(texId);
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeImportObjEntity(
    JNIEnv* env, jobject, jstring name, jstring objSource
) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->ImportObjEntity(JStringToStd(env, name), JStringToStd(env, objSource)));
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeAssignMaterialTextureSlot(
    JNIEnv*, jobject, jint matId, jint texId, jint slot
) {
    if (auto engine = AcquireEngine()) {
        return engine->AssignMaterialTextureSlot(
            static_cast<asta::u32>(matId),
            static_cast<asta::u32>(texId),
            static_cast<asta::i32>(slot)
        ) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetMaterialPbrExtras(
    JNIEnv*, jobject, jint matId, jfloat alphaCutoff, jboolean doubleSided
) {
    if (auto engine = AcquireEngine()) {
        return engine->SetMaterialPbrExtras(
            static_cast<asta::u32>(matId),
            alphaCutoff,
            doubleSided == JNI_TRUE
        ) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeRegisterBoneAnimationClip(
    JNIEnv* env, jobject, jstring name, jfloat durationSec, jboolean loop, jstring boneTracksPayload
) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->RegisterBoneAnimationClip(
            JStringToStd(env, name),
            durationSec,
            loop == JNI_TRUE,
            JStringToStd(env, boneTracksPayload)
        ));
    }
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeImportGltfPartEntity(
    JNIEnv* env, jobject,
    jstring name, jint parentId, jstring objSource, jboolean isSkinned, jint materialId,
    jfloat px, jfloat py, jfloat pz,
    jfloat rx, jfloat ry, jfloat rz,
    jfloat sx, jfloat sy, jfloat sz,
    jint skeletonId
) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->ImportGltfPartEntity(
            JStringToStd(env, name),
            static_cast<asta::u32>(parentId),
            JStringToStd(env, objSource),
            isSkinned == JNI_TRUE,
            static_cast<asta::u32>(materialId),
            {px, py, pz},
            {rx, ry, rz},
            {sx, sy, sz},
            static_cast<asta::u32>(skeletonId)
        ));
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeBindVehicleWheelEntity(
    JNIEnv*, jobject, jint vehicleId, jint wheelIndex, jint wheelEntityId
) {
    if (auto engine = AcquireEngine()) {
        return engine->BindVehicleWheelEntity(
            static_cast<asta::u32>(vehicleId),
            static_cast<asta::i32>(wheelIndex),
            static_cast<asta::u32>(wheelEntityId)
        ) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeResetDefaultScene(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->ResetDefaultScene();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeLoadValidationScene(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->LoadValidationScene();
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeLoadStressTestScene(JNIEnv*, jobject, jint meshCount) {
    if (auto engine = AcquireEngine()) engine->LoadStressTestScene(static_cast<asta::i32>(meshCount));
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeClearScene(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->ClearScene();
}

// ===================== Telemetry & State Sync =====================
// [0]=fps, [1]=frameMs, [2]=draws, [3]=tris, [4]=lines, [5]=lights, [6]=shadowSize,
// [7]=selectedId, [8]=isPlaying, [9]=viewW, [10]=viewH, [11]=state,
// [12]=camYaw, [13]=camPitch, [14]=camDist,
// [15]=posX, [16]=posY, [17]=posZ, [18]=rotX, [19]=rotY, [20]=rotZ, [21]=scaleX, [22]=scaleY, [23]=scaleZ
// [24]=glErrorCount, [25]=lastGlError, [26]=activeTextureCount
// ASTA 0.3: [27]=visibleObjects, [28]=culledObjects, [29]=batchCount, [30]=instancedObjects,
// [31]=cpuFrameTimeMs, [32]=gpuFrameTimeMs (-1 if unsupported), [33]=gpuMemoryKb,
// [34]=assetCacheHits, [35]=dirtyTransformUpdates
// ASTA 0.4: [36]=physicsBodies, [37]=activePhysicsBodies, [38]=collisionCount,
// [39]=physicsSubsteps, [40]=physicsStepMs, [41]=spatialCells, [42]=terrainEnabled
// ASTA 0.5: [43]=vehicleCount, [44]=activeVehicleId, [45]=vehicleSpeedKmh, [46]=vehicleGear,
// [47]=vehicleRpm, [48]=vehicleSteerDeg, [49]=vehicleGroundedWheels, [50]=vehicleCameraMode, [51]=vehicleStepMs
// ASTA 0.6: [52]=animatedEntities, [53]=skinnedMeshes, [54]=animClipCount, [55]=animSkeletonCount,
// [56]=activeAnimBones, [57]=animPlayheadSec, [58]=animDurationSec, [59]=animStateId, [60]=animBlendWeight, [61]=animStepMs
// UE Overhaul: [62]=simPaused, [63]=multiSelectCount, [64]=activeCharSpeed, [65]=activeCharGrounded, [66]=cameraComponentCount, [67]=audioComponentCount
JNIEXPORT jfloatArray JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetTelemetry(JNIEnv* env, jobject) {
    // ASTA 0.8: [68]=activeCharCrouching, [69]=activeCharCameraMode
    // ASTA 1.0: [70]=waterEnabled, [71]=foliageInstanceCount, [72]=exposureEV
    constexpr jsize kFields = 73;
    jfloat buf[kFields]{};

    if (auto engine = AcquireEngine()) {
        const asta::EngineTelemetry t = engine->GetTelemetry();
        buf[0]  = t.stats.fps;
        buf[1]  = t.stats.frameTimeMs;
        buf[2]  = static_cast<jfloat>(t.stats.drawCalls);
        buf[3]  = static_cast<jfloat>(t.stats.triangleCount);
        buf[4]  = static_cast<jfloat>(t.stats.lineCount);
        buf[5]  = static_cast<jfloat>(t.stats.lightCount);
        buf[6]  = static_cast<jfloat>(t.stats.shadowMapSize);
        buf[7]  = static_cast<jfloat>(t.stats.selectedEntityId);
        buf[8]  = t.stats.isPlaying ? 1.0f : 0.0f;
        buf[9]  = static_cast<jfloat>(t.stats.viewportWidth);
        buf[10] = static_cast<jfloat>(t.stats.viewportHeight);
        buf[11] = static_cast<jfloat>(static_cast<asta::i32>(t.state));
        buf[12] = t.cameraYawDeg;
        buf[13] = t.cameraPitchDeg;
        buf[14] = t.cameraDistance;
        buf[15] = t.selectedPosX;
        buf[16] = t.selectedPosY;
        buf[17] = t.selectedPosZ;
        buf[18] = t.selectedRotX;
        buf[19] = t.selectedRotY;
        buf[20] = t.selectedRotZ;
        buf[21] = t.selectedScaleX;
        buf[22] = t.selectedScaleY;
        buf[23] = t.selectedScaleZ;
        buf[24] = static_cast<jfloat>(engine->GetGlErrorCount());
        buf[25] = static_cast<jfloat>(engine->GetLastGlError());
        buf[26] = static_cast<jfloat>(engine->GetActiveTextureCount());
        buf[27] = static_cast<jfloat>(t.stats.visibleObjects);
        buf[28] = static_cast<jfloat>(t.stats.culledObjects);
        buf[29] = static_cast<jfloat>(t.stats.batchCount);
        buf[30] = static_cast<jfloat>(t.stats.instancedObjects);
        buf[31] = t.stats.cpuFrameTimeMs;
        buf[32] = t.stats.gpuFrameTimeMs;
        buf[33] = static_cast<jfloat>(t.stats.gpuMemoryKb);
        buf[34] = static_cast<jfloat>(t.stats.assetCacheHits);
        buf[35] = static_cast<jfloat>(t.stats.dirtyTransformUpdates);
        buf[36] = static_cast<jfloat>(t.stats.physicsBodies);
        buf[37] = static_cast<jfloat>(t.stats.activePhysicsBodies);
        buf[38] = static_cast<jfloat>(t.stats.collisionCount);
        buf[39] = static_cast<jfloat>(t.stats.physicsSubsteps);
        buf[40] = t.stats.physicsStepMs;
        buf[41] = static_cast<jfloat>(t.stats.spatialCells);
        buf[42] = t.stats.terrainEnabled ? 1.0f : 0.0f;
        buf[43] = static_cast<jfloat>(t.stats.vehicleCount);
        buf[44] = static_cast<jfloat>(t.stats.activeVehicleId);
        buf[45] = t.stats.vehicleSpeedKmh;
        buf[46] = static_cast<jfloat>(t.stats.vehicleGear);
        buf[47] = t.stats.vehicleRpm;
        buf[48] = t.stats.vehicleSteerDeg;
        buf[49] = static_cast<jfloat>(t.stats.vehicleGroundedWheels);
        buf[50] = static_cast<jfloat>(t.stats.vehicleCameraMode);
        buf[51] = t.stats.vehicleStepMs;
        buf[52] = static_cast<jfloat>(t.stats.animatedEntities);
        buf[53] = static_cast<jfloat>(t.stats.skinnedMeshes);
        buf[54] = static_cast<jfloat>(t.stats.animClipCount);
        buf[55] = static_cast<jfloat>(t.stats.animSkeletonCount);
        buf[56] = static_cast<jfloat>(t.stats.activeAnimBones);
        buf[57] = t.stats.animPlayheadSec;
        buf[58] = t.stats.animDurationSec;
        buf[59] = static_cast<jfloat>(t.stats.animStateId);
        buf[60] = t.stats.animBlendWeight;
        buf[61] = t.stats.animStepMs;
        buf[62] = t.stats.simPaused ? 1.0f : 0.0f;
        buf[63] = static_cast<jfloat>(t.stats.multiSelectCount);
        buf[64] = t.stats.activeCharSpeed;
        buf[65] = t.stats.activeCharGrounded ? 1.0f : 0.0f;
        buf[66] = static_cast<jfloat>(t.stats.cameraComponentCount);
        buf[67] = static_cast<jfloat>(t.stats.audioComponentCount);
        buf[68] = t.stats.activeCharCrouching ? 1.0f : 0.0f;
        buf[69] = static_cast<jfloat>(t.stats.activeCharCameraMode);
        buf[70] = t.stats.waterEnabled ? 1.0f : 0.0f;
        buf[71] = static_cast<jfloat>(t.stats.foliageInstanceCount);
        buf[72] = t.stats.exposureEV;
    }

    jfloatArray arr = env->NewFloatArray(kFields);
    if (arr) env->SetFloatArrayRegion(arr, 0, kFields, buf);
    return arr;
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetDiagnosticsReport(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetDiagnosticsReport().c_str());
    }
    return env->NewStringUTF("Engine not initialized.");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetSceneState(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetSceneStateString().c_str());
    }
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetMaterialsState(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) {
        return env->NewStringUTF(engine->GetMaterialsStateString().c_str());
    }
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetGpuInfo(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) return env->NewStringUTF(engine->GetGpuRenderer().c_str());
    return env->NewStringUTF("Unknown GPU");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetEnvironmentState(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) return env->NewStringUTF(engine->GetEnvironmentStateString().c_str());
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetGlVersion(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) return env->NewStringUTF(engine->GetGlVersion().c_str());
    return env->NewStringUTF("OpenGL ES 3.0");
}

// ==================== ASTA 1.0 LANDSCAPE, FOLIAGE, WATER & LIGHTING ====================
JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeApplyTerrainBrush(
    JNIEnv*, jobject, jfloat wx, jfloat wz, jfloat radius, jfloat strength, jint mode, jint paintLayer, jboolean pushUndo
) {
    if (auto engine = AcquireEngine()) {
        return engine->ApplyTerrainBrush(wx, wz, radius, strength, mode, paintLayer, pushUndo) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeTerrainUndo(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) return engine->TerrainUndo() ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeTerrainRedo(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) return engine->TerrainRedo() ? JNI_TRUE : JNI_FALSE;
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeFlattenTerrain(JNIEnv*, jobject, jfloat heightY) {
    if (auto engine = AcquireEngine()) engine->FlattenTerrain(heightY);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeResetTerrainProcedural(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->ResetTerrainProcedural();
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeExportTerrainCsv(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) return env->NewStringUTF(engine->ExportTerrainCsv().c_str());
    return env->NewStringUTF("");
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeImportTerrainCsv(JNIEnv* env, jobject, jstring csvStr) {
    if (auto engine = AcquireEngine()) {
        const char* c = csvStr ? env->GetStringUTFChars(csvStr, nullptr) : "";
        const std::string s(c ? c : "");
        if (csvStr && c) env->ReleaseStringUTFChars(csvStr, c);
        return engine->ImportTerrainCsv(s) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativePaintFoliageBrush(
    JNIEnv*, jobject, jfloat cx, jfloat cz, jfloat radius, jint count, jint type,
    jboolean randRot, jboolean randScale, jfloat minScale, jfloat maxScale
) {
    if (auto engine = AcquireEngine()) {
        return static_cast<jint>(engine->PaintFoliageBrush(cx, cz, radius, count, type, randRot, randScale, minScale, maxScale));
    }
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_example_engine_AstaNativeBridge_nativeEraseFoliageBrush(JNIEnv*, jobject, jfloat cx, jfloat cz, jfloat radius) {
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->EraseFoliageBrush(cx, cz, radius));
    return 0;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeClearFoliage(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->ClearFoliage();
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_AstaNativeBridge_nativeExportFoliageCsv(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) return env->NewStringUTF(engine->ExportFoliageCsv().c_str());
    return env->NewStringUTF("");
}

JNIEXPORT jboolean JNICALL
Java_com_example_engine_AstaNativeBridge_nativeImportFoliageCsv(JNIEnv* env, jobject, jstring csvStr) {
    if (auto engine = AcquireEngine()) {
        const char* c = csvStr ? env->GetStringUTFChars(csvStr, nullptr) : "";
        const std::string s(c ? c : "");
        if (csvStr && c) env->ReleaseStringUTFChars(csvStr, c);
        return engine->ImportFoliageCsv(s) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetWaterSettings(
    JNIEnv*, jobject, jboolean enabled, jfloat levelY, jfloat extent,
    jfloat sr, jfloat sg, jfloat sb, jfloat dr, jfloat dg, jfloat db,
    jfloat opacity, jfloat waveHeight, jfloat waveSpeed, jfloat reflStrength, jboolean collisionEnabled
) {
    if (auto engine = AcquireEngine()) {
        asta::WaterSettings ws;
        ws.enabled = enabled;
        ws.levelY = levelY;
        ws.extent = extent;
        ws.shallowR = sr; ws.shallowG = sg; ws.shallowB = sb;
        ws.deepR = dr; ws.deepG = dg; ws.deepB = db;
        ws.opacity = opacity;
        ws.waveHeight = waveHeight;
        ws.waveSpeed = waveSpeed;
        ws.reflectionStrength = reflStrength;
        ws.collisionEnabled = collisionEnabled;
        engine->SetWaterSettings(ws);
    }
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetExposureEV(JNIEnv*, jobject, jfloat ev) {
    if (auto engine = AcquireEngine()) engine->SetExposureEV(ev);
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeFrameAllEntities(JNIEnv*, jobject) {
    if (auto engine = AcquireEngine()) engine->FrameAllEntities();
}

} // extern "C"
