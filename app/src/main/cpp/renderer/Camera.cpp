#include "renderer/Camera.h"
#include <cmath>

namespace asta {

Camera::Camera() {
    RecalculateView();
    RecalculateProjection();
}

void Camera::SetAspectRatio(f32 aspect) {
    if (aspect > 0.001f) {
        m_aspect = aspect;
        RecalculateProjection();
    }
}

void Camera::SetFovDegrees(f32 fovDeg) {
    m_fovDeg = Clamp(fovDeg, 22.0f, 95.0f);
    RecalculateProjection();
}

void Camera::SetProjectionMode(ProjectionMode mode) {
    if (m_projectionMode != mode) {
        m_projectionMode = mode;
        RecalculateProjection();
    }
}

void Camera::SetViewPreset(CameraViewPreset preset) {
    m_useDirectLookAt = false;
    switch (preset) {
        case CameraViewPreset::Top:
            m_projectionMode = ProjectionMode::Orthographic;
            m_yawDeg = 0.0f;
            m_pitchDeg = 88.5f;
            break;
        case CameraViewPreset::Front:
            m_projectionMode = ProjectionMode::Orthographic;
            m_yawDeg = 0.0f;
            m_pitchDeg = 0.0f;
            break;
        case CameraViewPreset::Side:
            m_projectionMode = ProjectionMode::Orthographic;
            m_yawDeg = 90.0f;
            m_pitchDeg = 0.0f;
            break;
        case CameraViewPreset::Perspective:
        default:
            m_projectionMode = ProjectionMode::Perspective;
            m_yawDeg = kDefaultYawDeg;
            m_pitchDeg = kDefaultPitchDeg;
            break;
    }
    RecalculateView();
    RecalculateProjection();
}

void Camera::SetTarget(const Vec3& target) {
    m_target = target;
    RecalculateView();
}

void Camera::FocusOn(const Vec3& target, f32 distance) {
    m_target = target;
    m_distance = Clamp(distance, kMinDistance, kMaxDistance);
    RecalculateView();
    RecalculateProjection();
}

void Camera::Reset() {
    m_useDirectLookAt = false;
    m_target = {0.0f, 0.85f, 0.0f};
    m_yawDeg = kDefaultYawDeg;
    m_pitchDeg = kDefaultPitchDeg;
    m_distance = kDefaultDistance;
    m_fovDeg = kDefaultFovDeg;
    m_projectionMode = ProjectionMode::Perspective;
    RecalculateView();
    RecalculateProjection();
}

void Camera::SetDirectLookAt(const Vec3& eye, const Vec3& target) {
    m_useDirectLookAt = true;
    m_directEye = eye;
    m_target = target;
    RecalculateView();
}

void Camera::ClearDirectLookAt() {
    if (m_useDirectLookAt) {
        m_useDirectLookAt = false;
        RecalculateView();
    }
}

void Camera::Orbit(f32 deltaYawDeg, f32 deltaPitchDeg) {
    m_yawDeg += deltaYawDeg;
    while (m_yawDeg > 180.0f) m_yawDeg -= 360.0f;
    while (m_yawDeg < -180.0f) m_yawDeg += 360.0f;

    m_pitchDeg = Clamp(m_pitchDeg + deltaPitchDeg, kMinPitchDeg, kMaxPitchDeg);
    RecalculateView();
}

void Camera::Pan(f32 deltaX, f32 deltaY) {
    const f32 panScale = m_distance * 0.0015f;
    m_target += GetRight() * (-deltaX * panScale);
    m_target += GetUp() * (deltaY * panScale);
    RecalculateView();
}

void Camera::Zoom(f32 scaleFactor) {
    if (scaleFactor > 0.05f && scaleFactor < 10.0f) {
        m_distance = Clamp(m_distance / scaleFactor, kMinDistance, kMaxDistance);
        RecalculateView();
        if (m_projectionMode == ProjectionMode::Orthographic) {
            RecalculateProjection();
        }
    }
}

Vec3 Camera::GetPosition() const {
    if (m_useDirectLookAt) {
        return m_directEye;
    }
    const f32 yawRad = Radians(m_yawDeg);
    const f32 pitchRad = Radians(m_pitchDeg);
    const f32 cosPitch = std::cos(pitchRad);

    return {
        m_target.x + m_distance * cosPitch * std::sin(yawRad),
        m_target.y + m_distance * std::sin(pitchRad),
        m_target.z + m_distance * cosPitch * std::cos(yawRad)
    };
}

Vec3 Camera::GetForward() const {
    return (m_target - GetPosition()).Normalized();
}

Vec3 Camera::GetRight() const {
    const Vec3 fwd = GetForward();
    const Vec3 refUp = (std::fabs(fwd.y) > 0.985f) ? Vec3{0.0f, 0.0f, -1.0f} : Vec3{0.0f, 1.0f, 0.0f};
    return Vec3::Cross(fwd, refUp).Normalized();
}

Vec3 Camera::GetUp() const {
    return Vec3::Cross(GetRight(), GetForward()).Normalized();
}

Ray Camera::ScreenPointToRay(f32 ndcX, f32 ndcY) const {
    Mat4 invVp{};
    if (!GetViewProjectionMatrix().Inverse(invVp)) {
        return {GetPosition(), GetForward()};
    }

    Vec4 nearH = invVp.TransformPoint({ndcX, ndcY, -1.0f, 1.0f});
    Vec4 farH  = invVp.TransformPoint({ndcX, ndcY,  1.0f, 1.0f});

    if (std::fabs(nearH.w) < 1e-6f || std::fabs(farH.w) < 1e-6f) {
        return {GetPosition(), GetForward()};
    }

    const Vec3 nearP{nearH.x / nearH.w, nearH.y / nearH.w, nearH.z / nearH.w};
    const Vec3 farP{farH.x / farH.w, farH.y / farH.w, farH.z / farH.w};
    return {nearP, (farP - nearP).Normalized()};
}

void Camera::RecalculateView() {
    const Vec3 fwd = GetForward();
    const Vec3 refUp = (std::fabs(fwd.y) > 0.985f) ? Vec3{0.0f, 0.0f, -1.0f} : Vec3{0.0f, 1.0f, 0.0f};
    m_viewMatrix = Mat4::LookAt(GetPosition(), m_target, refUp);
}

void Camera::RecalculateProjection() {
    if (m_projectionMode == ProjectionMode::Perspective) {
        m_projectionMatrix = Mat4::Perspective(Radians(m_fovDeg), m_aspect, m_nearPlane, m_farPlane);
    } else {
        const f32 orthoHalfH = m_distance * 0.48f;
        const f32 orthoHalfW = orthoHalfH * m_aspect;
        m_projectionMatrix = Mat4::Ortho(-orthoHalfW, orthoHalfW, -orthoHalfH, orthoHalfH, m_nearPlane, m_farPlane);
    }
}

} // namespace asta
