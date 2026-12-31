#include "animation/AnimationController.h"
#include "animation/AnimationCore.h"
#include <algorithm>
#include <cmath>

namespace asta {

const char* AnimationController::StateName(AnimStateId state) {
    switch (state) {
        case AnimStateId::Idle:   return "Idle";
        case AnimStateId::Walk:   return "Walk";
        case AnimStateId::Run:    return "Run";
        case AnimStateId::Action: return "Jump";
        case AnimStateId::Crouch: return "Crouch";
    }
    return "Idle";
}

void AnimationController::EvaluateBlendSpace1D(
    const std::vector<BlendSpace1DSample>& samples,
    f32 paramValue,
    const Skeleton& skeleton,
    const std::vector<const AnimationClip*>& clipsByIndex,
    f32 normalizedTime,
    std::vector<PoseTransform>& outLocalPose
) {
    if (samples.empty() || clipsByIndex.empty()) return;

    size_t idxA = 0;
    size_t idxB = 0;
    f32 blendT = 0.0f;

    if (paramValue <= samples.front().paramValue || samples.size() == 1) {
        idxA = idxB = 0;
    } else if (paramValue >= samples.back().paramValue) {
        idxA = idxB = samples.size() - 1;
    } else {
        for (size_t i = 0; i + 1 < samples.size(); ++i) {
            if (paramValue >= samples[i].paramValue && paramValue <= samples[i + 1].paramValue) {
                idxA = i;
                idxB = i + 1;
                const f32 span = samples[i + 1].paramValue - samples[i].paramValue;
                blendT = (span > 1e-5f) ? Clamp((paramValue - samples[i].paramValue) / span, 0.0f, 1.0f) : 0.0f;
                break;
            }
        }
    }

    const AnimationClip* clipA = (idxA < clipsByIndex.size()) ? clipsByIndex[idxA] : nullptr;
    const AnimationClip* clipB = (idxB < clipsByIndex.size()) ? clipsByIndex[idxB] : nullptr;
    if (!clipA && !clipB) return;
    if (!clipA) clipA = clipB;
    if (!clipB) clipB = clipA;

    const f32 tA = normalizedTime * std::max(clipA->durationSec, 0.001f);
    if (idxA == idxB || blendT <= 0.001f) {
        AnimationCore::SampleSkeletonClip(skeleton, *clipA, tA, outLocalPose);
        return;
    }

    const f32 tB = normalizedTime * std::max(clipB->durationSec, 0.001f);
    std::vector<PoseTransform> poseA;
    std::vector<PoseTransform> poseB;
    AnimationCore::SampleSkeletonClip(skeleton, *clipA, tA, poseA);
    AnimationCore::SampleSkeletonClip(skeleton, *clipB, tB, poseB);
    AnimationCore::BlendLocalPoses(poseA, poseB, blendT, outLocalPose);
}

void AnimationController::EvaluateStateMachine(
    AnimationComponent& comp,
    f32 deltaTime,
    const Skeleton& skeleton,
    const AnimationClip* clipIdle,
    const AnimationClip* clipWalk,
    const AnimationClip* clipRun,
    const AnimationClip* clipAction,
    std::vector<PoseTransform>& outLocalPose,
    std::vector<AnimationEvent>& outEvents
) {
    // 1. Resolve target state from live Animation Blueprint parameters
    const f32 walkThresh = std::max(0.1f, comp.smWalkThreshold);
    const f32 runThresh = std::max(walkThresh + 0.5f, comp.smRunThreshold);
    AnimStateId desired = comp.smDefaultState;
    if (comp.smAllowJump && (!comp.stateGroundedParam || comp.actionTrigger)) {
        desired = AnimStateId::Action;
    } else if (comp.smAllowCrouch && comp.stateCrouchingParam && comp.stateGroundedParam) {
        desired = AnimStateId::Crouch;
    } else if (comp.stateSpeedParam >= runThresh) {
        desired = AnimStateId::Run;
    } else if (comp.stateSpeedParam >= walkThresh) {
        desired = AnimStateId::Walk;
    } else {
        desired = AnimStateId::Idle;
    }

    if (desired != comp.targetState) {
        comp.targetState = desired;
        comp.transitionProgress = 0.0f;
        if (desired == AnimStateId::Action) {
            comp.timeSec = 0.0f;
            comp.actionTrigger = false;
        }
    }

    // 2. Advance transition blend
    if (comp.targetState != comp.currentState) {
        const f32 dur = std::max(comp.transitionDuration, 0.05f);
        comp.transitionProgress += deltaTime / dur;
        if (comp.transitionProgress >= 1.0f) {
            comp.transitionProgress = 1.0f;
            comp.currentState = comp.targetState;
        }
    } else {
        comp.transitionProgress = 1.0f;
    }

    // 3. Resolve primary active clip & advance playback timeline
    const AnimationClip* activeClip = nullptr;
    if (comp.targetState == AnimStateId::Action && clipAction) {
        activeClip = clipAction;
    } else if (comp.targetState == AnimStateId::Crouch) {
        // Honest behavior: no fabricated skeletal crouch clip; blend Idle/Walk based on speed
        activeClip = (comp.stateSpeedParam >= walkThresh && clipWalk) ? clipWalk : clipIdle;
    } else if (comp.stateSpeedParam >= runThresh && clipRun) {
        activeClip = clipRun;
    } else if (comp.stateSpeedParam >= walkThresh && clipWalk) {
        activeClip = clipWalk;
    } else {
        activeClip = clipIdle;
    }

    const f32 clipDur = std::max(activeClip ? activeClip->durationSec : 1.0f, 0.05f);
    const f32 prevTime = comp.timeSec;
    if (comp.playing && deltaTime > 0.0f) {
        comp.timeSec += deltaTime * Clamp(comp.playbackSpeed, 0.1f, 4.0f);
    }
    bool looped = false;
    if (comp.targetState == AnimStateId::Action && clipAction) {
        if (comp.timeSec >= clipDur) {
            comp.timeSec = clipDur;
            if (comp.stateGroundedParam) {
                comp.targetState = (comp.stateSpeedParam >= 4.2f) ? AnimStateId::Run
                    : (comp.stateSpeedParam >= 0.45f ? AnimStateId::Walk : AnimStateId::Idle);
                comp.transitionProgress = 0.0f;
            }
        }
    } else if (comp.loop && comp.timeSec >= clipDur) {
        comp.timeSec = std::fmod(comp.timeSec, clipDur);
        looped = true;
    } else if (!comp.loop) {
        comp.timeSec = Clamp(comp.timeSec, 0.0f, clipDur);
    }

    if (activeClip && comp.playing && deltaTime > 0.0f) {
        AnimationCore::CollectTriggeredEvents(*activeClip, prevTime, comp.timeSec, looped, outEvents);
    }

    // Evaluate pose
    const f32 blendAlpha = Clamp(comp.transitionProgress, 0.0f, 1.0f);
    if (comp.currentState != comp.targetState && blendAlpha < 0.999f) {
        std::vector<PoseTransform> fromPose;
        std::vector<PoseTransform> toPose;
        const AnimationClip* cFrom = (comp.currentState == AnimStateId::Action) ? clipAction
            : (comp.currentState == AnimStateId::Run ? clipRun
            : (comp.currentState == AnimStateId::Walk ? clipWalk : clipIdle));
        const AnimationClip* cTo = activeClip;
        if (cFrom) AnimationCore::SampleSkeletonClip(skeleton, *cFrom, comp.timeSec, fromPose);
        if (cTo) AnimationCore::SampleSkeletonClip(skeleton, *cTo, comp.timeSec, toPose);
        if (!fromPose.empty() && !toPose.empty()) {
            AnimationCore::BlendLocalPoses(fromPose, toPose, blendAlpha, outLocalPose);
            return;
        }
    }

    if (comp.targetState == AnimStateId::Action && clipAction) {
        AnimationCore::SampleSkeletonClip(skeleton, *clipAction, comp.timeSec, outLocalPose);
    } else if (clipIdle && clipWalk && clipRun) {
        const std::vector<BlendSpace1DSample> samples = {
            {0.0f, clipIdle->id},
            {2.2f, clipWalk->id},
            {6.0f, clipRun->id}
        };
        const std::vector<const AnimationClip*> clips = {clipIdle, clipWalk, clipRun};
        const f32 normT = std::fmod(std::max(0.0f, comp.timeSec) / clipDur, 1.0f);
        EvaluateBlendSpace1D(samples, comp.stateSpeedParam, skeleton, clips, normT, outLocalPose);
    } else if (activeClip) {
        AnimationCore::SampleSkeletonClip(skeleton, *activeClip, comp.timeSec, outLocalPose);
    }
}

} // namespace asta
