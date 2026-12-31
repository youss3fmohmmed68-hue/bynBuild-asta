#pragma once

#include "animation/AnimationTypes.h"
#include <string>
#include <vector>

namespace asta {

class AnimationCore {
public:
    static PoseTransform EvaluateKeyframes(const std::vector<Keyframe>& keyframes, f32 timeSec, const PoseTransform& fallback);

    static void SampleSkeletonClip(
        const Skeleton& skeleton,
        const AnimationClip& clip,
        f32 timeSec,
        std::vector<PoseTransform>& outLocalPose
    );

    static void BlendLocalPoses(
        const std::vector<PoseTransform>& poseA,
        const std::vector<PoseTransform>& poseB,
        f32 weight,
        std::vector<PoseTransform>& outPose
    );

    static void ComputeSkinMatrices(
        const Skeleton& skeleton,
        const std::vector<PoseTransform>& localPose,
        std::array<Mat4, kMaxSkinBones>& outSkinMatrices,
        std::array<Mat4, kMaxSkinBones>& outGlobalMatrices,
        u32& outBoneCount
    );

    static void CollectTriggeredEvents(
        const AnimationClip& clip,
        f32 prevTimeSec,
        f32 currTimeSec,
        bool looped,
        std::vector<AnimationEvent>& outEvents
    );

    // Built-in default Skeleton & Clips (Humanoid + Door + Wheel + Patrol)
    static Skeleton CreateHumanoidSkeleton();
    static AnimationClip CreateClipIdle(const Skeleton& skel);
    static AnimationClip CreateClipWalk(const Skeleton& skel);
    static AnimationClip CreateClipRun(const Skeleton& skel);
    static AnimationClip CreateClipActionJump(const Skeleton& skel);
    static AnimationClip CreateClipDoorSwing();
    static AnimationClip CreateClipWheelSpin();
    static AnimationClip CreateClipPatrolBob();
};

} // namespace asta
