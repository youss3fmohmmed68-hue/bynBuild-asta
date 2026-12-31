#pragma once

#include "animation/AnimationController.h"
#include "animation/AnimationCore.h"
#include "animation/AnimationTypes.h"
#include "core/AssetManager.h"
#include "physics/PhysicsTypes.h"
#include <string>
#include <unordered_map>
#include <vector>

namespace asta {

class Scene;
struct Entity;
struct VehicleStats;

class AnimationSystem {
public:
    AnimationSystem() = default;

    void InitializeDefaults(AssetManager* assetManager = nullptr);
    void Reset();

    void Step(
        Scene& scene,
        f32 deltaTime,
        bool isScenePlaying,
        const VehicleStats* vehicleStats = nullptr
    );

    void RefreshStats(const Scene& scene);
    const AnimationStats& GetStats() const { return m_stats; }

    // Skeleton & Clip Registry (linked with AssetManager deduplication)
    u32 RegisterSkeleton(Skeleton skel, AssetManager* assetManager = nullptr);
    u32 RegisterClip(AnimationClip clip, AssetManager* assetManager = nullptr);
    const Skeleton* FindSkeleton(u32 id) const;
    const AnimationClip* FindClip(u32 id) const;
    AnimationClip* FindClipMutable(u32 id);
    const AnimationClip* FindClipByName(const std::string& name) const;
    const std::vector<Skeleton>& GetSkeletons() const { return m_skeletons; }
    const std::vector<AnimationClip>& GetClips() const { return m_clips; }

    // Editor Timeline, Keyframe Editor & Preview Operations
    void SeekEntityTime(Scene& scene, u32 entityId, f32 timeSec);
    u32 AddOrUpdateObjectKeyframe(Scene& scene, u32 entityId, f32 timeSec, AnimInterpMode interp);
    bool RemoveObjectKeyframe(Scene& scene, u32 entityId, f32 timeSec);
    bool CreateCustomClipFromPayload(const std::string& pipeSerializedClip, u32& outClipId);
    bool RegisterBoneAnimationClipFromPayload(
        const std::string& name,
        f32 durationSec,
        bool loop,
        const std::string& boneTracksPayload,
        u32& outClipId
    );

    // ASTA 0.9 Skeleton Editor, State Machine Blueprint & Retargeting
    void SetEntitySelectedBone(Scene& scene, u32 entityId, i32 boneIndex);
    bool SetEntityBoneOverride(
        Scene& scene, u32 entityId, i32 boneIndex,
        const Vec3& posOffset, const Vec3& rotOffsetDeg, const Vec3& scaleMul
    );
    void ResetEntityBoneOverrides(Scene& scene, u32 entityId);
    void SetEntityStateMachineConfig(
        Scene& scene, u32 entityId,
        f32 walkThresh, f32 runThresh, f32 transitionDur,
        bool allowJump, bool allowCrouch, i32 defaultState
    );
    u32 RegisterSkeletonFromPayload(const std::string& name, const std::string& pipePayload, AssetManager* assetManager = nullptr);
    std::string RetargetAnimationClip(
        u32 srcSkeletonId, u32 dstSkeletonId, u32 srcClipId,
        const std::string& newClipName, const std::string& boneMapPayload,
        u32& outClipId
    );
    std::string GetSkeletonsListString() const;

    // Viewport Debug Visualization (Skeleton Hierarchy + Joint Crosses + Keyframe Motion Paths)
    void BuildDebugLines(const Scene& scene, std::vector<PhysicsDebugLine>& outLines) const;

    // Compact JNI state serializers for Timeline, Skeleton Viewer & .asta Save System
    std::string GetClipsStateString() const;
    std::string GetSkeletonStateString(u32 skeletonId) const;
    std::string GetEntityKeyframesString(const Scene& scene, u32 entityId) const;
    std::string GetRecentEventsString() const;

    // Phase G: Built-in C++ runtime verification suite
    static bool RunAnimationSelfTests(std::string& outReport);

private:
    void EvaluateEntity(
        Scene& scene,
        Entity& entity,
        f32 deltaTime,
        bool advanceTime,
        const VehicleStats* vehicleStats
    );
    void ApplyClipToObjectHierarchy(Scene& scene, Entity& rootEntity, const AnimationClip& clip, f32 timeSec);

    std::vector<Skeleton> m_skeletons;
    std::vector<AnimationClip> m_clips;
    u32 m_nextSkeletonId = 1;
    u32 m_nextClipId = 1;
    AnimationStats m_stats{};
    std::vector<std::string> m_eventHistory;

    std::vector<PoseTransform> m_poseScratchA;
    std::vector<PoseTransform> m_poseScratchB;
    std::vector<PoseTransform> m_poseBlended;
    std::vector<AnimationEvent> m_eventsScratch;
};

} // namespace asta
