#pragma once

#include "core/Types.h"
#include "math/Vec.h"

namespace asta {

namespace CollisionLayers {
    inline constexpr u32 Default     = 1u << 0;
    inline constexpr u32 StaticWorld = 1u << 1;
    inline constexpr u32 DynamicBody = 1u << 2;
    inline constexpr u32 Terrain     = 1u << 3;
    inline constexpr u32 All         = 0xFFFFFFFFu;
} // namespace CollisionLayers

struct PhysicsComponent {
    bool enabled = false;
    f32 mass = 1.0f;
    f32 density = 1.0f; // kg / m^3 derived from mass & collider volume
    bool gravityEnabled = true;
    bool isStatic = false;
    bool isKinematic = false;
    bool collisionEnabled = true;
    CollisionShape shape = CollisionShape::Box;
    f32 restitution = 0.25f;
    f32 friction = 0.55f;
    f32 linearDamping = 0.04f;
    f32 angularDamping = 0.08f;
    u32 collisionLayer = CollisionLayers::Default;
    u32 collisionMask = CollisionLayers::All;

    // Runtime simulation state
    Vec3 velocity{0.0f, 0.0f, 0.0f};
    Vec3 angularVelocity{0.0f, 0.0f, 0.0f}; // rad/s around X, Y, Z
    Vec3 accumulatedForce{0.0f, 0.0f, 0.0f};
    Vec3 accumulatedTorque{0.0f, 0.0f, 0.0f};
    bool isGrounded = false;
    u32 groundEntityId = 0;

    bool IsImmovable() const {
        return isStatic || isKinematic || mass <= 1e-5f;
    }

    f32 GetInverseMass() const {
        return IsImmovable() ? 0.0f : (1.0f / mass);
    }

    void ResetDynamics() {
        velocity = {0.0f, 0.0f, 0.0f};
        angularVelocity = {0.0f, 0.0f, 0.0f};
        accumulatedForce = {0.0f, 0.0f, 0.0f};
        accumulatedTorque = {0.0f, 0.0f, 0.0f};
        isGrounded = false;
        groundEntityId = 0;
    }
};

struct CollisionEvent {
    u32 entityA = 0;
    u32 entityB = 0;
    Vec3 contactPoint{};
    Vec3 normal{}; // Points from entityA toward entityB
    f32 penetration = 0.0f;
    f32 normalImpulse = 0.0f;
};

struct PhysicsRaycastHit {
    bool hit = false;
    u32 entityId = 0;
    f32 distance = 0.0f;
    Vec3 position{};
    Vec3 normal{0.0f, 1.0f, 0.0f};
    bool isGround = false;
};

struct PhysicsStats {
    u32 bodyCount = 0;
    u32 activeDynamicBodies = 0;
    u32 staticBodies = 0;
    u32 collisionPairsChecked = 0;
    u32 activeCollisions = 0;
    u32 substepsLastFrame = 0;
    f32 physicsStepTimeMs = 0.0f;
    u32 spatialCellCount = 0;
};

struct PhysicsDebugLine {
    Vec3 a;
    Vec3 b;
    Vec4 color;
};

} // namespace asta
