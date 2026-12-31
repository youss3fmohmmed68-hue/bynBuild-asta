#include "vehicle/VehiclePhysics.h"
#include "physics/PhysicsWorld.h"
#include <algorithm>
#include <chrono>
#include <cmath>
#include <sstream>

namespace asta {

namespace {

void AppendWheelRingLines(
    const Vec3& hubPos,
    const Vec3& axleRight,
    const Vec3& wheelForward,
    const Vec3& wheelUp,
    f32 radius,
    const Vec4& color,
    std::vector<PhysicsDebugLine>& outLines
) {
    constexpr i32 kSegs = 16;
    for (i32 i = 0; i < kSegs; ++i) {
        const f32 a0 = static_cast<f32>(i) * (2.0f * kPi / static_cast<f32>(kSegs));
        const f32 a1 = static_cast<f32>(i + 1) * (2.0f * kPi / static_cast<f32>(kSegs));
        const Vec3 p0 = hubPos + wheelForward * (std::cos(a0) * radius) + wheelUp * (std::sin(a0) * radius);
        const Vec3 p1 = hubPos + wheelForward * (std::cos(a1) * radius) + wheelUp * (std::sin(a1) * radius);
        outLines.push_back({p0, p1, color});
    }
    // Axle hub crossbar
    outLines.push_back({hubPos - axleRight * 0.14f, hubPos + axleRight * 0.14f, color});
}

} // namespace

void VehiclePhysicsSystem::Reset() {
    m_stats = {};
}

f32 VehiclePhysicsSystem::ComputeGearRatio(i32 gear, i32 gearCount) {
    if (gear < 0) return -3.15f; // Reverse gear
    if (gear == 0) return 0.0f;  // Neutral
    const i32 count = std::max(3, std::min(gearCount, 6));
    const i32 clampedGear = std::max(1, std::min(gear, count));
    const f32 minRatio = 0.85f;
    const f32 maxRatio = 3.40f;
    const f32 t = static_cast<f32>(clampedGear - 1) / static_cast<f32>(count - 1);
    return maxRatio * std::pow(minRatio / maxRatio, t);
}

void VehiclePhysicsSystem::UpdateTransmission(
    VehicleComponent& v,
    f32 forwardSpeedMs,
    f32 throttle,
    f32 brakeOrReverse,
    bool forceReverse
) {
    const i32 maxGear = std::max(3, std::min(v.gearCount, 6));
    const f32 absSpeedMs = std::fabs(forwardSpeedMs);
    const f32 maxSpeedMs = std::max(5.0f, v.maxSpeedKmh / 3.6f);

    if (forceReverse || (brakeOrReverse > 0.15f && forwardSpeedMs < 0.75f)) {
        v.currentGear = -1;
    } else if (v.currentGear < 1 && (throttle > 0.08f || forwardSpeedMs > 0.6f)) {
        v.currentGear = 1;
    } else if (v.currentGear == 0) {
        v.currentGear = 1;
    }

    if (v.currentGear >= 1) {
        const f32 speedFrac = Clamp(absSpeedMs / maxSpeedMs, 0.0f, 1.15f);
        // Desired gear index based on vehicle speed with clean hysteresis
        const f32 gearStep = 1.0f / static_cast<f32>(maxGear);
        const f32 upThreshold = static_cast<f32>(v.currentGear) * gearStep * 0.96f;
        const f32 downThreshold = static_cast<f32>(v.currentGear - 1) * gearStep * 0.78f;
        if (v.currentGear < maxGear && speedFrac > upThreshold && throttle > 0.15f) {
            ++v.currentGear;
        } else if (v.currentGear > 1 && speedFrac < downThreshold) {
            --v.currentGear;
        }
    }

    // Engine RPM curve (idle 850 .. redline 6800 RPM)
    const f32 gearRatio = std::fabs(ComputeGearRatio(v.currentGear, maxGear));
    const f32 gearBandSpeed = std::max(3.5f, (maxSpeedMs / std::max(0.75f, gearRatio * 0.85f)));
    const f32 normalizedWheelRpm = Clamp(absSpeedMs / gearBandSpeed, 0.0f, 1.0f);
    const f32 targetRpm = 850.0f + normalizedWheelRpm * 5450.0f + std::max(throttle, (v.currentGear == -1 ? brakeOrReverse : 0.0f)) * 550.0f;
    v.engineRpm = Clamp(v.engineRpm + (targetRpm - v.engineRpm) * 0.25f, 800.0f, 7000.0f);
}

void VehiclePhysicsSystem::RefreshStats(const Scene& scene, u32 preferredActiveVehicleId) {
    VehicleStats s{};
    const Entity* active = nullptr;

    for (const Entity& e : scene.GetEntities()) {
        if (!e.vehicle.enabled) continue;
        ++s.vehicleCount;
        if (e.id == preferredActiveVehicleId || (!active && preferredActiveVehicleId == 0)) {
            active = &e;
        } else if (!active) {
            active = &e;
        }
    }

    if (active) {
        s.activeVehicleEntityId = active->id;
        s.speedKmh = active->vehicle.speedKmh;
        s.currentGear = active->vehicle.currentGear;
        s.engineRpm = active->vehicle.engineRpm;
        s.steerAngleDeg = active->vehicle.currentSteerDeg;
        s.groundedWheels = active->vehicle.groundedWheels;
    }
    m_stats = s;
}

void VehiclePhysicsSystem::StepSubstep(
    Scene& scene,
    PhysicsWorld& physicsWorld,
    const TerrainSystem* terrain,
    const VehicleController& controller,
    f32 dt
) {
    const auto tStart = std::chrono::steady_clock::now();

    VehicleStats stats{};
    const u32 controlledId = controller.GetTargetVehicleId();
    const VehicleInputCommand& cmd = controller.GetSmoothedCommand();

    std::vector<Entity>& entities = scene.GetEntitiesMutable();
    const Entity* primaryStatsEntity = nullptr;

    for (Entity& e : entities) {
        if (!e.vehicle.enabled) continue;
        ++stats.vehicleCount;

        // Keep PhysicsComponent synchronized with Vehicle mass & collider validity
        if (!e.physics.enabled) {
            e.physics.enabled = true;
        }
        e.vehicle.mass = Clamp(e.vehicle.mass, 250.0f, 12000.0f);
        if (!e.physics.IsImmovable() && std::fabs(e.physics.mass - e.vehicle.mass) > 0.1f) {
            e.physics.mass = e.vehicle.mass;
            PhysicsWorld::SyncMassAndDensity(e);
        }

        if (e.id == controlledId || (controlledId == 0 && !primaryStatsEntity)) {
            primaryStatsEntity = &e;
        }

        if (!e.visible || e.physics.IsImmovable()) continue;

        const Mat4 world = scene.GetWorldMatrix(e.id);
        Vec3 c0{world.At(0, 0), world.At(0, 1), world.At(0, 2)};
        Vec3 c1{world.At(1, 0), world.At(1, 1), world.At(1, 2)};
        Vec3 c2{world.At(2, 0), world.At(2, 1), world.At(2, 2)};
        const Vec3 right = (c0.LengthSq() > 1e-5f) ? c0.Normalized() : Vec3{1.0f, 0.0f, 0.0f};
        const Vec3 up = (c1.LengthSq() > 1e-5f) ? c1.Normalized() : Vec3{0.0f, 1.0f, 0.0f};
        // ASTA forward convention: local -Z
        const Vec3 forward = (c2.LengthSq() > 1e-5f) ? (-c2).Normalized() : Vec3{0.0f, 0.0f, -1.0f};

        const Vec3 chassisPos = world.GetTranslation();
        const Vec3 worldCoM = chassisPos +
            right * e.vehicle.centerOfMassOffset.x +
            up * e.vehicle.centerOfMassOffset.y +
            forward * e.vehicle.centerOfMassOffset.z;

        const bool isControlled = (controlledId == 0 && primaryStatsEntity == &e) || (e.id == controlledId);
        const f32 rawThrottle = isControlled ? cmd.throttle : 0.0f;
        const f32 rawBrakeOrRev = isControlled ? cmd.brakeOrReverse : 0.0f;
        const f32 rawSteer = isControlled ? cmd.steer : 0.0f;
        const bool handbrake = isControlled ? cmd.handbrake : false;
        const bool forceRev = isControlled ? cmd.forceReverse : false;

        // Speed-sensitive steering limit keeps high-speed driving stable on mobile touch controls
        const f32 vForward = Vec3::Dot(e.physics.velocity, forward);
        const f32 speedAbsMs = std::fabs(vForward);
        const f32 maxSteerRad = Radians(Clamp(e.vehicle.maxSteerAngleDeg, 5.0f, 55.0f));
        const f32 speedSteerFactor = Clamp(1.0f - (speedAbsMs / 48.0f) * 0.45f, 0.45f, 1.0f);
        const f32 effectiveSteerRad = rawSteer * maxSteerRad * speedSteerFactor;

        e.vehicle.currentSteerDeg = Degrees(effectiveSteerRad);
        e.vehicle.speedMs = vForward;
        e.vehicle.speedKmh = speedAbsMs * 3.6f;
        e.vehicle.activeThrottle = rawThrottle;
        e.vehicle.activeBrake = rawBrakeOrRev;
        e.vehicle.activeHandbrake = handbrake;

        UpdateTransmission(e.vehicle, vForward, rawThrottle, rawBrakeOrRev, forceRev);

        // Determine longitudinal drive & brake demand
        const bool inReverseDrive = (e.vehicle.currentGear < 0) && (rawBrakeOrRev > 0.05f);
        const f32 footBrakeFactor = (e.vehicle.currentGear >= 0) ? rawBrakeOrRev : rawThrottle;
        const f32 maxSpeedMs = Clamp(e.vehicle.maxSpeedKmh / 3.6f, 4.0f, 110.0f);
        const f32 reverseMaxMs = std::min(maxSpeedMs * 0.38f, 11.5f);

        const i32 drivenCount = std::max(1, static_cast<i32>(
            (e.vehicle.wheels[0].isDriven ? 1 : 0) +
            (e.vehicle.wheels[1].isDriven ? 1 : 0) +
            (e.vehicle.wheels[2].isDriven ? 1 : 0) +
            (e.vehicle.wheels[3].isDriven ? 1 : 0)
        ));

        f32 totalEngineForce = 0.0f;
        if (inReverseDrive && vForward > -reverseMaxMs) {
            const f32 torqueScale = std::fabs(ComputeGearRatio(-1, e.vehicle.gearCount)) / 3.15f;
            totalEngineForce = -e.vehicle.engineForce * rawBrakeOrRev * torqueScale * 0.78f;
        } else if (!inReverseDrive && rawThrottle > 0.02f && vForward < maxSpeedMs) {
            const f32 gearRatio = ComputeGearRatio(e.vehicle.currentGear, e.vehicle.gearCount);
            const f32 limiter = Clamp(1.0f - (vForward / maxSpeedMs) * 0.65f, 0.12f, 1.0f);
            totalEngineForce = e.vehicle.engineForce * rawThrottle * (gearRatio / 2.4f) * limiter;
        }

        // Numerical safety cap on per-wheel suspension force (max 3.2G per wheel prevents NaN explosions)
        const f32 maxWheelSpringForce = std::max(500.0f, e.vehicle.mass * 9.81f * 3.2f);
        const u32 rayMask = CollisionLayers::All & ~(CollisionLayers::Default & 0u);
        u32 groundedCount = 0;

        Vec3 netForce{0.0f, 0.0f, 0.0f};
        Vec3 netTorque{0.0f, 0.0f, 0.0f};

        for (i32 wi = 0; wi < 4; ++wi) {
            const WheelConfig& wc = e.vehicle.wheels[wi];
            WheelRuntime& wr = e.vehicle.wheelRuntime[wi];

            const f32 wheelRadius = Clamp(wc.radius, 0.12f, 1.5f);
            const f32 restLen = Clamp(wc.suspensionRestLength, 0.08f, 1.5f);
            const f32 kSpring = Clamp(wc.suspensionStiffness, 500.0f, 150000.0f);
            const f32 cDamper = Clamp(wc.suspensionDamping, 50.0f, 30000.0f);

            const Vec3 hardpoint = chassisPos +
                right * wc.localPosition.x +
                up * wc.localPosition.y +
                forward * wc.localPosition.z;
            wr.worldHardpointPos = hardpoint;

            const f32 steerRad = wc.isSteerable ? effectiveSteerRad : 0.0f;
            wr.steerAngleDeg = Degrees(steerRad);

            // Raycast downward along chassis -up to detect ground/terrain/obstacle contact
            const Ray wheelRay{hardpoint, -up};
            const f32 rayMax = restLen + wheelRadius;
            PhysicsRaycastHit hit{};
            const bool didHit = physicsWorld.RaycastPrepared(wheelRay, rayMax, rayMask, e.id, hit);

            if (didHit && hit.distance <= rayMax) {
                wr.grounded = true;
                ++groundedCount;
                wr.contactPoint = hit.position;
                wr.contactNormal = hit.normal;

                const f32 suspLen = Clamp(hit.distance - wheelRadius, 0.0f, restLen);
                const f32 compression = restLen - suspLen; // meters compressed
                const f32 compressionVel = Clamp((compression - wr.prevCompression) / std::max(dt, 1e-4f), -12.0f, 12.0f);

                wr.prevCompression = compression;
                wr.suspensionLength = suspLen;
                wr.compressionRatio = Clamp(compression / restLen, 0.0f, 1.0f);

                const f32 rawSpringForce = kSpring * compression + cDamper * compressionVel;
                const f32 springForce = Clamp(rawSpringForce, 0.0f, maxWheelSpringForce);
                wr.suspensionForceN = springForce;

                // Apply suspension force along surface/chassis up
                const f32 normalAlign = Clamp(Vec3::Dot(hit.normal, up), 0.25f, 1.0f);
                const Vec3 suspForceVec = up * (springForce * normalAlign);
                netForce += suspForceVec;

                const Vec3 leverArm = hardpoint - worldCoM;
                // Scale pitch/roll torque slightly (0.55) for smooth mobile vehicle handling
                Vec3 suspTorque = Vec3::Cross(leverArm, suspForceVec);
                netTorque += suspTorque * 0.55f;

                // Wheel local horizontal frame (steered around chassis up)
                const f32 cs = std::cos(steerRad);
                const f32 sn = std::sin(steerRad);
                const Vec3 wheelFwd = (forward * cs + right * sn).Normalized();
                const Vec3 wheelRight = (right * cs - forward * sn).Normalized();

                // Velocity of contact patch in world space
                const Vec3 velAtWheel = e.physics.velocity + Vec3::Cross(e.physics.angularVelocity, leverArm);
                const f32 vWheelFwd = Vec3::Dot(velAtWheel, wheelFwd);
                const f32 vWheelLat = Vec3::Dot(velAtWheel, wheelRight);

                // Tire grip cap derived from normal load (Coulomb cone)
                const f32 gripCoeff = Clamp(wc.friction, 0.1f, 3.0f);
                const bool isRearWheel = (wi >= 2);
                const f32 latGripScale = (handbrake && isRearWheel) ? 0.28f : 1.0f;
                const f32 maxNormalLoad = std::max(springForce, e.vehicle.mass * 2.45f);

                // Lateral tire friction force (prevents sideways sliding, allows drifting on handbrake)
                const f32 desiredLatForce = -(vWheelLat * (e.vehicle.mass * 0.25f)) * 9.5f * latGripScale;
                const f32 maxLatForce = maxNormalLoad * gripCoeff * latGripScale;
                const f32 latForceMag = Clamp(desiredLatForce, -maxLatForce, maxLatForce);
                const Vec3 latForceVec = wheelRight * latForceMag;
                netForce += latForceVec;

                // Yaw steering torque from horizontal lever arm (projected onto XZ plane for roll-free turning)
                const Vec3 yawArm{leverArm.x, 0.0f, leverArm.z};
                const Vec3 yawTorque = Vec3::Cross(yawArm, latForceVec);
                netTorque.y += yawTorque.y;

                // Longitudinal drive / braking / handbrake / rolling resistance
                f32 longForceMag = 0.0f;
                if (wc.isDriven) {
                    longForceMag += totalEngineForce / static_cast<f32>(drivenCount);
                }

                // Braking + handbrake clamping to avoid overshoot reversal on zero crossing
                const f32 wheelBrake = (footBrakeFactor * e.vehicle.brakeForce * 0.25f) +
                                       ((handbrake && isRearWheel) ? e.vehicle.handbrakeForce * 0.5f : 0.0f);
                const f32 rollResist = (e.vehicle.mass * 0.25f) * 9.81f * e.vehicle.rollingResistance;
                const f32 totalStopCap = wheelBrake + rollResist;
                if (std::fabs(vWheelFwd) > 0.04f) {
                    const f32 maxDeltaVForce = (std::fabs(vWheelFwd) * e.vehicle.mass * 0.25f) / std::max(dt, 1e-4f);
                    const f32 clampedStop = std::min(totalStopCap, maxDeltaVForce);
                    longForceMag += (vWheelFwd > 0.0f ? -clampedStop : clampedStop);
                } else if (std::fabs(longForceMag) < totalStopCap) {
                    // Static hold on slope when braked/parked
                    longForceMag = 0.0f;
                    e.physics.velocity.x *= 0.85f;
                    e.physics.velocity.z *= 0.85f;
                }

                const f32 maxLongTire = maxNormalLoad * gripCoeff * 1.15f;
                longForceMag = Clamp(longForceMag, -maxLongTire, maxLongTire);
                const Vec3 longForceVec = wheelFwd * longForceMag;
                netForce += longForceVec;
                netTorque.y += Vec3::Cross(yawArm, longForceVec).y * 0.35f;

                // Update visual wheel spin from ground rolling speed
                if (handbrake && isRearWheel) {
                    wr.angularVelocityRad = 0.0f;
                } else {
                    wr.angularVelocityRad = vWheelFwd / wheelRadius;
                    wr.spinAngleDeg -= Degrees(wr.angularVelocityRad * dt);
                    while (wr.spinAngleDeg > 360.0f) wr.spinAngleDeg -= 360.0f;
                    while (wr.spinAngleDeg < -360.0f) wr.spinAngleDeg += 360.0f;
                }
            } else {
                // Airborne wheel gently returns to full extension
                wr.grounded = false;
                wr.prevCompression = 0.0f;
                wr.suspensionLength += (restLen - wr.suspensionLength) * Clamp(8.0f * dt, 0.0f, 1.0f);
                wr.compressionRatio = 0.0f;
                wr.suspensionForceN = 0.0f;
                wr.angularVelocityRad *= 0.96f;
                wr.spinAngleDeg -= Degrees(wr.angularVelocityRad * dt);
            }

            wr.worldHubPos = hardpoint - up * wr.suspensionLength;
        }

        e.vehicle.groundedWheels = groundedCount;

        // Aerodynamic drag opposing velocity squared
        const f32 vLen = e.physics.velocity.Length();
        if (vLen > 0.1f) {
            const f32 dragMag = 0.5f * 1.225f * Clamp(e.vehicle.aeroDragCoeff, 0.05f, 2.5f) * 2.2f * vLen * vLen;
            netForce += e.physics.velocity * (-dragMag / vLen);
        }

        // Anti-roll & self-righting pitch/roll damping so fast corners stay planted without flipping wildly
        const f32 uprightDot = Clamp(up.y, -1.0f, 1.0f);
        if (groundedCount > 0 || uprightDot > 0.25f) {
            const Vec3 stabilizeAxis = Vec3::Cross(up, Vec3{0.0f, 1.0f, 0.0f});
            netTorque.x += stabilizeAxis.x * e.vehicle.mass * 1.8f - e.physics.angularVelocity.x * e.vehicle.mass * 1.4f;
            netTorque.z += stabilizeAxis.z * e.vehicle.mass * 1.8f - e.physics.angularVelocity.z * e.vehicle.mass * 1.4f;
        }
        // Subtle yaw damping when steering is centered
        if (std::fabs(rawSteer) < 0.05f && groundedCount > 0) {
            netTorque.y -= e.physics.angularVelocity.y * e.vehicle.mass * 1.6f;
        }

        // NaN / extreme impulse protection
        if (std::isfinite(netForce.x) && std::isfinite(netForce.y) && std::isfinite(netForce.z)) {
            e.physics.accumulatedForce += netForce;
        }
        if (std::isfinite(netTorque.x) && std::isfinite(netTorque.y) && std::isfinite(netTorque.z)) {
            e.physics.accumulatedTorque += netTorque;
        }
    }

    if (primaryStatsEntity) {
        stats.activeVehicleEntityId = primaryStatsEntity->id;
        stats.speedKmh = primaryStatsEntity->vehicle.speedKmh;
        stats.currentGear = primaryStatsEntity->vehicle.currentGear;
        stats.engineRpm = primaryStatsEntity->vehicle.engineRpm;
        stats.steerAngleDeg = primaryStatsEntity->vehicle.currentSteerDeg;
        stats.groundedWheels = primaryStatsEntity->vehicle.groundedWheels;
    }

    const auto tEnd = std::chrono::steady_clock::now();
    stats.vehicleStepMs = std::chrono::duration<f32, std::milli>(tEnd - tStart).count();
    m_stats = stats;
}

void VehiclePhysicsSystem::SyncVisualWheels(Scene& scene) {
    for (const Entity& v : scene.GetEntities()) {
        if (!v.vehicle.enabled) continue;
        for (i32 i = 0; i < 4; ++i) {
            const u32 wheelEntId = v.vehicle.wheels[i].visualEntityId;
            if (wheelEntId == 0) continue;
            Entity* wEnt = scene.FindEntity(wheelEntId);
            if (!wEnt) continue;

            const WheelConfig& wc = v.vehicle.wheels[i];
            const WheelRuntime& wr = v.vehicle.wheelRuntime[i];
            const f32 restOrCurrentLen = (wr.suspensionLength > 0.001f) ? wr.suspensionLength : wc.suspensionRestLength;

            // Convert child local position cleanly accounting for chassis scale
            const f32 sx = std::max(0.05f, std::fabs(v.transform.scale.x));
            const f32 sy = std::max(0.05f, std::fabs(v.transform.scale.y));
            const f32 sz = std::max(0.05f, std::fabs(v.transform.scale.z));

            wEnt->transform.position = {
                wc.localPosition.x / sx,
                (wc.localPosition.y - restOrCurrentLen) / sy,
                wc.localPosition.z / sz
            };
            // Transform order ry * rx * rz: rz=90 tilts Y-cylinder to X axle, rx=spin, ry=steer
            wEnt->transform.rotationDeg = {
                wr.spinAngleDeg,
                wr.steerAngleDeg,
                90.0f
            };
            // Cylinder mesh base dimensions: radius=0.6, height=1.5.
            // Scale executes before RotateZ(90): Y scales wheel width along X axle, X & Z scale wheel radius.
            const f32 diamScale = (wc.radius / 0.6f);
            const f32 widthScale = (wc.width / 1.5f);
            wEnt->transform.scale = {
                diamScale / sx,
                widthScale / sy,
                diamScale / sz
            };
            scene.MarkTransformDirty(wheelEntId);
        }
    }
    scene.UpdateWorldTransforms();
}

bool VehiclePhysicsSystem::ResetVehicle(Scene& scene, const TerrainSystem* terrain, u32 vehicleEntityId) {
    Entity* e = scene.FindEntity(vehicleEntityId);
    if (!e || !e->vehicle.enabled) return false;

    e->physics.ResetDynamics();
    e->vehicle.ResetRuntime();

    // Keep current Y heading, level pitch & roll, and ensure safe height above terrain/floor
    e->transform.rotationDeg.x = 0.0f;
    e->transform.rotationDeg.z = 0.0f;
    const f32 floorY = (terrain && terrain->IsEnabled())
        ? terrain->SampleHeight(e->transform.position.x, e->transform.position.z)
        : 0.0f;
    const f32 safeMinY = floorY + e->vehicle.suspensionTravel + e->vehicle.wheelRadius + 0.35f;
    if (e->transform.position.y < safeMinY) {
        e->transform.position.y = safeMinY;
    }

    scene.MarkTransformDirty(vehicleEntityId);
    SyncVisualWheels(scene);
    return true;
}

bool VehiclePhysicsSystem::AttachFourWheelMeshes(Scene& scene, u32 vehicleEntityId) {
    Entity* vehicle = scene.FindEntity(vehicleEntityId);
    if (!vehicle) return false;

    static const char* kWheelNames[4] = {"Wheel_FL", "Wheel_FR", "Wheel_RL", "Wheel_RR"};
    for (i32 i = 0; i < 4; ++i) {
        const u32 existingId = vehicle->vehicle.wheels[i].visualEntityId;
        if (existingId != 0 && scene.FindEntity(existingId) != nullptr) {
            continue;
        }
        u32 matchedChildId = 0;
        for (const Entity& cand : scene.GetEntities()) {
            if (cand.parentId == vehicleEntityId && cand.name == kWheelNames[i]) {
                matchedChildId = cand.id;
                break;
            }
        }
        if (matchedChildId != 0) {
            vehicle->vehicle.wheels[i].visualEntityId = matchedChildId;
            continue;
        }
        const u32 wId = scene.CreateEntity(kWheelNames[i], EntityType::Cylinder, vehicleEntityId);
        if (Entity* wEnt = scene.FindEntity(wId)) {
            wEnt->materialId = 1; // Dark Slate tire look
            wEnt->castShadows = true;
            wEnt->receiveShadows = true;
            wEnt->physics.enabled = false;
            wEnt->physics.collisionEnabled = false;
        }
        // Reacquire parent pointer safely after vector push_back
        vehicle = scene.FindEntity(vehicleEntityId);
        if (!vehicle) return false;
        vehicle->vehicle.wheels[i].visualEntityId = wId;
    }

    VehiclePhysicsSystem tmp;
    tmp.SyncVisualWheels(scene);
    return true;
}

void VehiclePhysicsSystem::BuildDebugLines(const Scene& scene, std::vector<PhysicsDebugLine>& outLines) const {
    const Vec4 comColor{0.25f, 0.96f, 1.0f, 1.0f};      // Cyan CoM
    const Vec4 strutColor{0.96f, 0.72f, 0.18f, 0.95f};  // Amber spring strut
    const Vec4 steerColor{0.18f, 0.96f, 0.42f, 1.0f};   // Green steering vector
    const Vec4 hitColor{1.0f, 0.25f, 0.55f, 1.0f};      // Crimson-magenta ground contact
    const Vec4 airWheelColor{0.62f, 0.68f, 0.76f, 0.65f};
    const Vec4 groundedWheelColor{0.22f, 0.92f, 0.68f, 0.95f};
    const Vec4 velColor{1.0f, 0.88f, 0.20f, 1.0f};      // Speed arrow

    for (const Entity& e : scene.GetEntities()) {
        if (!e.vehicle.enabled || !scene.IsEffectivelyVisible(e.id)) continue;

        const Mat4 world = scene.GetWorldMatrix(e.id);
        Vec3 c0{world.At(0, 0), world.At(0, 1), world.At(0, 2)};
        Vec3 c1{world.At(1, 0), world.At(1, 1), world.At(1, 2)};
        Vec3 c2{world.At(2, 0), world.At(2, 1), world.At(2, 2)};
        const Vec3 right = (c0.LengthSq() > 1e-5f) ? c0.Normalized() : Vec3{1.0f, 0.0f, 0.0f};
        const Vec3 up = (c1.LengthSq() > 1e-5f) ? c1.Normalized() : Vec3{0.0f, 1.0f, 0.0f};
        const Vec3 forward = (c2.LengthSq() > 1e-5f) ? (-c2).Normalized() : Vec3{0.0f, 0.0f, -1.0f};

        const Vec3 pos = world.GetTranslation();
        const Vec3 com = pos + right * e.vehicle.centerOfMassOffset.x +
                         up * e.vehicle.centerOfMassOffset.y +
                         forward * e.vehicle.centerOfMassOffset.z;

        // Center of mass cross
        outLines.push_back({com - right * 0.25f, com + right * 0.25f, comColor});
        outLines.push_back({com - up * 0.25f, com + up * 0.25f, comColor});
        outLines.push_back({com - forward * 0.25f, com + forward * 0.25f, comColor});

        // Vehicle velocity arrow
        if (e.physics.velocity.LengthSq() > 0.05f) {
            outLines.push_back({com, com + e.physics.velocity * 0.35f, velColor});
        }

        // Wheels, struts, steer vectors & contact normals
        for (i32 i = 0; i < 4; ++i) {
            const WheelConfig& wc = e.vehicle.wheels[i];
            const WheelRuntime& wr = e.vehicle.wheelRuntime[i];

            const Vec3 hardpoint = pos + right * wc.localPosition.x +
                                   up * wc.localPosition.y +
                                   forward * wc.localPosition.z;
            const f32 suspLen = (wr.suspensionLength > 0.001f) ? wr.suspensionLength : wc.suspensionRestLength;
            const Vec3 hub = hardpoint - up * suspLen;

            const f32 steerRad = Radians(wr.steerAngleDeg);
            const f32 cs = std::cos(steerRad);
            const f32 sn = std::sin(steerRad);
            const Vec3 wFwd = (forward * cs + right * sn).Normalized();
            const Vec3 wRight = (right * cs - forward * sn).Normalized();

            // Strut line from chassis hardpoint to wheel hub
            const Vec4 compressedCol{
                Clamp(strutColor.x + wr.compressionRatio * 0.2f, 0.0f, 1.0f),
                Clamp(strutColor.y * (1.0f - wr.compressionRatio * 0.65f), 0.1f, 1.0f),
                strutColor.z,
                1.0f
            };
            outLines.push_back({hardpoint, hub, compressedCol});

            // Wheel circumference
            const Vec4 wCol = wr.grounded ? groundedWheelColor : airWheelColor;
            AppendWheelRingLines(hub, wRight, wFwd, up, wc.radius, wCol, outLines);

            // Steering direction arrow on steerable wheels
            if (wc.isSteerable) {
                outLines.push_back({hub, hub + wFwd * (wc.radius + 0.55f), steerColor});
            }

            // Contact point marker & surface normal
            if (wr.grounded) {
                outLines.push_back({wr.contactPoint, wr.contactPoint + wr.contactNormal * 0.45f, hitColor});
                outLines.push_back({wr.contactPoint - wRight * 0.1f, wr.contactPoint + wRight * 0.1f, hitColor});
            }
        }
    }
}

bool VehiclePhysicsSystem::RunVehicleSelfTests(std::string& outReport) {
    std::ostringstream ss;
    i32 passed = 0;
    i32 total = 0;

    auto check = [&](const char* name, bool ok) {
        ++total;
        if (ok) ++passed;
        ss << (ok ? "[PASS] " : "[FAIL] ") << name << "\n";
    };

    auto makeTestVehicleScene = [](Scene& scene, TerrainSystem* /*terrain*/) -> u32 {
        scene.Clear();
        const u32 floorId = scene.CreateEntity("TestRoad", EntityType::Plane, 0);
        if (Entity* fl = scene.FindEntity(floorId)) {
            fl->transform.scale = {5.0f, 1.0f, 5.0f};
            fl->physics.enabled = true;
            fl->physics.isStatic = true;
            fl->physics.gravityEnabled = false;
            fl->physics.collisionEnabled = true;
            fl->physics.shape = CollisionShape::AABB;
            fl->physics.collisionLayer = CollisionLayers::StaticWorld;
        }
        const u32 carId = scene.CreateEntity("TestSedan", EntityType::Cube, 0);
        if (Entity* car = scene.FindEntity(carId)) {
            car->transform.position = {0.0f, 0.95f, 0.0f};
            car->transform.scale = {1.2f, 0.42f, 2.35f};
            car->physics.enabled = true;
            car->physics.mass = 1250.0f;
            car->physics.gravityEnabled = true;
            car->physics.collisionEnabled = true;
            car->physics.shape = CollisionShape::Box;
            car->physics.collisionLayer = CollisionLayers::DynamicBody;
            car->vehicle.enabled = true;
            car->vehicle.mass = 1250.0f;
            car->vehicle.engineForce = 5500.0f;
            car->vehicle.brakeForce = 8500.0f;
            car->vehicle.maxSpeedKmh = 120.0f;
            car->vehicle.gearCount = 5;
            car->vehicle.InitializeDefaultFourWheels();
        }
        AttachFourWheelMeshes(scene, carId);
        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();
        return carId;
    };

    // 1. Vehicle Creation & 4-Wheel Configuration Test
    {
        Scene scene;
        const u32 carId = makeTestVehicleScene(scene, nullptr);
        const Entity* car = scene.FindEntity(carId);
        bool wheelVisualsOk = (car != nullptr && car->vehicle.enabled);
        for (i32 i = 0; i < 4 && wheelVisualsOk; ++i) {
            if (car->vehicle.wheels[i].visualEntityId == 0 ||
                scene.FindEntity(car->vehicle.wheels[i].visualEntityId) == nullptr) {
                wheelVisualsOk = false;
            }
        }
        check("Vehicle Creation & 4-Wheel Mesh Attachment", wheelVisualsOk);
    }

    // 2. Suspension Settling & Ground Contact Detection Test
    {
        Scene scene;
        const u32 carId = makeTestVehicleScene(scene, nullptr);
        PhysicsWorld world;
        VehiclePhysicsSystem vSys;
        VehicleController ctrl;
        ctrl.SetTargetVehicleId(carId);
        world.SetVehiclePhysicsSystem(&vSys, &ctrl);

        for (i32 i = 0; i < 90; ++i) {
            ctrl.Update(PhysicsWorld::kFixedTimestep);
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        const Entity* car = scene.FindEntity(carId);
        const bool settled = car &&
            car->vehicle.groundedWheels == 4u &&
            car->transform.position.y > 0.35f &&
            car->transform.position.y < 1.35f &&
            std::isfinite(car->transform.position.y);
        check("4-Wheel Suspension Settling & Ground Contact", settled);
    }

    // 3. Acceleration, Gear Shifting & Braking Test
    {
        Scene scene;
        const u32 carId = makeTestVehicleScene(scene, nullptr);
        PhysicsWorld world;
        VehiclePhysicsSystem vSys;
        VehicleController ctrl;
        ctrl.SetTargetVehicleId(carId);
        world.SetVehiclePhysicsSystem(&vSys, &ctrl);

        // Settle
        for (i32 i = 0; i < 40; ++i) {
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        // Accelerate
        ctrl.SetTouchInput(1.0f, 0.0f, 0.0f, false);
        for (i32 i = 0; i < 240; ++i) {
            ctrl.Update(PhysicsWorld::kFixedTimestep);
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        const Entity* car = scene.FindEntity(carId);
        const f32 topAccelSpeedKmh = car ? car->vehicle.speedKmh : 0.0f;
        const i32 upshiftedGear = car ? car->vehicle.currentGear : 0;
        const bool movedForward = car && car->transform.position.z < -2.0f && topAccelSpeedKmh > 18.0f && upshiftedGear >= 2;

        // Apply Braking
        ctrl.SetTouchInput(0.0f, 1.0f, 0.0f, true);
        for (i32 i = 0; i < 120; ++i) {
            ctrl.Update(PhysicsWorld::kFixedTimestep);
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        const f32 brakedSpeedKmh = car ? car->vehicle.speedKmh : 999.0f;
        check("Acceleration & Automatic Gear Upshifting", movedForward);
        check("Braking & Handbrake Deceleration", brakedSpeedKmh < topAccelSpeedKmh * 0.45f);
    }

    // 4. Reverse Gear & Steering Turning Test
    {
        Scene scene;
        const u32 carId = makeTestVehicleScene(scene, nullptr);
        PhysicsWorld world;
        VehiclePhysicsSystem vSys;
        VehicleController ctrl;
        ctrl.SetTargetVehicleId(carId);
        world.SetVehiclePhysicsSystem(&vSys, &ctrl);

        for (i32 i = 0; i < 40; ++i) {
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        // Drive backward from standstill (brake/reverse pedal held)
        ctrl.SetTouchInput(0.0f, 1.0f, 0.0f, false);
        for (i32 i = 0; i < 90; ++i) {
            ctrl.Update(PhysicsWorld::kFixedTimestep);
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        const Entity* car = scene.FindEntity(carId);
        const bool reversed = car && car->vehicle.currentGear == -1 && car->transform.position.z > 0.8f;

        // Reset, accelerate & steer right
        vSys.ResetVehicle(scene, nullptr, carId);
        ctrl.ClearInput();
        ctrl.SetTouchInput(0.9f, 0.0f, 1.0f, false);
        for (i32 i = 0; i < 150; ++i) {
            ctrl.Update(PhysicsWorld::kFixedTimestep);
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        const bool steered = car && std::fabs(car->transform.rotationDeg.y) > 5.0f && car->transform.position.x > 0.5f;
        check("Reverse Gear Engagement & Backward Motion", reversed);
        check("Steering Direction & Yaw Turning Response", steered);
    }

    // 5. Extreme / Unstable Suspension Settings Guard + Vehicle Reset Test
    {
        Scene scene;
        const u32 carId = makeTestVehicleScene(scene, nullptr);
        Entity* car = scene.FindEntity(carId);
        // Intentionally extreme stiff spring + near-zero damping + upside-down tilt
        car->vehicle.suspensionStrength = 140000.0f;
        car->vehicle.suspensionDamping = 60.0f;
        car->vehicle.ApplySharedWheelParameters();
        car->transform.position = {0.0f, 0.60f, 0.0f};
        car->transform.rotationDeg = {12.0f, 45.0f, 18.0f};
        scene.MarkAllTransformsDirty();
        scene.UpdateWorldTransforms();

        PhysicsWorld world;
        VehiclePhysicsSystem vSys;
        VehicleController ctrl;
        ctrl.SetTargetVehicleId(carId);
        world.SetVehiclePhysicsSystem(&vSys, &ctrl);

        for (i32 i = 0; i < 90; ++i) {
            world.Step(scene, nullptr, PhysicsWorld::kFixedTimestep, true);
        }
        const bool stableNoNaN = std::isfinite(car->transform.position.x) &&
                                 std::isfinite(car->transform.position.y) &&
                                 std::isfinite(car->transform.position.z) &&
                                 car->transform.position.y < 5.0f &&
                                 car->transform.position.y > -1.0f;

        const bool resetOk = vSys.ResetVehicle(scene, nullptr, carId) &&
                             std::fabs(car->transform.rotationDeg.x) < 0.01f &&
                             std::fabs(car->transform.rotationDeg.z) < 0.01f &&
                             car->physics.velocity.LengthSq() < 1e-6f;
        check("Unstable High-Stiffness Suspension Clamping & Reset Recovery", stableNoNaN && resetOk);
    }

    ss << "-------------------------------------------\n";
    ss << "Native C++ Vehicle Self-Tests: " << passed << " / " << total << " PASSED\n";
    outReport = ss.str();
    return passed == total;
}

} // namespace asta
