#pragma once

#include "animation/AnimationTypes.h"
#include <string>
#include <vector>

namespace asta {

struct BlendSpace1DSample {
    f32 paramValue = 0.0f;
    u32 clipId = 0;
};

class AnimationController {
public:
    static void EvaluateStateMachine(
        AnimationComponent& comp,
        f32 deltaTime,
        const Skeleton& skeleton,
        const AnimationClip* clipIdle,
        const AnimationClip* clipWalk,
        const AnimationClip* clipRun,
        const AnimationClip* clipAction,
        std::vector<PoseTransform>& outLocalPose,
        std::vector<AnimationEvent>& outEvents
    );

    static void EvaluateBlendSpace1D(
        const std::vector<BlendSpace1DSample>& samples,
        f32 paramValue,
        const Skeleton& skeleton,
        const std::vector<const AnimationClip*>& clipsByIndex,
        f32 normalizedTime,
        std::vector<PoseTransform>& outLocalPose
    );

    static const char* StateName(AnimStateId state);
};

} // namespace asta
