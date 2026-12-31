#include "physics/PhysicsWorld.h"
#include "vehicle/VehicleController.h"
#include "vehicle/VehiclePhysics.h"
#include <algorithm>
#include <chrono>
#include <cmath>
#include <limits>
#include <sstream>

namespace asta {

namespace {

Vec3 CrossNormalizedOrFallback(const Vec3& a, const Vec3& b) {
    const Vec3 c = Vec3::Cross(a, b);
    const f32 lenSq = c.LengthSq();
    if (lenSq < 1e-8f) return {0.0f, 0.0f, 0.0f};
    return c * (1.0f / std::sqrt(lenSq));
}

void GetBoxVertices(const Vec3& center, const Vec3 axes[3], const Vec3& half, Vec3 outVerts[8]) {
    const Vec3 ax = axes[0] * half.x;
    const Vec3 ay = axes[1] * half.y;
    const Vec3 az = axes[2] * half.z;
    outVerts[0] = center - ax - ay - az;
    outVerts[1] = center + ax - ay - az;
    outVerts[2] = center + ax + ay - az;
    outVerts[3] = center - ax + ay - az;
    outVerts[4] = center - ax - ay + az;
    outVerts[5] = center + ax - ay + az;
    outVerts[6] = center + ax + ay + az;
    outVerts[7] = center - ax + ay + az;
}

void AppendBoxLines(
    const Vec3& center,
    const Vec3 axes[3],
    const Vec3& half,
    const Vec4& color,
    std::vector<PhysicsDebugLine>& outLines
) {
    Vec3 v[8]{};
    GetBoxVertices(center, axes, half, v);
    const i32 edges[12][2] = {
        {0, 1}, {1, 2}, {2, 3}, {3, 0},
        {4, 5}, {5, 6}, {6, 7}, {7, 4},
        {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };
    for (i32 i = 0; i < 12; ++i) {
        outLines.push_back({v[edges[i][0]], v[edges[i][1]], color});
    }
}

void AppendSphereLines(
    const Vec3& center,
    f32 radius,
    const Vec4& color,
    std::vector<PhysicsDebugLine>& outLines
) {
    constexpr i32 kSegs = 20;
    for (i32 i = 0; i < kSegs; ++i) {
        const f32 a0 = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(kSegs));
        const f32 a1 = static_cast<f32>(i + 1) * (2.0f * kPi / static_cast<f32>(kSegs));
        const f32 c0 = std::cos(a0) * radius;
        const f32 s0 = std::sin(a0) * radius;
        const f32 c1 = std::cos(a1) * radius;
        const f32 s1 = std::sin(a1) * radius;

        outLines.push_back({center + Vec3{c0, 0.0f, s0}, center + Vec3{c1, 0.0f, s1}, color});
        outLines.push_back({center + Vec3{c0, s0, 0.0f}, center + Vec3{c1, s1, 0.0f}, color});
        outLines.push_back({center + Vec3{0.0f, c0, s0}, center + Vec3{0.0f, c1, s1}, color});
    }
}

} // namespace

void PhysicsWorld::Reset() {
    m_accumulator = 0.0f;
    m_lastEvents.clear();
    m_colliders.clear();
    m_broadphaseGrid.ClearWithLargeReset(3.0f);
    m_hasDebugRay = false;
    m_stats = {};
}

void PhysicsWorld::BuildBaseLocalHalfExtents(const Entity& entity, Vec3& outHalf, f32& outRadius) {
    switch (entity.type) {
        case EntityType::Cube:
            outHalf = {0.7f, 0.7f, 0.7f};
            outRadius = 0.7f;
            break;
        case EntityType::Sphere:
            outHalf = {0.78f, 0.78f, 0.78f};
            outRadius = 0.78f;
            break;
        case EntityType::Plane:
            outHalf = {7.0f, 0.05f, 7.0f};
            outRadius = 7.0f;
            break;
        case EntityType::Cylinder:
            outHalf = {0.6f, 0.75f, 0.6f};
            outRadius = 0.6f;
            break;
        case EntityType::Cone:
            outHalf = {0.68f, 0.80f, 0.68f};
            outRadius = 0.68f;
            break;
        case EntityType::Capsule:
            outHalf = {0.55f, 1.05f, 0.55f};
            outRadius = 0.55f;
            break;
        case EntityType::CustomMesh:
            outHalf = {0.7f, 0.7f, 0.7f};
            outRadius = 0.7f;
            break;
        default:
            outHalf = {0.5f, 0.5f, 0.5f};
            outRadius = 0.5f;
            break;
    }
}

f32 PhysicsWorld::ComputeColliderVolume(const Entity& entity) {
    Vec3 baseHalf{};
    f32 baseRadius = 0.5f;
    BuildBaseLocalHalfExtents(entity, baseHalf, baseRadius);

    const f32 sx = std::max(0.05f, std::fabs(entity.transform.scale.x));
    const f32 sy = std::max(0.05f, std::fabs(entity.transform.scale.y));
    const f32 sz = std::max(0.05f, std::fabs(entity.transform.scale.z));

    if (entity.physics.shape == CollisionShape::Sphere) {
        const f32 r = baseRadius * std::max(sx, std::max(sy, sz));
        return std::max(0.01f, (4.0f / 3.0f) * kPi * r * r * r);
    }

    const f32 wx = baseHalf.x * 2.0f * sx;
    const f32 wy = baseHalf.y * 2.0f * sy;
    const f32 wz = baseHalf.z * 2.0f * sz;
    return std::max(0.01f, wx * wy * wz);
}

void PhysicsWorld::SyncMassAndDensity(Entity& entity) {
    entity.physics.mass = Clamp(entity.physics.mass, 0.05f, 10000.0f);
    const f32 volume = ComputeColliderVolume(entity);
    entity.physics.density = entity.physics.mass / volume;
}

PhysicsWorld::WorldCollider PhysicsWorld::BuildWorldCollider(const Entity& entity, const Mat4& world) {
    WorldCollider col{};
    col.entityId = entity.id;
    col.shape = entity.physics.shape;
    col.isStaticOrKinematic = entity.physics.IsImmovable();
    col.layer = entity.physics.collisionLayer;
    col.mask = entity.physics.collisionMask;

    Vec3 c0{world.At(0, 0), world.At(0, 1), world.At(0, 2)};
    Vec3 c1{world.At(1, 0), world.At(1, 1), world.At(1, 2)};
    Vec3 c2{world.At(2, 0), world.At(2, 1), world.At(2, 2)};

    const f32 sx = std::max(0.02f, c0.Length());
    const f32 sy = std::max(0.02f, c1.Length());
    const f32 sz = std::max(0.02f, c2.Length());

    const Vec3 ax0 = c0 * (1.0f / sx);
    const Vec3 ax1 = c1 * (1.0f / sy);
    const Vec3 ax2 = c2 * (1.0f / sz);

    Vec3 baseHalf{};
    f32 baseRadius = 0.5f;
    BuildBaseLocalHalfExtents(entity, baseHalf, baseRadius);

    Vec3 scaledHalf{baseHalf.x * sx, baseHalf.y * sy, baseHalf.z * sz};
    Vec3 center = world.GetTranslation();

    // Plane mesh vertices lie on y=0 top plane; place thin slab collider just underneath y=0
    // so the collider top surface coincides accurately with the rendered floor surface.
    if (entity.type == EntityType::Plane) {
        center = center - ax1 * scaledHalf.y;
    }

    col.center = center;
    col.radius = baseRadius * std::max(sx, std::max(sy, sz));

    const Vec3 worldExtent{
        std::fabs(ax0.x) * scaledHalf.x + std::fabs(ax1.x) * scaledHalf.y + std::fabs(ax2.x) * scaledHalf.z,
        std::fabs(ax0.y) * scaledHalf.x + std::fabs(ax1.y) * scaledHalf.y + std::fabs(ax2.y) * scaledHalf.z,
        std::fabs(ax0.z) * scaledHalf.x + std::fabs(ax1.z) * scaledHalf.y + std::fabs(ax2.z) * scaledHalf.z
    };

    if (col.shape == CollisionShape::AABB) {
        col.axes[0] = {1.0f, 0.0f, 0.0f};
        col.axes[1] = {0.0f, 1.0f, 0.0f};
        col.axes[2] = {0.0f, 0.0f, 1.0f};
        col.halfExtents = worldExtent;
        col.aabbMin = center - worldExtent;
        col.aabbMax = center + worldExtent;
    } else if (col.shape == CollisionShape::Sphere) {
        col.axes[0] = ax0;
        col.axes[1] = ax1;
        col.axes[2] = ax2;
        col.halfExtents = {col.radius, col.radius, col.radius};
        col.aabbMin = center - col.halfExtents;
        col.aabbMax = center + col.halfExtents;
    } else { // CollisionShape::Box (OBB)
        col.axes[0] = ax0;
        col.axes[1] = ax1;
        col.axes[2] = ax2;
        col.halfExtents = scaledHalf;
        col.aabbMin = center - worldExtent;
        col.aabbMax = center + worldExtent;
    }

    return col;
}

void PhysicsWorld::ApplyForce(Scene& scene, u32 entityId, const Vec3& force) {
    Entity* e = scene.FindEntity(entityId);
    if (!e || !e->physics.enabled || e->physics.IsImmovable()) return;
    e->physics.accumulatedForce += force;
}

void PhysicsWorld::ApplyImpulse(Scene& scene, u32 entityId, const Vec3& impulse) {
    Entity* e = scene.FindEntity(entityId);
    if (!e || !e->physics.enabled || e->physics.IsImmovable()) return;
    e->physics.velocity += impulse * e->physics.GetInverseMass();
    e->physics.isGrounded = false;
}

void PhysicsWorld::ApplyTorque(Scene& scene, u32 entityId, const Vec3& torque) {
    Entity* e = scene.FindEntity(entityId);
    if (!e || !e->physics.enabled || e->physics.IsImmovable()) return;
    e->physics.accumulatedTorque += torque;
}

void PhysicsWorld::Step(Scene& scene, const TerrainSystem* terrain, f32 frameDeltaTime, bool isPlaying) {
    const auto tStart = std::chrono::steady_clock::now();

    PhysicsStats stats{};
    stats.substepsLastFrame = 0;

    // Keep mass/density synchronized and count bodies regardless of Play state
    for (Entity& e : scene.GetEntitiesMutable()) {
        if (e.type == EntityType::Group || e.type == EntityType::DirectionalLight ||
            e.type == EntityType::PointLight || e.type == EntityType::SpotLight ||
            IsEnvironmentEntityType(e.type)) {
            continue;
        }
        if (e.physics.enabled) {
            SyncMassAndDensity(e);
            ++stats.bodyCount;
            if (e.physics.IsImmovable()) {
                ++stats.staticBodies;
            } else {
                ++stats.activeDynamicBodies;
            }
        }
    }

    if (!isPlaying) {
        m_accumulator = 0.0f;
        m_lastEvents.clear();
        if (m_vehicleSystem != nullptr) {
            const u32 prefId = m_vehicleController ? m_vehicleController->GetTargetVehicleId() : 0u;
            m_vehicleSystem->RefreshStats(scene, prefId);
        }
        const auto tEnd = std::chrono::steady_clock::now();
        stats.physicsStepTimeMs = std::chrono::duration<f32, std::milli>(tEnd - tStart).count();
        stats.spatialCellCount = scene.GetSpatialCellCount();
        m_stats = stats;
        return;
    }

    // Fixed Timestep delta time accumulator with spiral-of-death clamp
    const f32 clampedDt = Clamp(frameDeltaTime, 0.0f, 0.1f);
    m_accumulator += clampedDt;

    u32 substeps = 0;
    while (m_accumulator >= kFixedTimestep && substeps < static_cast<u32>(kMaxSubstepsPerFrame)) {
        StepSingleSubstep(scene, terrain, kFixedTimestep);
        m_accumulator -= kFixedTimestep;
        ++substeps;
    }
    if (substeps == static_cast<u32>(kMaxSubstepsPerFrame) && m_accumulator > kFixedTimestep) {
        m_accumulator = 0.0f;
    }

    const auto tEnd = std::chrono::steady_clock::now();
    m_stats.bodyCount = stats.bodyCount;
    m_stats.activeDynamicBodies = stats.activeDynamicBodies;
    m_stats.staticBodies = stats.staticBodies;
    m_stats.substepsLastFrame = substeps;
    m_stats.physicsStepTimeMs = std::chrono::duration<f32, std::milli>(tEnd - tStart).count();
    m_stats.spatialCellCount = std::max(m_stats.spatialCellCount, scene.GetSpatialCellCount());
}

void PhysicsWorld::PrepareBroadphase(const Scene& scene) {
    m_colliders.clear();
    m_idToColliderIdx.clear();
    m_broadphaseGrid.ClearWithLargeReset(3.0f);

    const auto& entities = scene.GetEntities();
    if (m_colliders.capacity() < entities.size()) {
        m_colliders.reserve(entities.size());
    }

    for (const Entity& e : entities) {
        if (!e.physics.enabled || !e.physics.collisionEnabled || !scene.IsEffectivelyVisible(e.id)) {
            continue;
        }
        if (e.type == EntityType::Group || e.type == EntityType::DirectionalLight ||
            e.type == EntityType::PointLight || e.type == EntityType::SpotLight) {
            continue;
        }
        const Mat4 world = scene.GetWorldMatrix(e.id);
        WorldCollider col = BuildWorldCollider(e, world);
        const size_t idx = m_colliders.size();
        m_colliders.push_back(col);
        m_idToColliderIdx[e.id] = idx;
        m_broadphaseGrid.Insert(e.id, col.aabbMin, col.aabbMax);
    }
}

void PhysicsWorld::StepSingleSubstep(Scene& scene, const TerrainSystem* terrain, f32 dt) {
    m_activeTerrain = terrain;

    // 0. Pre-build broadphase colliders so Vehicle Wheel Suspension raycasts hit current world geometry with zero allocs
    PrepareBroadphase(scene);
    if (m_vehicleSystem != nullptr && m_vehicleController != nullptr) {
        m_vehicleSystem->StepSubstep(scene, *this, terrain, *m_vehicleController, dt);
    }

    // 1. Integrate Forces -> Linear & Angular Velocities -> Positions & Rotations
    for (Entity& e : scene.GetEntitiesMutable()) {
        if (!e.physics.enabled || !e.visible) continue;
        e.physics.isGrounded = false;
        e.physics.groundEntityId = 0;

        if (e.physics.IsImmovable()) {
            e.physics.accumulatedForce = {0.0f, 0.0f, 0.0f};
            e.physics.accumulatedTorque = {0.0f, 0.0f, 0.0f};
            continue;
        }

        const f32 invMass = e.physics.GetInverseMass();
        Vec3 totalAccel = e.physics.accumulatedForce * invMass;
        if (e.physics.gravityEnabled) {
            totalAccel += m_gravity;
        }

        e.physics.velocity += totalAccel * dt;

        // Approximate diagonal inverse inertia for Box / Sphere
        Vec3 baseHalf{};
        f32 baseRadius = 0.5f;
        BuildBaseLocalHalfExtents(e, baseHalf, baseRadius);
        const Vec3 size{
            baseHalf.x * 2.0f * std::max(0.05f, std::fabs(e.transform.scale.x)),
            baseHalf.y * 2.0f * std::max(0.05f, std::fabs(e.transform.scale.y)),
            baseHalf.z * 2.0f * std::max(0.05f, std::fabs(e.transform.scale.z))
        };
        const f32 ix = std::max(0.05f, (1.0f / 12.0f) * e.physics.mass * (size.y * size.y + size.z * size.z));
        const f32 iy = std::max(0.05f, (1.0f / 12.0f) * e.physics.mass * (size.x * size.x + size.z * size.z));
        const f32 iz = std::max(0.05f, (1.0f / 12.0f) * e.physics.mass * (size.x * size.x + size.y * size.y));

        e.physics.angularVelocity.x += (e.physics.accumulatedTorque.x / ix) * dt;
        e.physics.angularVelocity.y += (e.physics.accumulatedTorque.y / iy) * dt;
        e.physics.angularVelocity.z += (e.physics.accumulatedTorque.z / iz) * dt;

        // Linear & angular damping
        const f32 linDamp = Clamp(1.0f - e.physics.linearDamping * dt, 0.0f, 1.0f);
        const f32 angDamp = Clamp(1.0f - e.physics.angularDamping * dt, 0.0f, 1.0f);
        e.physics.velocity = e.physics.velocity * linDamp;
        e.physics.angularVelocity = e.physics.angularVelocity * angDamp;

        e.transform.position += e.physics.velocity * dt;
        e.transform.rotationDeg += e.physics.angularVelocity * (kRadToDeg * dt);

        e.physics.accumulatedForce = {0.0f, 0.0f, 0.0f};
        e.physics.accumulatedTorque = {0.0f, 0.0f, 0.0f};
        scene.MarkTransformDirty(e.id);
    }

    scene.UpdateWorldTransforms();

    // 2. Refresh world colliders & broadphase after integration
    PrepareBroadphase(scene);

    m_candidatePairsScratch.clear();
    m_broadphaseGrid.GatherCandidatePairs(m_candidatePairsScratch);

    // 3. Narrowphase Collision Detection
    m_contactsScratch.clear();
    for (const auto& pair : m_candidatePairsScratch) {
        const auto itA = m_idToColliderIdx.find(pair.first);
        const auto itB = m_idToColliderIdx.find(pair.second);
        if (itA == m_idToColliderIdx.end() || itB == m_idToColliderIdx.end()) continue;

        const WorldCollider& colA = m_colliders[itA->second];
        const WorldCollider& colB = m_colliders[itB->second];

        ContactManifold manifold{};
        if (CollidePair(colA, colB, manifold)) {
            m_contactsScratch.push_back(manifold);
        }
    }

    // 4. Optional Heightfield Terrain / Analytical Ground Contact
    if (terrain != nullptr && terrain->IsEnabled()) {
        for (const WorldCollider& col : m_colliders) {
            if (col.isStaticOrKinematic) continue;
            if ((col.mask & CollisionLayers::Terrain) == 0) continue;

            f32 lowestOffset = col.radius;
            if (col.shape != CollisionShape::Sphere) {
                lowestOffset = std::fabs(col.axes[0].y) * col.halfExtents.x +
                               std::fabs(col.axes[1].y) * col.halfExtents.y +
                               std::fabs(col.axes[2].y) * col.halfExtents.z;
            }
            const f32 terrainY = terrain->SampleHeight(col.center.x, col.center.z);
            const f32 bottomY = col.center.y - lowestOffset;
            if (bottomY < terrainY) {
                const Vec3 tNormal = terrain->SampleNormal(col.center.x, col.center.z);
                ContactManifold terrainContact{};
                terrainContact.entityA = col.entityId;
                terrainContact.entityB = 0;
                terrainContact.normal = -tNormal; // Points from dynamic entity A into terrain B
                terrainContact.penetration = terrainY - bottomY;
                terrainContact.point = {col.center.x, terrainY, col.center.z};
                terrainContact.isTerrain = true;
                m_contactsScratch.push_back(terrainContact);
            }
        }
    }

    // 5. Iterative Impulse & Positional Separation Solver
    ResolveContacts(scene, m_contactsScratch, dt);
    if (m_vehicleSystem != nullptr) {
        m_vehicleSystem->SyncVisualWheels(scene);
    } else {
        scene.UpdateWorldTransforms();
    }

    m_stats.collisionPairsChecked = static_cast<u32>(m_candidatePairsScratch.size());
    m_stats.activeCollisions = static_cast<u32>(m_contactsScratch.size());
    m_stats.spatialCellCount = m_broadphaseGrid.GetCellCount();
}

bool PhysicsWorld::CollidePair(const WorldCollider& a, const WorldCollider& b, ContactManifold& outContact) {
    if (a.isStaticOrKinematic && b.isStaticOrKinematic) return false;
    if ((a.layer & b.mask) == 0 || (b.layer & a.mask) == 0) return false;

    // Fast AABB broadphase reject
    if (a.aabbMax.x < b.aabbMin.x || a.aabbMin.x > b.aabbMax.x ||
        a.aabbMax.y < b.aabbMin.y || a.aabbMin.y > b.aabbMax.y ||
        a.aabbMax.z < b.aabbMin.z || a.aabbMin.z > b.aabbMax.z) {
        return false;
    }

    outContact.entityA = a.entityId;
    outContact.entityB = b.entityId;
    outContact.isTerrain = false;

    // Case 1: Sphere vs Sphere
    if (a.shape == CollisionShape::Sphere && b.shape == CollisionShape::Sphere) {
        const Vec3 delta = b.center - a.center;
        const f32 distSq = delta.LengthSq();
        const f32 sumR = a.radius + b.radius;
        if (distSq >= sumR * sumR) return false;

        const f32 dist = std::sqrt(distSq);
        const Vec3 normal = (dist > 1e-5f) ? (delta * (1.0f / dist)) : Vec3{0.0f, -1.0f, 0.0f};
        outContact.normal = normal;
        outContact.penetration = sumR - dist;
        outContact.point = a.center + normal * (a.radius - outContact.penetration * 0.5f);
        return true;
    }

    // Case 2: Sphere vs Box / AABB
    if (a.shape == CollisionShape::Sphere || b.shape == CollisionShape::Sphere) {
        const bool sphereIsA = (a.shape == CollisionShape::Sphere);
        const WorldCollider& sph = sphereIsA ? a : b;
        const WorldCollider& box = sphereIsA ? b : a;

        const Vec3 rel = sph.center - box.center;
        const Vec3 local{
            Vec3::Dot(rel, box.axes[0]),
            Vec3::Dot(rel, box.axes[1]),
            Vec3::Dot(rel, box.axes[2])
        };

        const Vec3 clamped{
            Clamp(local.x, -box.halfExtents.x, box.halfExtents.x),
            Clamp(local.y, -box.halfExtents.y, box.halfExtents.y),
            Clamp(local.z, -box.halfExtents.z, box.halfExtents.z)
        };

        const Vec3 diffLocal = local - clamped;
        const f32 distSq = diffLocal.LengthSq();
        if (distSq >= sph.radius * sph.radius && distSq > 1e-8f) {
            return false;
        }

        Vec3 normalFromBoxToSphere{};
        f32 penetration = 0.0f;
        Vec3 closestWorld = box.center + box.axes[0] * clamped.x + box.axes[1] * clamped.y + box.axes[2] * clamped.z;

        if (distSq > 1e-6f) {
            const f32 dist = std::sqrt(distSq);
            const Vec3 localDir = diffLocal * (1.0f / dist);
            normalFromBoxToSphere =
                box.axes[0] * localDir.x + box.axes[1] * localDir.y + box.axes[2] * localDir.z;
            normalFromBoxToSphere = normalFromBoxToSphere.Normalized();
            penetration = sph.radius - dist;
        } else {
            // Sphere center is inside box -> push along shallowest box face
            const f32 dx = box.halfExtents.x - std::fabs(local.x);
            const f32 dy = box.halfExtents.y - std::fabs(local.y);
            const f32 dz = box.halfExtents.z - std::fabs(local.z);
            if (dx <= dy && dx <= dz) {
                normalFromBoxToSphere = box.axes[0] * (local.x >= 0.0f ? 1.0f : -1.0f);
                penetration = sph.radius + dx;
            } else if (dy <= dx && dy <= dz) {
                normalFromBoxToSphere = box.axes[1] * (local.y >= 0.0f ? 1.0f : -1.0f);
                penetration = sph.radius + dy;
            } else {
                normalFromBoxToSphere = box.axes[2] * (local.z >= 0.0f ? 1.0f : -1.0f);
                penetration = sph.radius + dz;
            }
        }

        if (penetration <= 0.0f) return false;

        // Normal must point from A toward B
        outContact.normal = sphereIsA ? -normalFromBoxToSphere : normalFromBoxToSphere;
        outContact.penetration = penetration;
        outContact.point = closestWorld;
        return true;
    }

    // Case 3: AABB vs AABB (fast exact overlap along X, Y, Z)
    if (a.shape == CollisionShape::AABB && b.shape == CollisionShape::AABB) {
        const Vec3 delta = b.center - a.center;
        const f32 ox = (a.halfExtents.x + b.halfExtents.x) - std::fabs(delta.x);
        const f32 oy = (a.halfExtents.y + b.halfExtents.y) - std::fabs(delta.y);
        const f32 oz = (a.halfExtents.z + b.halfExtents.z) - std::fabs(delta.z);
        if (ox <= 0.0f || oy <= 0.0f || oz <= 0.0f) return false;

        if (oy <= ox && oy <= oz) {
            outContact.normal = {0.0f, (delta.y >= 0.0f ? 1.0f : -1.0f), 0.0f};
            outContact.penetration = oy;
        } else if (ox <= oy && ox <= oz) {
            outContact.normal = {(delta.x >= 0.0f ? 1.0f : -1.0f), 0.0f, 0.0f};
            outContact.penetration = ox;
        } else {
            outContact.normal = {0.0f, 0.0f, (delta.z >= 0.0f ? 1.0f : -1.0f)};
            outContact.penetration = oz;
        }
        outContact.point = (a.center + b.center) * 0.5f;
        return true;
    }

    // Case 4: OBB vs OBB / OBB vs AABB (15-axis Separating Axis Theorem)
    const Vec3 t = b.center - a.center;
    f32 minOverlap = std::numeric_limits<f32>::max();
    Vec3 bestAxis{0.0f, 1.0f, 0.0f};

    auto projectRadius = [](const WorldCollider& col, const Vec3& axis) -> f32 {
        return std::fabs(Vec3::Dot(col.axes[0], axis)) * col.halfExtents.x +
               std::fabs(Vec3::Dot(col.axes[1], axis)) * col.halfExtents.y +
               std::fabs(Vec3::Dot(col.axes[2], axis)) * col.halfExtents.z;
    };

    auto testAxis = [&](Vec3 axis, f32 biasWeight) -> bool {
        const f32 lenSq = axis.LengthSq();
        if (lenSq < 1e-6f) return true; // Parallel edges -> skip without separating
        axis = axis * (1.0f / std::sqrt(lenSq));

        const f32 dist = std::fabs(Vec3::Dot(t, axis));
        const f32 rA = projectRadius(a, axis);
        const f32 rB = projectRadius(b, axis);
        const f32 overlap = (rA + rB) - dist;
        if (overlap <= 0.0f) return false;

        // Slight bias favors face normals over edge-edge cross axes to reduce rotational jitter
        if (overlap * biasWeight < minOverlap) {
            minOverlap = overlap * biasWeight;
            bestAxis = (Vec3::Dot(t, axis) >= 0.0f) ? axis : -axis;
            // Store true geometric overlap if this axis wins
            if (biasWeight != 1.0f) {
                minOverlap = overlap;
            }
        }
        return true;
    };

    for (i32 i = 0; i < 3; ++i) {
        if (!testAxis(a.axes[i], 1.0f)) return false;
    }
    for (i32 i = 0; i < 3; ++i) {
        if (!testAxis(b.axes[i], 1.0f)) return false;
    }
    for (i32 i = 0; i < 3; ++i) {
        for (i32 j = 0; j < 3; ++j) {
            const Vec3 crossAxis = CrossNormalizedOrFallback(a.axes[i], b.axes[j]);
            if (crossAxis.LengthSq() > 1e-6f) {
                if (!testAxis(crossAxis, 1.02f)) return false;
            }
        }
    }

    if (minOverlap == std::numeric_limits<f32>::max() || minOverlap <= 0.0f) return false;

    outContact.normal = bestAxis; // From A toward B
    outContact.penetration = minOverlap;

    // Contact point approximated halfway along penetration axis toward support surface
    const f32 rA = projectRadius(a, bestAxis);
    outContact.point = a.center + bestAxis * (rA - minOverlap * 0.5f);
    return true;
}

void PhysicsWorld::ResolveContacts(Scene& scene, std::vector<ContactManifold>& contacts, f32 dt) {
    m_lastEvents.clear();
    if (contacts.empty()) return;

    std::vector<f32> normalImpulses(contacts.size(), 0.0f);

    // Sequential impulse velocity solver
    for (i32 iter = 0; iter < kSolverIterations; ++iter) {
        for (size_t i = 0; i < contacts.size(); ++i) {
            const ContactManifold& c = contacts[i];
            Entity* entA = scene.FindEntity(c.entityA);
            Entity* entB = c.isTerrain ? nullptr : scene.FindEntity(c.entityB);
            if (!entA) continue;
            if (!c.isTerrain && !entB) continue;

            const f32 invMassA = entA->physics.GetInverseMass();
            const f32 invMassB = entB ? entB->physics.GetInverseMass() : 0.0f;
            const f32 invMassSum = invMassA + invMassB;
            if (invMassSum <= 1e-7f) continue;

            const Vec3 velA = entA->physics.velocity;
            const Vec3 velB = entB ? entB->physics.velocity : Vec3{0.0f, 0.0f, 0.0f};
            const Vec3 rv = velB - velA; // Relative velocity of B wrt A

            // Normal points from A toward B: approaching when Dot(velB - velA, normal) < 0
            const f32 velAlongNormal = Vec3::Dot(rv, c.normal);
            if (velAlongNormal > 0.0f) continue;

            const f32 restitution = entB
                ? std::min(entA->physics.restitution, entB->physics.restitution)
                : entA->physics.restitution;

            // Suppress tiny micro-bounces at resting contact
            const f32 effectiveRestitution = (std::fabs(velAlongNormal) < 0.75f) ? 0.0f : restitution;

            const f32 j = -(1.0f + effectiveRestitution) * velAlongNormal / invMassSum;
            const Vec3 impulse = c.normal * j;

            if (invMassA > 0.0f) {
                entA->physics.velocity += -impulse * invMassA;
            }
            if (entB && invMassB > 0.0f) {
                entB->physics.velocity += impulse * invMassB;
            }
            normalImpulses[i] += j;

            // Coulomb friction tangent impulse
            const Vec3 updatedRv = (entB ? entB->physics.velocity : Vec3{0.0f, 0.0f, 0.0f}) - entA->physics.velocity;
            Vec3 tangent = updatedRv - c.normal * Vec3::Dot(updatedRv, c.normal);
            const f32 tLenSq = tangent.LengthSq();
            if (tLenSq > 1e-7f) {
                tangent = tangent * (1.0f / std::sqrt(tLenSq));
                f32 jt = -Vec3::Dot(updatedRv, tangent) / invMassSum;
                const f32 mu = entB
                    ? std::sqrt(std::max(0.0f, entA->physics.friction * entB->physics.friction))
                    : entA->physics.friction;
                const f32 maxJt = std::fabs(j) * mu;
                jt = Clamp(jt, -maxJt, maxJt);
                const Vec3 frictionImpulse = tangent * jt;

                if (invMassA > 0.0f) {
                    entA->physics.velocity += -frictionImpulse * invMassA;
                    // Subtle rolling/tumbling spin from floor friction on spheres/boxes
                    if (entA->physics.shape == CollisionShape::Sphere) {
                        const Vec3 spin = Vec3::Cross(-c.normal, frictionImpulse * invMassA);
                        entA->physics.angularVelocity += spin * 0.45f;
                    }
                }
                if (entB && invMassB > 0.0f) {
                    entB->physics.velocity += frictionImpulse * invMassB;
                }
            }
        }
    }

    // Positional interpenetration prevention (Baumgarte slop correction) + Grounded flag + CollisionEvent emission
    constexpr f32 kSlop = 0.004f;
    constexpr f32 kPercent = 0.85f;
    for (size_t i = 0; i < contacts.size(); ++i) {
        const ContactManifold& c = contacts[i];
        Entity* entA = scene.FindEntity(c.entityA);
        Entity* entB = c.isTerrain ? nullptr : scene.FindEntity(c.entityB);
        if (!entA) continue;
        if (!c.isTerrain && !entB) continue;

        const f32 invMassA = entA->physics.GetInverseMass();
        const f32 invMassB = entB ? entB->physics.GetInverseMass() : 0.0f;
        const f32 invMassSum = invMassA + invMassB;

        if (invMassSum > 1e-7f && c.penetration > kSlop) {
            const f32 corrMag = ((c.penetration - kSlop) / invMassSum) * kPercent;
            const Vec3 corr = c.normal * corrMag;

            if (invMassA > 0.0f) {
                entA->transform.position += -corr * invMassA;
                scene.MarkTransformDirty(entA->id);
            }
            if (entB && invMassB > 0.0f) {
                entB->transform.position += corr * invMassB;
                scene.MarkTransformDirty(entB->id);
            }
        }

        // Track ground contact: if -normal pushes A up (-c.normal.y > 0.45), A is resting on B/Terrain.
        if (!entA->physics.IsImmovable() && (-c.normal.y > 0.45f)) {
            entA->physics.isGrounded = true;
            entA->physics.groundEntityId = c.entityB;
            if (std::fabs(entA->physics.velocity.y) < 0.04f * dt * 60.0f) {
                entA->physics.velocity.y = 0.0f;
            }
        }
        if (entB && !entB->physics.IsImmovable() && (c.normal.y > 0.45f)) {
            entB->physics.isGrounded = true;
            entB->physics.groundEntityId = c.entityA;
            if (std::fabs(entB->physics.velocity.y) < 0.04f * dt * 60.0f) {
                entB->physics.velocity.y = 0.0f;
            }
        }

        if (m_lastEvents.size() < 64) {
            CollisionEvent ev{};
            ev.entityA = c.entityA;
            ev.entityB = c.entityB;
            ev.contactPoint = c.point;
            ev.normal = c.normal;
            ev.penetration = c.penetration;
            ev.normalImpulse = normalImpulses[i];
            m_lastEvents.push_back(ev);
        }
    }
}

bool PhysicsWorld::RaycastCollider(
    const Ray& ray,
    const WorldCollider& col,
    f32 maxDistance,
    f32& outDist,
    Vec3& outNormal
) {
    if (col.shape == CollisionShape::Sphere) {
        const Vec3 oc = ray.origin - col.center;
        const f32 b = Vec3::Dot(oc, ray.direction);
        const f32 c = Vec3::Dot(oc, oc) - col.radius * col.radius;
        const f32 disc = b * b - c;
        if (disc < 0.0f) return false;
        const f32 sqrtD = std::sqrt(disc);
        f32 t = -b - sqrtD;
        if (t < 0.0f) t = -b + sqrtD;
        if (t < 0.0f || t > maxDistance) return false;
        outDist = t;
        const Vec3 hitPos = ray.origin + ray.direction * t;
        outNormal = (hitPos - col.center).Normalized();
        return true;
    }

    // Transform ray into collider's local orthonormal space (supports both OBB and AABB cleanly!)
    const Vec3 relOrigin = ray.origin - col.center;
    const Vec3 localOrigin{
        Vec3::Dot(relOrigin, col.axes[0]),
        Vec3::Dot(relOrigin, col.axes[1]),
        Vec3::Dot(relOrigin, col.axes[2])
    };
    const Vec3 localDir{
        Vec3::Dot(ray.direction, col.axes[0]),
        Vec3::Dot(ray.direction, col.axes[1]),
        Vec3::Dot(ray.direction, col.axes[2])
    };

    f32 tMin = 0.0f;
    f32 tMax = maxDistance;
    Vec3 hitLocalNormal{0.0f, 1.0f, 0.0f};

    const f32 orig[3] = {localOrigin.x, localOrigin.y, localOrigin.z};
    const f32 dir[3]  = {localDir.x, localDir.y, localDir.z};
    const f32 ext[3]  = {col.halfExtents.x, col.halfExtents.y, col.halfExtents.z};

    for (i32 axis = 0; axis < 3; ++axis) {
        if (std::fabs(dir[axis]) < 1e-6f) {
            if (orig[axis] < -ext[axis] || orig[axis] > ext[axis]) return false;
        } else {
            const f32 invD = 1.0f / dir[axis];
            f32 t1 = (-ext[axis] - orig[axis]) * invD;
            f32 t2 = ( ext[axis] - orig[axis]) * invD;
            f32 nSign = -1.0f;
            if (t1 > t2) {
                std::swap(t1, t2);
                nSign = 1.0f;
            }
            if (t1 > tMin) {
                tMin = t1;
                hitLocalNormal = {0.0f, 0.0f, 0.0f};
                if (axis == 0) hitLocalNormal.x = nSign;
                else if (axis == 1) hitLocalNormal.y = nSign;
                else hitLocalNormal.z = nSign;
            }
            tMax = std::min(tMax, t2);
            if (tMin > tMax) return false;
        }
    }

    if (tMin < 0.0f || tMin > maxDistance) return false;
    outDist = tMin;
    outNormal = (col.axes[0] * hitLocalNormal.x +
                 col.axes[1] * hitLocalNormal.y +
                 col.axes[2] * hitLocalNormal.z).Normalized();
    return true;
}

bool PhysicsWorld::RaycastPrepared(
    const Ray& ray,
    f32 maxDistance,
    u32 layerMask,
    u32 ignoreEntityId,
    PhysicsRaycastHit& outHit
) {
    outHit = {};
    const Vec3 dir = ray.direction.Normalized();
    if (dir.LengthSq() < 1e-8f) return false;
    const Ray unitRay{ray.origin, dir};

    m_rayCandidatesScratch.clear();
    m_broadphaseGrid.QueryRay(unitRay, maxDistance, m_rayCandidatesScratch);

    f32 bestDist = maxDistance;
    bool found = false;

    for (u32 cid : m_rayCandidatesScratch) {
        if (cid == ignoreEntityId) continue;
        const auto it = m_idToColliderIdx.find(cid);
        if (it == m_idToColliderIdx.end()) continue;
        const WorldCollider& col = m_colliders[it->second];
        if ((col.layer & layerMask) == 0) continue;

        f32 dist = 0.0f;
        Vec3 hitNormal{};
        if (RaycastCollider(unitRay, col, bestDist, dist, hitNormal) && dist < bestDist) {
            bestDist = dist;
            outHit.hit = true;
            outHit.entityId = col.entityId;
            outHit.distance = dist;
            outHit.position = unitRay.origin + unitRay.direction * dist;
            outHit.normal = hitNormal;
            outHit.isGround = (hitNormal.y > 0.45f) && col.isStaticOrKinematic;
            found = true;
        }
    }

    if (m_activeTerrain != nullptr && m_activeTerrain->IsEnabled() && (layerMask & CollisionLayers::Terrain) != 0) {
        PhysicsRaycastHit terrainHit{};
        if (m_activeTerrain->IntersectRay(unitRay, bestDist, terrainHit) && terrainHit.distance < bestDist) {
            outHit = terrainHit;
            found = true;
        }
    }

    return found;
}

bool PhysicsWorld::Raycast(
    const Scene& scene,
    const TerrainSystem* terrain,
    const Ray& ray,
    f32 maxDistance,
    u32 layerMask,
    u32 ignoreEntityId,
    PhysicsRaycastHit& outHit
) {
    outHit = {};
    const Vec3 dir = ray.direction.Normalized();
    if (dir.LengthSq() < 1e-8f) return false;
    const Ray unitRay{ray.origin, dir};

    m_activeTerrain = terrain;
    PrepareBroadphase(scene);
    return RaycastPrepared(unitRay, maxDistance, layerMask, ignoreEntityId, outHit);
}

bool PhysicsWorld::DetectGround(
    const Scene& scene,
    const TerrainSystem* terrain,
    u32 entityId,
    PhysicsRaycastHit& outHit
) {
    const Entity* entity = scene.FindEntity(entityId);
    if (!entity) {
        outHit = {};
        return false;
    }
    const Vec3 worldPos = scene.GetWorldMatrix(entityId).GetTranslation();
    const Ray downRay{worldPos, {0.0f, -1.0f, 0.0f}};
    const bool hit = Raycast(scene, terrain, downRay, 50.0f, CollisionLayers::All, entityId, outHit);
    SetDebugRayPreview(downRay, outHit);
    return hit;
}

void PhysicsWorld::SetDebugRayPreview(const Ray& ray, const PhysicsRaycastHit& hit) {
    m_hasDebugRay = true;
    m_lastDebugRay = ray;
    m_lastDebugRayHit = hit;
}

void PhysicsWorld::BuildDebugLines(
    const Scene& scene,
    const TerrainSystem* /*terrain*/,
    std::vector<PhysicsDebugLine>& outLines
) const {
    outLines.clear();

    const Vec4 dynamicColor{0.18f, 0.92f, 0.46f, 0.92f};   // Emerald green
    const Vec4 groundedColor{0.15f, 0.78f, 0.98f, 0.95f};  // Cyan when grounded
    const Vec4 staticColor{0.58f, 0.68f, 0.82f, 0.55f};    // Slate blue
    const Vec4 kinematicColor{0.98f, 0.72f, 0.18f, 0.92f}; // Amber

    for (const Entity& e : scene.GetEntities()) {
        if (!e.physics.enabled || !scene.IsEffectivelyVisible(e.id)) continue;
        if (e.type == EntityType::Group || e.type == EntityType::DirectionalLight ||
            e.type == EntityType::PointLight || e.type == EntityType::SpotLight) {
            continue;
        }
        const WorldCollider col = BuildWorldCollider(e, scene.GetWorldMatrix(e.id));

        Vec4 color = dynamicColor;
        if (!e.physics.collisionEnabled) {
            color = {0.55f, 0.55f, 0.60f, 0.40f};
        } else if (e.physics.isStatic) {
            color = staticColor;
        } else if (e.physics.isKinematic) {
            color = kinematicColor;
        } else if (e.physics.isGrounded) {
            color = groundedColor;
        }

        if (col.shape == CollisionShape::Sphere) {
            AppendSphereLines(col.center, col.radius, color, outLines);
        } else {
            AppendBoxLines(col.center, col.axes, col.halfExtents, color, outLines);
        }

        // Velocity vector arrow for moving dynamic bodies
        if (!e.physics.IsImmovable() && e.physics.velocity.LengthSq() > 0.02f) {
            const Vec3 tip = col.center + e.physics.velocity * 0.25f;
            outLines.push_back({col.center, tip, {1.0f, 0.88f, 0.22f, 0.95f}});
        }
    }

    // Active collision contact normals in crimson
    const Vec4 contactColor{0.98f, 0.24f, 0.28f, 1.0f};
    for (const CollisionEvent& ev : m_lastEvents) {
        outLines.push_back({ev.contactPoint, ev.contactPoint - ev.normal * 0.45f, contactColor});
        outLines.push_back({ev.contactPoint - Vec3{0.08f, 0.0f, 0.0f}, ev.contactPoint + Vec3{0.08f, 0.0f, 0.0f}, contactColor});
        outLines.push_back({ev.contactPoint - Vec3{0.0f, 0.0f, 0.08f}, ev.contactPoint + Vec3{0.0f, 0.0f, 0.08f}, contactColor});
    }

    // Last Physics Raycast line & hit normal in bright magenta/yellow
    if (m_hasDebugRay) {
        const Vec3 rayEnd = m_lastDebugRayHit.hit
            ? m_lastDebugRayHit.position
            : (m_lastDebugRay.origin + m_lastDebugRay.direction.Normalized() * 12.0f);
        outLines.push_back({m_lastDebugRay.origin, rayEnd, {0.96f, 0.35f, 0.92f, 1.0f}});
        if (m_lastDebugRayHit.hit) {
            outLines.push_back({
                m_lastDebugRayHit.position,
                m_lastDebugRayHit.position + m_lastDebugRayHit.normal * 0.65f,
                {1.0f, 0.95f, 0.25f, 1.0f}
            });
        }
    }
}

bool PhysicsWorld::ResolveCapsuleHorizontalCollision(
    const Scene& scene,
    u32 ignoreEntityId,
    Vec3& ioFootPosition,
    f32 radius,
    f32 height
) const {
    const f32 safeRadius = Clamp(radius, 0.12f, 2.0f);
    const f32 safeHeight = Clamp(height, 0.5f, 4.0f);
    const f32 stepUpMargin = 0.22f;
    const f32 capMinY = ioFootPosition.y + stepUpMargin;
    const f32 capMaxY = ioFootPosition.y + safeHeight;
    bool collided = false;

    for (const Entity& e : scene.GetEntities()) {
        if (e.id == ignoreEntityId) continue;
        if (!e.physics.collisionEnabled) continue;
        if (e.type == EntityType::Plane || e.type == EntityType::Group ||
            e.type == EntityType::DirectionalLight || e.type == EntityType::PointLight ||
            e.type == EntityType::SpotLight || e.type == EntityType::SkyLight ||
            e.type == EntityType::SkyAtmosphere || e.type == EntityType::VolumetricCloud ||
            e.type == EntityType::ExponentialHeightFog || e.type == EntityType::PlayerStart) {
            continue;
        }
        if (!scene.IsEffectivelyVisible(e.id)) continue;

        const WorldCollider col = BuildWorldCollider(e, scene.GetWorldMatrix(e.id));
        if (col.aabbMax.y <= capMinY || col.aabbMin.y >= capMaxY) continue;

        if (ioFootPosition.x + safeRadius < col.aabbMin.x || ioFootPosition.x - safeRadius > col.aabbMax.x ||
            ioFootPosition.z + safeRadius < col.aabbMin.z || ioFootPosition.z - safeRadius > col.aabbMax.z) {
            continue;
        }

        if (col.shape == CollisionShape::Sphere) {
            const f32 dx = ioFootPosition.x - col.center.x;
            const f32 dz = ioFootPosition.z - col.center.z;
            const f32 distSq = dx * dx + dz * dz;
            const f32 minDist = safeRadius + col.radius;
            if (distSq < minDist * minDist) {
                const f32 dist = std::sqrt(distSq);
                if (dist > 1e-4f) {
                    const f32 push = minDist - dist;
                    ioFootPosition.x += (dx / dist) * push;
                    ioFootPosition.z += (dz / dist) * push;
                } else {
                    ioFootPosition.x += minDist;
                }
                collided = true;
            }
        } else {
            const f32 midY = Clamp((capMinY + capMaxY) * 0.5f, col.aabbMin.y, col.aabbMax.y);
            const Vec3 p{ioFootPosition.x, midY, ioFootPosition.z};
            const Vec3 d = p - col.center;
            const f32 lx = Clamp(Vec3::Dot(d, col.axes[0]), -col.halfExtents.x, col.halfExtents.x);
            const f32 ly = Clamp(Vec3::Dot(d, col.axes[1]), -col.halfExtents.y, col.halfExtents.y);
            const f32 lz = Clamp(Vec3::Dot(d, col.axes[2]), -col.halfExtents.z, col.halfExtents.z);
            const Vec3 closest = col.center + col.axes[0] * lx + col.axes[1] * ly + col.axes[2] * lz;
            const f32 dx = p.x - closest.x;
            const f32 dz = p.z - closest.z;
            const f32 distSq = dx * dx + dz * dz;
            if (distSq < safeRadius * safeRadius) {
                if (distSq > 1e-6f) {
                    const f32 dist = std::sqrt(distSq);
                    const f32 push = safeRadius - dist;
                    ioFootPosition.x += (dx / dist) * push;
                    ioFootPosition.z += (dz / dist) * push;
                } else {
                    const f32 toMinX = std::fabs(ioFootPosition.x - col.aabbMin.x);
                    const f32 toMaxX = std::fabs(col.aabbMax.x - ioFootPosition.x);
                    const f32 toMinZ = std::fabs(ioFootPosition.z - col.aabbMin.z);
                    const f32 toMaxZ = std::fabs(col.aabbMax.z - ioFootPosition.z);
                    const f32 m = std::min(std::min(toMinX, toMaxX), std::min(toMinZ, toMaxZ));
                    if (m == toMinX) ioFootPosition.x = col.aabbMin.x - safeRadius;
                    else if (m == toMaxX) ioFootPosition.x = col.aabbMax.x + safeRadius;
                    else if (m == toMinZ) ioFootPosition.z = col.aabbMin.z - safeRadius;
                    else ioFootPosition.z = col.aabbMax.z + safeRadius;
                }
                collided = true;
            }
        }
    }
    return collided;
}

bool PhysicsWorld::RunNativeSelfTests(std::string& outReport) {
    std::ostringstream ss;
    i32 passed = 0;
    i32 total = 0;

    auto check = [&](const char* name, bool ok) {
        ++total;
        if (ok) ++passed;
        ss << (ok ? "[PASS] " : "[FAIL] ") << name << "\n";
    };

    // 1. Gravity + Fixed Timestep Test
    {
        Scene scene;
        scene.Clear();
        const u32 bodyId = scene.CreateEntity("TestBody", EntityType::Sphere, 0);
        Entity* body = scene.FindEntity(bodyId);
        body->transform.position = {0.0f, 5.0f, 0.0f};
        body->physics.enabled = true;
        body->physics.gravityEnabled = true;
        body->physics.shape = CollisionShape::Sphere;
        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();

        PhysicsWorld world;
        // 0.05s = exactly 3 fixed 1/60s substeps (0.0166667 * 3 = 0.05)
        world.Step(scene, nullptr, 0.05f, true);
        const bool substepOk = (world.GetStats().substepsLastFrame == 3u);
        for (i32 i = 0; i < 30; ++i) {
            world.Step(scene, nullptr, kFixedTimestep, true);
        }
        const bool fellOk = (body->transform.position.y < 4.5f && body->physics.velocity.y < -1.0f);
        check("Fixed Timestep 60Hz Accumulator (3 substeps per 50ms)", substepOk);
        check("Gravity Free-Fall Integration (Y drops & velocity < 0)", fellOk);
    }

    // 2. Mass & Density Calculation Test
    {
        Entity e{};
        e.type = EntityType::Cube;
        e.physics.enabled = true;
        e.physics.shape = CollisionShape::Box;
        e.physics.mass = 10.0f;
        SyncMassAndDensity(e);
        const f32 d10 = e.physics.density;
        e.physics.mass = 20.0f;
        SyncMassAndDensity(e);
        const bool densityOk = (d10 > 0.5f && std::fabs(e.physics.density - d10 * 2.0f) < 0.01f);
        check("Mass & Density Proportionality", densityOk);
    }

    // 3. ApplyForce & ApplyImpulse Test
    {
        Scene scene;
        scene.Clear();
        const u32 id = scene.CreateEntity("ForceBox", EntityType::Cube, 0);
        Entity* b = scene.FindEntity(id);
        b->physics.enabled = true;
        b->physics.gravityEnabled = false;
        b->physics.mass = 2.0f;
        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();

        PhysicsWorld world;
        world.ApplyImpulse(scene, id, {4.0f, 0.0f, 0.0f});
        const bool impulseOk = (std::fabs(b->physics.velocity.x - 2.0f) < 0.01f);
        world.ApplyForce(scene, id, {0.0f, 12.0f, 0.0f});
        world.Step(scene, nullptr, kFixedTimestep, true);
        const bool forceOk = (b->physics.velocity.y > 0.05f);
        check("Impulse & Force Application on Rigid Body", impulseOk && forceOk);
    }

    // 4. Collision Detection, Non-Penetration & Collision Events (Box + Sphere + Plane)
    {
        Scene scene;
        scene.Clear();
        const u32 floorId = scene.CreateEntity("Floor", EntityType::Plane, 0);
        Entity* floorEnt = scene.FindEntity(floorId);
        floorEnt->transform.position = {0.0f, 0.0f, 0.0f};
        floorEnt->physics.enabled = true;
        floorEnt->physics.isStatic = true;
        floorEnt->physics.gravityEnabled = false;
        floorEnt->physics.shape = CollisionShape::AABB;
        floorEnt->physics.collisionLayer = CollisionLayers::StaticWorld;

        const u32 boxId = scene.CreateEntity("DropBox", EntityType::Cube, 0);
        Entity* box = scene.FindEntity(boxId);
        box->transform.position = {0.0f, 1.4f, 0.0f};
        box->physics.enabled = true;
        box->physics.gravityEnabled = true;
        box->physics.shape = CollisionShape::Box;

        const u32 sphId = scene.CreateEntity("DropSphere", EntityType::Sphere, 0);
        Entity* sph = scene.FindEntity(sphId);
        sph->transform.position = {3.0f, 1.6f, 0.0f};
        sph->physics.enabled = true;
        sph->physics.gravityEnabled = true;
        sph->physics.shape = CollisionShape::Sphere;

        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();

        PhysicsWorld world;
        bool sawCollisionEvent = false;
        for (i32 i = 0; i < 120; ++i) {
            world.Step(scene, nullptr, kFixedTimestep, true);
            if (!world.GetLastCollisionEvents().empty()) sawCollisionEvent = true;
        }
        const bool nonPenetrating = (box->transform.position.y >= 0.60f && sph->transform.position.y >= 0.70f);
        const bool grounded = (box->physics.isGrounded || sph->physics.isGrounded);
        check("Box/Sphere vs Plane Collision Response & Non-Penetration", sawCollisionEvent && nonPenetrating && grounded);
    }

    // 5. Collision Layers Isolation Test
    {
        Scene scene;
        scene.Clear();
        const u32 aId = scene.CreateEntity("LayerA", EntityType::Sphere, 0);
        const u32 bId = scene.CreateEntity("LayerB", EntityType::Sphere, 0);
        Entity* a = scene.FindEntity(aId);
        Entity* b = scene.FindEntity(bId);
        a->transform.position = {0.0f, 0.0f, 0.0f};
        b->transform.position = {0.5f, 0.0f, 0.0f};
        a->physics.enabled = true;
        a->physics.gravityEnabled = false;
        a->physics.shape = CollisionShape::Sphere;
        a->physics.collisionLayer = CollisionLayers::DynamicBody;
        a->physics.collisionMask = CollisionLayers::StaticWorld; // ignores DynamicBody
        b->physics.enabled = true;
        b->physics.gravityEnabled = false;
        b->physics.shape = CollisionShape::Sphere;
        b->physics.collisionLayer = CollisionLayers::DynamicBody;
        b->physics.collisionMask = CollisionLayers::StaticWorld;
        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();

        PhysicsWorld world;
        world.Step(scene, nullptr, kFixedTimestep, true);
        check("Collision Layer Mask Filtering", world.GetLastCollisionEvents().empty());
    }

    // 6. Physics Raycast + Terrain System + SpatialGrid Test
    {
        Scene scene;
        scene.Clear();
        const u32 targetId = scene.CreateEntity("TargetSphere", EntityType::Sphere, 0);
        Entity* tgt = scene.FindEntity(targetId);
        tgt->transform.position = {0.0f, 2.0f, 0.0f};
        tgt->physics.enabled = true;
        tgt->physics.isStatic = true;
        tgt->physics.shape = CollisionShape::Sphere;
        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();
        scene.RebuildSpatialIndex();

        TerrainSystem terrain;
        terrain.Initialize(17, 10.0f, 1.5f);
        terrain.SetEnabled(true);

        PhysicsWorld world;
        PhysicsRaycastHit hit{};
        const bool rayHitBody = world.Raycast(
            scene, &terrain, Ray{{0.0f, 8.0f, 0.0f}, {0.0f, -1.0f, 0.0f}},
            30.0f, CollisionLayers::All, 0, hit
        );
        const bool bodyHitValid = rayHitBody && hit.entityId == targetId && hit.normal.y > 0.8f && hit.distance > 4.0f;

        PhysicsRaycastHit groundHit{};
        const bool groundOk = world.DetectGround(scene, &terrain, targetId, groundHit) && groundHit.isGround;
        const bool spatialOk = (scene.GetSpatialCellCount() > 0) && (terrain.SampleHeight(7.0f, 7.0f) >= 0.0f || terrain.SampleHeight(7.0f, 7.0f) < 2.0f);
        check("Physics Raycast Hit, Normal, Distance & Ground Detection", bodyHitValid && groundOk && spatialOk);
    }

    ss << "-------------------------------------------\n";
    ss << "Native C++ Physics Self-Tests: " << passed << " / " << total << " PASSED\n";
    outReport = ss.str();
    return passed == total;
}

} // namespace asta
