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
    if (auto engine = AcquireEngine()) return static_cast<jint>(engine->OnTapSelect(x, y));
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
    if (auto engine = AcquireEngine()) engine->SelectEntity(static_cast<asta::u32>(id));
}

JNIEXPORT void JNICALL
Java_com_example_engine_AstaNativeBridge_nativeSetEntityVisible(JNIEnv*, jobject, jint id, jboolean visible) {
    if (auto engine = AcquireEngine()) engine->SetEntityVisible(static_cast<asta::u32>(id), visible == JNI_TRUE);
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
    jfloat er, jfloat eg, jfloat eb, jfloat uvTiling, jboolean useChecker
) {
    if (auto engine = AcquireEngine()) {
        return engine->UpdateMaterial(
            static_cast<asta::u32>(id), {r, g, b}, metallic, roughness, normalStrength,
            {er, eg, eb}, uvTiling, useChecker == JNI_TRUE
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
JNIEXPORT jfloatArray JNICALL
Java_com_example_engine_AstaNativeBridge_nativeGetTelemetry(JNIEnv* env, jobject) {
    constexpr jsize kFields = 27;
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
Java_com_example_engine_AstaNativeBridge_nativeGetGlVersion(JNIEnv* env, jobject) {
    if (auto engine = AcquireEngine()) return env->NewStringUTF(engine->GetGlVersion().c_str());
    return env->NewStringUTF("OpenGL ES 3.0");
}

} // extern "C"
