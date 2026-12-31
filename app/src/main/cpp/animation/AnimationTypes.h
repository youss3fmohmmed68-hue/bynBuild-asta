#pragma once

#include "core/Types.h"
#include "math/Mat4.h"
#include "math/Vec.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <string>
#include <vector>

namespace asta {

inline constexpr u32 kMaxSkinBones = 32;

enum class AnimInterpMode : i32 {
    Linear = 0,
    Step   = 1,
    Cubic  = 2
};

enum class AnimStateId : i32 {
    Idle   = 0,
    Walk   = 1,
    Run    = 2,
    Action = 3,
    Crouch = 4
};

struct Quat {
    f32 x = 0.0f;
    f32 y = 0.0f;
    f32 z = 0.0f;
    f32 w = 1.0f;

    static constexpr Quat Identity() { return {0.0f, 0.0f, 0.0f, 1.0f}; }

    f32 LengthSq() const { return x * x + y * y + z * z + w * w; }

    Quat Normalized() const {
        const f32 lenSq = LengthSq();
        if (lenSq <= 1e-10f || !std::isfinite(lenSq)) {
            return Identity();
        }
        const f32 inv = 1.0f / std::sqrt(lenSq);
        return {x * inv, y * inv, z * inv, w * inv};
    }

    Quat operator*(const Quat& r) const {
        return {
            w * r.x + x * r.w + y * r.z - z * r.y,
            w * r.y - x * r.z + y * r.w + z * r.x,
            w * r.z + x * r.y - y * r.x + z * r.w,
            w * r.w - x * r.x - y * r.y - z * r.z
        };
    }

    static Quat FromAxisAngle(const Vec3& axis, f32 rad) {
        const Vec3 n = axis.Normalized();
        const f32 half = rad * 0.5f;
        const f32 s = std::sin(half);
        const f32 c = std::cos(half);
        return {n.x * s, n.y * s, n.z * s, c};
    }

    // Matches Transform::GetModelMatrix() Ry * Rx * Rz convention.
    static Quat FromEulerDeg(const Vec3& deg) {
        const Quat qy = FromAxisAngle({0.0f, 1.0f, 0.0f}, Radians(deg.y));
        const Quat qx = FromAxisAngle({1.0f, 0.0f, 0.0f}, Radians(deg.x));
        const Quat qz = FromAxisAngle({0.0f, 0.0f, 1.0f}, Radians(deg.z));
        return (qy * qx * qz).Normalized();
    }

    static Quat Slerp(const Quat& a, const Quat& b, f32 t) {
        const f32 u = Clamp(t, 0.0f, 1.0f);
        Quat qa = a.Normalized();
        Quat qb = b.Normalized();
        f32 dot = qa.x * qb.x + qa.y * qb.y + qa.z * qb.z + qa.w * qb.w;
        if (dot < 0.0f) {
            qb = {-qb.x, -qb.y, -qb.z, -qb.w};
            dot = -dot;
        }
        if (dot > 0.9995f) {
            return Quat{
                qa.x + (qb.x - qa.x) * u,
                qa.y + (qb.y - qa.y) * u,
                qa.z + (qb.z - qa.z) * u,
                qa.w + (qb.w - qa.w) * u
            }.Normalized();
        }
        const f32 theta0 = std::acos(Clamp(dot, -1.0f, 1.0f));
        const f32 theta = theta0 * u;
        const f32 sinTheta = std::sin(theta);
        const f32 sinTheta0 = std::sin(theta0);
        if (std::fabs(sinTheta0) < 1e-6f) {
            return qa;
        }
        const f32 s0 = std::cos(theta) - dot * (sinTheta / sinTheta0);
        const f32 s1 = sinTheta / sinTheta0;
        return Quat{
            qa.x * s0 + qb.x * s1,
            qa.y * s0 + qb.y * s1,
            qa.z * s0 + qb.z * s1,
            qa.w * s0 + qb.w * s1
        }.Normalized();
    }

    Mat4 ToMat4() const {
        const Quat q = Normalized();
        const f32 xx = q.x * q.x;
        const f32 yy = q.y * q.y;
        const f32 zz = q.z * q.z;
        const f32 xy = q.x * q.y;
        const f32 xz = q.x * q.z;
        const f32 yz = q.y * q.z;
        const f32 wx = q.w * q.x;
        const f32 wy = q.w * q.y;
        const f32 wz = q.w * q.z;

        Mat4 r = Mat4::Identity();
        r.At(0, 0) = 1.0f - 2.0f * (yy + zz);
        r.At(0, 1) = 2.0f * (xy + wz);
        r.At(0, 2) = 2.0f * (xz - wy);

        r.At(1, 0) = 2.0f * (xy - wz);
        r.At(1, 1) = 1.0f - 2.0f * (xx + zz);
        r.At(1, 2) = 2.0f * (yz + wx);

        r.At(2, 0) = 2.0f * (xz + wy);
        r.At(2, 1) = 2.0f * (yz - wx);
        r.At(2, 2) = 1.0f - 2.0f * (xx + yy);
        return r;
    }

    Vec3 ToEulerDeg() const {
        // Approximate YXZ decomposition aligned with FromEulerDeg(Y*X*Z)
        const Mat4 mat = ToMat4();
        const f32 sinX = Clamp(-mat.At(2, 1), -1.0f, 1.0f);
        const f32 xRad = std::asin(sinX);
        const f32 cosX = std::cos(xRad);
        f32 yRad = 0.0f;
        f32 zRad = 0.0f;
        if (std::fabs(cosX) > 1e-4f) {
            yRad = std::atan2(mat.At(2, 0), mat.At(2, 2));
            zRad = std::atan2(mat.At(0, 1), mat.At(1, 1));
        } else {
            yRad = std::atan2(-mat.At(0, 2), mat.At(0, 0));
            zRad = 0.0f;
        }
        return {Degrees(xRad), Degrees(yRad), Degrees(zRad)};
    }
};

struct PoseTransform {
    Vec3 position{0.0f, 0.0f, 0.0f};
    Quat rotation = Quat::Identity();
    Vec3 scale{1.0f, 1.0f, 1.0f};

    Mat4 ToMat4() const {
        return Mat4::Translate(position) * rotation.ToMat4() * Mat4::Scale(scale);
    }
};

struct Bone {
    std::string name;
    i32 parentIndex = -1;
    Vec3 bindPosition{0.0f, 0.0f, 0.0f};
    Vec3 bindRotationDeg{0.0f, 0.0f, 0.0f};
    Vec3 bindScale{1.0f, 1.0f, 1.0f};
    Mat4 localBindMatrix = Mat4::Identity();
    Mat4 inverseBindMatrix = Mat4::Identity();
};

struct Skeleton {
    u32 id = 0;
    u64 contentHash = 0;
    std::string name;
    std::vector<Bone> bones;

    i32 FindBone(const std::string& boneName) const {
        for (size_t i = 0; i < bones.size(); ++i) {
            if (bones[i].name == boneName) return static_cast<i32>(i);
        }
        return -1;
    }

    void FinalizeBindPose() {
        std::vector<Mat4> globalBind(bones.size(), Mat4::Identity());
        for (size_t i = 0; i < bones.size(); ++i) {
            PoseTransform pt{bones[i].bindPosition, Quat::FromEulerDeg(bones[i].bindRotationDeg), bones[i].bindScale};
            bones[i].localBindMatrix = pt.ToMat4();
            const i32 p = bones[i].parentIndex;
            if (p >= 0 && static_cast<size_t>(p) < i) {
                globalBind[i] = globalBind[static_cast<size_t>(p)] * bones[i].localBindMatrix;
            } else {
                globalBind[i] = bones[i].localBindMatrix;
            }
            Mat4 inv = Mat4::Identity();
            if (globalBind[i].Inverse(inv)) {
                bones[i].inverseBindMatrix = inv;
            } else {
                bones[i].inverseBindMatrix = Mat4::Identity();
            }
        }
    }
};

struct Keyframe {
    f32 timeSec = 0.0f;
    Vec3 position{0.0f, 0.0f, 0.0f};
    Vec3 rotationDeg{0.0f, 0.0f, 0.0f};
    Vec3 scale{1.0f, 1.0f, 1.0f};
    AnimInterpMode interp = AnimInterpMode::Linear;
};

struct BoneChannel {
    std::string boneName;
    i32 boneIndexHint = -1;
    std::vector<Keyframe> keyframes;
};

struct ObjectTrack {
    // Target selector: "Self", "Wheel_FL", "Door_Left", etc., or exact child name
    std::string targetName = "Self";
    bool additiveOffset = false; // If true, adds pose offsets onto rest transform; false = drives local transform
    std::vector<Keyframe> keyframes;
};

struct AnimationEvent {
    f32 timeSec = 0.0f;
    std::string name;
    std::string payload;
};

struct AnimationClip {
    u32 id = 0;
    u64 contentHash = 0;
    std::string name;
    f32 durationSec = 1.0f;
    bool loop = true;
    bool isObjectClip = false;
    std::vector<BoneChannel> boneChannels;
    std::vector<ObjectTrack> objectTracks;
    std::vector<AnimationEvent> events;
};

struct BonePoseOverride {
    Vec3 posOffset{0.0f, 0.0f, 0.0f};
    Vec3 rotOffsetDeg{0.0f, 0.0f, 0.0f};
    Vec3 scaleMul{1.0f, 1.0f, 1.0f};
    bool active = false;
};

struct AnimationComponent {
    bool enabled = false;
    u32 skeletonId = 0;
    u32 clipId = 0;
    u32 secondaryClipId = 0;
    f32 blendWeight = 0.0f;   // 0 = primary clip only, 1 = secondary clip only
    f32 playbackSpeed = 1.0f;
    f32 timeSec = 0.0f;
    bool playing = false;     // Live animation preview or active playback
    bool loop = true;

    // Animation Controller / State Machine parameters
    bool useStateMachine = false;
    AnimStateId currentState = AnimStateId::Idle;
    AnimStateId targetState = AnimStateId::Idle;
    f32 stateSpeedParam = 0.0f; // 0..10 m/s for Idle -> Walk -> Run blend space
    bool stateGroundedParam = true;
    bool stateCrouchingParam = false;
    bool actionTrigger = false;
    f32 transitionProgress = 1.0f;
    f32 transitionDuration = 0.25f;

    // Live State Machine Blueprint rules (driven by Animation Blueprint editor)
    f32 smWalkThreshold = 0.45f;
    f32 smRunThreshold = 4.2f;
    bool smAllowJump = true;
    bool smAllowCrouch = true;
    AnimStateId smDefaultState = AnimStateId::Idle;

    // Non-destructive Skeleton Editor state
    i32 selectedBoneIndex = -1;
    std::array<BonePoseOverride, kMaxSkinBones> boneOverrides{};

    // Phase D Vehicle-to-Animation link
    bool bindToVehicle = false;

    // Cached runtime skin matrices & bone world positions (for GPU + Skeleton Debug Gizmos)
    u32 activeBoneCount = 0;
    std::array<Mat4, kMaxSkinBones> skinMatrices{};
    std::array<Mat4, kMaxSkinBones> globalBoneMatrices{};
    std::string lastEventTriggered;
};

struct AnimationStats {
    u32 animatedEntities = 0;
    u32 skinnedMeshes = 0;
    u32 clipCount = 0;
    u32 skeletonCount = 0;
    u32 activeBoneCount = 0;
    u32 activeEntityId = 0;
    u32 activeClipId = 0;
    f32 playheadSec = 0.0f;
    f32 clipDurationSec = 1.0f;
    i32 stateId = 0;
    f32 blendWeight = 0.0f;
    f32 animStepMs = 0.0f;
    bool previewPlaying = false;
    std::string lastEventName;
};

} // namespace asta
