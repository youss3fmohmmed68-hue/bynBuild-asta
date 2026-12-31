#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include "physics/PhysicsTypes.h"
#include "physics/PhysicsWorld.h"
#include "renderer/Camera.h"
#include "scene/Scene.h"
#include "world/TerrainSystem.h"
#include <string>
#include <vector>

namespace asta {

struct CharacterInputState {
    f32 moveX = 0.0f;
    f32 moveY = 0.0f;
    bool sprint = false;
    bool jumpRequested = false;
    bool crouch = false;
};

struct CharacterStats {
    u32 activeCharacterId = 0;
    f32 speed = 0.0f;
    bool grounded = false;
    bool crouching = false;
    i32 cameraMode = 0; // 0=ThirdPerson, 1=FirstPerson, 2=Free
    u32 cameraComponentCount = 0;
    u32 audioComponentCount = 0;
};

class CharacterController {
public:
    static constexpr f32 kFixedStep = 1.0f / 60.0f;
    static constexpr i32 kMaxSubsteps = 4;

    void SetTouchInput(f32 moveX, f32 moveY, bool sprint, bool jump, bool crouch = false);
    void SetKeyboardInput(bool forward, bool backward, bool left, bool right, bool sprint, bool jump, bool crouch = false);
    void ClearInput();

    void AddCameraOrbitOffset(f32 deltaYawDeg, f32 deltaPitchDeg);
    void AdjustFollowDistance(f32 scaleFactor);

    void Step(Scene& scene, PhysicsWorld& physicsWorld, const TerrainSystem* terrain, f32 deltaTime, bool isPlaying);
    bool UpdateFollowCamera(const Scene& scene, PhysicsWorld& physicsWorld, const TerrainSystem* terrain, Camera& camera, f32 deltaTime);
    bool UpdatePreviewCamera(const Scene& scene, Camera& camera) const;

    void RefreshStats(const Scene& scene);
    const CharacterStats& GetStats() const { return m_stats; }

    static void BuildComponentDebugLines(
        const Scene& scene,
        std::vector<PhysicsDebugLine>& outLines
    );

    static bool RunCharacterSelfTests(std::string& outReport);

private:
    void StepFixedSubstep(Scene& scene, PhysicsWorld& physicsWorld, const TerrainSystem* terrain, f32 dt);
    f32 SampleGroundHeight(
        const Scene& scene,
        PhysicsWorld& physicsWorld,
        const TerrainSystem* terrain,
        const Entity& characterEntity
    ) const;

    CharacterInputState m_touchInput{};
    CharacterInputState m_keyInput{};
    f32 m_accumulator = 0.0f;
    f32 m_orbitYawOffsetDeg = 0.0f;
    f32 m_orbitPitchOffsetDeg = 16.0f;
    f32 m_followDistScale = 1.0f;
    bool m_cameraInitialized = false;
    Vec3 m_smoothedCamEye{0.0f, 2.2f, -4.5f};
    Vec3 m_smoothedCamTarget{0.0f, 1.2f, 0.0f};
    CharacterStats m_stats{};
};

} // namespace asta
