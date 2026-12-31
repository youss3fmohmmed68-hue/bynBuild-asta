#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include <string>

namespace asta {

// Unreal-style dynamic component slots attachable/removable on any scene Actor.
enum class ComponentType : i32 {
    StaticMesh = 0,
    Camera     = 1,
    Light      = 2,
    Audio      = 3,
    Collision  = 4,
    Physics    = 5,
    Character  = 6,
    Movement   = 7
};

enum class LightKind : i32 {
    Directional = 0,
    Point       = 1,
    Spot        = 2
};

struct CameraComponent {
    bool enabled = false;
    f32 fovDeg = 60.0f;
    f32 nearClip = 0.1f;
    f32 farClip = 250.0f;
    bool activePreview = false;
    Vec3 thirdPersonOffset{0.0f, 1.75f, -3.6f};
};

struct AudioComponent {
    bool enabled = false;
    std::string clipPath = "Content/Audio/Ambient_Wind.wav";
    f32 volume = 1.0f;
    f32 pitch = 1.0f;
    bool loop = true;
    bool spatial3D = true;
    f32 minDistance = 1.0f;
    f32 maxDistance = 18.0f;
    bool playing = false;
};

enum class CharacterCameraMode : i32 {
    ThirdPerson = 0,
    FirstPerson = 1,
    Free        = 2
};

struct CharacterComponent {
    bool enabled = false;
    f32 moveSpeed = 4.2f;
    f32 runMultiplier = 1.65f;
    f32 crouchSpeedMultiplier = 0.55f;
    f32 jumpVelocity = 5.8f;
    f32 capsuleRadius = 0.38f;
    f32 capsuleHeight = 1.78f;
    f32 crouchHeight = 1.05f;
    f32 gravityScale = 1.0f;
    bool followCameraEnabled = true;
    CharacterCameraMode cameraMode = CharacterCameraMode::ThirdPerson;
    bool cameraCollisionEnabled = true;

    // Runtime simulation fields (reset on Stop)
    bool isGrounded = false;
    bool isCrouching = false;
    f32 currentCapsuleHeight = 1.78f;
    f32 currentSpeed = 0.0f;
    f32 verticalVelocity = 0.0f;
    f32 cameraYawDeg = 0.0f;
    f32 cameraPitchDeg = 16.0f;
    f32 followDistance = 4.4f;
    f32 followHeight = 1.75f;
};

struct MovementComponent {
    bool enabled = false;
    f32 linearSpeed = 2.0f;
    Vec3 moveAxis{0.0f, 1.0f, 0.0f};
    f32 patrolAmplitude = 0.6f;
    Vec3 rotateSpeedDegPerSec{0.0f, 25.0f, 0.0f};
    f32 bobFrequency = 1.5f;
    f32 elapsedSec = 0.0f;
};

struct SnapSettings {
    bool gridSnapEnabled = false;
    f32 gridSnapSize = 0.5f;
    bool rotSnapEnabled = false;
    f32 rotSnapDeg = 15.0f;
    bool scaleSnapEnabled = false;
    f32 scaleSnapStep = 0.25f;
    bool localSpace = false;
};

} // namespace asta
