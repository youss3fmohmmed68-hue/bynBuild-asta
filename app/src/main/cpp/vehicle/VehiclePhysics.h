#pragma once

#include "physics/PhysicsTypes.h"
#include "scene/Scene.h"
#include "vehicle/VehicleController.h"
#include "vehicle/VehicleTypes.h"
#include "world/TerrainSystem.h"
#include <string>
#include <vector>

namespace asta {

class PhysicsWorld;

// ASTA ENGINE 0.5 Vehicle Physics System
// Works directly on top of PhysicsWorld's rigid bodies, raycasts, spatial grid, and terrain.
class VehiclePhysicsSystem {
public:
    VehiclePhysicsSystem() = default;

    void Reset();

    // Advances vehicle suspension, steering, drivetrain, traction, drag & visual wheels inside PhysicsWorld substep.
    void StepSubstep(
        Scene& scene,
        PhysicsWorld& physicsWorld,
        const TerrainSystem* terrain,
        const VehicleController& controller,
        f32 dt
    );

    // Refreshes vehicle telemetry counts even when editor is paused.
    void RefreshStats(const Scene& scene, u32 preferredActiveVehicleId);

    // Updates child wheel entity transforms from WheelRuntime state.
    void SyncVisualWheels(Scene& scene);

    // Resets a vehicle upright at safe height with zero velocity/RPM.
    bool ResetVehicle(Scene& scene, const TerrainSystem* terrain, u32 vehicleEntityId);

    // Ensures 4 child Cylinder wheel meshes exist under a vehicle chassis entity.
    static bool AttachFourWheelMeshes(Scene& scene, u32 vehicleEntityId);

    // Appends optional debug visualization lines (wheel rings, contact points, struts, CoM, steer, velocity).
    void BuildDebugLines(const Scene& scene, std::vector<PhysicsDebugLine>& outLines) const;

    const VehicleStats& GetStats() const { return m_stats; }

    // Deterministic C++ validation tests for vehicle creation, wheels, drivetrain, steering, reverse, suspension, reset & stability.
    static bool RunVehicleSelfTests(std::string& outReport);

private:
    static f32 ComputeGearRatio(i32 gear, i32 gearCount);
    static void UpdateTransmission(VehicleComponent& v, f32 forwardSpeedMs, f32 throttle, f32 brakeOrReverse, bool forceReverse);

    VehicleStats m_stats{};
};

} // namespace asta
