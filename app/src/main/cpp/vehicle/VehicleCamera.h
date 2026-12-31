#pragma once

#include "math/Mat4.h"
#include "math/Vec.h"
#include "renderer/Camera.h"
#include "scene/Scene.h"
#include "vehicle/VehicleTypes.h"

namespace asta {

// Additive Vehicle Follow Camera supporting Third-Person Chase and First-Person Hood views.
// Preserves the existing Editor Camera completely when VehicleCameraMode::EditorOrbit is active.
class VehicleCamera {
public:
    void SetMode(VehicleCameraMode mode);
    VehicleCameraMode GetMode() const { return m_mode; }

    void SetFollowDistance(f32 distance) { m_distance = Clamp(distance, 2.2f, 20.0f); }
    f32 GetFollowDistance() const { return m_distance; }

    void SetFollowHeight(f32 height) { m_height = Clamp(height, 0.4f, 8.0f); }
    f32 GetFollowHeight() const { return m_height; }

    void SetSmoothness(f32 smoothness) { m_smoothness = Clamp(smoothness, 1.0f, 25.0f); }
    f32 GetSmoothness() const { return m_smoothness; }

    void AddOrbitOffset(f32 deltaYawDeg, f32 deltaPitchDeg);
    void ResetOffset();
    void SnapToVehicle(const Scene& scene, u32 vehicleEntityId);

    // Updates editorCamera with smooth vehicle follow pose when mode != EditorOrbit.
    void Update(f32 dt, const Scene& scene, u32 vehicleEntityId, Camera& editorCamera);

private:
    VehicleCameraMode m_mode = VehicleCameraMode::EditorOrbit;
    f32 m_distance = 6.2f;
    f32 m_height = 2.15f;
    f32 m_smoothness = 7.5f;
    f32 m_orbitYawOffsetDeg = 0.0f;
    f32 m_orbitPitchOffsetDeg = 8.0f;

    bool m_hasPose = false;
    Vec3 m_currentEye{0.0f, 2.5f, 6.2f};
    Vec3 m_currentTarget{0.0f, 0.8f, 0.0f};
};

} // namespace asta
