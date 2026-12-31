#include "character/CharacterController.h"
#include "math/Vec.h"
#include "math/Mat4.h"
#include <algorithm>
#include <cmath>
#include <sstream>

namespace asta {

inline f32 Lerp(f32 a, f32 b, f32 t) {
    return a + (b - a) * Clamp(t, 0.0f, 1.0f);
}

inline Vec3 Lerp(const Vec3& a, const Vec3& b, f32 t) {
    const f32 alpha = Clamp(t, 0.0f, 1.0f);
    return {
        a.x + (b.x - a.x) * alpha,
        a.y + (b.y - a.y) * alpha,
        a.z + (b.z - a.z) * alpha
    };
}

void CharacterController::SetTouchInput(f32 moveX, f32 moveY, bool sprint, bool jump) {
    m_touchInput.moveX = Clamp(moveX, -1.0f, 1.0f);
    m_touchInput.moveY = Clamp(moveY, -1.0f, 1.0f);
    m_touchInput.sprint = sprint;
    if (jump) {
        m_touchInput.jumpRequested = true;
    }
}

void CharacterController::SetKeyboardInput(bool forward, bool backward, bool left, bool right, bool sprint, bool jump) {
    f32 x = 0.0f;
    f32 y = 0.0f;
    if (right) x += 1.0f;
    if (left) x -= 1.0f;
    if (forward) y += 1.0f;
    if (backward) y -= 1.0f;
    m_keyInput.moveX = x;
    m_keyInput.moveY = y;
    m_keyInput.sprint = sprint;
    if (jump) {
        m_keyInput.jumpRequested = true;
    }
}

void CharacterController::ClearInput() {
    m_touchInput = {};
    m_keyInput = {};
    m_orbitYawOffsetDeg = 0.0f;
    m_orbitPitchOffsetDeg = 16.0f;
    m_followDistScale = 1.0f;
    m_cameraInitialized = false;
}

void CharacterController::AddCameraOrbitOffset(f32 deltaYawDeg, f32 deltaPitchDeg) {
    m_orbitYawOffsetDeg += deltaYawDeg;
    while (m_orbitYawOffsetDeg > 180.0f) m_orbitYawOffsetDeg -= 360.0f;
    while (m_orbitYawOffsetDeg < -180.0f) m_orbitYawOffsetDeg += 360.0f;
    m_orbitPitchOffsetDeg = Clamp(m_orbitPitchOffsetDeg + deltaPitchDeg, -18.0f, 65.0f);
}

void CharacterController::AdjustFollowDistance(f32 scaleFactor) {
    if (scaleFactor > 0.01f) {
        m_followDistScale = Clamp(m_followDistScale / scaleFactor, 0.45f, 2.2f);
    }
}

f32 CharacterController::SampleGroundHeight(
    const Scene& scene,
    PhysicsWorld& physicsWorld,
    const TerrainSystem* terrain,
    const Entity& characterEntity
) const {
    f32 highestGround = -1000.0f;
    const Vec3 pos = scene.GetWorldMatrix(characterEntity.id).GetTranslation();
    if (terrain != nullptr && terrain->IsEnabled()) {
        highestGround = std::max(highestGround, terrain->SampleHeight(pos.x, pos.z));
    }

    PhysicsRaycastHit hit{};
    if (physicsWorld.DetectGround(scene, terrain, characterEntity.id, hit)) {
        highestGround = std::max(highestGround, hit.position.y);
    }
    return highestGround > -999.0f ? highestGround : 0.0f;
}

void CharacterController::Step(
    Scene& scene,
    PhysicsWorld& physicsWorld,
    const TerrainSystem* terrain,
    f32 deltaTime,
    bool isPlaying
) {
    const f32 dt = Clamp(deltaTime, 0.0f, 0.05f);
    if (!isPlaying || dt <= 0.0f) {
        RefreshStats(scene);
        return;
    }

    // Step lightweight procedural MovementComponent on all enabled actors
    for (Entity& e : scene.GetEntitiesMutable()) {
        if (!e.movement.enabled || e.character.enabled || e.vehicle.enabled) continue;
        e.movement.elapsedSec += dt;
        if (e.movement.patrolAmplitude > 0.001f && e.movement.linearSpeed > 0.001f) {
            Vec3 axis = e.movement.moveAxis;
            if (axis.LengthSq() < 1e-6f) axis = {0.0f, 1.0f, 0.0f};
            axis = axis.Normalized();
            const f32 vel = std::cos(e.movement.elapsedSec * e.movement.bobFrequency) *
                            e.movement.patrolAmplitude * e.movement.linearSpeed;
            e.transform.position += axis * (vel * dt);
        }
        e.transform.rotationDeg.x += e.movement.rotateSpeedDegPerSec.x * dt;
        e.transform.rotationDeg.y += e.movement.rotateSpeedDegPerSec.y * dt;
        e.transform.rotationDeg.z += e.movement.rotateSpeedDegPerSec.z * dt;
        scene.MarkTransformDirty(e.id);
    }

    // Find active character (prefer selected entity if it has CharacterComponent)
    Entity* activeChar = nullptr;
    if (Entity* sel = scene.GetSelectedEntity()) {
        if (sel->character.enabled) {
            activeChar = sel;
        }
    }
    if (!activeChar) {
        for (Entity& e : scene.GetEntitiesMutable()) {
            if (e.character.enabled) {
                activeChar = &e;
                break;
            }
        }
    }

    if (activeChar) {
        CharacterComponent& ch = activeChar->character;

        f32 inX = m_touchInput.moveX + m_keyInput.moveX;
        f32 inY = m_touchInput.moveY + m_keyInput.moveY;
        const f32 magSq = inX * inX + inY * inY;
        if (magSq > 1.0f) {
            const f32 inv = 1.0f / std::sqrt(magSq);
            inX *= inv;
            inY *= inv;
        }
        const bool sprint = m_touchInput.sprint || m_keyInput.sprint;
        const bool jumpPressed = m_touchInput.jumpRequested || m_keyInput.jumpRequested;
        m_touchInput.jumpRequested = false;
        m_keyInput.jumpRequested = false;

        const f32 yawRad = Radians(ch.cameraYawDeg + m_orbitYawOffsetDeg);
        const Vec3 camFwd{std::sin(yawRad), 0.0f, std::cos(yawRad)};
        const Vec3 camRight{camFwd.z, 0.0f, -camFwd.x};
        const Vec3 wishDir = camFwd * inY - camRight * inX;
        const f32 wishMag = std::min(1.0f, wishDir.Length());

        const f32 targetSpeed = (wishMag > 0.04f)
            ? wishMag * ch.moveSpeed * (sprint ? ch.runMultiplier : 1.0f)
            : 0.0f;
        const f32 accelAlpha = Clamp(dt * 12.0f, 0.0f, 1.0f);
        ch.currentSpeed = Lerp(ch.currentSpeed, targetSpeed, accelAlpha);

        if (wishMag > 0.04f) {
            const Vec3 moveDir = wishDir.Normalized();
            activeChar->transform.position.x += moveDir.x * ch.currentSpeed * dt;
            activeChar->transform.position.z += moveDir.z * ch.currentSpeed * dt;

            const f32 desiredYawDeg = std::atan2(moveDir.x, moveDir.z) * (180.0f / 3.14159265359f);
            f32 diff = desiredYawDeg - activeChar->transform.rotationDeg.y;
            while (diff > 180.0f) diff -= 360.0f;
            while (diff < -180.0f) diff += 360.0f;
            activeChar->transform.rotationDeg.y += diff * Clamp(dt * 11.0f, 0.0f, 1.0f);
        }

        const f32 groundY = SampleGroundHeight(scene, physicsWorld, terrain, *activeChar);
        if (jumpPressed && ch.isGrounded) {
            ch.verticalVelocity = ch.jumpVelocity;
            ch.isGrounded = false;
            if (activeChar->anim.enabled) {
                activeChar->anim.actionTrigger = true;
            }
        }

        ch.verticalVelocity -= 9.81f * std::max(0.2f, ch.gravityScale) * dt;
        activeChar->transform.position.y += ch.verticalVelocity * dt;
        if (activeChar->transform.position.y <= groundY) {
            activeChar->transform.position.y = groundY;
            ch.verticalVelocity = 0.0f;
            ch.isGrounded = true;
        } else if (activeChar->transform.position.y - groundY > 0.06f) {
            ch.isGrounded = false;
        }

        // Sync skeletal animation state machine parameters directly from locomotion speed
        if (activeChar->anim.enabled) {
            activeChar->anim.useStateMachine = true;
            activeChar->anim.playing = true;
            activeChar->anim.stateSpeedParam = Clamp(ch.currentSpeed, 0.0f, 10.0f);
        }

        scene.MarkTransformDirty(activeChar->id);
    }

    RefreshStats(scene);
}

bool CharacterController::UpdateFollowCamera(const Scene& scene, Camera& camera, f32 deltaTime) {
    const Entity* activeChar = nullptr;
    if (const Entity* sel = scene.GetSelectedEntity()) {
        if (sel->character.enabled && sel->character.followCameraEnabled) {
            activeChar = sel;
        }
    }
    if (!activeChar) {
        for (const Entity& e : scene.GetEntities()) {
            if (e.character.enabled && e.character.followCameraEnabled) {
                activeChar = &e;
                break;
            }
        }
    }
    if (!activeChar) return false;

    const Vec3 charPos = scene.GetWorldMatrix(activeChar->id).GetTranslation();
    const f32 yawRad = Radians(activeChar->character.cameraYawDeg + m_orbitYawOffsetDeg);
    const f32 pitchRad = Radians(Clamp(m_orbitPitchOffsetDeg, -18.0f, 65.0f));
    const f32 dist = Clamp(activeChar->character.followDistance * m_followDistScale, 2.0f, 12.0f);
    const f32 horiz = std::cos(pitchRad) * dist;
    const f32 vert = std::sin(pitchRad) * dist;

    const Vec3 target{charPos.x, charPos.y + activeChar->character.followHeight * 0.72f, charPos.z};
    const Vec3 eye{
        target.x - std::sin(yawRad) * horiz,
        target.y + vert,
        target.z - std::cos(yawRad) * horiz
    };

    if (!m_cameraInitialized) {
        m_smoothedCamEye = eye;
        m_smoothedCamTarget = target;
        m_cameraInitialized = true;
    } else {
        const f32 alpha = Clamp(deltaTime * 10.0f, 0.0f, 1.0f);
        m_smoothedCamEye = Lerp(m_smoothedCamEye, eye, alpha);
        m_smoothedCamTarget = Lerp(m_smoothedCamTarget, target, alpha);
    }

    camera.SetDirectLookAt(m_smoothedCamEye, m_smoothedCamTarget);
    return true;
}

bool CharacterController::UpdatePreviewCamera(const Scene& scene, Camera& camera) const {
    for (const Entity& e : scene.GetEntities()) {
        if (e.camera.enabled && e.camera.activePreview && scene.IsEffectivelyVisible(e.id)) {
            const Mat4 world = scene.GetWorldMatrix(e.id);
            const Vec3 eye = world.GetTranslation();
            const Vec4 fwd4 = world.TransformPoint({0.0f, 0.0f, 1.0f, 0.0f});
            Vec3 fwd{fwd4.x, fwd4.y, fwd4.z};
            if (fwd.LengthSq() < 1e-6f) fwd = {0.0f, 0.0f, 1.0f};
            else fwd = fwd.Normalized();
            camera.SetFovDegrees(Clamp(e.camera.fovDeg, 20.0f, 110.0f));
            camera.SetDirectLookAt(eye, eye + fwd * 5.0f);
            return true;
        }
    }
    return false;
}

void CharacterController::RefreshStats(const Scene& scene) {
    m_stats = {};
    u32 firstCharId = 0;
    const Entity* activeChar = nullptr;
    for (const Entity& e : scene.GetEntities()) {
        if (e.camera.enabled) ++m_stats.cameraComponentCount;
        if (e.audio.enabled) ++m_stats.audioComponentCount;
        if (e.character.enabled) {
            if (firstCharId == 0) firstCharId = e.id;
            if (scene.GetSelectedEntityId() == e.id || !activeChar) {
                activeChar = &e;
            }
        }
    }
    if (activeChar) {
        m_stats.activeCharacterId = activeChar->id;
        m_stats.speed = activeChar->character.currentSpeed;
        m_stats.grounded = activeChar->character.isGrounded;
    } else {
        m_stats.activeCharacterId = firstCharId;
    }
}

void CharacterController::BuildComponentDebugLines(
    const Scene& scene,
    std::vector<PhysicsDebugLine>& outLines
) {
    const Vec4 camColor{0.38f, 0.86f, 1.0f, 0.90f};
    const Vec4 audioMinColor{0.25f, 0.95f, 0.58f, 0.72f};
    const Vec4 audioMaxColor{0.98f, 0.72f, 0.24f, 0.45f};
    const Vec4 charColor{0.96f, 0.48f, 0.92f, 0.85f};
    const Vec4 multiSelColor{1.0f, 0.76f, 0.16f, 0.95f};

    auto appendBox = [&](const Vec3& minP, const Vec3& maxP, const Vec4& col) {
        const Vec3 c000{minP.x, minP.y, minP.z};
        const Vec3 c100{maxP.x, minP.y, minP.z};
        const Vec3 c010{minP.x, maxP.y, minP.z};
        const Vec3 c110{maxP.x, maxP.y, minP.z};
        const Vec3 c001{minP.x, minP.y, maxP.z};
        const Vec3 c101{maxP.x, minP.y, maxP.z};
        const Vec3 c011{minP.x, maxP.y, maxP.z};
        const Vec3 c111{maxP.x, maxP.y, maxP.z};
        outLines.push_back({c000, c100, col});
        outLines.push_back({c100, c101, col});
        outLines.push_back({c101, c001, col});
        outLines.push_back({c001, c000, col});
        outLines.push_back({c010, c110, col});
        outLines.push_back({c110, c111, col});
        outLines.push_back({c111, c011, col});
        outLines.push_back({c011, c010, col});
        outLines.push_back({c000, c010, col});
        outLines.push_back({c100, c110, col});
        outLines.push_back({c101, c111, col});
        outLines.push_back({c001, c011, col});
    };

    auto appendRing = [&](const Vec3& center, f32 radius, const Vec4& col, i32 segs = 16) {
        for (i32 i = 0; i < segs; ++i) {
            const f32 a0 = (2.0f * 3.14159265f * i) / segs;
            const f32 a1 = (2.0f * 3.14159265f * (i + 1)) / segs;
            outLines.push_back({
                {center.x + std::cos(a0) * radius, center.y, center.z + std::sin(a0) * radius},
                {center.x + std::cos(a1) * radius, center.y, center.z + std::sin(a1) * radius},
                col
            });
        }
    };

    const bool multiSel = scene.GetSelectedIds().size() > 1;

    for (const Entity& e : scene.GetEntities()) {
        if (!scene.IsEffectivelyVisible(e.id)) continue;
        const Mat4 world = scene.GetWorldMatrix(e.id);
        const Vec3 pos = world.GetTranslation();

        if (multiSel && scene.IsSelected(e.id) && e.type != EntityType::Group) {
            const f32 r = (e.type == EntityType::Plane) ? 3.5f : 0.95f * std::max({
                std::fabs(e.transform.scale.x),
                std::fabs(e.transform.scale.y),
                std::fabs(e.transform.scale.z)
            });
            const f32 yOff = (e.type == EntityType::SkinnedMesh) ? 0.95f : 0.0f;
            appendBox(
                {pos.x - r, pos.y + yOff - r, pos.z - r},
                {pos.x + r, pos.y + yOff + r, pos.z + r},
                multiSelColor
            );
        }

        if (e.camera.enabled) {
            const Vec4 f4 = world.TransformPoint({0.0f, 0.0f, 1.0f, 0.0f});
            const Vec4 u4 = world.TransformPoint({0.0f, 1.0f, 0.0f, 0.0f});
            const Vec4 r4 = world.TransformPoint({1.0f, 0.0f, 0.0f, 0.0f});
            Vec3 fwd{f4.x, f4.y, f4.z};
            Vec3 up{u4.x, u4.y, u4.z};
            Vec3 right{r4.x, r4.y, r4.z};
            fwd = fwd.LengthSq() > 1e-6f ? fwd.Normalized() : Vec3{0.0f, 0.0f, 1.0f};
            up = up.LengthSq() > 1e-6f ? up.Normalized() : Vec3{0.0f, 1.0f, 0.0f};
            right = right.LengthSq() > 1e-6f ? right.Normalized() : Vec3{1.0f, 0.0f, 0.0f};

            const f32 dist = 1.6f;
            const f32 halfH = dist * std::tan(Radians(Clamp(e.camera.fovDeg, 20.0f, 100.0f) * 0.5f)) * 0.55f;
            const f32 halfW = halfH * 1.6f;
            const Vec3 farC = pos + fwd * dist;
            const Vec3 tl = farC + up * halfH - right * halfW;
            const Vec3 tr = farC + up * halfH + right * halfW;
            const Vec3 bl = farC - up * halfH - right * halfW;
            const Vec3 br = farC - up * halfH + right * halfW;
            outLines.push_back({pos, tl, camColor});
            outLines.push_back({pos, tr, camColor});
            outLines.push_back({pos, bl, camColor});
            outLines.push_back({pos, br, camColor});
            outLines.push_back({tl, tr, camColor});
            outLines.push_back({tr, br, camColor});
            outLines.push_back({br, bl, camColor});
            outLines.push_back({bl, tl, camColor});
        }

        if (e.audio.enabled && scene.IsSelected(e.id)) {
            appendRing(pos, Clamp(e.audio.minDistance, 0.2f, 12.0f), audioMinColor, 16);
            appendRing(pos, Clamp(e.audio.maxDistance, 0.5f, 30.0f), audioMaxColor, 20);
        }

        if (e.character.enabled && scene.IsSelected(e.id)) {
            const f32 r = Clamp(e.character.capsuleRadius, 0.2f, 1.2f);
            const f32 h = Clamp(e.character.capsuleHeight, 0.8f, 3.0f);
            appendRing({pos.x, pos.y + r, pos.z}, r, charColor, 14);
            appendRing({pos.x, pos.y + h - r, pos.z}, r, charColor, 14);
        }
    }
}

bool CharacterController::RunCharacterSelfTests(std::string& outReport) {
    Scene testScene;
    testScene.Clear();
    const u32 floorId = testScene.CreateEntity("TestFloor", EntityType::Plane, 0);
    if (Entity* fl = testScene.FindEntity(floorId)) {
        fl->transform.position = {0.0f, 0.0f, 0.0f};
        fl->physics.enabled = true;
        fl->physics.isStatic = true;
    }

    const u32 charId = testScene.CreateSkinnedCharacterActor("TestHero", 0);
    Entity* hero = testScene.FindEntity(charId);
    if (!hero) {
        outReport = "FAIL: Character entity creation failed";
        return false;
    }
    hero->character.enabled = true;
    hero->character.moveSpeed = 4.5f;
    hero->character.runMultiplier = 1.6f;
    hero->character.jumpVelocity = 5.5f;
    hero->transform.position = {0.0f, 0.0f, 0.0f};
    testScene.SetSelectedEntityId(charId);

    PhysicsWorld phys;
    TerrainSystem terrain;
    terrain.Initialize(17, 14.0f, 0.0f);
    terrain.SetEnabled(false);

    CharacterController ctrl;
    ctrl.SetTouchInput(0.0f, 1.0f, true, true);
    for (int i = 0; i < 30; ++i) {
        testScene.UpdateWorldTransforms();
        ctrl.Step(testScene, phys, &terrain, 1.0f / 60.0f, true);
    }

    Camera cam;
    const bool camUpdated = ctrl.UpdateFollowCamera(testScene, cam, 1.0f / 60.0f);
    const f32 movedDist = std::hypot(hero->transform.position.x, hero->transform.position.z);
    const bool ok = movedDist > 0.25f && hero->character.currentSpeed > 1.0f && camUpdated && cam.HasDirectLookAt();

    std::ostringstream ss;
    ss << "CharacterController Self-Test: " << (ok ? "PASS" : "FAIL")
       << " | MovedDist=" << movedDist
       << "m | Speed=" << hero->character.currentSpeed
       << " m/s | Grounded=" << (hero->character.isGrounded ? 1 : 0)
       << " | FollowCam=" << (camUpdated ? "YES" : "NO");
    outReport = ss.str();
    return ok;
}

} // namespace asta
