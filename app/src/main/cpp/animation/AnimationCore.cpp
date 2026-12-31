#include "animation/AnimationCore.h"
#include <algorithm>
#include <cmath>

namespace asta {

static Vec3 LerpVec3(const Vec3& a, const Vec3& b, f32 t) {
    return {
        a.x + (b.x - a.x) * t,
        a.y + (b.y - a.y) * t,
        a.z + (b.z - a.z) * t
    };
}

static f32 SmoothHermite(f32 t) {
    const f32 u = Clamp(t, 0.0f, 1.0f);
    return u * u * (3.0f - 2.0f * u);
}

static Vec3 CatmullRomVec3(const Vec3& p0, const Vec3& p1, const Vec3& p2, const Vec3& p3, f32 t) {
    const f32 t2 = t * t;
    const f32 t3 = t2 * t;
    return {
        0.5f * ((2.0f * p1.x) + (-p0.x + p2.x) * t +
                (2.0f * p0.x - 5.0f * p1.x + 4.0f * p2.x - p3.x) * t2 +
                (-p0.x + 3.0f * p1.x - 3.0f * p2.x + p3.x) * t3),
        0.5f * ((2.0f * p1.y) + (-p0.y + p2.y) * t +
                (2.0f * p0.y - 5.0f * p1.y + 4.0f * p2.y - p3.y) * t2 +
                (-p0.y + 3.0f * p1.y - 3.0f * p2.y + p3.y) * t3),
        0.5f * ((2.0f * p1.z) + (-p0.z + p2.z) * t +
                (2.0f * p0.z - 5.0f * p1.z + 4.0f * p2.z - p3.z) * t2 +
                (-p0.z + 3.0f * p1.z - 3.0f * p2.z + p3.z) * t3)
    };
}

PoseTransform AnimationCore::EvaluateKeyframes(
    const std::vector<Keyframe>& keyframes,
    f32 timeSec,
    const PoseTransform& fallback
) {
    if (keyframes.empty()) {
        return fallback;
    }
    if (keyframes.size() == 1 || timeSec <= keyframes.front().timeSec) {
        const Keyframe& k = keyframes.front();
        return {k.position, Quat::FromEulerDeg(k.rotationDeg), k.scale};
    }
    if (timeSec >= keyframes.back().timeSec) {
        const Keyframe& k = keyframes.back();
        return {k.position, Quat::FromEulerDeg(k.rotationDeg), k.scale};
    }

    size_t idx = 0;
    for (size_t i = 0; i + 1 < keyframes.size(); ++i) {
        if (timeSec >= keyframes[i].timeSec && timeSec <= keyframes[i + 1].timeSec) {
            idx = i;
            break;
        }
    }

    const Keyframe& k1 = keyframes[idx];
    const Keyframe& k2 = keyframes[idx + 1];
    const f32 span = k2.timeSec - k1.timeSec;
    if (span <= 1e-6f) {
        return {k2.position, Quat::FromEulerDeg(k2.rotationDeg), k2.scale};
    }

    const f32 rawT = Clamp((timeSec - k1.timeSec) / span, 0.0f, 1.0f);
    if (k1.interp == AnimInterpMode::Step) {
        return {k1.position, Quat::FromEulerDeg(k1.rotationDeg), k1.scale};
    }

    const Quat q1 = Quat::FromEulerDeg(k1.rotationDeg);
    const Quat q2 = Quat::FromEulerDeg(k2.rotationDeg);

    if (k1.interp == AnimInterpMode::Cubic) {
        const size_t i0 = (idx > 0) ? (idx - 1) : 0;
        const size_t i3 = (idx + 2 < keyframes.size()) ? (idx + 2) : (keyframes.size() - 1);
        const f32 smoothT = SmoothHermite(rawT);
        return {
            CatmullRomVec3(keyframes[i0].position, k1.position, k2.position, keyframes[i3].position, rawT),
            Quat::Slerp(q1, q2, smoothT),
            LerpVec3(k1.scale, k2.scale, smoothT)
        };
    }

    // Linear position/scale + shortest-arc quaternion SLERP rotation
    return {
        LerpVec3(k1.position, k2.position, rawT),
        Quat::Slerp(q1, q2, rawT),
        LerpVec3(k1.scale, k2.scale, rawT)
    };
}

void AnimationCore::SampleSkeletonClip(
    const Skeleton& skeleton,
    const AnimationClip& clip,
    f32 timeSec,
    std::vector<PoseTransform>& outLocalPose
) {
    const size_t n = skeleton.bones.size();
    outLocalPose.resize(n);
    for (size_t i = 0; i < n; ++i) {
        const Bone& b = skeleton.bones[i];
        outLocalPose[i] = {b.bindPosition, Quat::FromEulerDeg(b.bindRotationDeg), b.bindScale};
    }

    const f32 dur = std::max(clip.durationSec, 0.001f);
    f32 t = timeSec;
    if (clip.loop) {
        t = std::fmod(std::max(0.0f, timeSec), dur);
    } else {
        t = Clamp(timeSec, 0.0f, dur);
    }

    for (const BoneChannel& ch : clip.boneChannels) {
        i32 boneIdx = ch.boneIndexHint;
        if (boneIdx < 0 || static_cast<size_t>(boneIdx) >= n ||
            skeleton.bones[static_cast<size_t>(boneIdx)].name != ch.boneName) {
            boneIdx = skeleton.FindBone(ch.boneName);
        }
        if (boneIdx < 0 || static_cast<size_t>(boneIdx) >= n) continue;

        const size_t bi = static_cast<size_t>(boneIdx);
        const PoseTransform evaluated = EvaluateKeyframes(ch.keyframes, t, PoseTransform{});
        // Bone channel keyframes store additive delta offsets relative to bind pose
        outLocalPose[bi].position = skeleton.bones[bi].bindPosition + evaluated.position;
        outLocalPose[bi].rotation = (Quat::FromEulerDeg(skeleton.bones[bi].bindRotationDeg) * evaluated.rotation).Normalized();
        outLocalPose[bi].scale = skeleton.bones[bi].bindScale * evaluated.scale;
    }
}

void AnimationCore::BlendLocalPoses(
    const std::vector<PoseTransform>& poseA,
    const std::vector<PoseTransform>& poseB,
    f32 weight,
    std::vector<PoseTransform>& outPose
) {
    const size_t n = std::min(poseA.size(), poseB.size());
    outPose.resize(n);
    const f32 w = Clamp(weight, 0.0f, 1.0f);
    for (size_t i = 0; i < n; ++i) {
        outPose[i].position = LerpVec3(poseA[i].position, poseB[i].position, w);
        outPose[i].rotation = Quat::Slerp(poseA[i].rotation, poseB[i].rotation, w);
        outPose[i].scale = LerpVec3(poseA[i].scale, poseB[i].scale, w);
    }
}

void AnimationCore::ComputeSkinMatrices(
    const Skeleton& skeleton,
    const std::vector<PoseTransform>& localPose,
    std::array<Mat4, kMaxSkinBones>& outSkinMatrices,
    std::array<Mat4, kMaxSkinBones>& outGlobalMatrices,
    u32& outBoneCount
) {
    const size_t count = std::min(skeleton.bones.size(), static_cast<size_t>(kMaxSkinBones));
    outBoneCount = static_cast<u32>(count);

    for (size_t i = 0; i < count; ++i) {
        const Mat4 localMat = (i < localPose.size()) ? localPose[i].ToMat4() : skeleton.bones[i].localBindMatrix;
        const i32 parent = skeleton.bones[i].parentIndex;
        if (parent >= 0 && static_cast<size_t>(parent) < i) {
            outGlobalMatrices[i] = outGlobalMatrices[static_cast<size_t>(parent)] * localMat;
        } else {
            outGlobalMatrices[i] = localMat;
        }
        outSkinMatrices[i] = outGlobalMatrices[i] * skeleton.bones[i].inverseBindMatrix;
    }
    for (size_t i = count; i < kMaxSkinBones; ++i) {
        outSkinMatrices[i] = Mat4::Identity();
        outGlobalMatrices[i] = Mat4::Identity();
    }
}

void AnimationCore::CollectTriggeredEvents(
    const AnimationClip& clip,
    f32 prevTimeSec,
    f32 currTimeSec,
    bool looped,
    std::vector<AnimationEvent>& outEvents
) {
    if (clip.events.empty()) return;
    for (const AnimationEvent& ev : clip.events) {
        if (!looped) {
            if (ev.timeSec >= prevTimeSec && ev.timeSec < currTimeSec) {
                outEvents.push_back(ev);
            }
        } else {
            if (ev.timeSec >= prevTimeSec || ev.timeSec < currTimeSec) {
                outEvents.push_back(ev);
            }
        }
    }
}

Skeleton AnimationCore::CreateHumanoidSkeleton() {
    Skeleton s;
    s.id = 1;
    s.name = "Skel_Humanoid12";
    s.bones = {
        // 0: Pelvis (root around hip height 0.92m)
        {"Pelvis",    -1, {0.0f, 0.92f, 0.0f},   {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 1: Spine
        {"Spine",      0, {0.0f, 0.24f, 0.0f},   {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 2: Chest
        {"Chest",      1, {0.0f, 0.26f, 0.0f},   {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 3: Head
        {"Head",       2, {0.0f, 0.28f, 0.0f},   {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 4..5: Left Arm & Forearm
        {"UpperArm_L", 2, {-0.26f, 0.14f, 0.0f}, {0, 0, 0}, {1, 1, 1}, {}, {}},
        {"Forearm_L",  4, {0.0f, -0.32f, 0.0f},  {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 6..7: Right Arm & Forearm
        {"UpperArm_R", 2, {0.26f, 0.14f, 0.0f},  {0, 0, 0}, {1, 1, 1}, {}, {}},
        {"Forearm_R",  6, {0.0f, -0.32f, 0.0f},  {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 8..9: Left Thigh & Shin
        {"Thigh_L",    0, {-0.13f, -0.06f, 0.0f},{0, 0, 0}, {1, 1, 1}, {}, {}},
        {"Shin_L",     8, {0.0f, -0.44f, 0.0f},  {0, 0, 0}, {1, 1, 1}, {}, {}},
        // 10..11: Right Thigh & Shin
        {"Thigh_R",    0, {0.13f, -0.06f, 0.0f}, {0, 0, 0}, {1, 1, 1}, {}, {}},
        {"Shin_R",    10, {0.0f, -0.44f, 0.0f},  {0, 0, 0}, {1, 1, 1}, {}, {}},
    };
    s.FinalizeBindPose();
    return s;
}

static Keyframe KF(f32 t, Vec3 pos, Vec3 rot, AnimInterpMode mode = AnimInterpMode::Linear) {
    return {t, pos, rot, {1.0f, 1.0f, 1.0f}, mode};
}

AnimationClip AnimationCore::CreateClipIdle(const Skeleton& skel) {
    AnimationClip c;
    c.id = 1;
    c.name = "Clip_Idle";
    c.durationSec = 2.0f;
    c.loop = true;

    BoneChannel pelvis{"Pelvis", skel.FindBone("Pelvis"), {
        KF(0.0f, {0, 0.0f, 0}, {0, 0, 0}, AnimInterpMode::Cubic),
        KF(1.0f, {0, -0.025f, 0}, {2, 0, 0}, AnimInterpMode::Cubic),
        KF(2.0f, {0, 0.0f, 0}, {0, 0, 0}, AnimInterpMode::Cubic),
    }};
    BoneChannel chest{"Chest", skel.FindBone("Chest"), {
        KF(0.0f, {0, 0, 0}, {1.5f, 0, 0}, AnimInterpMode::Cubic),
        KF(1.0f, {0, 0.01f, 0}, {-2.0f, 3.0f, 0}, AnimInterpMode::Cubic),
        KF(2.0f, {0, 0, 0}, {1.5f, 0, 0}, AnimInterpMode::Cubic),
    }};
    BoneChannel armL{"UpperArm_L", skel.FindBone("UpperArm_L"), {
        KF(0.0f, {0, 0, 0}, {0, 0, -6}, AnimInterpMode::Cubic),
        KF(1.0f, {0, 0, 0}, {4, 0, -9}, AnimInterpMode::Cubic),
        KF(2.0f, {0, 0, 0}, {0, 0, -6}, AnimInterpMode::Cubic),
    }};
    BoneChannel armR{"UpperArm_R", skel.FindBone("UpperArm_R"), {
        KF(0.0f, {0, 0, 0}, {0, 0, 6}, AnimInterpMode::Cubic),
        KF(1.0f, {0, 0, 0}, {4, 0, 9}, AnimInterpMode::Cubic),
        KF(2.0f, {0, 0, 0}, {0, 0, 6}, AnimInterpMode::Cubic),
    }};
    c.boneChannels = {pelvis, chest, armL, armR};
    return c;
}

AnimationClip AnimationCore::CreateClipWalk(const Skeleton& skel) {
    AnimationClip c;
    c.id = 2;
    c.name = "Clip_Walk";
    c.durationSec = 1.0f;
    c.loop = true;

    c.boneChannels = {
        {"Pelvis", skel.FindBone("Pelvis"), {
            KF(0.00f, {0,  0.00f, 0}, {0, -4, 0}),
            KF(0.25f, {0,  0.04f, 0}, {0,  0, 2}),
            KF(0.50f, {0,  0.00f, 0}, {0,  4, 0}),
            KF(0.75f, {0,  0.04f, 0}, {0,  0,-2}),
            KF(1.00f, {0,  0.00f, 0}, {0, -4, 0}),
        }},
        {"Chest", skel.FindBone("Chest"), {
            KF(0.00f, {0, 0, 0}, {4,  6, 0}),
            KF(0.50f, {0, 0, 0}, {4, -6, 0}),
            KF(1.00f, {0, 0, 0}, {4,  6, 0}),
        }},
        {"Thigh_L", skel.FindBone("Thigh_L"), {
            KF(0.00f, {0, 0, 0}, { 28, 0, 0}),
            KF(0.50f, {0, 0, 0}, {-26, 0, 0}),
            KF(1.00f, {0, 0, 0}, { 28, 0, 0}),
        }},
        {"Shin_L", skel.FindBone("Shin_L"), {
            KF(0.00f, {0, 0, 0}, {  8, 0, 0}),
            KF(0.25f, {0, 0, 0}, { 28, 0, 0}),
            KF(0.50f, {0, 0, 0}, { 42, 0, 0}),
            KF(0.75f, {0, 0, 0}, { 10, 0, 0}),
            KF(1.00f, {0, 0, 0}, {  8, 0, 0}),
        }},
        {"Thigh_R", skel.FindBone("Thigh_R"), {
            KF(0.00f, {0, 0, 0}, {-26, 0, 0}),
            KF(0.50f, {0, 0, 0}, { 28, 0, 0}),
            KF(1.00f, {0, 0, 0}, {-26, 0, 0}),
        }},
        {"Shin_R", skel.FindBone("Shin_R"), {
            KF(0.00f, {0, 0, 0}, { 42, 0, 0}),
            KF(0.25f, {0, 0, 0}, { 10, 0, 0}),
            KF(0.50f, {0, 0, 0}, {  8, 0, 0}),
            KF(0.75f, {0, 0, 0}, { 28, 0, 0}),
            KF(1.00f, {0, 0, 0}, { 42, 0, 0}),
        }},
        {"UpperArm_L", skel.FindBone("UpperArm_L"), {
            KF(0.00f, {0, 0, 0}, {-22, 0, -5}),
            KF(0.50f, {0, 0, 0}, { 22, 0, -5}),
            KF(1.00f, {0, 0, 0}, {-22, 0, -5}),
        }},
        {"UpperArm_R", skel.FindBone("UpperArm_R"), {
            KF(0.00f, {0, 0, 0}, { 22, 0, 5}),
            KF(0.50f, {0, 0, 0}, {-22, 0, 5}),
            KF(1.00f, {0, 0, 0}, { 22, 0, 5}),
        }},
    };
    c.events = {
        {0.05f, "Footstep_L", "walk"},
        {0.55f, "Footstep_R", "walk"},
    };
    return c;
}

AnimationClip AnimationCore::CreateClipRun(const Skeleton& skel) {
    AnimationClip c;
    c.id = 3;
    c.name = "Clip_Run";
    c.durationSec = 0.68f;
    c.loop = true;

    c.boneChannels = {
        {"Pelvis", skel.FindBone("Pelvis"), {
            KF(0.00f, {0,  0.02f, 0}, {10, -8, 0}),
            KF(0.17f, {0,  0.09f, 0}, {12,  0, 3}),
            KF(0.34f, {0,  0.02f, 0}, {10,  8, 0}),
            KF(0.51f, {0,  0.09f, 0}, {12,  0,-3}),
            KF(0.68f, {0,  0.02f, 0}, {10, -8, 0}),
        }},
        {"Chest", skel.FindBone("Chest"), {
            KF(0.00f, {0, 0, 0}, {14,  12, 0}),
            KF(0.34f, {0, 0, 0}, {14, -12, 0}),
            KF(0.68f, {0, 0, 0}, {14,  12, 0}),
        }},
        {"Thigh_L", skel.FindBone("Thigh_L"), {
            KF(0.00f, {0, 0, 0}, { 48, 0, 0}),
            KF(0.34f, {0, 0, 0}, {-46, 0, 0}),
            KF(0.68f, {0, 0, 0}, { 48, 0, 0}),
        }},
        {"Shin_L", skel.FindBone("Shin_L"), {
            KF(0.00f, {0, 0, 0}, {18, 0, 0}),
            KF(0.34f, {0, 0, 0}, {72, 0, 0}),
            KF(0.68f, {0, 0, 0}, {18, 0, 0}),
        }},
        {"Thigh_R", skel.FindBone("Thigh_R"), {
            KF(0.00f, {0, 0, 0}, {-46, 0, 0}),
            KF(0.34f, {0, 0, 0}, { 48, 0, 0}),
            KF(0.68f, {0, 0, 0}, {-46, 0, 0}),
        }},
        {"Shin_R", skel.FindBone("Shin_R"), {
            KF(0.00f, {0, 0, 0}, {72, 0, 0}),
            KF(0.34f, {0, 0, 0}, {18, 0, 0}),
            KF(0.68f, {0, 0, 0}, {72, 0, 0}),
        }},
        {"UpperArm_L", skel.FindBone("UpperArm_L"), {
            KF(0.00f, {0, 0, 0}, {-45, 0, -8}),
            KF(0.34f, {0, 0, 0}, { 45, 0, -8}),
            KF(0.68f, {0, 0, 0}, {-45, 0, -8}),
        }},
        {"Forearm_L", skel.FindBone("Forearm_L"), {
            KF(0.00f, {0, 0, 0}, {-62, 0, 0}),
            KF(0.68f, {0, 0, 0}, {-62, 0, 0}),
        }},
        {"UpperArm_R", skel.FindBone("UpperArm_R"), {
            KF(0.00f, {0, 0, 0}, { 45, 0, 8}),
            KF(0.34f, {0, 0, 0}, {-45, 0, 8}),
            KF(0.68f, {0, 0, 0}, { 45, 0, 8}),
        }},
        {"Forearm_R", skel.FindBone("Forearm_R"), {
            KF(0.00f, {0, 0, 0}, {-62, 0, 0}),
            KF(0.68f, {0, 0, 0}, {-62, 0, 0}),
        }},
    };
    c.events = {
        {0.02f, "SprintStep_L", "run"},
        {0.36f, "SprintStep_R", "run"},
    };
    return c;
}

AnimationClip AnimationCore::CreateClipActionJump(const Skeleton& skel) {
    AnimationClip c;
    c.id = 4;
    c.name = "Clip_ActionJump";
    c.durationSec = 1.1f;
    c.loop = false;

    c.boneChannels = {
        {"Pelvis", skel.FindBone("Pelvis"), {
            KF(0.00f, {0,  0.00f, 0}, { 0, 0, 0}, AnimInterpMode::Cubic),
            KF(0.20f, {0, -0.14f, 0}, {12, 0, 0}, AnimInterpMode::Cubic),
            KF(0.55f, {0,  0.48f, 0}, {-8, 0, 0}, AnimInterpMode::Cubic),
            KF(0.90f, {0, -0.08f, 0}, { 8, 0, 0}, AnimInterpMode::Cubic),
            KF(1.10f, {0,  0.00f, 0}, { 0, 0, 0}, AnimInterpMode::Cubic),
        }},
        {"UpperArm_L", skel.FindBone("UpperArm_L"), {
            KF(0.00f, {0, 0, 0}, {  0, 0, -8}),
            KF(0.55f, {0, 0, 0}, {135, 0,-18}),
            KF(1.10f, {0, 0, 0}, {  0, 0, -8}),
        }},
        {"UpperArm_R", skel.FindBone("UpperArm_R"), {
            KF(0.00f, {0, 0, 0}, {  0, 0,  8}),
            KF(0.55f, {0, 0, 0}, {135, 0, 18}),
            KF(1.10f, {0, 0, 0}, {  0, 0,  8}),
        }},
    };
    c.events = {
        {0.20f, "JumpTakeoff", "action"},
        {0.90f, "JumpLand", "action"},
    };
    return c;
}

AnimationClip AnimationCore::CreateClipDoorSwing() {
    AnimationClip c;
    c.id = 5;
    c.name = "Anim_DoorSwing";
    c.durationSec = 2.4f;
    c.loop = true;
    c.isObjectClip = true;

    ObjectTrack track;
    track.targetName = "Self";
    track.additiveOffset = false;
    track.keyframes = {
        KF(0.00f, {0.0f, 0.0f, 0.0f}, {0.0f,  0.0f, 0.0f}, AnimInterpMode::Cubic),
        KF(0.90f, {0.0f, 0.0f, 0.0f}, {0.0f, 88.0f, 0.0f}, AnimInterpMode::Cubic),
        KF(1.50f, {0.0f, 0.0f, 0.0f}, {0.0f, 88.0f, 0.0f}, AnimInterpMode::Cubic),
        KF(2.40f, {0.0f, 0.0f, 0.0f}, {0.0f,  0.0f, 0.0f}, AnimInterpMode::Cubic),
    };
    c.objectTracks = {track};
    c.events = {
        {0.85f, "DoorOpened", "hinge_88"},
        {2.30f, "DoorClosed", "hinge_0"},
    };
    return c;
}

AnimationClip AnimationCore::CreateClipWheelSpin() {
    AnimationClip c;
    c.id = 6;
    c.name = "Anim_WheelSpin";
    c.durationSec = 1.2f;
    c.loop = true;
    c.isObjectClip = true;

    ObjectTrack track;
    track.targetName = "Self";
    track.additiveOffset = true;
    track.keyframes = {
        KF(0.00f, {0.0f, 0.0f, 0.0f}, {  0.0f, 0.0f, 90.0f}, AnimInterpMode::Linear),
        KF(0.40f, {0.0f, 0.0f, 0.0f}, {120.0f, 0.0f, 90.0f}, AnimInterpMode::Linear),
        KF(0.80f, {0.0f, 0.0f, 0.0f}, {240.0f, 0.0f, 90.0f}, AnimInterpMode::Linear),
        KF(1.20f, {0.0f, 0.0f, 0.0f}, {360.0f, 0.0f, 90.0f}, AnimInterpMode::Linear),
    };
    c.objectTracks = {track};
    c.events = {
        {1.15f, "WheelRevolution", "360deg"},
    };
    return c;
}

AnimationClip AnimationCore::CreateClipPatrolBob() {
    AnimationClip c;
    c.id = 7;
    c.name = "Anim_PatrolBob";
    c.durationSec = 2.0f;
    c.loop = true;
    c.isObjectClip = true;

    ObjectTrack track;
    track.targetName = "Self";
    track.additiveOffset = true;
    track.keyframes = {
        KF(0.0f, {0.0f, 0.00f, 0.0f}, {0.0f,   0.0f, 0.0f}, AnimInterpMode::Cubic),
        KF(1.0f, {0.0f, 0.45f, 0.0f}, {0.0f, 180.0f, 0.0f}, AnimInterpMode::Cubic),
        KF(2.0f, {0.0f, 0.00f, 0.0f}, {0.0f, 360.0f, 0.0f}, AnimInterpMode::Cubic),
    };
    c.objectTracks = {track};
    return c;
}

} // namespace asta
