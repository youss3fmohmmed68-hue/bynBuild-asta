#include "vehicle/VehicleCamera.h"
#include <cmath>

namespace asta {

void VehicleCamera::SetMode(VehicleCameraMode mode) {
    if (m_mode != mode) {
        m_mode = mode;
        m_hasPose = false;
    }
}

void VehicleCamera::AddOrbitOffset(f32 deltaYawDeg, f32 deltaPitchDeg) {
    m_orbitYawOffsetDeg += deltaYawDeg;
    while (m_orbitYawOffsetDeg > 180.0f) m_orbitYawOffsetDeg -= 360.0f;
    while (m_orbitYawOffsetDeg < -180.0f) m_orbitYawOffsetDeg += 360.0f;
    m_orbitPitchOffsetDeg = Clamp(m_orbitPitchOffsetDeg + deltaPitchDeg, -20.0f, 45.0f);
}

void VehicleCamera::ResetOffset() {
    m_orbitYawOffsetDeg = 0.0f;
    m_orbitPitchOffsetDeg = 8.0f;
    m_hasPose = false;
}

void VehicleCamera::SnapToVehicle(const Scene& scene, u32 vehicleEntityId) {
    m_hasPose = false;
    if (m_mode == VehicleCameraMode::EditorOrbit) return;
    const Entity* vehicle = scene.FindEntity(vehicleEntityId);
    if (!vehicle) return;

    const Mat4 world = scene.GetWorldMatrix(vehicleEntityId);
    const Vec3 pos = world.GetTranslation();
    Vec3 forward{-world.At(2, 0), -world.At(2, 1), -world.At(2, 2)};
    forward.y = 0.0f;
    if (forward.LengthSq() < 1e-5f) forward = {0.0f, 0.0f, -1.0f};
    forward = forward.Normalized();

    if (m_mode == VehicleCameraMode::FirstPersonHood) {
        m_currentEye = pos + Vec3{0.0f, 0.92f, 0.0f} - forward * 0.15f;
        m_currentTarget = m_currentEye + forward * 12.0f + Vec3{0.0f, -0.35f, 0.0f};
    } else {
        m_currentEye = pos - forward * m_distance + Vec3{0.0f, m_height, 0.0f};
        m_currentTarget = pos + forward * 2.2f + Vec3{0.0f, 0.65f, 0.0f};
    }
    m_hasPose = true;
}

void VehicleCamera::Update(f32 dt, const Scene& scene, u32 vehicleEntityId, Camera& editorCamera) {
    if (m_mode == VehicleCameraMode::EditorOrbit || vehicleEntityId == 0) {
        editorCamera.ClearDirectLookAt();
        return;
    }

    const Entity* vehicle = scene.FindEntity(vehicleEntityId);
    if (!vehicle) {
        editorCamera.ClearDirectLookAt();
        return;
    }

    const Mat4 world = scene.GetWorldMatrix(vehicleEntityId);
    const Vec3 pos = world.GetTranslation();

    // Forward (-Z in vehicle local space), flattened horizontally for motion-sickness-free chase stability
    Vec3 forward{-world.At(2, 0), -world.At(2, 1), -world.At(2, 2)};
    const Vec3 fullForward = forward.LengthSq() > 1e-5f ? forward.Normalized() : Vec3{0.0f, 0.0f, -1.0f};
    Vec3 flatForward{forward.x, 0.0f, forward.z};
    if (flatForward.LengthSq() < 1e-5f) flatForward = {0.0f, 0.0f, -1.0f};
    flatForward = flatForward.Normalized();

    const Vec3 right = Vec3::Cross(flatForward, Vec3{0.0f, 1.0f, 0.0f}).Normalized();

    Vec3 desiredEye{};
    Vec3 desiredTarget{};

    if (m_mode == VehicleCameraMode::FirstPersonHood) {
        // First-person cockpit / hood mount
        const Vec3 up = Vec3::Cross(right, fullForward).Normalized();
        const f32 yawRad = Radians(m_orbitYawOffsetDeg);
        const Vec3 lookDir = (fullForward * std::cos(yawRad) + right * std::sin(yawRad)).Normalized();
        desiredEye = pos + up * 0.88f + fullForward * 0.25f;
        desiredTarget = desiredEye + lookDir * 14.0f + Vec3{0.0f, -0.35f, 0.0f};
        m_currentEye = desiredEye;
        m_currentTarget = desiredTarget;
        m_hasPose = true;
    } else {
        // Smooth Third-Person Chase Camera with user orbit offset
        const f32 yawRad = Radians(m_orbitYawOffsetDeg);
        const f32 pitchRad = Radians(m_orbitPitchOffsetDeg);
        const Vec3 orbitHorizontal = (flatForward * std::cos(yawRad) + right * std::sin(yawRad)).Normalized();
        const f32 horizDist = m_distance * std::cos(pitchRad);
        const f32 extraHeight = m_distance * std::sin(pitchRad) * 0.45f;

        desiredTarget = pos + flatForward * 2.1f + Vec3{0.0f, 0.65f, 0.0f};
        desiredEye = pos - orbitHorizontal * horizDist + Vec3{0.0f, m_height + extraHeight, 0.0f};

        if (!m_hasPose) {
            m_currentEye = desiredEye;
            m_currentTarget = desiredTarget;
            m_hasPose = true;
        } else {
            const f32 safeDt = Clamp(dt, 0.0f, 0.1f);
            const f32 alpha = 1.0f - std::exp(-m_smoothness * safeDt);
            m_currentEye = m_currentEye + (desiredEye - m_currentEye) * alpha;
            m_currentTarget = m_currentTarget + (desiredTarget - m_currentTarget) * alpha;
        }
    }

    editorCamera.SetDirectLookAt(m_currentEye, m_currentTarget);
}

} // namespace asta
