#pragma once

#include "core/Types.h"
#include "math/Vec.h"
#include <array>

namespace asta {

enum class VehicleCameraMode : i32 {
    EditorOrbit       = 0,
    ThirdPersonFollow = 1,
    FirstPersonHood   = 2
};

struct WheelConfig {
    Vec3 localPosition{0.0f, -0.20f, 0.0f};
    f32 radius = 0.36f;
    f32 width = 0.24f;
    f32 suspensionRestLength = 0.42f;
    f32 suspensionStiffness = 28000.0f;
    f32 suspensionDamping = 4200.0f;
    f32 friction = 1.15f;
    bool isSteerable = false;
    bool isDriven = false;
    u32 visualEntityId = 0; // Optional child mesh entity representing this wheel
};

struct WheelRuntime {
    bool grounded = false;
    Vec3 worldHubPos{};
    Vec3 worldHardpointPos{};
    Vec3 contactPoint{};
    Vec3 contactNormal{0.0f, 1.0f, 0.0f};
    f32 suspensionLength = 0.42f;
    f32 prevCompression = 0.0f;
    f32 compressionRatio = 0.0f; // 0 = fully extended, 1 = fully compressed
    f32 suspensionForceN = 0.0f;
    f32 steerAngleDeg = 0.0f;
    f32 spinAngleDeg = 0.0f;
    f32 angularVelocityRad = 0.0f;
};

struct VehicleComponent {
    bool enabled = false;
    f32 mass = 1250.0f;
    Vec3 centerOfMassOffset{0.0f, -0.22f, 0.0f};

    // Drivetrain & Dynamics
    f32 engineForce = 4200.0f;      // Peak drive force at wheel contact (N)
    f32 brakeForce = 6800.0f;       // Footbrake force (N)
    f32 handbrakeForce = 9200.0f;   // Handbrake locking force (N)
    f32 maxSteerAngleDeg = 32.0f;
    f32 maxSpeedKmh = 120.0f;
    i32 gearCount = 5;              // Forward gears (3..6)
    f32 wheelRadius = 0.36f;
    f32 suspensionStrength = 28000.0f;
    f32 suspensionDamping = 4200.0f;
    f32 suspensionTravel = 0.42f;
    f32 tireFriction = 1.15f;
    f32 rollingResistance = 0.015f;
    f32 aeroDragCoeff = 0.36f;

    // 4-wheel layout: [0]=FrontLeft, [1]=FrontRight, [2]=RearLeft, [3]=RearRight
    std::array<WheelConfig, 4> wheels{};
    std::array<WheelRuntime, 4> wheelRuntime{};

    // Runtime drivetrain & telemetry state
    i32 currentGear = 1;       // -1 = Reverse, 0 = Neutral, 1..gearCount = Forward
    f32 engineRpm = 850.0f;
    f32 speedMs = 0.0f;
    f32 speedKmh = 0.0f;
    f32 currentSteerDeg = 0.0f;
    f32 activeThrottle = 0.0f;
    f32 activeBrake = 0.0f;
    bool activeHandbrake = false;
    u32 groundedWheels = 0;

    void InitializeDefaultFourWheels(f32 halfTrackX = 0.92f, f32 hubY = -0.14f, f32 halfWheelbaseZ = 1.32f) {
        // Forward direction in ASTA local space is +Z (or -Z; using -Z forward matches Camera/Light conventions!)
        // Wait: Check light/camera forward convention: ComputeLightDirection uses -Z forward.
        // Using -Z as vehicle Forward, +X as Right, +Y as Up keeps left/right intuitive:
        // FrontLeft (-X, -Z), FrontRight (+X, -Z), RearLeft (-X, +Z), RearRight (+X, +Z).
        wheels[0] = {{-halfTrackX, hubY, -halfWheelbaseZ}, wheelRadius, 0.24f, suspensionTravel, suspensionStrength, suspensionDamping, tireFriction, true,  false, wheels[0].visualEntityId};
        wheels[1] = {{ halfTrackX, hubY, -halfWheelbaseZ}, wheelRadius, 0.24f, suspensionTravel, suspensionStrength, suspensionDamping, tireFriction, true,  false, wheels[1].visualEntityId};
        wheels[2] = {{-halfTrackX, hubY,  halfWheelbaseZ}, wheelRadius, 0.26f, suspensionTravel, suspensionStrength, suspensionDamping, tireFriction, false, true,  wheels[2].visualEntityId};
        wheels[3] = {{ halfTrackX, hubY,  halfWheelbaseZ}, wheelRadius, 0.26f, suspensionTravel, suspensionStrength, suspensionDamping, tireFriction, false, true,  wheels[3].visualEntityId};
    }

    void ApplySharedWheelParameters() {
        for (WheelConfig& w : wheels) {
            w.radius = wheelRadius;
            w.suspensionRestLength = suspensionTravel;
            w.suspensionStiffness = suspensionStrength;
            w.suspensionDamping = suspensionDamping;
            w.friction = tireFriction;
        }
    }

    void ResetRuntime() {
        currentGear = 1;
        engineRpm = 850.0f;
        speedMs = 0.0f;
        speedKmh = 0.0f;
        currentSteerDeg = 0.0f;
        activeThrottle = 0.0f;
        activeBrake = 0.0f;
        activeHandbrake = false;
        groundedWheels = 0;
        for (WheelRuntime& wr : wheelRuntime) {
            wr = {};
            wr.suspensionLength = suspensionTravel;
        }
    }
};

struct VehicleInputCommand {
    f32 throttle = 0.0f;       // 0..1 forward accelerator
    f32 brakeOrReverse = 0.0f; // 0..1 brake (and reverse when stopped/slow)
    f32 steer = 0.0f;          // -1 (left) .. +1 (right)
    bool handbrake = false;
    bool forceReverse = false;
};

struct VehicleStats {
    u32 vehicleCount = 0;
    u32 activeVehicleEntityId = 0;
    f32 speedKmh = 0.0f;
    i32 currentGear = 1;
    f32 engineRpm = 850.0f;
    f32 steerAngleDeg = 0.0f;
    u32 groundedWheels = 0;
    f32 vehicleStepMs = 0.0f;
};

} // namespace asta
