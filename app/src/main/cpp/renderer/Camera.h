#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"

namespace asta {

// 3D Orbit Camera supporting Perspective and Orthographic projection, Pan, Focus, and Raycasting.
class Camera {
public:
    Camera();

    void SetAspectRatio(f32 aspect);
    void SetFovDegrees(f32 fovDeg);
    void SetProjectionMode(ProjectionMode mode);
    void SetViewPreset(CameraViewPreset preset);
    ProjectionMode GetProjectionMode() const { return m_projectionMode; }

    void SetTarget(const Vec3& target);
    void FocusOn(const Vec3& target, f32 distance = 4.6f);
    void Reset();

    // Navigation controls
    void Orbit(f32 deltaYawDeg, f32 deltaPitchDeg);
    void Pan(f32 deltaX, f32 deltaY);
    void Zoom(f32 scaleFactor);

    // Additive direct look-at override (used by VehicleCamera follow/hood modes)
    void SetDirectLookAt(const Vec3& eye, const Vec3& target);
    void ClearDirectLookAt();
    bool HasDirectLookAt() const { return m_useDirectLookAt; }

    Vec3 GetPosition() const;
    Vec3 GetForward() const;
    Vec3 GetRight() const;
    Vec3 GetUp() const;
    Vec3 GetTarget() const { return m_target; }
    f32 GetYawDegrees() const { return m_yawDeg; }
    f32 GetPitchDegrees() const { return m_pitchDeg; }
    f32 GetDistance() const { return m_distance; }
    f32 GetFovDegrees() const { return m_fovDeg; }

    const Mat4& GetViewMatrix() const { return m_viewMatrix; }
    const Mat4& GetProjectionMatrix() const { return m_projectionMatrix; }
    Mat4 GetViewProjectionMatrix() const { return m_projectionMatrix * m_viewMatrix; }

    // Unprojects normalized device coordinates [-1, 1] into a world-space picking ray.
    Ray ScreenPointToRay(f32 ndcX, f32 ndcY) const;

private:
    void RecalculateView();
    void RecalculateProjection();

    static constexpr f32 kDefaultYawDeg   = 8.0f;
    static constexpr f32 kDefaultPitchDeg = 8.5f;
    static constexpr f32 kDefaultDistance = 8.5f;
    static constexpr f32 kDefaultFovDeg   = 54.0f;
    static constexpr f32 kMinPitchDeg     = -89.0f;
    static constexpr f32 kMaxPitchDeg     = 89.0f;
    static constexpr f32 kMinDistance     = 1.8f;
    static constexpr f32 kMaxDistance     = 64.0f;

    ProjectionMode m_projectionMode = ProjectionMode::Perspective;
    Vec3 m_target{0.0f, 0.85f, 0.0f};
    f32 m_yawDeg = kDefaultYawDeg;
    f32 m_pitchDeg = kDefaultPitchDeg;
    f32 m_distance = kDefaultDistance;
    f32 m_fovDeg = kDefaultFovDeg;
    f32 m_aspect = 16.0f / 9.0f;
    f32 m_nearPlane = 0.1f;
    f32 m_farPlane = 1600.0f;

    bool m_useDirectLookAt = false;
    Vec3 m_directEye{0.0f, 2.5f, 6.0f};

    Mat4 m_viewMatrix = Mat4::Identity();
    Mat4 m_projectionMatrix = Mat4::Identity();
};

} // namespace asta
