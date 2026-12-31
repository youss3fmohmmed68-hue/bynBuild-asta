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

void CharacterController::SetTouchInput(f32 moveX, f32 moveY, bool sprint, bool jump, bool crouch) {
    m_touchInput.moveX = Clamp(moveX, -1.0f, 1.0f);
    m_touchInput.moveY = Clamp(moveY, -1.0f, 1.0f);
    m_touchInput.sprint = sprint;
    m_touchInput.crouch = crouch;
    if (jump) {
        m_touchInput.jumpRequested = true;
    }
}

void CharacterController::SetKeyboardInput(bool forward, bool backward, bool left, bool right, bool sprint, bool jump, bool crouch) {
    f32 x = 0.0f;
    f32 y = 0.0f;
    if (right) x += 1.0f;
    if (left) x -= 1.0f;
    if (forward) y += 1.0f;
    if (backward) y -= 1.0f;
    m_keyInput.moveX = x;
    m_keyInput.moveY = y;
    m_keyInput.sprint = sprint;
    m_keyInput.crouch = crouch;
    if (jump) {
        m_keyInput.jumpRequested = true;
    }
}

void CharacterController::ClearInput() {
    m_touchInput = {};
    m_keyInput = {};
    m_accumulator = 0.0f;
    m_orbitYawOffsetDeg = 0.0f;
    m_orbitPitchOffsetDeg = 16.0f;
    m_followDistScale = 1.0f;
    m_cameraInitialized = false;
}

void CharacterController::AddCameraOrbitOffset(f32 deltaYawDeg, f32 deltaPitchDeg) {
    m_orbitYawOffsetDeg += deltaYawDeg;
    while (m_orbitYawOffsetDeg > 180.0f) m_orbitYawOffsetDeg -= 360.0f;
    while (m_orbitYawOffsetDeg < -180.0f) m_orbitYawOffsetDeg += 360.0f;
    m_orbitPitchOffsetDeg = Clamp(m_orbitPitchOffsetDeg + deltaPitchDeg, -25.0f, 70.0f);
}

void CharacterController::AdjustFollowDistance(f32 scaleFactor) {
    if (scaleFactor > 0.01f) {
        m_followDistScale = Clamp(m_followDistScale / scaleFactor, 0.4f, 2.4f);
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
    if (!isPlaying) {
        m_accumulator = 0.0f;
        RefreshStats(scene);
        return;
    }

    const f32 clampedDt = Clamp(deltaTime, 0.0f, 0.1f);
    m_accumulator += clampedDt;
    i32 substeps = 0;
    while (m_accumulator >= kFixedStep && substeps < kMaxSubsteps) {
        StepFixedSubstep(scene, physicsWorld, terrain, kFixedStep);
        m_accumulator -= kFixedStep;
        ++substeps;
    }
    if (substeps == kMaxSubsteps && m_accumulator > kFixedStep) {
        m_accumulator = 0.0f;
    }

    RefreshStats(scene);
}

void CharacterController::StepFixedSubstep(
    Scene& scene,
    PhysicsWorld& physicsWorld,
    const TerrainSystem* terrain,
    f32 dt
) {
    // Step lightweight procedural MovementComponent on all enabled non-character/non-vehicle actors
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
    if (!activeChar) return;

    CharacterComponent& ch = activeChar->character;

    // 1. Combine analog touch joystick & keyboard inputs
    f32 inX = m_touchInput.moveX + m_keyInput.moveX;
    f32 inY = m_touchInput.moveY + m_keyInput.moveY;
    const f32 magSq = inX * inX + inY * inY;
    if (magSq > 1.0f) {
        const f32 inv = 1.0f / std::sqrt(magSq);
        inX *= inv;
        inY *= inv;
    }

    const bool wantCrouch = m_touchInput.crouch || m_keyInput.crouch;
    bool canStand = true;
    if (!wantCrouch && ch.isCrouching) {
        // Check ceiling clearance before standing up from crouch
        const Vec3 origin{
            activeChar->transform.position.x,
            activeChar->transform.position.y + ch.crouchHeight * 0.85f,
            activeChar->transform.position.z
        };
        const f32 needed = std::max(0.1f, ch.capsuleHeight - ch.crouchHeight * 0.85f);
        PhysicsRaycastHit ceilHit{};
        if (physicsWorld.Raycast(scene, terrain, Ray{origin, {0.0f, 1.0f, 0.0f}}, needed, CollisionLayers::All, activeChar->id, ceilHit)) {
            if (ceilHit.distance < needed) {
                canStand = false;
            }
        }
    }
    ch.isCrouching = wantCrouch || (ch.isCrouching && !canStand);

    const f32 targetCapH = ch.isCrouching
        ? Clamp(ch.crouchHeight, 0.65f, ch.capsuleHeight)
        : Clamp(ch.capsuleHeight, 0.9f, 3.0f);
    if (ch.currentCapsuleHeight < 0.4f) ch.currentCapsuleHeight = targetCapH;
    ch.currentCapsuleHeight = Lerp(ch.currentCapsuleHeight, targetCapH, Clamp(dt * 12.0f, 0.0f, 1.0f));

    // Sprint is disabled while crouching
    const bool sprint = (m_touchInput.sprint || m_keyInput.sprint) && !ch.isCrouching;
    const bool jumpPressed = m_touchInput.jumpRequested || m_keyInput.jumpRequested;
    m_touchInput.jumpRequested = false;
    m_keyInput.jumpRequested = false;

    const f32 yawRad = Radians(ch.cameraYawDeg + m_orbitYawOffsetDeg);
    const Vec3 camFwd{std::sin(yawRad), 0.0f, std::cos(yawRad)};
    const Vec3 camRight{camFwd.z, 0.0f, -camFwd.x};
    const Vec3 wishDir = camFwd * inY - camRight * inX;
    const f32 wishMag = std::min(1.0f, wishDir.Length());

    const f32 speedMult = ch.isCrouching
        ? Clamp(ch.crouchSpeedMultiplier, 0.2f, 0.95f)
        : (sprint ? Clamp(ch.runMultiplier, 1.0f, 3.5f) : 1.0f);
    const f32 targetSpeed = (wishMag > 0.04f) ? wishMag * ch.moveSpeed * speedMult : 0.0f;
    const f32 accelAlpha = Clamp(dt * (ch.isGrounded ? 12.0f : 5.0f), 0.0f, 1.0f);
    ch.currentSpeed = Lerp(ch.currentSpeed, targetSpeed, accelAlpha);

    // 2. Horizontal movement + facing rotation
    if (wishMag > 0.04f) {
        const Vec3 moveDir = wishDir.Normalized();
        activeChar->transform.position.x += moveDir.x * ch.currentSpeed * dt;
        activeChar->transform.position.z += moveDir.z * ch.currentSpeed * dt;

        // In First-Person mode keep facing aligned with camera; in Third-Person align toward movement direction
        if (ch.cameraMode == CharacterCameraMode::FirstPerson) {
            activeChar->transform.rotationDeg.y = ch.cameraYawDeg + m_orbitYawOffsetDeg;
        } else {
            const f32 desiredYawDeg = std::atan2(moveDir.x, moveDir.z) * kRadToDeg;
            f32 diff = desiredYawDeg - activeChar->transform.rotationDeg.y;
            while (diff > 180.0f) diff -= 360.0f;
            while (diff < -180.0f) diff += 360.0f;
            activeChar->transform.rotationDeg.y += diff * Clamp(dt * 11.0f, 0.0f, 1.0f);
        }
    } else if (ch.cameraMode == CharacterCameraMode::FirstPerson) {
        activeChar->transform.rotationDeg.y = ch.cameraYawDeg + m_orbitYawOffsetDeg;
    }

    // 3. Horizontal capsule-vs-world collision resolution against solid Sphere/AABB/OBB obstacles
    if (activeChar->physics.collisionEnabled) {
        physicsWorld.ResolveCapsuleHorizontalCollision(
            scene,
            activeChar->id,
            activeChar->transform.position,
            ch.capsuleRadius,
            ch.currentCapsuleHeight
        );
    }

    // 4. Gravity, jump, and vertical ground detection
    const f32 groundY = SampleGroundHeight(scene, physicsWorld, terrain, *activeChar);
    if (jumpPressed && ch.isGrounded && !ch.isCrouching) {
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

    // 5. Sync skeletal animation state machine parameters (Idle/Walk/Run/Jump grounded awareness)
    if (activeChar->anim.enabled) {
        activeChar->anim.useStateMachine = true;
        activeChar->anim.playing = true;
        activeChar->anim.stateSpeedParam = Clamp(ch.currentSpeed, 0.0f, 12.0f);
        activeChar->anim.stateGroundedParam = ch.isGrounded;
        activeChar->anim.stateCrouchingParam = ch.isCrouching;
    }

    scene.MarkTransformDirty(activeChar->id);
}

bool CharacterController::UpdateFollowCamera(
    const Scene& scene,
    PhysicsWorld& physicsWorld,
    const TerrainSystem* terrain,
    Camera& camera,
    f32 deltaTime
) {
    const Entity* activeChar = nullptr;
    if (const Entity* sel = scene.GetSelectedEntity()) {
        if (sel->character.enabled && sel->character.followCameraEnabled &&
            sel->character.cameraMode != CharacterCameraMode::Free) {
            activeChar = sel;
        }
    }
    if (!activeChar) {
        for (const Entity& e : scene.GetEntities()) {
            if (e.character.enabled && e.character.followCameraEnabled &&
                e.character.cameraMode != CharacterCameraMode::Free) {
                activeChar = &e;
                break;
            }
        }
    }
    if (!activeChar) return false;

    const CharacterComponent& ch = activeChar->character;
    const Vec3 charPos = scene.GetWorldMatrix(activeChar->id).GetTranslation();
    const f32 yawRad = Radians(ch.cameraYawDeg + m_orbitYawOffsetDeg);
    const f32 pitchRad = Radians(Clamp(m_orbitPitchOffsetDeg, -25.0f, 70.0f));
    const f32 activeH = ch.currentCapsuleHeight > 0.4f ? ch.currentCapsuleHeight : ch.capsuleHeight;

    if (ch.cameraMode == CharacterCameraMode::FirstPerson) {
        // First-Person Eye Camera anchored inside head height
        const Vec3 eye{charPos.x, charPos.y + activeH * 0.88f, charPos.z};
        const f32 cosP = std::cos(pitchRad);
        const Vec3 fwd{
            std::sin(yawRad) * cosP,
            -std::sin(pitchRad),
            std::cos(yawRad) * cosP
        };
        const Vec3 target = eye + fwd * 6.0f;
        m_smoothedCamEye = eye;
        m_smoothedCamTarget = target;
        m_cameraInitialized = true;
        camera.SetDirectLookAt(eye, target);
        return true;
    }

    // Third-Person Follow Camera with optional collision pullback
    const f32 dist = Clamp(ch.followDistance * m_followDistScale, 1.5f, 14.0f);
    const f32 horiz = std::cos(pitchRad) * dist;
    const f32 vert = std::sin(pitchRad) * dist;
    const f32 crouchRatio = ch.isCrouching ? 0.68f : 1.0f;

    const Vec3 target{charPos.x, charPos.y + ch.followHeight * 0.72f * crouchRatio, charPos.z};
    Vec3 desiredEye{
        target.x - std::sin(yawRad) * horiz,
        target.y + vert,
        target.z - std::cos(yawRad) * horiz
    };

    if (ch.cameraCollisionEnabled) {
        Vec3 rayVec = desiredEye - target;
        const f32 rayLen = rayVec.Length();
        if (rayLen > 0.25f) {
            const Vec3 rayDir = rayVec * (1.0f / rayLen);
            PhysicsRaycastHit camHit{};
            if (physicsWorld.Raycast(scene, terrain, Ray{target, rayDir}, rayLen, CollisionLayers::All, activeChar->id, camHit)) {
                const f32 safeDist = std::max(0.7f, camHit.distance - 0.28f);
                desiredEye = target + rayDir * safeDist;
            }
        }
        // Prevent camera clipping below terrain surface
        const f32 minGroundY = (terrain != nullptr && terrain->IsEnabled())
            ? terrain->SampleHeight(desiredEye.x, desiredEye.z) + 0.35f
            : 0.35f;
        if (desiredEye.y < minGroundY) {
            desiredEye.y = minGroundY;
        }
    }

    if (!m_cameraInitialized) {
        m_smoothedCamEye = desiredEye;
        m_smoothedCamTarget = target;
        m_cameraInitialized = true;
    } else {
        const f32 alpha = Clamp(deltaTime * 11.0f, 0.0f, 1.0f);
        m_smoothedCamEye = Lerp(m_smoothedCamEye, desiredEye, alpha);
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
        m_stats.crouching = activeChar->character.isCrouching;
        m_stats.cameraMode = static_cast<i32>(activeChar->character.cameraMode);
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
            const f32 h = Clamp(
                e.character.currentCapsuleHeight > 0.4f ? e.character.currentCapsuleHeight : e.character.capsuleHeight,
                0.65f, 3.0f
            );
            appendRing({pos.x, pos.y + r, pos.z}, r, charColor, 14);
            appendRing({pos.x, pos.y + h - r, pos.z}, r, charColor, 14);
            // Vertical capsule struts
            outLines.push_back({{pos.x + r, pos.y + r, pos.z}, {pos.x + r, pos.y + h - r, pos.z}, charColor});
            outLines.push_back({{pos.x - r, pos.y + r, pos.z}, {pos.x - r, pos.y + h - r, pos.z}, charColor});
            outLines.push_back({{pos.x, pos.y + r, pos.z + r}, {pos.x, pos.y + h - r, pos.z + r}, charColor});
            outLines.push_back({{pos.x, pos.y + r, pos.z - r}, {pos.x, pos.y + h - r, pos.z - r}, charColor});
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

    const u32 wallId = testScene.CreateEntity("TestWall", EntityType::Cube, 0);
    if (Entity* wall = testScene.FindEntity(wallId)) {
        wall->transform.position = {0.0f, 1.0f, 3.0f};
        wall->transform.scale = {4.0f, 2.0f, 0.6f};
        wall->physics.collisionEnabled = true;
        wall->physics.isStatic = true;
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
    // Test 1: Walk forward + sprint + jump + grounded animation sync
    ctrl.SetTouchInput(0.0f, 1.0f, true, true, false);
    for (int i = 0; i < 6; ++i) {
        testScene.UpdateWorldTransforms();
        ctrl.Step(testScene, phys, &terrain, 1.0f / 60.0f, true);
    }
    const bool jumpAirborneSynced = !hero->character.isGrounded && !hero->anim.stateGroundedParam;

    // Test 2: Run forward into wall to verify horizontal collision stop
    ctrl.SetTouchInput(0.0f, 1.0f, true, false, false);
    for (int i = 0; i < 90; ++i) {
        testScene.UpdateWorldTransforms();
        ctrl.Step(testScene, phys, &terrain, 1.0f / 60.0f, true);
    }
    const bool wallBlocked = hero->transform.position.z < 2.75f;

    // Test 3: Crouch reduces capsule height and disables sprint
    ctrl.SetTouchInput(0.0f, 1.0f, true, false, true);
    for (int i = 0; i < 20; ++i) {
        testScene.UpdateWorldTransforms();
        ctrl.Step(testScene, phys, &terrain, 1.0f / 60.0f, true);
    }
    const bool crouchOk = hero->character.isCrouching && hero->character.currentCapsuleHeight < 1.3f;

    Camera cam;
    const bool thirdPersonOk = ctrl.UpdateFollowCamera(testScene, phys, &terrain, cam, 1.0f / 60.0f);
    hero->character.cameraMode = CharacterCameraMode::FirstPerson;
    const bool firstPersonOk = ctrl.UpdateFollowCamera(testScene, phys, &terrain, cam, 1.0f / 60.0f);
    const f32 movedDist = std::hypot(hero->transform.position.x, hero->transform.position.z);
    const bool ok = movedDist > 0.25f && jumpAirborneSynced && wallBlocked && crouchOk && thirdPersonOk && firstPersonOk && cam.HasDirectLookAt();

    std::ostringstream ss;
    ss << "CharacterController 0.8 Self-Test: " << (ok ? "PASS" : "FAIL")
       << " | Moved=" << movedDist << "m"
       << " | JumpAnimSync=" << (jumpAirborneSynced ? "YES" : "NO")
       << " | WallCol=" << (wallBlocked ? "PASS" : "FAIL")
       << " | Crouch=" << (crouchOk ? "PASS" : "FAIL")
       << " | 3P=" << (thirdPersonOk ? "YES" : "NO")
       << " | 1P=" << (firstPersonOk ? "YES" : "NO");
    outReport = ss.str();
    return ok;
}

} // namespace asta
