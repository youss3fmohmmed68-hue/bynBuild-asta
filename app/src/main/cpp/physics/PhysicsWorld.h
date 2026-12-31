#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"
#include "physics/PhysicsTypes.h"
#include "scene/Scene.h"
#include "world/SpatialGrid.h"
#include "world/TerrainSystem.h"
#include <string>
#include <unordered_map>
#include <vector>

namespace asta {

class VehicleController;
class VehiclePhysicsSystem;

// ASTA ENGINE 0.4 Real C++17 Physics World
// Features:
// - Fixed Timestep simulation with delta time accumulator & substep clamping
// - Gravity, Mass, Density, Inertia Tensor, Linear & Angular Velocity, Damping
// - Force / Torque / Impulse application
// - SpatialGrid broadphase + AABB, Sphere, and OBB (15-axis SAT) collision detection & response
// - Collision Layers & Collision Events
// - Raycast against physics colliders & terrain/ground + Debug visualization lines
class PhysicsWorld {
public:
    static constexpr f32 kFixedTimestep = 1.0f / 60.0f;
    static constexpr i32 kMaxSubstepsPerFrame = 4;
    static constexpr i32 kSolverIterations = 4;

    PhysicsWorld() = default;

    void Reset();

    // Advances physics by frameDeltaTime using fixed 1/60s substeps when isPlaying == true.
    // Still refreshes spatial stats and collider density even in editor mode.
    void Step(Scene& scene, const TerrainSystem* terrain, f32 frameDeltaTime, bool isPlaying);

    void SetGravity(const Vec3& gravity) { m_gravity = gravity; }
    const Vec3& GetGravity() const { return m_gravity; }

    // External force/impulse API (applied on next substep)
    void ApplyForce(Scene& scene, u32 entityId, const Vec3& force);
    void ApplyImpulse(Scene& scene, u32 entityId, const Vec3& impulse);
    void ApplyTorque(Scene& scene, u32 entityId, const Vec3& torque);

    // Computes physical volume and updates entity.physics.density from mass & collider shape/scale.
    static f32 ComputeColliderVolume(const Entity& entity);
    static void SyncMassAndDensity(Entity& entity);

    void SetVehiclePhysicsSystem(VehiclePhysicsSystem* vehicleSystem, const VehicleController* controller) {
        m_vehicleSystem = vehicleSystem;
        m_vehicleController = controller;
    }

    // Raycast against all collision-enabled physics bodies (+ optional terrain ground).
    bool Raycast(
        const Scene& scene,
        const TerrainSystem* terrain,
        const Ray& ray,
        f32 maxDistance,
        u32 layerMask,
        u32 ignoreEntityId,
        PhysicsRaycastHit& outHit
    );

    // Zero-allocation raycast reusing the active substep broadphase grid & collider cache.
    bool RaycastPrepared(
        const Ray& ray,
        f32 maxDistance,
        u32 layerMask,
        u32 ignoreEntityId,
        PhysicsRaycastHit& outHit
    );

    // Downward ground check from an entity's center.
    bool DetectGround(
        const Scene& scene,
        const TerrainSystem* terrain,
        u32 entityId,
        PhysicsRaycastHit& outHit
    );

    // Pushes a vertical character capsule horizontally out of solid Sphere/AABB/OBB colliders.
    bool ResolveCapsuleHorizontalCollision(
        const Scene& scene,
        u32 ignoreEntityId,
        Vec3& ioFootPosition,
        f32 radius,
        f32 height
    ) const;

    // Debug wireframe lines for colliders, contact points/normals, and last raycast hit.
    void BuildDebugLines(
        const Scene& scene,
        const TerrainSystem* terrain,
        std::vector<PhysicsDebugLine>& outLines
    ) const;

    const std::vector<CollisionEvent>& GetLastCollisionEvents() const { return m_lastEvents; }
    const PhysicsStats& GetStats() const { return m_stats; }
    const PhysicsRaycastHit& GetLastRaycastHit() const { return m_lastDebugRayHit; }
    void SetDebugRayPreview(const Ray& ray, const PhysicsRaycastHit& hit);

    // Executes deterministic C++ unit tests on isolated scenes and returns pass/fail summary.
    static bool RunNativeSelfTests(std::string& outReport);

private:
    struct WorldCollider {
        u32 entityId = 0;
        CollisionShape shape = CollisionShape::Box;
        Vec3 center{};
        Vec3 halfExtents{0.5f, 0.5f, 0.5f}; // For Box & AABB
        f32 radius = 0.5f;                  // For Sphere
        Vec3 axes[3] = {
            {1.0f, 0.0f, 0.0f},
            {0.0f, 1.0f, 0.0f},
            {0.0f, 0.0f, 1.0f}
        };
        Vec3 aabbMin{};
        Vec3 aabbMax{};
        bool isStaticOrKinematic = false;
        u32 layer = CollisionLayers::Default;
        u32 mask = CollisionLayers::All;
    };

    struct ContactManifold {
        u32 entityA = 0;
        u32 entityB = 0;
        Vec3 point{};
        Vec3 normal{}; // From A to B
        f32 penetration = 0.0f;
        bool isTerrain = false;
    };

    static WorldCollider BuildWorldCollider(const Entity& entity, const Mat4& world);
    static void BuildBaseLocalHalfExtents(const Entity& entity, Vec3& outHalf, f32& outRadius);
    static bool CollidePair(const WorldCollider& a, const WorldCollider& b, ContactManifold& outContact);
    static bool RaycastCollider(const Ray& ray, const WorldCollider& col, f32 maxDistance, f32& outDist, Vec3& outNormal);

    void PrepareBroadphase(const Scene& scene);
    void StepSingleSubstep(Scene& scene, const TerrainSystem* terrain, f32 dt);
    void ResolveContacts(Scene& scene, std::vector<ContactManifold>& contacts, f32 dt);

    Vec3 m_gravity{0.0f, -9.81f, 0.0f};
    f32 m_accumulator = 0.0f;

    SpatialGrid m_broadphaseGrid;
    std::vector<WorldCollider> m_colliders;
    std::unordered_map<u32, size_t> m_idToColliderIdx;
    std::vector<std::pair<u32, u32>> m_candidatePairsScratch;
    std::vector<ContactManifold> m_contactsScratch;
    std::vector<u32> m_rayCandidatesScratch;
    std::vector<CollisionEvent> m_lastEvents;
    PhysicsStats m_stats{};

    const TerrainSystem* m_activeTerrain = nullptr;
    VehiclePhysicsSystem* m_vehicleSystem = nullptr;
    const VehicleController* m_vehicleController = nullptr;

    bool m_hasDebugRay = false;
    Ray m_lastDebugRay{};
    PhysicsRaycastHit m_lastDebugRayHit{};
};

} // namespace asta
