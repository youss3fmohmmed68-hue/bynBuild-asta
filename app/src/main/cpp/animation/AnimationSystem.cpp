#include "animation/AnimationSystem.h"
#include "scene/Scene.h"
#include "vehicle/VehicleTypes.h"
#include <algorithm>
#include <cctype>
#include <chrono>
#include <cmath>
#include <iomanip>
#include <sstream>

namespace asta {

static u64 HashSkeleton(const Skeleton& s) {
    std::ostringstream ss;
    ss << s.name << '|';
    for (const Bone& b : s.bones) {
        ss << b.name << ':' << b.parentIndex << ':'
           << b.bindPosition.x << ',' << b.bindPosition.y << ',' << b.bindPosition.z << ';';
    }
    return AssetManager::HashString(ss.str());
}

static u64 HashClip(const AnimationClip& c) {
    std::ostringstream ss;
    ss << c.name << '|' << c.durationSec << '|' << (c.loop ? 1 : 0)
       << '|' << (c.isObjectClip ? 1 : 0) << '|' << c.boneChannels.size() << '|' << c.objectTracks.size();
    for (const BoneChannel& ch : c.boneChannels) {
        ss << "|B:" << ch.boneName << ':' << ch.keyframes.size();
    }
    for (const ObjectTrack& tr : c.objectTracks) {
        ss << "|O:" << tr.targetName << ':' << tr.keyframes.size();
    }
    return AssetManager::HashString(ss.str());
}

static std::string SanitizeAnimPipe(const std::string& s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        if (c == '|' || c == '\n' || c == '\r' || c == ';') out.push_back('_');
        else out.push_back(c);
    }
    return out;
}

void AnimationSystem::InitializeDefaults(AssetManager* assetManager) {
    m_skeletons.clear();
    m_clips.clear();
    m_eventHistory.clear();
    m_nextSkeletonId = 1;
    m_nextClipId = 1;

    Skeleton humanoid = AnimationCore::CreateHumanoidSkeleton();
    RegisterSkeleton(humanoid, assetManager);

    RegisterClip(AnimationCore::CreateClipIdle(humanoid), assetManager);
    RegisterClip(AnimationCore::CreateClipWalk(humanoid), assetManager);
    RegisterClip(AnimationCore::CreateClipRun(humanoid), assetManager);
    RegisterClip(AnimationCore::CreateClipActionJump(humanoid), assetManager);
    RegisterClip(AnimationCore::CreateClipDoorSwing(), assetManager);
    RegisterClip(AnimationCore::CreateClipWheelSpin(), assetManager);
    RegisterClip(AnimationCore::CreateClipPatrolBob(), assetManager);
}

void AnimationSystem::Reset() {
    m_eventHistory.clear();
}

u32 AnimationSystem::RegisterSkeleton(Skeleton skel, AssetManager* assetManager) {
    skel.FinalizeBindPose();
    const u64 hash = HashSkeleton(skel);
    if (assetManager) {
        u32 existingId = 0;
        if (assetManager->FindSkeletonByHash(hash, existingId) && FindSkeleton(existingId) != nullptr) {
            return existingId;
        }
    }
    for (const Skeleton& existing : m_skeletons) {
        if (existing.contentHash == hash && existing.name == skel.name) {
            return existing.id;
        }
    }
    skel.id = m_nextSkeletonId++;
    skel.contentHash = hash;
    const u64 bytesEst = static_cast<u64>(skel.bones.size() * sizeof(Bone) + 64);
    m_skeletons.push_back(std::move(skel));
    const u32 assignedId = m_skeletons.back().id;
    if (assetManager) {
        assetManager->RegisterSkeleton(assignedId, m_skeletons.back().name, hash, bytesEst, assignedId == 1);
    }
    return assignedId;
}

u32 AnimationSystem::RegisterClip(AnimationClip clip, AssetManager* assetManager) {
    clip.durationSec = Clamp(clip.durationSec, 0.1f, 120.0f);
    const u64 hash = HashClip(clip);
    if (assetManager) {
        u32 existingId = 0;
        if (assetManager->FindClipByHash(hash, existingId) && FindClip(existingId) != nullptr) {
            return existingId;
        }
    }
    for (const AnimationClip& existing : m_clips) {
        if (existing.contentHash == hash && existing.name == clip.name) {
            return existing.id;
        }
    }
    clip.id = m_nextClipId++;
    clip.contentHash = hash;
    const u64 bytesEst = static_cast<u64>(
        clip.boneChannels.size() * sizeof(BoneChannel) +
        clip.objectTracks.size() * sizeof(ObjectTrack) + 128
    );
    m_clips.push_back(std::move(clip));
    const u32 assignedId = m_clips.back().id;
    if (assetManager) {
        assetManager->RegisterAnimationClip(assignedId, m_clips.back().name, hash, bytesEst, assignedId <= 7);
    }
    return assignedId;
}

const Skeleton* AnimationSystem::FindSkeleton(u32 id) const {
    for (const Skeleton& s : m_skeletons) {
        if (s.id == id) return &s;
    }
    return nullptr;
}

const AnimationClip* AnimationSystem::FindClip(u32 id) const {
    for (const AnimationClip& c : m_clips) {
        if (c.id == id) return &c;
    }
    return nullptr;
}

AnimationClip* AnimationSystem::FindClipMutable(u32 id) {
    for (AnimationClip& c : m_clips) {
        if (c.id == id) return &c;
    }
    return nullptr;
}

const AnimationClip* AnimationSystem::FindClipByName(const std::string& name) const {
    for (const AnimationClip& c : m_clips) {
        if (c.name == name) return &c;
    }
    return nullptr;
}

void AnimationSystem::Step(
    Scene& scene,
    f32 deltaTime,
    bool isScenePlaying,
    const VehicleStats* vehicleStats
) {
    const auto t0 = std::chrono::steady_clock::now();
    const f32 clampedDt = Clamp(deltaTime, 0.0f, 0.1f);

    u32 animatedCount = 0;
    u32 skinnedCount = 0;
    u32 activeBones = 0;

    auto& entities = scene.GetEntitiesMutable();
    // Iterate by index because EvaluateEntity does not insert/remove entities
    for (size_t i = 0; i < entities.size(); ++i) {
        Entity& e = entities[i];
        if (!e.anim.enabled && e.type != EntityType::SkinnedMesh) continue;
        if (e.type == EntityType::SkinnedMesh && !e.anim.enabled) {
            e.anim.enabled = true;
            if (e.anim.skeletonId == 0 && !m_skeletons.empty()) {
                e.anim.skeletonId = m_skeletons.front().id;
            }
            if (e.anim.clipId == 0 && !m_clips.empty()) {
                e.anim.clipId = m_clips.front().id;
            }
        }
        if (!e.anim.enabled) continue;

        ++animatedCount;
        if (e.type == EntityType::SkinnedMesh) {
            ++skinnedCount;
        }

        const bool advance = isScenePlaying || e.anim.playing;
        EvaluateEntity(scene, e, clampedDt, advance, vehicleStats);
        if (e.anim.activeBoneCount > activeBones) {
            activeBones = e.anim.activeBoneCount;
        }
    }

    const auto t1 = std::chrono::steady_clock::now();
    m_stats.animStepMs = std::chrono::duration<f32, std::milli>(t1 - t0).count();
    m_stats.animatedEntities = animatedCount;
    m_stats.skinnedMeshes = skinnedCount;
    m_stats.clipCount = static_cast<u32>(m_clips.size());
    m_stats.skeletonCount = static_cast<u32>(m_skeletons.size());
    m_stats.activeBoneCount = activeBones;
    RefreshStats(scene);
}

void AnimationSystem::EvaluateEntity(
    Scene& scene,
    Entity& entity,
    f32 deltaTime,
    bool advanceTime,
    const VehicleStats* vehicleStats
) {
    // Phase D: Vehicle-to-Animation synchronization
    if (entity.anim.bindToVehicle && vehicleStats != nullptr && vehicleStats->vehicleCount > 0) {
        const f32 vehSpeedMs = std::fabs(vehicleStats->speedKmh) / 3.6f;
        entity.anim.stateSpeedParam = Clamp(vehSpeedMs, 0.0f, 10.0f);
        if (entity.anim.useStateMachine && advanceTime) {
            entity.anim.playing = true;
        }
    }

    m_eventsScratch.clear();

    // Case 1: Skeletal Mesh Animation
    if (entity.anim.skeletonId != 0) {
        const Skeleton* skel = FindSkeleton(entity.anim.skeletonId);
        if (skel && !skel->bones.empty()) {
            const AnimationClip* clipPrimary = FindClip(entity.anim.clipId);
            if (!clipPrimary && !m_clips.empty()) clipPrimary = &m_clips.front();

            if (entity.anim.useStateMachine) {
                auto findClipByKeyword = [this](const char* kw1, const char* kw2) -> const AnimationClip* {
                    if (const AnimationClip* exact = FindClipByName(kw1)) return exact;
                    if (kw2 == nullptr) return nullptr;
                    std::string needle = kw2;
                    for (char& ch : needle) ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
                    for (const AnimationClip& c : m_clips) {
                        std::string low = c.name;
                        for (char& ch : low) ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
                        if (low.find(needle) != std::string::npos) return &c;
                    }
                    return nullptr;
                };
                const AnimationClip* cIdle = findClipByKeyword("Clip_Idle", "idle");
                const AnimationClip* cWalk = findClipByKeyword("Clip_Walk", "walk");
                const AnimationClip* cRun  = findClipByKeyword("Clip_Run", "run");
                const AnimationClip* cAct  = findClipByKeyword("Clip_ActionJump", "jump");
                if (!cIdle) cIdle = clipPrimary;

                const bool prevPlaying = entity.anim.playing;
                if (advanceTime) entity.anim.playing = true;
                AnimationController::EvaluateStateMachine(
                    entity.anim,
                    advanceTime ? deltaTime : 0.0f,
                    *skel,
                    cIdle,
                    cWalk,
                    cRun,
                    cAct,
                    m_poseBlended,
                    m_eventsScratch
                );
                if (!advanceTime) entity.anim.playing = prevPlaying;
            } else if (clipPrimary) {
                const f32 dur = std::max(clipPrimary->durationSec, 0.05f);
                const f32 prevTime = entity.anim.timeSec;
                bool looped = false;
                if (advanceTime && deltaTime > 0.0f) {
                    entity.anim.timeSec += deltaTime * Clamp(entity.anim.playbackSpeed, 0.1f, 4.0f);
                    if (entity.anim.loop && entity.anim.timeSec >= dur) {
                        entity.anim.timeSec = std::fmod(entity.anim.timeSec, dur);
                        looped = true;
                    } else if (!entity.anim.loop) {
                        entity.anim.timeSec = Clamp(entity.anim.timeSec, 0.0f, dur);
                        if (entity.anim.timeSec >= dur) {
                            entity.anim.playing = false;
                        }
                    }
                    AnimationCore::CollectTriggeredEvents(*clipPrimary, prevTime, entity.anim.timeSec, looped, m_eventsScratch);
                }

                AnimationCore::SampleSkeletonClip(*skel, *clipPrimary, entity.anim.timeSec, m_poseScratchA);
                const AnimationClip* clipSecondary = (entity.anim.secondaryClipId != 0)
                    ? FindClip(entity.anim.secondaryClipId)
                    : nullptr;
                if (clipSecondary && entity.anim.blendWeight > 0.001f) {
                    const f32 secTime = (entity.anim.timeSec / dur) * std::max(clipSecondary->durationSec, 0.05f);
                    AnimationCore::SampleSkeletonClip(*skel, *clipSecondary, secTime, m_poseScratchB);
                    AnimationCore::BlendLocalPoses(m_poseScratchA, m_poseScratchB, entity.anim.blendWeight, m_poseBlended);
                } else {
                    m_poseBlended = m_poseScratchA;
                }
            }

            if (!m_poseBlended.empty()) {
                // Non-destructive Skeleton Editor bone pose overrides
                const size_t overrideCount = std::min(m_poseBlended.size(), entity.anim.boneOverrides.size());
                for (size_t bi = 0; bi < overrideCount; ++bi) {
                    const BonePoseOverride& ov = entity.anim.boneOverrides[bi];
                    if (!ov.active) continue;
                    m_poseBlended[bi].position = m_poseBlended[bi].position + ov.posOffset;
                    const Quat qOff = Quat::FromEulerDeg(ov.rotOffsetDeg);
                    m_poseBlended[bi].rotation = (m_poseBlended[bi].rotation * qOff).Normalized();
                    m_poseBlended[bi].scale = {
                        Clamp(m_poseBlended[bi].scale.x * ov.scaleMul.x, 0.05f, 10.0f),
                        Clamp(m_poseBlended[bi].scale.y * ov.scaleMul.y, 0.05f, 10.0f),
                        Clamp(m_poseBlended[bi].scale.z * ov.scaleMul.z, 0.05f, 10.0f)
                    };
                }
                AnimationCore::ComputeSkinMatrices(
                    *skel,
                    m_poseBlended,
                    entity.anim.skinMatrices,
                    entity.anim.globalBoneMatrices,
                    entity.anim.activeBoneCount
                );
            }
        }
    }

    // Case 2: Object / Door / Wheel Keyframe Timeline Animation
    const AnimationClip* objClip = FindClip(entity.anim.clipId);
    if (objClip && !objClip->objectTracks.empty()) {
        const f32 dur = std::max(objClip->durationSec, 0.05f);
        const f32 prevTime = entity.anim.timeSec;
        bool looped = false;
        if (entity.anim.skeletonId == 0 && advanceTime && deltaTime > 0.0f) {
            entity.anim.timeSec += deltaTime * Clamp(entity.anim.playbackSpeed, 0.1f, 4.0f);
            if (entity.anim.loop && entity.anim.timeSec >= dur) {
                entity.anim.timeSec = std::fmod(entity.anim.timeSec, dur);
                looped = true;
            } else if (!entity.anim.loop) {
                entity.anim.timeSec = Clamp(entity.anim.timeSec, 0.0f, dur);
                if (entity.anim.timeSec >= dur) {
                    entity.anim.playing = false;
                }
            }
            AnimationCore::CollectTriggeredEvents(*objClip, prevTime, entity.anim.timeSec, looped, m_eventsScratch);
        }

        // Only evaluate & mutate transforms when advancing playback OR scrubbing/previewing
        if (advanceTime) {
            ApplyClipToObjectHierarchy(scene, entity, *objClip, entity.anim.timeSec);
        }
    }

    if (!m_eventsScratch.empty()) {
        for (const AnimationEvent& ev : m_eventsScratch) {
            std::string entry = entity.name + ":" + ev.name;
            entity.anim.lastEventTriggered = ev.name;
            m_eventHistory.push_back(entry);
            if (m_eventHistory.size() > 12) {
                m_eventHistory.erase(m_eventHistory.begin());
            }
        }
    }
}

void AnimationSystem::ApplyClipToObjectHierarchy(Scene& scene, Entity& rootEntity, const AnimationClip& clip, f32 timeSec) {
    const f32 dur = std::max(clip.durationSec, 0.05f);
    const f32 t = clip.loop ? std::fmod(std::max(0.0f, timeSec), dur) : Clamp(timeSec, 0.0f, dur);

    for (const ObjectTrack& track : clip.objectTracks) {
        if (track.keyframes.empty()) continue;
        PoseTransform fallback{rootEntity.transform.position, Quat::FromEulerDeg(rootEntity.transform.rotationDeg), rootEntity.transform.scale};
        const PoseTransform evaluated = AnimationCore::EvaluateKeyframes(track.keyframes, t, fallback);

        if (track.targetName.empty() || track.targetName == "Self") {
            // Do not override chassis physics transform if active vehicle driving is running unless additive is off in preview
            if (!rootEntity.vehicle.enabled || !track.additiveOffset) {
                if (track.additiveOffset) {
                    rootEntity.transform.rotationDeg = evaluated.rotation.ToEulerDeg();
                    rootEntity.transform.position.y += evaluated.position.y * 0.02f;
                } else {
                    rootEntity.transform.position = evaluated.position;
                    rootEntity.transform.rotationDeg = evaluated.rotation.ToEulerDeg();
                    rootEntity.transform.scale = evaluated.scale;
                }
                scene.MarkTransformDirty(rootEntity.id);
            }
        } else {
            // Find matching child entity (e.g. "Door_Left", "Wheel_FL")
            for (Entity& child : scene.GetEntitiesMutable()) {
                if (child.parentId == rootEntity.id && child.name == track.targetName) {
                    child.transform.position = evaluated.position;
                    child.transform.rotationDeg = evaluated.rotation.ToEulerDeg();
                    child.transform.scale = evaluated.scale;
                    scene.MarkTransformDirty(child.id);
                }
            }
        }
    }
}

void AnimationSystem::SeekEntityTime(Scene& scene, u32 entityId, f32 timeSec) {
    Entity* target = scene.FindEntity(entityId);
    if (!target) {
        for (Entity& e : scene.GetEntitiesMutable()) {
            if (e.anim.enabled || e.type == EntityType::SkinnedMesh) {
                target = &e;
                break;
            }
        }
    }
    if (!target) return;
    target->anim.enabled = true;
    target->anim.timeSec = std::max(0.0f, timeSec);
    EvaluateEntity(scene, *target, 0.0f, false, nullptr);

    // Apply object track pose immediately while scrubbing timeline in editor!
    if (const AnimationClip* clip = FindClip(target->anim.clipId)) {
        if (!clip->objectTracks.empty()) {
            ApplyClipToObjectHierarchy(scene, *target, *clip, target->anim.timeSec);
        }
    }
    scene.UpdateWorldTransforms();
    RefreshStats(scene);
}

u32 AnimationSystem::AddOrUpdateObjectKeyframe(Scene& scene, u32 entityId, f32 timeSec, AnimInterpMode interp) {
    Entity* e = scene.FindEntity(entityId);
    if (!e) return 0;

    e->anim.enabled = true;
    const f32 safeTime = Clamp(timeSec, 0.0f, 60.0f);

    AnimationClip* existing = FindClipMutable(e->anim.clipId);
    // Do not mutate built-in shared skeletal/preset clips 1..7 directly; spawn a custom editable clip
    if (!existing || existing->id <= 7 || !existing->isObjectClip) {
        AnimationClip custom;
        custom.name = "Anim_" + SanitizeAnimPipe(e->name);
        custom.durationSec = std::max(2.0f, safeTime + 0.5f);
        custom.loop = e->anim.loop;
        custom.isObjectClip = true;
        ObjectTrack tr;
        tr.targetName = "Self";
        tr.additiveOffset = false;
        tr.keyframes.push_back({
            0.0f,
            e->transform.position,
            e->transform.rotationDeg,
            e->transform.scale,
            interp
        });
        if (safeTime > 0.05f) {
            tr.keyframes.push_back({
                safeTime,
                e->transform.position,
                e->transform.rotationDeg,
                e->transform.scale,
                interp
            });
        }
        custom.objectTracks.push_back(std::move(tr));
        const u32 newId = RegisterClip(std::move(custom), nullptr);
        e->anim.clipId = newId;
        e->anim.timeSec = safeTime;
        RefreshStats(scene);
        return newId;
    }

    if (existing->objectTracks.empty()) {
        existing->objectTracks.push_back({"Self", false, {}});
    }
    auto& keys = existing->objectTracks[0].keyframes;
    bool updated = false;
    for (Keyframe& kf : keys) {
        if (std::fabs(kf.timeSec - safeTime) < 0.06f) {
            kf.position = e->transform.position;
            kf.rotationDeg = e->transform.rotationDeg;
            kf.scale = e->transform.scale;
            kf.interp = interp;
            updated = true;
            break;
        }
    }
    if (!updated) {
        keys.push_back({
            safeTime,
            e->transform.position,
            e->transform.rotationDeg,
            e->transform.scale,
            interp
        });
        std::sort(keys.begin(), keys.end(), [](const Keyframe& a, const Keyframe& b) {
            return a.timeSec < b.timeSec;
        });
    }
    if (!keys.empty()) {
        existing->durationSec = std::max(existing->durationSec, keys.back().timeSec);
    }
    e->anim.timeSec = safeTime;
    RefreshStats(scene);
    return existing->id;
}

bool AnimationSystem::RemoveObjectKeyframe(Scene& scene, u32 entityId, f32 timeSec) {
    Entity* e = scene.FindEntity(entityId);
    if (!e) return false;
    AnimationClip* clip = FindClipMutable(e->anim.clipId);
    if (!clip || clip->objectTracks.empty() || clip->id <= 7) return false;

    auto& keys = clip->objectTracks[0].keyframes;
    if (keys.size() <= 1) return false;
    auto bestIt = keys.begin();
    f32 bestDist = std::fabs(bestIt->timeSec - timeSec);
    for (auto it = keys.begin(); it != keys.end(); ++it) {
        const f32 d = std::fabs(it->timeSec - timeSec);
        if (d < bestDist) {
            bestDist = d;
            bestIt = it;
        }
    }
    if (bestDist <= 0.15f) {
        keys.erase(bestIt);
        RefreshStats(scene);
        return true;
    }
    return false;
}

bool AnimationSystem::CreateCustomClipFromPayload(const std::string& pipeSerializedClip, u32& outClipId) {
    // Format: clipName|duration|loop(0/1)|keyTime,px,py,pz,rx,ry,rz,sx,sy,sz,interp;...
    std::vector<std::string> parts;
    std::stringstream ss(pipeSerializedClip);
    std::string tok;
    while (std::getline(ss, tok, '|')) {
        parts.push_back(tok);
    }
    if (parts.size() < 4) return false;

    AnimationClip clip;
    clip.name = parts[0].empty() ? "CustomClip" : parts[0];
    clip.durationSec = Clamp(std::strtof(parts[1].c_str(), nullptr), 0.1f, 120.0f);
    clip.loop = (std::atoi(parts[2].c_str()) != 0);
    clip.isObjectClip = true;

    ObjectTrack track;
    track.targetName = "Self";
    track.additiveOffset = false;

    std::stringstream ks(parts[3]);
    std::string kTok;
    while (std::getline(ks, kTok, ';')) {
        if (kTok.empty()) continue;
        std::vector<f32> vals;
        std::stringstream vs(kTok);
        std::string num;
        while (std::getline(vs, num, ',')) {
            vals.push_back(std::strtof(num.c_str(), nullptr));
        }
        if (vals.size() >= 11) {
            Keyframe kf{};
            kf.timeSec = vals[0];
            kf.position = {vals[1], vals[2], vals[3]};
            kf.rotationDeg = {vals[4], vals[5], vals[6]};
            kf.scale = {vals[7], vals[8], vals[9]};
            const i32 m = static_cast<i32>(vals[10]);
            kf.interp = (m == 1) ? AnimInterpMode::Step : (m == 2 ? AnimInterpMode::Cubic : AnimInterpMode::Linear);
            track.keyframes.push_back(kf);
        }
    }
    if (track.keyframes.empty()) return false;
    std::sort(track.keyframes.begin(), track.keyframes.end(), [](const Keyframe& a, const Keyframe& b) {
        return a.timeSec < b.timeSec;
    });
    clip.objectTracks.push_back(std::move(track));

    // Update existing custom clip with the same name if found
    for (AnimationClip& existing : m_clips) {
        if (existing.id > 7 && existing.name == clip.name) {
            existing.durationSec = clip.durationSec;
            existing.loop = clip.loop;
            existing.objectTracks = clip.objectTracks;
            outClipId = existing.id;
            return true;
        }
    }
    outClipId = RegisterClip(std::move(clip), nullptr);
    return outClipId > 0;
}

bool AnimationSystem::RegisterBoneAnimationClipFromPayload(
    const std::string& name,
    f32 durationSec,
    bool loop,
    const std::string& boneTracksPayload,
    u32& outClipId
) {
    outClipId = 0;
    if (boneTracksPayload.empty()) return false;

    AnimationClip clip;
    clip.name = name.empty() ? "Imported_Anim" : name;
    clip.durationSec = Clamp(durationSec, 0.05f, 120.0f);
    clip.loop = loop;
    clip.isObjectClip = false;

    std::stringstream bs(boneTracksPayload);
    std::string boneEntry;
    while (std::getline(bs, boneEntry, '#')) {
        if (boneEntry.empty()) continue;
        const size_t colonPos = boneEntry.find(':');
        if (colonPos == std::string::npos) continue;
        BoneChannel ch;
        ch.boneName = boneEntry.substr(0, colonPos);
        const std::string kfsStr = boneEntry.substr(colonPos + 1);
        std::stringstream ks(kfsStr);
        std::string kTok;
        while (std::getline(ks, kTok, ';')) {
            if (kTok.empty()) continue;
            std::vector<f32> vals;
            std::stringstream vs(kTok);
            std::string num;
            while (std::getline(vs, num, ',')) {
                vals.push_back(std::strtof(num.c_str(), nullptr));
            }
            if (vals.size() >= 11) {
                Keyframe kf{};
                kf.timeSec = vals[0];
                kf.position = {vals[1], vals[2], vals[3]};
                kf.rotationDeg = {vals[4], vals[5], vals[6]};
                kf.scale = {vals[7], vals[8], vals[9]};
                const i32 m = static_cast<i32>(vals[10]);
                kf.interp = (m == 1) ? AnimInterpMode::Step : (m == 2 ? AnimInterpMode::Cubic : AnimInterpMode::Linear);
                ch.keyframes.push_back(kf);
            }
        }
        if (!ch.keyframes.empty()) {
            std::sort(ch.keyframes.begin(), ch.keyframes.end(), [](const Keyframe& a, const Keyframe& b) {
                return a.timeSec < b.timeSec;
            });
            clip.boneChannels.push_back(std::move(ch));
        }
    }

    if (clip.boneChannels.empty()) return false;
    for (AnimationClip& existing : m_clips) {
        if (existing.id > 7 && existing.name == clip.name) {
            existing.durationSec = clip.durationSec;
            existing.loop = clip.loop;
            existing.isObjectClip = false;
            existing.boneChannels = clip.boneChannels;
            outClipId = existing.id;
            return true;
        }
    }
    outClipId = RegisterClip(std::move(clip), nullptr);
    return outClipId > 0;
}

void AnimationSystem::RefreshStats(const Scene& scene) {
    u32 animatedCount = 0;
    u32 skinnedCount = 0;
    u32 activeEntityId = 0;
    const Entity* activeEnt = scene.GetSelectedEntity();
    if (activeEnt && (activeEnt->anim.enabled || activeEnt->type == EntityType::SkinnedMesh)) {
        activeEntityId = activeEnt->id;
    } else {
        for (const Entity& e : scene.GetEntities()) {
            if (e.anim.enabled || e.type == EntityType::SkinnedMesh) {
                activeEntityId = e.id;
                activeEnt = &e;
                break;
            }
        }
    }
    for (const Entity& e : scene.GetEntities()) {
        if (e.anim.enabled) ++animatedCount;
        if (e.type == EntityType::SkinnedMesh) ++skinnedCount;
    }
    m_stats.animatedEntities = animatedCount;
    m_stats.skinnedMeshes = skinnedCount;
    m_stats.clipCount = static_cast<u32>(m_clips.size());
    m_stats.skeletonCount = static_cast<u32>(m_skeletons.size());
    m_stats.activeEntityId = activeEntityId;

    if (activeEnt && activeEnt->anim.enabled) {
        m_stats.activeClipId = activeEnt->anim.clipId;
        m_stats.playheadSec = activeEnt->anim.timeSec;
        const AnimationClip* clip = FindClip(activeEnt->anim.clipId);
        m_stats.clipDurationSec = clip ? clip->durationSec : 1.0f;
        m_stats.stateId = static_cast<i32>(activeEnt->anim.currentState);
        m_stats.blendWeight = activeEnt->anim.blendWeight;
        m_stats.activeBoneCount = activeEnt->anim.activeBoneCount;
        m_stats.previewPlaying = activeEnt->anim.playing;
        m_stats.lastEventName = activeEnt->anim.lastEventTriggered;
    } else {
        m_stats.activeClipId = 0;
        m_stats.playheadSec = 0.0f;
        m_stats.clipDurationSec = 1.0f;
        m_stats.stateId = 0;
        m_stats.blendWeight = 0.0f;
        m_stats.activeBoneCount = 0;
        m_stats.previewPlaying = false;
        m_stats.lastEventName.clear();
    }
}

void AnimationSystem::BuildDebugLines(const Scene& scene, std::vector<PhysicsDebugLine>& outLines) const {
    const Vec4 boneColor{0.18f, 0.92f, 0.98f, 0.96f};
    const Vec4 jointColor{1.00f, 0.72f, 0.22f, 0.98f};
    const Vec4 pathColor{0.35f, 0.95f, 0.45f, 0.90f};

    for (const Entity& e : scene.GetEntities()) {
        if (!scene.IsEffectivelyVisible(e.id) || !e.anim.enabled) continue;
        const Mat4 entityWorld = scene.GetWorldMatrix(e.id);

        if (e.anim.skeletonId != 0 && e.anim.activeBoneCount > 0) {
            const Skeleton* skel = FindSkeleton(e.anim.skeletonId);
            if (skel) {
                const size_t n = std::min(static_cast<size_t>(e.anim.activeBoneCount), skel->bones.size());
                for (size_t i = 0; i < n; ++i) {
                    const Mat4 boneWorld = entityWorld * e.anim.globalBoneMatrices[i];
                    const Vec3 pos = boneWorld.GetTranslation();

                    const bool isSelected = (static_cast<i32>(i) == e.anim.selectedBoneIndex);
                    const Vec4 jc = isSelected ? Vec4{1.0f, 0.25f, 0.20f, 1.0f} : jointColor;
                    const Vec4 bc = isSelected ? Vec4{1.0f, 0.85f, 0.15f, 1.0f} : boneColor;

                    // Joint cross marker (enlarged when selected in Skeleton Editor)
                    const f32 r = isSelected ? 0.095f : 0.045f;
                    outLines.push_back({{pos.x - r, pos.y, pos.z}, {pos.x + r, pos.y, pos.z}, jc});
                    outLines.push_back({{pos.x, pos.y - r, pos.z}, {pos.x, pos.y + r, pos.z}, jc});
                    outLines.push_back({{pos.x, pos.y, pos.z - r}, {pos.x, pos.y, pos.z + r}, jc});

                    const i32 p = skel->bones[i].parentIndex;
                    if (p >= 0 && static_cast<size_t>(p) < n) {
                        const Mat4 parentWorld = entityWorld * e.anim.globalBoneMatrices[static_cast<size_t>(p)];
                        const Vec3 parentPos = parentWorld.GetTranslation();
                        outLines.push_back({parentPos, pos, bc});
                    }
                }
            }
        }

        // Draw object keyframe motion path if clip has >1 keyframes
        const AnimationClip* clip = FindClip(e.anim.clipId);
        if (clip && !clip->objectTracks.empty() && clip->objectTracks[0].keyframes.size() >= 2) {
            const auto& keys = clip->objectTracks[0].keyframes;
            for (size_t k = 0; k + 1 < keys.size(); ++k) {
                outLines.push_back({keys[k].position, keys[k + 1].position, pathColor});
            }
        }
    }
}

std::string AnimationSystem::GetClipsStateString() const {
    // id|name|duration|loop|isObject|boneChannels|keyframes|events
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    for (const AnimationClip& c : m_clips) {
        size_t kfCount = 0;
        for (const BoneChannel& ch : c.boneChannels) kfCount += ch.keyframes.size();
        for (const ObjectTrack& tr : c.objectTracks) kfCount += tr.keyframes.size();
        ss << c.id << '|' << SanitizeAnimPipe(c.name) << '|'
           << c.durationSec << '|' << (c.loop ? 1 : 0) << '|'
           << (c.isObjectClip ? 1 : 0) << '|' << c.boneChannels.size() << '|'
           << kfCount << '|' << c.events.size() << '\n';
    }
    return ss.str();
}

std::string AnimationSystem::GetSkeletonStateString(u32 skeletonId) const {
    const Skeleton* skel = (skeletonId != 0) ? FindSkeleton(skeletonId)
        : (m_skeletons.empty() ? nullptr : &m_skeletons.front());
    if (!skel) return "";
    // boneIndex|parentIndex|name|bx|by|bz
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    for (size_t i = 0; i < skel->bones.size(); ++i) {
        const Bone& b = skel->bones[i];
        ss << i << '|' << b.parentIndex << '|' << SanitizeAnimPipe(b.name) << '|'
           << b.bindPosition.x << '|' << b.bindPosition.y << '|' << b.bindPosition.z << '\n';
    }
    return ss.str();
}

std::string AnimationSystem::GetEntityKeyframesString(const Scene& scene, u32 entityId) const {
    const Entity* e = scene.FindEntity(entityId);
    if (!e || e->anim.clipId == 0) return "";
    const AnimationClip* clip = FindClip(e->anim.clipId);
    if (!clip) return "";
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    if (!clip->objectTracks.empty()) {
        for (const Keyframe& kf : clip->objectTracks[0].keyframes) {
            ss << kf.timeSec << '|' << static_cast<i32>(kf.interp) << '|'
               << kf.position.x << '|' << kf.position.y << '|' << kf.position.z << '|'
               << kf.rotationDeg.x << '|' << kf.rotationDeg.y << '|' << kf.rotationDeg.z << '|'
               << kf.scale.x << '|' << kf.scale.y << '|' << kf.scale.z << '\n';
        }
    } else if (!clip->boneChannels.empty()) {
        for (const Keyframe& kf : clip->boneChannels[0].keyframes) {
            ss << kf.timeSec << '|' << static_cast<i32>(kf.interp) << '|'
               << kf.position.x << '|' << kf.position.y << '|' << kf.position.z << '|'
               << kf.rotationDeg.x << '|' << kf.rotationDeg.y << '|' << kf.rotationDeg.z << '|'
               << kf.scale.x << '|' << kf.scale.y << '|' << kf.scale.z << '\n';
        }
    }
    return ss.str();
}

std::string AnimationSystem::GetRecentEventsString() const {
    std::ostringstream ss;
    for (size_t i = 0; i < m_eventHistory.size(); ++i) {
        if (i > 0) ss << " | ";
        ss << m_eventHistory[i];
    }
    return ss.str();
}

bool AnimationSystem::RunAnimationSelfTests(std::string& outReport) {
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(3);
    bool allPassed = true;
    auto check = [&](const char* name, bool cond, const std::string& detail) {
        ss << (cond ? "[PASS] " : "[FAIL] ") << name << " — " << detail << "\n";
        if (!cond) allPassed = false;
    };

    ss << "ASTA ENGINE 0.6 C++ Animation System Self-Tests\n";
    ss << "-----------------------------------------------\n";

    // Test 1: Skeleton Hierarchy & Inverse Bind Matrices
    AssetManager assets;
    AnimationSystem animSys;
    animSys.InitializeDefaults(&assets);
    const Skeleton* skel = animSys.FindSkeleton(1);
    const bool skelOk = (skel != nullptr && skel->bones.size() == 12 &&
                         skel->FindBone("Head") == 3 && skel->bones[3].parentIndex == 2);
    check("1. Bone Hierarchy & Bind Pose", skelOk,
          skel ? ("bones=" + std::to_string(skel->bones.size()) + " root=" + skel->bones[0].name) : "missing");

    // Test 2: Linear, Step, Cubic Interpolation + Quaternion SLERP
    std::vector<Keyframe> linKeys = {
        {0.0f, {0, 0, 0}, {0,   0, 0}, {1, 1, 1}, AnimInterpMode::Linear},
        {1.0f, {2, 4, 0}, {0,  90, 0}, {2, 2, 2}, AnimInterpMode::Linear},
    };
    const PoseTransform midLin = AnimationCore::EvaluateKeyframes(linKeys, 0.5f, {});
    const Vec3 midEuler = midLin.rotation.ToEulerDeg();
    const bool interpOk = std::fabs(midLin.position.x - 1.0f) < 0.01f &&
                          std::fabs(midLin.position.y - 2.0f) < 0.01f &&
                          std::fabs(midEuler.y - 45.0f) < 1.0f;
    check("2. Keyframe Interp & Quat SLERP", interpOk,
          "pos=(" + std::to_string(midLin.position.x) + "," + std::to_string(midLin.position.y) + ") rotY=" + std::to_string(midEuler.y));

    // Test 3: Skinning Matrix Palette Computation
    const AnimationClip* walk = animSys.FindClipByName("Clip_Walk");
    std::vector<PoseTransform> poseA, poseB, blended;
    std::array<Mat4, kMaxSkinBones> skinMats{};
    std::array<Mat4, kMaxSkinBones> globalMats{};
    u32 boneCount = 0;
    bool skinOk = false;
    if (skel && walk) {
        AnimationCore::SampleSkeletonClip(*skel, *walk, 0.25f, poseA);
        AnimationCore::ComputeSkinMatrices(*skel, poseA, skinMats, globalMats, boneCount);
        const f32 thighY = globalMats[8].GetTranslation().y;
        skinOk = (boneCount == 12 && std::isfinite(skinMats[8].At(0, 0)) && thighY > 0.5f);
    }
    check("3. GPU Skinning Palette", skinOk,
          "boneCount=" + std::to_string(boneCount));

    // Test 4: Clip Pose Blending
    const AnimationClip* idle = animSys.FindClipByName("Clip_Idle");
    const AnimationClip* run = animSys.FindClipByName("Clip_Run");
    bool blendOk = false;
    if (skel && idle && run) {
        AnimationCore::SampleSkeletonClip(*skel, *idle, 0.5f, poseA);
        AnimationCore::SampleSkeletonClip(*skel, *run, 0.3f, poseB);
        AnimationCore::BlendLocalPoses(poseA, poseB, 0.5f, blended);
        blendOk = (blended.size() == skel->bones.size());
    }
    check("4. Animation Pose Blending", blendOk,
          "blendedBones=" + std::to_string(blended.size()));

    // Test 5: State Machine & 1D Blend Space + Events
    bool smOk = false;
    std::string smDetail = "missing clips";
    if (skel && idle && walk && run) {
        const AnimationClip* act = animSys.FindClipByName("Clip_ActionJump");
        AnimationComponent comp{};
        comp.enabled = true;
        comp.skeletonId = skel->id;
        comp.useStateMachine = true;
        comp.playing = true;
        comp.stateSpeedParam = 5.5f; // Should transition to Run
        std::vector<AnimationEvent> events;
        for (int s = 0; s < 30; ++s) {
            AnimationController::EvaluateStateMachine(comp, 0.016f, *skel, idle, walk, run, act, blended, events);
        }
        smOk = (comp.currentState == AnimStateId::Run && !events.empty());
        smDetail = std::string("state=") + AnimationController::StateName(comp.currentState) +
                   " eventsFired=" + std::to_string(events.size());
    }
    check("5. State Machine & Blend Space", smOk, smDetail);

    // Test 6: Object Timeline Keyframing + Door/Vehicle Compatibility
    Scene testScene;
    testScene.BuildDefaultEditorScene();
    const u32 doorId = testScene.CreateEntity("TestDoor", EntityType::Cube, 0);
    if (Entity* door = testScene.FindEntity(doorId)) {
        door->transform.rotationDeg = {0.0f, 0.0f, 0.0f};
        animSys.AddOrUpdateObjectKeyframe(testScene, doorId, 0.0f, AnimInterpMode::Linear);
        door->transform.rotationDeg = {0.0f, 90.0f, 0.0f};
        animSys.AddOrUpdateObjectKeyframe(testScene, doorId, 1.0f, AnimInterpMode::Linear);
        animSys.SeekEntityTime(testScene, doorId, 0.5f);
    }
    const Entity* afterSeek = testScene.FindEntity(doorId);
    const bool objOk = (afterSeek != nullptr && afterSeek->transform.rotationDeg.y > 35.0f && afterSeek->transform.rotationDeg.y < 55.0f);
    check("6. Object Keyframe Timeline Seek", objOk,
          afterSeek ? ("rotY@0.5s=" + std::to_string(afterSeek->transform.rotationDeg.y)) : "missing");

    // Test 7: AssetManager Deduplication for Clips & Skeletons
    const u32 dupSkel = animSys.RegisterSkeleton(AnimationCore::CreateHumanoidSkeleton(), &assets);
    const bool assetOk = (dupSkel == 1 && assets.GetCacheHits() >= 1);
    check("7. AssetManager Animation Cache", assetOk,
          "dupId=" + std::to_string(dupSkel) + " cacheHits=" + std::to_string(assets.GetCacheHits()));

    ss << "Summary: " << (allPassed ? "ALL 7 ANIMATION TESTS PASSED" : "SOME TESTS FAILED") << "\n";
    outReport = ss.str();
    return allPassed;
}

void AnimationSystem::SetEntitySelectedBone(Scene& scene, u32 entityId, i32 boneIndex) {
    Entity* e = scene.FindEntity(entityId);
    if (!e) return;
    if (boneIndex < -1 || boneIndex >= static_cast<i32>(kMaxSkinBones)) return;
    e->anim.selectedBoneIndex = boneIndex;
}

bool AnimationSystem::SetEntityBoneOverride(
    Scene& scene, u32 entityId, i32 boneIndex,
    const Vec3& posOffset, const Vec3& rotOffsetDeg, const Vec3& scaleMul
) {
    Entity* e = scene.FindEntity(entityId);
    if (!e || boneIndex < 0 || boneIndex >= static_cast<i32>(kMaxSkinBones)) return false;
    BonePoseOverride& ov = e->anim.boneOverrides[static_cast<size_t>(boneIndex)];
    ov.posOffset = posOffset;
    ov.rotOffsetDeg = rotOffsetDeg;
    ov.scaleMul = {
        Clamp(scaleMul.x, 0.05f, 10.0f),
        Clamp(scaleMul.y, 0.05f, 10.0f),
        Clamp(scaleMul.z, 0.05f, 10.0f)
    };
    ov.active = (std::fabs(posOffset.x) > 1e-4f || std::fabs(posOffset.y) > 1e-4f || std::fabs(posOffset.z) > 1e-4f ||
                 std::fabs(rotOffsetDeg.x) > 1e-3f || std::fabs(rotOffsetDeg.y) > 1e-3f || std::fabs(rotOffsetDeg.z) > 1e-3f ||
                 std::fabs(ov.scaleMul.x - 1.0f) > 1e-3f || std::fabs(ov.scaleMul.y - 1.0f) > 1e-3f || std::fabs(ov.scaleMul.z - 1.0f) > 1e-3f);
    e->anim.selectedBoneIndex = boneIndex;
    return true;
}

void AnimationSystem::ResetEntityBoneOverrides(Scene& scene, u32 entityId) {
    Entity* e = scene.FindEntity(entityId);
    if (!e) return;
    for (BonePoseOverride& ov : e->anim.boneOverrides) {
        ov = BonePoseOverride{};
    }
}

void AnimationSystem::SetEntityStateMachineConfig(
    Scene& scene, u32 entityId,
    f32 walkThresh, f32 runThresh, f32 transitionDur,
    bool allowJump, bool allowCrouch, i32 defaultState
) {
    Entity* e = scene.FindEntity(entityId);
    if (!e) return;
    e->anim.smWalkThreshold = Clamp(walkThresh, 0.1f, 8.0f);
    e->anim.smRunThreshold = Clamp(std::max(runThresh, e->anim.smWalkThreshold + 0.5f), 0.8f, 15.0f);
    e->anim.transitionDuration = Clamp(transitionDur, 0.05f, 2.0f);
    e->anim.smAllowJump = allowJump;
    e->anim.smAllowCrouch = allowCrouch;
    switch (defaultState) {
        case 1: e->anim.smDefaultState = AnimStateId::Walk; break;
        case 2: e->anim.smDefaultState = AnimStateId::Run; break;
        case 3: e->anim.smDefaultState = AnimStateId::Action; break;
        case 4: e->anim.smDefaultState = AnimStateId::Crouch; break;
        default: e->anim.smDefaultState = AnimStateId::Idle; break;
    }
}

u32 AnimationSystem::RegisterSkeletonFromPayload(const std::string& name, const std::string& pipePayload, AssetManager* assetManager) {
    // Format per line/semicolon: boneName,parentIdx,px,py,pz,rx,ry,rz,sx,sy,sz
    Skeleton skel;
    skel.name = name.empty() ? "Imported_Skeleton" : SanitizeAnimPipe(name);

    std::stringstream ss(pipePayload);
    std::string tok;
    while (std::getline(ss, tok, ';')) {
        if (tok.empty()) continue;
        std::vector<std::string> fields;
        std::stringstream fs(tok);
        std::string f;
        while (std::getline(fs, f, ',')) {
            fields.push_back(f);
        }
        if (fields.size() >= 11 && skel.bones.size() < kMaxSkinBones) {
            Bone b;
            b.name = fields[0].empty() ? ("Bone_" + std::to_string(skel.bones.size())) : fields[0];
            b.parentIndex = std::atoi(fields[1].c_str());
            if (b.parentIndex >= static_cast<i32>(skel.bones.size())) b.parentIndex = -1;
            b.bindPosition = {
                std::strtof(fields[2].c_str(), nullptr),
                std::strtof(fields[3].c_str(), nullptr),
                std::strtof(fields[4].c_str(), nullptr)
            };
            b.bindRotationDeg = {
                std::strtof(fields[5].c_str(), nullptr),
                std::strtof(fields[6].c_str(), nullptr),
                std::strtof(fields[7].c_str(), nullptr)
            };
            b.bindScale = {
                std::max(0.01f, std::strtof(fields[8].c_str(), nullptr)),
                std::max(0.01f, std::strtof(fields[9].c_str(), nullptr)),
                std::max(0.01f, std::strtof(fields[10].c_str(), nullptr))
            };
            skel.bones.push_back(std::move(b));
        }
    }
    if (skel.bones.empty()) return 0;
    return RegisterSkeleton(std::move(skel), assetManager);
}

std::string AnimationSystem::RetargetAnimationClip(
    u32 srcSkeletonId, u32 dstSkeletonId, u32 srcClipId,
    const std::string& newClipName, const std::string& boneMapPayload,
    u32& outClipId
) {
    outClipId = 0;
    const Skeleton* srcSkel = FindSkeleton(srcSkeletonId);
    const Skeleton* dstSkel = FindSkeleton(dstSkeletonId);
    const AnimationClip* srcClip = FindClip(srcClipId);
    if (!srcSkel || !dstSkel || !srcClip) {
        return "ERROR: Missing source skeleton, target skeleton, or clip.";
    }
    if (srcClip->boneChannels.empty()) {
        return "ERROR: Selected clip has no skeletal bone channels to retarget.";
    }

    // Parse explicit mapping "srcBone=dstBone;..."
    std::unordered_map<std::string, std::string> mapLookup;
    std::stringstream ms(boneMapPayload);
    std::string pairTok;
    while (std::getline(ms, pairTok, ';')) {
        const size_t eq = pairTok.find('=');
        if (eq != std::string::npos && eq > 0 && eq + 1 < pairTok.size()) {
            mapLookup[pairTok.substr(0, eq)] = pairTok.substr(eq + 1);
        }
    }

    AnimationClip dstClip;
    dstClip.name = newClipName.empty() ? (srcClip->name + "_Retargeted") : SanitizeAnimPipe(newClipName);
    dstClip.durationSec = srcClip->durationSec;
    dstClip.loop = srcClip->loop;
    dstClip.isObjectClip = false;
    dstClip.events = srcClip->events;

    u32 mappedCount = 0;
    u32 missingCount = 0;
    for (const BoneChannel& ch : srcClip->boneChannels) {
        std::string targetName = ch.boneName;
        auto it = mapLookup.find(ch.boneName);
        if (it != mapLookup.end()) {
            targetName = it->second;
        }
        const i32 dstIdx = dstSkel->FindBone(targetName);
        if (dstIdx >= 0) {
            BoneChannel mappedCh = ch;
            mappedCh.boneName = targetName;
            mappedCh.boneIndexHint = dstIdx;
            dstClip.boneChannels.push_back(std::move(mappedCh));
            ++mappedCount;
        } else {
            ++missingCount;
        }
    }
    if (mappedCount == 0) {
        return "ERROR: Zero compatible bones found between '" + srcSkel->name + "' and '" + dstSkel->name + "'.";
    }
    outClipId = RegisterClip(std::move(dstClip), nullptr);
    std::ostringstream ss;
    ss << "OK: Retargeted clip id=" << outClipId
       << " mapped=" << mappedCount
       << " missing=" << missingCount;
    return ss.str();
}

std::string AnimationSystem::GetSkeletonsListString() const {
    std::ostringstream ss;
    for (size_t i = 0; i < m_skeletons.size(); ++i) {
        if (i > 0) ss << ';';
        const Skeleton& s = m_skeletons[i];
        ss << s.id << '|' << SanitizeAnimPipe(s.name) << '|' << s.bones.size();
    }
    return ss.str();
}

} // namespace asta
