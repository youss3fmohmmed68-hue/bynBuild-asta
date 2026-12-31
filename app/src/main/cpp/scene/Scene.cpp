#include "scene/Scene.h"
#include "animation/AnimationSystem.h"
#include "vehicle/VehiclePhysics.h"
#include <algorithm>
#include <cmath>

namespace asta {

void Scene::ResetEnvironmentDefaults() {
    m_ambientColor = {0.58f, 0.72f, 0.90f};
    m_ambientIntensity = 0.62f;
    m_skySettings = SkyAtmosphereSettings{};
    m_cloudSettings = VolumetricCloudSettings{};
    m_fogSettings = HeightFogSettings{};
}

void Scene::BuildDefaultEditorScene() {
    Clear();
    ResetEnvironmentDefaults();
    m_allowFallbackEnvironment = false;

    // UE5 Lighting & Atmosphere Folder matching the reference scene
    const u32 lightGroupId = CreateEntity("Lighting", EntityType::Group, 0);

    // Primary Sun / Directional Light (ahead behind horizon-left casting warm sunlit sheen across floor)
    const u32 dirLightId = CreateEntity("DirectionalLight", EntityType::DirectionalLight, lightGroupId);
    if (Entity* dir = FindEntity(dirLightId)) {
        dir->transform.position = {0.0f, 3.35f, -3.5f};
        dir->transform.rotationDeg = {-26.0f, 166.0f, 0.0f};
        dir->light.color = {1.0f, 0.97f, 0.92f};
        dir->light.intensity = 4.5f;
        dir->light.castShadows = true;
    }

    const u32 fogId = CreateEntity("ExponentialHeightFog", EntityType::ExponentialHeightFog, lightGroupId);
    if (Entity* fog = FindEntity(fogId)) {
        fog->transform.position = {0.0f, 2.25f, -2.5f};
    }

    const u32 skyAtmoId = CreateEntity("SkyAtmosphere", EntityType::SkyAtmosphere, lightGroupId);
    if (Entity* atmo = FindEntity(skyAtmoId)) {
        atmo->transform.position = {0.0f, 4.10f, -2.5f};
    }

    const u32 skyLightId = CreateEntity("SkyLight", EntityType::SkyLight, lightGroupId);
    if (Entity* sl = FindEntity(skyLightId)) {
        sl->transform.position = {0.0f, 3.65f, -2.5f};
        sl->light.color = {0.62f, 0.77f, 0.96f};
        sl->light.intensity = 0.68f;
    }

    const u32 cloudId = CreateEntity("VolumetricCloud", EntityType::VolumetricCloud, lightGroupId);
    if (Entity* cloud = FindEntity(cloudId)) {
        cloud->transform.position = {0.0f, 4.65f, -2.5f};
    }

    // Vast horizon-spanning prototype checkered Floor
    const u32 floorId = CreateEntity("Floor", EntityType::Plane, 0);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {140.0f, 1.0f, 140.0f};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
    }

    // PlayerStart spawn marker in viewport center
    const u32 startId = CreateEntity("PlayerStart", EntityType::PlayerStart, 0);
    if (Entity* ps = FindEntity(startId)) {
        ps->transform.position = {0.0f, 0.90f, 0.0f};
    }

    m_selectedEntityId = startId;
    m_selectedIds = {startId};
}

void Scene::BuildGraphicsValidationScene() {
    Clear();
    m_allowFallbackEnvironment = true;

    const u32 envGroup = CreateEntity("Validation_Env", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Shadow_Floor", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {1.35f, 1.0f, 1.35f};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
    }

    const u32 pbrGroup = CreateEntity("PBR_Matrix", EntityType::Group, 0);
    // Row 1: Metallic / Roughness spheres (materials 1, 2, 5, 6, 4)
    const u32 sphereMats[5] = {6, 1, 4, 2, 5};
    const char* sphereNames[5] = {
        "Sphere_MatteClay", "Sphere_SlatePBR", "Sphere_EmissiveCyan",
        "Sphere_BrushedSteel", "Sphere_GoldAlloy"
    };
    u32 firstSelectId = 0;
    for (i32 i = 0; i < 5; ++i) {
        const u32 id = CreateEntity(sphereNames[i], EntityType::Sphere, pbrGroup);
        if (Entity* e = FindEntity(id)) {
            e->transform.position = {-3.6f + static_cast<f32>(i) * 1.8f, 0.85f, -1.6f};
            e->materialId = sphereMats[i];
            e->castShadows = true;
            e->receiveShadows = true;
            if (i == 2) firstSelectId = id;
        }
    }

    // Row 2: Normal-mapped Cube + Cylinder + Cone + Roughness blocks
    const u32 normCube = CreateEntity("NormalMap_BrickCube", EntityType::Cube, pbrGroup);
    if (Entity* e = FindEntity(normCube)) {
        e->transform.position = {0.0f, 0.95f, 1.1f};
        e->transform.rotationDeg = {0.0f, -22.0f, 0.0f};
        e->materialId = 7; // Assigned normal-mapped validation material in Engine::LoadValidationScene
        e->autoRotate = true;
        e->autoRotateSpeedDegPerSec = {0.0f, 18.0f, 0.0f};
        firstSelectId = normCube;
    }

    const u32 cylL = CreateEntity("Metal_Cylinder", EntityType::Cylinder, pbrGroup);
    if (Entity* e = FindEntity(cylL)) {
        e->transform.position = {-2.2f, 0.78f, 1.2f};
        e->materialId = 5;
    }

    const u32 coneR = CreateEntity("Rough_Cone", EntityType::Cone, pbrGroup);
    if (Entity* e = FindEntity(coneR)) {
        e->transform.position = {2.2f, 0.82f, 1.2f};
        e->materialId = 6;
    }

    const u32 lightGroup = CreateEntity("Validation_Lights", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {4.5f, 7.0f, 4.5f};
        d->transform.rotationDeg = {-50.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.5f;
        d->light.castShadows = true;
    }

    const u32 ptWarm = CreateEntity("Point_WarmAmber", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptWarm)) {
        p->transform.position = {-3.2f, 2.2f, 1.8f};
        p->light.color = {1.0f, 0.62f, 0.28f};
        p->light.intensity = 7.5f;
        p->light.range = 11.0f;
    }

    const u32 ptCool = CreateEntity("Point_CoolBlue", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptCool)) {
        p->transform.position = {3.2f, 2.2f, 1.8f};
        p->light.color = {0.28f, 0.72f, 1.0f};
        p->light.intensity = 7.5f;
        p->light.range = 11.0f;
    }

    const u32 sp1 = CreateEntity("Spot_RimMagenta", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp1)) {
        s->transform.position = {-2.8f, 3.4f, -3.2f};
        s->transform.rotationDeg = {-42.0f, 145.0f, 0.0f};
        s->light.color = {0.95f, 0.35f, 0.72f};
        s->light.intensity = 11.0f;
        s->light.range = 13.0f;
        s->light.innerConeDeg = 16.0f;
        s->light.outerConeDeg = 38.0f;
    }

    const u32 sp2 = CreateEntity("Spot_RimEmerald", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp2)) {
        s->transform.position = {2.8f, 3.4f, -3.2f};
        s->transform.rotationDeg = {-42.0f, -145.0f, 0.0f};
        s->light.color = {0.26f, 0.92f, 0.62f};
        s->light.intensity = 11.0f;
        s->light.range = 13.0f;
        s->light.innerConeDeg = 16.0f;
        s->light.outerConeDeg = 38.0f;
    }

    m_selectedEntityId = firstSelectId;
}

void Scene::BuildPhysicsValidationScene() {
    Clear();
    m_allowFallbackEnvironment = true;

    const u32 envGroup = CreateEntity("Physics_Environment", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Physics_Ground", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {1.5f, 1.0f, 1.5f};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
        floor->physics.enabled = true;
        floor->physics.isStatic = true;
        floor->physics.gravityEnabled = false;
        floor->physics.collisionEnabled = true;
        floor->physics.shape = CollisionShape::AABB;
        floor->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    // Static platform / obstacle block
    const u32 platformId = CreateEntity("Static_ObstacleBox", EntityType::Cube, envGroup);
    if (Entity* plat = FindEntity(platformId)) {
        plat->transform.position = {-1.8f, 0.55f, 0.0f};
        plat->transform.rotationDeg = {0.0f, 15.0f, -12.0f};
        plat->transform.scale = {1.8f, 0.55f, 1.6f};
        plat->materialId = 2; // M_BrushedSteel
        plat->physics.enabled = true;
        plat->physics.isStatic = true;
        plat->physics.gravityEnabled = false;
        plat->physics.collisionEnabled = true;
        plat->physics.shape = CollisionShape::Box;
        plat->physics.mass = 0.0f;
        plat->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    const u32 actorsGroup = CreateEntity("Rigid_Bodies", EntityType::Group, 0);

    // Stacked falling cubes (OBB collision + gravity + angular impulse)
    u32 heroCubeId = 0;
    for (i32 i = 0; i < 3; ++i) {
        const u32 id = CreateEntity("Dyn_Cube_" + std::to_string(i + 1), EntityType::Cube, actorsGroup);
        if (Entity* c = FindEntity(id)) {
            c->transform.position = {static_cast<f32>(i) * 0.28f - 0.1f, 2.4f + static_cast<f32>(i) * 1.9f, 0.0f};
            c->transform.rotationDeg = {0.0f, static_cast<f32>(i * 18), 0.0f};
            c->transform.scale = {0.9f, 0.9f, 0.9f};
            c->materialId = (i % 2 == 0) ? 1 : 5;
            c->physics.enabled = true;
            c->physics.mass = 2.0f + static_cast<f32>(i) * 0.5f;
            c->physics.gravityEnabled = true;
            c->physics.isStatic = false;
            c->physics.isKinematic = false;
            c->physics.collisionEnabled = true;
            c->physics.shape = CollisionShape::Box;
            c->physics.restitution = 0.28f;
            c->physics.collisionLayer = CollisionLayers::DynamicBody;
            if (i == 0) heroCubeId = id;
        }
    }

    // Bouncy Sphere hitting the tilted static box
    const u32 sphereA = CreateEntity("Dyn_BouncySphere", EntityType::Sphere, actorsGroup);
    if (Entity* s = FindEntity(sphereA)) {
        s->transform.position = {-1.85f, 3.8f, 0.1f};
        s->transform.scale = {0.85f, 0.85f, 0.85f};
        s->materialId = 4; // M_EmissiveCyan
        s->physics.enabled = true;
        s->physics.mass = 1.4f;
        s->physics.gravityEnabled = true;
        s->physics.collisionEnabled = true;
        s->physics.shape = CollisionShape::Sphere;
        s->physics.restitution = 0.62f;
        s->physics.collisionLayer = CollisionLayers::DynamicBody;
    }

    // Heavy AABB Sphere/Block pair on right side
    const u32 sphereB = CreateEntity("Dyn_HeavySphere", EntityType::Sphere, actorsGroup);
    if (Entity* s = FindEntity(sphereB)) {
        s->transform.position = {2.1f, 3.2f, -0.3f};
        s->transform.scale = {1.0f, 1.0f, 1.0f};
        s->materialId = 5; // M_GoldAlloy
        s->physics.enabled = true;
        s->physics.mass = 5.0f;
        s->physics.gravityEnabled = true;
        s->physics.collisionEnabled = true;
        s->physics.shape = CollisionShape::Sphere;
        s->physics.restitution = 0.35f;
        s->physics.collisionLayer = CollisionLayers::DynamicBody;
    }

    const u32 aabbCrate = CreateEntity("Dyn_AabbCrate", EntityType::Cube, actorsGroup);
    if (Entity* b = FindEntity(aabbCrate)) {
        b->transform.position = {2.15f, 1.2f, -0.3f};
        b->transform.scale = {1.0f, 1.0f, 1.0f};
        b->materialId = 6; // M_MatteClay
        b->physics.enabled = true;
        b->physics.mass = 2.5f;
        b->physics.gravityEnabled = true;
        b->physics.collisionEnabled = true;
        b->physics.shape = CollisionShape::AABB;
        b->physics.restitution = 0.15f;
        b->physics.collisionLayer = CollisionLayers::DynamicBody;
    }

    // Lighting
    const u32 lightGroup = CreateEntity("Lighting", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {5.0f, 8.0f, 5.0f};
        d->transform.rotationDeg = {-50.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.5f;
        d->light.castShadows = true;
    }
    const u32 ptId = CreateEntity("Warm_FillLight", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptId)) {
        p->transform.position = {-2.6f, 3.2f, 2.4f};
        p->light.color = {1.0f, 0.72f, 0.42f};
        p->light.intensity = 7.0f;
        p->light.range = 14.0f;
    }

    m_selectedEntityId = heroCubeId;
}

void Scene::BuildVehicleValidationScene() {
    Clear();
    m_allowFallbackEnvironment = true;

    const u32 envGroup = CreateEntity("Driving_Arena", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Driving_Floor", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {4.2f, 1.0f, 4.2f}; // 58.8m x 58.8m track
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
        floor->physics.enabled = true;
        floor->physics.isStatic = true;
        floor->physics.gravityEnabled = false;
        floor->physics.collisionEnabled = true;
        floor->physics.shape = CollisionShape::AABB;
        floor->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    // Wide inclined ramp for climbing & suspension compression testing
    const u32 rampId = CreateEntity("Drive_Ramp", EntityType::Cube, envGroup);
    if (Entity* ramp = FindEntity(rampId)) {
        ramp->transform.position = {0.0f, 0.14f, -9.5f};
        ramp->transform.rotationDeg = {-10.0f, 0.0f, 0.0f};
        ramp->transform.scale = {3.2f, 0.35f, 3.8f};
        ramp->materialId = 2; // M_BrushedSteel
        ramp->physics.enabled = true;
        ramp->physics.isStatic = true;
        ramp->physics.gravityEnabled = false;
        ramp->physics.collisionEnabled = true;
        ramp->physics.shape = CollisionShape::Box;
        ramp->physics.mass = 0.0f;
        ramp->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    // Low speed bumps for front/rear independent suspension testing
    const u32 bump1 = CreateEntity("Speed_Bump_1", EntityType::Cube, envGroup);
    if (Entity* b = FindEntity(bump1)) {
        b->transform.position = {0.0f, 0.08f, -2.5f};
        b->transform.scale = {3.6f, 0.18f, 0.55f};
        b->materialId = 5; // M_GoldAlloy
        b->physics.enabled = true;
        b->physics.isStatic = true;
        b->physics.gravityEnabled = false;
        b->physics.collisionEnabled = true;
        b->physics.shape = CollisionShape::Box;
        b->physics.mass = 0.0f;
        b->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    const u32 bump2 = CreateEntity("Speed_Bump_2", EntityType::Cube, envGroup);
    if (Entity* b = FindEntity(bump2)) {
        b->transform.position = {-4.2f, 0.08f, -5.5f};
        b->transform.rotationDeg = {0.0f, 22.0f, 0.0f};
        b->transform.scale = {3.0f, 0.20f, 0.55f};
        b->materialId = 5;
        b->physics.enabled = true;
        b->physics.isStatic = true;
        b->physics.gravityEnabled = false;
        b->physics.collisionEnabled = true;
        b->physics.shape = CollisionShape::Box;
        b->physics.mass = 0.0f;
        b->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    // Dynamic obstacle crates for bumper impact testing
    const u32 obstaclesGroup = CreateEntity("Track_Obstacles", EntityType::Group, 0);
    const f32 crateX[3] = {-3.2f, 3.2f, 4.8f};
    const f32 crateZ[3] = {-1.2f, -4.5f, 1.5f};
    for (i32 i = 0; i < 3; ++i) {
        const u32 cid = CreateEntity("Track_Crate_" + std::to_string(i + 1), EntityType::Cube, obstaclesGroup);
        if (Entity* c = FindEntity(cid)) {
            c->transform.position = {crateX[i], 0.75f, crateZ[i]};
            c->transform.scale = {0.72f, 0.72f, 0.72f};
            c->materialId = (i % 2 == 0) ? 6 : 5;
            c->physics.enabled = true;
            c->physics.mass = 18.0f;
            c->physics.gravityEnabled = true;
            c->physics.collisionEnabled = true;
            c->physics.shape = CollisionShape::Box;
            c->physics.restitution = 0.2f;
            c->physics.collisionLayer = CollisionLayers::DynamicBody;
        }
    }

    // Hero Drivable SUV/Minibus Prototype
    const u32 vehiclesGroup = CreateEntity("Vehicles", EntityType::Group, 0);
    const u32 carId = CreateVehicleActor("ASTA_TestVehicle", vehiclesGroup);
    if (Entity* car = FindEntity(carId)) {
        car->transform.position = {0.0f, 0.88f, 4.5f};
        car->transformDirty = true;
    }

    // Lighting
    const u32 lightGroup = CreateEntity("Lighting", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {7.0f, 12.0f, 7.0f};
        d->transform.rotationDeg = {-52.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.6f;
        d->light.castShadows = true;
    }
    const u32 ptId = CreateEntity("Track_FillLight", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptId)) {
        p->transform.position = {0.0f, 4.5f, 2.0f};
        p->light.color = {0.42f, 0.78f, 1.0f};
        p->light.intensity = 9.0f;
        p->light.range = 24.0f;
    }

    MarkAllTransformsDirty();
    UpdateWorldTransforms();
    VehiclePhysicsSystem tmp;
    tmp.SyncVisualWheels(*this);
    m_selectedEntityId = carId;
}

void Scene::BuildAnimationValidationScene(AnimationSystem& animSys) {
    Clear();
    m_allowFallbackEnvironment = true;

    const u32 envGroup = CreateEntity("Animation_Arena", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Stage_Floor", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {2.2f, 1.0f, 2.2f};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
        floor->physics.enabled = true;
        floor->physics.isStatic = true;
        floor->physics.gravityEnabled = false;
        floor->physics.collisionEnabled = true;
        floor->physics.shape = CollisionShape::AABB;
        floor->physics.collisionLayer = CollisionLayers::StaticWorld;
    }

    const u32 actorsGroup = CreateEntity("Animated_Actors", EntityType::Group, 0);

    // 1. Primary GPU-Skinned 12-bone Humanoid driven by State Machine + 1D Blend Space
    const u32 heroId = CreateSkinnedCharacterActor("SkinnedHumanoid_Hero", actorsGroup);
    if (Entity* hero = FindEntity(heroId)) {
        hero->transform.position = {-1.8f, 0.0f, 0.4f};
        hero->transform.rotationDeg = {0.0f, 18.0f, 0.0f};
        hero->materialId = 1;
        hero->anim.enabled = true;
        hero->anim.skeletonId = 1;
        const AnimationClip* walkClip = animSys.FindClipByName("Clip_Walk");
        hero->anim.clipId = walkClip ? walkClip->id : 2u;
        hero->anim.useStateMachine = true;
        hero->anim.stateSpeedParam = 2.2f; // Walks by default in Blend Space
        hero->anim.playing = true;
        hero->anim.loop = true;
    }

    // 2. Object Animation: Hinged Door opening and closing smoothly
    const u32 doorId = CreateEntity("Hinged_SecurityDoor", EntityType::Cube, actorsGroup);
    if (Entity* door = FindEntity(doorId)) {
        door->transform.position = {1.8f, 0.85f, -1.4f};
        door->transform.scale = {0.16f, 1.25f, 0.90f};
        door->materialId = 5; // M_GoldAlloy
        const AnimationClip* doorClip = animSys.FindClipByName("Anim_DoorSwing");
        door->anim.enabled = true;
        door->anim.skeletonId = 0;
        door->anim.clipId = doorClip ? doorClip->id : 5u;
        door->anim.playing = true;
        door->anim.loop = true;
    }

    // 3. Object Animation: Spinning Mechanical Rotor Wheel
    const u32 wheelId = CreateEntity("Animated_RotorWheel", EntityType::Cylinder, actorsGroup);
    if (Entity* wheel = FindEntity(wheelId)) {
        wheel->transform.position = {2.5f, 0.85f, 1.1f};
        wheel->transform.rotationDeg = {0.0f, 0.0f, 90.0f};
        wheel->transform.scale = {0.82f, 0.25f, 0.82f};
        wheel->materialId = 2; // M_BrushedSteel
        const AnimationClip* wheelClip = animSys.FindClipByName("Anim_WheelSpin");
        wheel->anim.enabled = true;
        wheel->anim.skeletonId = 0;
        wheel->anim.clipId = wheelClip ? wheelClip->id : 6u;
        wheel->anim.playing = true;
        wheel->anim.loop = true;
    }

    // 4. Object Animation: Patrol Supply Crate with Cubic Keyframe Interpolation
    const u32 crateId = CreateEntity("Patrol_SupplyCrate", EntityType::Cube, actorsGroup);
    if (Entity* crate = FindEntity(crateId)) {
        crate->transform.position = {-0.2f, 0.72f, -2.2f};
        crate->transform.scale = {0.72f, 0.72f, 0.72f};
        crate->materialId = 4; // M_EmissiveCyan
        const AnimationClip* patrolClip = animSys.FindClipByName("Anim_PatrolBob");
        crate->anim.enabled = true;
        crate->anim.skeletonId = 0;
        crate->anim.clipId = patrolClip ? patrolClip->id : 7u;
        crate->anim.playing = true;
        crate->anim.loop = true;
    }

    // 5. Vehicle + Linked Escort Character (speed drives State Machine Idle -> Walk -> Run)
    const u32 vehId = CreateVehicleActor("ASTA_AnimVehicle", actorsGroup);
    if (Entity* car = FindEntity(vehId)) {
        car->transform.position = {0.2f, 0.88f, 3.6f};
        car->transformDirty = true;
    }
    const u32 escortId = CreateSkinnedCharacterActor("Escort_Runner", actorsGroup);
    if (Entity* escort = FindEntity(escortId)) {
        escort->transform.position = {2.1f, 0.0f, 3.4f};
        escort->transform.rotationDeg = {0.0f, -15.0f, 0.0f};
        escort->materialId = 4;
        escort->anim.enabled = true;
        escort->anim.skeletonId = 1;
        escort->anim.useStateMachine = true;
        escort->anim.bindToVehicle = true;
        escort->anim.playing = true;
        escort->anim.loop = true;
    }

    // 3-Point Studio PBR Lighting
    const u32 lightGroup = CreateEntity("Lighting", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {6.0f, 10.0f, 6.0f};
        d->transform.rotationDeg = {-50.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.6f;
        d->light.castShadows = true;
    }
    const u32 ptWarm = CreateEntity("Warm_FillLight", EntityType::PointLight, lightGroup);
    if (Entity* p = FindEntity(ptWarm)) {
        p->transform.position = {-3.5f, 3.2f, 2.2f};
        p->light.color = {1.0f, 0.70f, 0.36f};
        p->light.intensity = 8.0f;
        p->light.range = 16.0f;
    }
    const u32 spotCool = CreateEntity("Cool_RimSpot", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(spotCool)) {
        s->transform.position = {3.2f, 4.0f, -3.2f};
        s->transform.rotationDeg = {-45.0f, -135.0f, 0.0f};
        s->light.color = {0.34f, 0.82f, 1.0f};
        s->light.intensity = 12.0f;
        s->light.range = 18.0f;
        s->light.innerConeDeg = 18.0f;
        s->light.outerConeDeg = 42.0f;
    }

    MarkAllTransformsDirty();
    UpdateWorldTransforms();
    VehiclePhysicsSystem tmpVeh;
    tmpVeh.SyncVisualWheels(*this);
    animSys.Step(*this, 0.0f, false, nullptr);
    m_selectedEntityId = heroId;
}

void Scene::BuildStressTestScene(i32 targetMeshCount) {
    Clear();
    m_allowFallbackEnvironment = true;
    const i32 count = Clamp(targetMeshCount, 1, 1500);

    const u32 envGroup = CreateEntity("Stress_Env", EntityType::Group, 0);
    const u32 floorId = CreateEntity("Stress_Floor", EntityType::Plane, envGroup);
    if (Entity* floor = FindEntity(floorId)) {
        const f32 floorScale = Clamp(static_cast<f32>(std::sqrt(static_cast<f32>(count))) * 0.24f, 1.4f, 6.0f);
        floor->transform.position = {0.0f, 0.0f, 0.0f};
        floor->transform.scale = {floorScale, 1.0f, floorScale};
        floor->materialId = 3; // M_FloorGrid
        floor->castShadows = false;
        floor->receiveShadows = true;
    }

    const u32 actorsGroup = CreateEntity("Stress_Actors", EntityType::Group, 0);
    m_entities.reserve(static_cast<size_t>(count) + 12);

    const i32 cols = std::max(1, static_cast<i32>(std::ceil(std::sqrt(static_cast<f32>(count)))));
    const i32 rows = std::max(1, (count + cols - 1) / cols);
    const f32 spacing = 2.05f;
    const f32 halfW = static_cast<f32>(cols - 1) * spacing * 0.5f;
    const f32 halfD = static_cast<f32>(rows - 1) * spacing * 0.5f;

    const EntityType types[4] = {
        EntityType::Cube, EntityType::Sphere, EntityType::Cylinder, EntityType::Cone
    };
    // Mix matte, slate, emissive, brushed steel, gold alloy, and normal-mapped brick (id 7)
    const u32 mats[6] = {1, 2, 4, 5, 6, 7};

    u32 firstMeshId = 0;
    for (i32 i = 0; i < count; ++i) {
        const i32 col = i % cols;
        const i32 row = i / cols;
        const f32 x = static_cast<f32>(col) * spacing - halfW;
        const f32 z = static_cast<f32>(row) * spacing - halfD;
        const EntityType t = types[i % 4];
        const u32 id = CreateEntity("StressObj_" + std::to_string(i + 1), t, actorsGroup);
        if (Entity* e = FindEntity(id)) {
            e->transform.position = {x, 0.72f, z};
            e->transform.scale = {0.72f, 0.72f, 0.72f};
            e->transform.rotationDeg = {0.0f, static_cast<f32>((i * 23) % 360), 0.0f};
            e->materialId = mats[i % 6];
            e->castShadows = true;
            e->receiveShadows = true;
            // Animate ~20% of objects during soak/play stress runs
            if ((i % 5) == 0) {
                e->autoRotate = true;
                e->autoRotateSpeedDegPerSec = {0.0f, 18.0f + static_cast<f32>(i % 4) * 7.0f, 0.0f};
            }
            if (i == 0) firstMeshId = id;
        }
    }

    // Saturate all supported shader lights: 1 Directional + 4 Point + 2 Spot
    const u32 lightGroup = CreateEntity("Stress_Lights", EntityType::Group, 0);
    const u32 dirId = CreateEntity("Sun_KeyLight", EntityType::DirectionalLight, lightGroup);
    if (Entity* d = FindEntity(dirId)) {
        d->transform.position = {6.0f, 10.0f, 6.0f};
        d->transform.rotationDeg = {-50.0f, 36.0f, 0.0f};
        d->light.color = {1.0f, 0.96f, 0.90f};
        d->light.intensity = 2.4f;
        d->light.castShadows = true;
    }

    const f32 lightRadius = std::max(halfW, halfD) * 0.65f + 2.0f;
    const Vec3 ptColors[4] = {
        {1.0f, 0.60f, 0.25f},
        {0.25f, 0.72f, 1.0f},
        {0.95f, 0.35f, 0.70f},
        {0.30f, 0.95f, 0.58f},
    };
    const f32 ptOffsets[4][2] = {
        {-1.0f, -1.0f}, {1.0f, -1.0f}, {-1.0f, 1.0f}, {1.0f, 1.0f}
    };
    for (i32 i = 0; i < 4; ++i) {
        const u32 pid = CreateEntity("Stress_PointLight_" + std::to_string(i + 1), EntityType::PointLight, lightGroup);
        if (Entity* p = FindEntity(pid)) {
            p->transform.position = {ptOffsets[i][0] * lightRadius, 3.2f, ptOffsets[i][1] * lightRadius};
            p->light.color = ptColors[i];
            p->light.intensity = 10.0f;
            p->light.range = lightRadius * 2.4f;
        }
    }

    const u32 sp1 = CreateEntity("Stress_SpotLight_1", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp1)) {
        s->transform.position = {-lightRadius * 0.8f, 6.0f, -lightRadius * 0.8f};
        s->transform.rotationDeg = {-45.0f, 135.0f, 0.0f};
        s->light.color = {0.42f, 0.82f, 1.0f};
        s->light.intensity = 14.0f;
        s->light.range = lightRadius * 3.0f;
        s->light.innerConeDeg = 18.0f;
        s->light.outerConeDeg = 42.0f;
    }

    const u32 sp2 = CreateEntity("Stress_SpotLight_2", EntityType::SpotLight, lightGroup);
    if (Entity* s = FindEntity(sp2)) {
        s->transform.position = {lightRadius * 0.8f, 6.0f, lightRadius * 0.8f};
        s->transform.rotationDeg = {-45.0f, -45.0f, 0.0f};
        s->light.color = {1.0f, 0.56f, 0.34f};
        s->light.intensity = 14.0f;
        s->light.range = lightRadius * 3.0f;
        s->light.innerConeDeg = 18.0f;
        s->light.outerConeDeg = 42.0f;
    }

    m_selectedEntityId = firstMeshId;
}

void Scene::Clear() {
    m_entities.clear();
    m_idToIndex.clear();
    m_playSnapshot.clear();
    m_spatialGrid.ClearWithLargeReset(3.0f);
    m_selectedEntityId = 0;
    m_selectedIds.clear();
    m_nextEntityId = 1;
    m_lastDirtyUpdates = 0;
    m_hierarchyDirty = true;
    m_spatialDirty = true;
    m_allowFallbackEnvironment = false;
    ResetEnvironmentDefaults();
}

void Scene::RebuildIndexMap() {
    m_idToIndex.clear();
    m_idToIndex.reserve(m_entities.size() * 2 + 8);
    for (size_t i = 0; i < m_entities.size(); ++i) {
        m_idToIndex[m_entities[i].id] = i;
    }
}

void Scene::Update(f32 deltaTime, bool isPlaying) {
    if (!isPlaying || deltaTime <= 0.0f) return;

    auto wrapDeg = [](f32 a) -> f32 {
        while (a > 180.0f) a -= 360.0f;
        while (a < -180.0f) a += 360.0f;
        return a;
    };

    for (Entity& entity : m_entities) {
        if (!entity.autoRotate) continue;
        entity.transform.rotationDeg.x = wrapDeg(entity.transform.rotationDeg.x + entity.autoRotateSpeedDegPerSec.x * deltaTime);
        entity.transform.rotationDeg.y = wrapDeg(entity.transform.rotationDeg.y + entity.autoRotateSpeedDegPerSec.y * deltaTime);
        entity.transform.rotationDeg.z = wrapDeg(entity.transform.rotationDeg.z + entity.autoRotateSpeedDegPerSec.z * deltaTime);
        entity.transformDirty = true;
        m_hierarchyDirty = true;
        m_spatialDirty = true;
    }
}

u32 Scene::CreateEntity(const std::string& name, EntityType type, u32 parentId) {
    Entity e{};
    e.id = m_nextEntityId++;
    e.parentId = parentId;
    e.name = name.empty() ? ("Actor_" + std::to_string(e.id)) : name;
    e.type = type;

    if (type == EntityType::Plane) {
        e.castShadows = false;
        e.receiveShadows = true;
        e.materialId = 3;
        e.physics.enabled = true;
        e.physics.isStatic = true;
        e.physics.gravityEnabled = false;
        e.physics.collisionEnabled = true;
        e.physics.shape = CollisionShape::AABB;
        e.physics.mass = 0.0f;
        e.physics.collisionLayer = CollisionLayers::StaticWorld;
    } else if (type == EntityType::PointLight) {
        e.transform.position = {0.0f, 2.5f, 2.0f};
        e.light.color = {1.0f, 0.85f, 0.65f};
        e.light.intensity = 6.0f;
        e.light.range = 10.0f;
        e.castShadows = false;
    } else if (type == EntityType::SpotLight) {
        e.transform.position = {2.5f, 3.2f, 2.5f};
        e.transform.rotationDeg = {-45.0f, -45.0f, 0.0f};
        e.light.color = {0.45f, 0.85f, 1.0f};
        e.light.intensity = 9.0f;
        e.light.range = 12.0f;
        e.castShadows = false;
    } else if (type == EntityType::DirectionalLight) {
        e.transform.position = {4.0f, 6.0f, 4.0f};
        e.transform.rotationDeg = {-48.0f, 38.0f, 0.0f};
        e.light.color = {1.0f, 0.96f, 0.90f};
        e.light.intensity = 2.4f;
        e.castShadows = true;
    } else if (type == EntityType::SkyLight) {
        e.transform.position = {0.0f, 3.65f, -2.5f};
        e.light.color = {0.60f, 0.75f, 0.94f};
        e.light.intensity = 0.45f;
        e.castShadows = false;
    } else if (IsEnvironmentEntityType(type)) {
        e.transform.position = {0.0f, 2.5f, 0.0f};
        e.castShadows = false;
        e.receiveShadows = false;
    } else if (type == EntityType::SkinnedMesh) {
        e.transform.position = {0.0f, 0.0f, 0.0f};
        e.materialId = 1;
        e.anim.enabled = true;
        e.anim.skeletonId = 1;
        e.anim.clipId = 1;
        e.anim.playing = true;
        e.anim.loop = true;
        e.anim.useStateMachine = true;
        e.anim.stateSpeedParam = 0.0f;
        e.physics.shape = CollisionShape::Box;
        e.physics.collisionLayer = CollisionLayers::DynamicBody;
    } else if (type != EntityType::Group) {
        e.transform.position = (type == EntityType::Capsule)
            ? Vec3{0.0f, 1.05f, 0.0f}
            : Vec3{0.0f, 0.9f, 0.0f};
        e.materialId = 1;
        e.physics.shape = (type == EntityType::Sphere) ? CollisionShape::Sphere : CollisionShape::Box;
        e.physics.collisionLayer = CollisionLayers::DynamicBody;
    }

    e.SyncDefaultComponentFlags();
    e.transformDirty = true;
    m_entities.push_back(std::move(e));
    const size_t newIdx = m_entities.size() - 1;
    m_idToIndex[m_entities[newIdx].id] = newIdx;
    m_hierarchyDirty = true;
    m_spatialDirty = true;
    return m_entities[newIdx].id;
}

u32 Scene::CreateVehicleActor(const std::string& name, u32 parentId) {
    const u32 chassisId = CreateEntity(name.empty() ? "ASTA_Vehicle" : name, EntityType::Cube, parentId);
    if (Entity* car = FindEntity(chassisId)) {
        car->transform.position = {0.0f, 0.88f, 0.0f};
        car->transform.rotationDeg = {0.0f, 0.0f, 0.0f};
        car->transform.scale = {1.30f, 0.42f, 2.30f};
        car->materialId = 4; // M_EmissiveCyan / Sport accent
        car->castShadows = true;
        car->receiveShadows = true;

        car->physics.enabled = true;
        car->physics.mass = 1250.0f;
        car->physics.gravityEnabled = true;
        car->physics.isStatic = false;
        car->physics.isKinematic = false;
        car->physics.collisionEnabled = true;
        car->physics.shape = CollisionShape::Box;
        car->physics.restitution = 0.08f;
        car->physics.friction = 0.35f;
        car->physics.collisionLayer = CollisionLayers::DynamicBody;

        car->vehicle.enabled = true;
        car->vehicle.mass = 1250.0f;
        car->vehicle.engineForce = 5600.0f;
        car->vehicle.brakeForce = 8500.0f;
        car->vehicle.handbrakeForce = 11000.0f;
        car->vehicle.maxSteerAngleDeg = 32.0f;
        car->vehicle.maxSpeedKmh = 120.0f;
        car->vehicle.gearCount = 5;
        car->vehicle.wheelRadius = 0.36f;
        car->vehicle.suspensionStrength = 28000.0f;
        car->vehicle.suspensionDamping = 4200.0f;
        car->vehicle.InitializeDefaultFourWheels(0.95f, -0.14f, 1.32f);
    }

    // Visual cabin roof box (purely visual child; chassis RigidBody owns collision)
    const u32 cabinId = CreateEntity((name.empty() ? "Vehicle" : name) + "_Cabin", EntityType::Cube, chassisId);
    if (Entity* cab = FindEntity(cabinId)) {
        cab->transform.position = {0.0f, 0.92f, 0.14f};
        cab->transform.scale = {0.82f, 0.90f, 0.56f};
        cab->materialId = 2; // M_BrushedSteel
        cab->castShadows = true;
        cab->receiveShadows = true;
        cab->physics.enabled = false;
        cab->physics.collisionEnabled = false;
    }

    VehiclePhysicsSystem::AttachFourWheelMeshes(*this, chassisId);
    MarkTransformDirty(chassisId);
    UpdateWorldTransforms();
    return chassisId;
}

u32 Scene::CreateSkinnedCharacterActor(const std::string& name, u32 parentId) {
    const u32 charId = CreateEntity(name.empty() ? "Skinned_Character" : name, EntityType::SkinnedMesh, parentId);
    if (Entity* ch = FindEntity(charId)) {
        ch->transform.position = {0.0f, 0.0f, 0.0f};
        ch->transform.scale = {1.0f, 1.0f, 1.0f};
        ch->materialId = 1;
        ch->castShadows = true;
        ch->receiveShadows = true;
        ch->anim.enabled = true;
        ch->anim.skeletonId = 1;
        ch->anim.clipId = 1;
        ch->anim.useStateMachine = true;
        ch->anim.playing = true;
        ch->anim.loop = true;
        ch->anim.stateSpeedParam = 0.0f;
    }
    MarkTransformDirty(charId);
    UpdateWorldTransforms();
    return charId;
}

u32 Scene::CreatePlayableCharacterActor(const std::string& name, u32 parentId) {
    const u32 charId = CreateSkinnedCharacterActor(
        name.empty() ? "Playable_Character" : name,
        parentId
    );
    if (Entity* ch = FindEntity(charId)) {
        ch->character.enabled = true;
        ch->character.moveSpeed = 4.4f;
        ch->character.runMultiplier = 1.65f;
        ch->character.jumpVelocity = 5.8f;
        ch->character.capsuleRadius = 0.38f;
        ch->character.capsuleHeight = 1.78f;
        ch->character.gravityScale = 1.0f;
        ch->character.followCameraEnabled = true;

        ch->physics.enabled = false; // CharacterController manages ground raycast & capsule height cleanly
        ch->physics.collisionEnabled = true;
        ch->physics.shape = CollisionShape::Box;

        ch->anim.enabled = true;
        ch->anim.skeletonId = 1;
        ch->anim.clipId = 1;
        ch->anim.useStateMachine = true;
        ch->anim.playing = true;
        ch->anim.loop = true;
    }
    MarkTransformDirty(charId);
    UpdateWorldTransforms();
    return charId;
}

bool Scene::DeleteEntity(u32 id) {
    if (!FindEntity(id)) return false;

    // Collect entity and all descendants recursively.
    std::vector<u32> toRemove;
    toRemove.push_back(id);
    bool added = true;
    while (added) {
        added = false;
        for (const Entity& e : m_entities) {
            if (std::find(toRemove.begin(), toRemove.end(), e.id) != toRemove.end()) continue;
            if (std::find(toRemove.begin(), toRemove.end(), e.parentId) != toRemove.end()) {
                toRemove.push_back(e.id);
                added = true;
            }
        }
    }

    m_entities.erase(
        std::remove_if(m_entities.begin(), m_entities.end(), [&](const Entity& e) {
            return std::find(toRemove.begin(), toRemove.end(), e.id) != toRemove.end();
        }),
        m_entities.end()
    );
    RebuildIndexMap();
    m_hierarchyDirty = true;
    m_spatialDirty = true;

    m_selectedIds.erase(
        std::remove_if(m_selectedIds.begin(), m_selectedIds.end(), [&](u32 sel) {
            return std::find(toRemove.begin(), toRemove.end(), sel) != toRemove.end();
        }),
        m_selectedIds.end()
    );

    if (std::find(toRemove.begin(), toRemove.end(), m_selectedEntityId) != toRemove.end()) {
        m_selectedEntityId = m_selectedIds.empty()
            ? (m_entities.empty() ? 0 : m_entities.front().id)
            : m_selectedIds.back();
    }
    SanitizeSelection();
    return true;
}

u32 Scene::DuplicateEntity(u32 id) {
    const Entity* src = FindEntity(id);
    if (!src) return 0;

    Entity copy = *src;
    copy.id = m_nextEntityId++;
    copy.name = src->name + "_Copy";
    if (copy.type != EntityType::Group) {
        copy.transform.position.x += 1.2f;
    }
    copy.transformDirty = true;
    m_entities.push_back(std::move(copy));
    const size_t newIdx = m_entities.size() - 1;
    m_idToIndex[m_entities[newIdx].id] = newIdx;
    m_hierarchyDirty = true;
    m_spatialDirty = true;
    SetSelectedEntityId(m_entities[newIdx].id, false);
    return m_selectedEntityId;
}

u32 Scene::DeleteSelectedEntities() {
    std::vector<u32> ids = m_selectedIds;
    if (ids.empty() && m_selectedEntityId != 0) {
        ids.push_back(m_selectedEntityId);
    }
    u32 deleted = 0;
    for (u32 id : ids) {
        if (FindEntity(id) && DeleteEntity(id)) {
            ++deleted;
        }
    }
    return deleted;
}

u32 Scene::DuplicateSelectedEntities() {
    std::vector<u32> ids = m_selectedIds;
    if (ids.empty() && m_selectedEntityId != 0) {
        ids.push_back(m_selectedEntityId);
    }
    if (ids.empty()) return 0;

    std::vector<u32> created;
    created.reserve(ids.size());
    for (u32 id : ids) {
        const Entity* src = FindEntity(id);
        if (!src) continue;
        Entity copy = *src;
        copy.id = m_nextEntityId++;
        copy.name = src->name + "_Copy";
        if (copy.type != EntityType::Group) {
            copy.transform.position.x += 1.2f;
        }
        copy.transformDirty = true;
        m_entities.push_back(std::move(copy));
        const size_t newIdx = m_entities.size() - 1;
        m_idToIndex[m_entities[newIdx].id] = newIdx;
        created.push_back(m_entities[newIdx].id);
    }
    if (created.empty()) return 0;
    m_hierarchyDirty = true;
    m_spatialDirty = true;
    m_selectedIds = created;
    m_selectedEntityId = created.back();
    return created.back();
}

bool Scene::ReparentEntity(u32 id, u32 newParentId) {
    if (id == newParentId) return false;
    Entity* e = FindEntity(id);
    if (!e) return false;
    if (newParentId != 0) {
        u32 cursor = newParentId;
        i32 guard = 0;
        while (cursor != 0 && guard++ < 64) {
            if (cursor == id) return false; // Prevent cycle
            const Entity* p = FindEntity(cursor);
            cursor = p ? p->parentId : 0;
        }
    }
    e->parentId = newParentId;
    MarkTransformDirty(id);
    return true;
}

bool Scene::AddComponent(u32 id, ComponentType comp) {
    Entity* e = FindEntity(id);
    if (!e) return false;
    switch (comp) {
        case ComponentType::StaticMesh:
            e->hasStaticMeshComponent = true;
            if (e->type == EntityType::Group || e->type == EntityType::PointLight ||
                e->type == EntityType::SpotLight || e->type == EntityType::DirectionalLight) {
                e->materialId = std::max(1u, e->materialId);
            }
            break;
        case ComponentType::Camera:
            e->camera.enabled = true;
            break;
        case ComponentType::Light:
            e->hasLightComponent = true;
            if (e->type != EntityType::DirectionalLight && e->type != EntityType::SpotLight) {
                e->lightKind = LightKind::Point;
            }
            if (e->light.intensity < 0.1f) e->light.intensity = 4.0f;
            break;
        case ComponentType::Audio:
            e->audio.enabled = true;
            break;
        case ComponentType::Collision:
            e->physics.collisionEnabled = true;
            break;
        case ComponentType::Physics:
            e->physics.enabled = true;
            e->physics.collisionEnabled = true;
            e->physics.mass = std::max(1.0f, e->physics.mass);
            break;
        case ComponentType::Character:
            e->character.enabled = true;
            e->anim.enabled = true;
            e->anim.skeletonId = 1;
            e->anim.useStateMachine = true;
            e->anim.playing = true;
            e->anim.loop = true;
            break;
        case ComponentType::Movement:
            e->movement.enabled = true;
            break;
    }
    MarkTransformDirty(id);
    return true;
}

bool Scene::RemoveComponent(u32 id, ComponentType comp) {
    Entity* e = FindEntity(id);
    if (!e) return false;
    switch (comp) {
        case ComponentType::StaticMesh:
            e->hasStaticMeshComponent = false;
            break;
        case ComponentType::Camera:
            e->camera.enabled = false;
            e->camera.activePreview = false;
            break;
        case ComponentType::Light:
            e->hasLightComponent = false;
            break;
        case ComponentType::Audio:
            e->audio.enabled = false;
            e->audio.playing = false;
            break;
        case ComponentType::Collision:
            e->physics.collisionEnabled = false;
            break;
        case ComponentType::Physics:
            e->physics.enabled = false;
            e->physics.ResetDynamics();
            break;
        case ComponentType::Character:
            e->character.enabled = false;
            e->character.currentSpeed = 0.0f;
            e->character.verticalVelocity = 0.0f;
            break;
        case ComponentType::Movement:
            e->movement.enabled = false;
            e->movement.elapsedSec = 0.0f;
            break;
    }
    MarkTransformDirty(id);
    return true;
}

Entity* Scene::FindEntity(u32 id) {
    const auto it = m_idToIndex.find(id);
    if (it == m_idToIndex.end() || it->second >= m_entities.size()) {
        return nullptr;
    }
    return &m_entities[it->second];
}

const Entity* Scene::FindEntity(u32 id) const {
    const auto it = m_idToIndex.find(id);
    if (it == m_idToIndex.end() || it->second >= m_entities.size()) {
        return nullptr;
    }
    return &m_entities[it->second];
}

void Scene::SetSelectedEntityId(u32 id, bool additive) {
    if (id == 0) {
        if (!additive) {
            ClearSelection();
        }
        return;
    }
    if (!additive) {
        m_selectedIds.clear();
        m_selectedIds.push_back(id);
        m_selectedEntityId = id;
    } else {
        if (std::find(m_selectedIds.begin(), m_selectedIds.end(), id) == m_selectedIds.end()) {
            m_selectedIds.push_back(id);
        }
        m_selectedEntityId = id;
    }
}

void Scene::ToggleSelectEntity(u32 id) {
    if (id == 0) return;
    const auto it = std::find(m_selectedIds.begin(), m_selectedIds.end(), id);
    if (it != m_selectedIds.end()) {
        m_selectedIds.erase(it);
        if (m_selectedEntityId == id) {
            m_selectedEntityId = m_selectedIds.empty() ? 0 : m_selectedIds.back();
        }
    } else {
        if (m_selectedEntityId != 0 &&
            std::find(m_selectedIds.begin(), m_selectedIds.end(), m_selectedEntityId) == m_selectedIds.end()) {
            m_selectedIds.push_back(m_selectedEntityId);
        }
        m_selectedIds.push_back(id);
        m_selectedEntityId = id;
    }
}

void Scene::ClearSelection() {
    m_selectedEntityId = 0;
    m_selectedIds.clear();
}

bool Scene::IsSelected(u32 id) const {
    if (id == 0) return false;
    if (id == m_selectedEntityId) return true;
    return std::find(m_selectedIds.begin(), m_selectedIds.end(), id) != m_selectedIds.end();
}

void Scene::SanitizeSelection() {
    m_selectedIds.erase(
        std::remove_if(m_selectedIds.begin(), m_selectedIds.end(), [&](u32 id) {
            return FindEntity(id) == nullptr;
        }),
        m_selectedIds.end()
    );
    if (m_selectedEntityId != 0 && !FindEntity(m_selectedEntityId)) {
        m_selectedEntityId = m_selectedIds.empty() ? 0 : m_selectedIds.back();
    }
    if (m_selectedEntityId != 0 &&
        std::find(m_selectedIds.begin(), m_selectedIds.end(), m_selectedEntityId) == m_selectedIds.end()) {
        m_selectedIds.push_back(m_selectedEntityId);
    }
}

Entity* Scene::GetSelectedEntity() {
    return (m_selectedEntityId == 0) ? nullptr : FindEntity(m_selectedEntityId);
}

const Entity* Scene::GetSelectedEntity() const {
    return (m_selectedEntityId == 0) ? nullptr : FindEntity(m_selectedEntityId);
}

void Scene::MarkTransformDirty(u32 id) {
    Entity* root = FindEntity(id);
    if (!root) return;
    root->transformDirty = true;
    m_hierarchyDirty = true;
    m_spatialDirty = true;

    // For typical scenes, flag descendants cleanly without allocating recursively.
    for (Entity& e : m_entities) {
        if (e.parentId == id) {
            e.transformDirty = true;
        }
    }
}

void Scene::MarkAllTransformsDirty() {
    for (Entity& e : m_entities) {
        e.transformDirty = true;
    }
    m_hierarchyDirty = true;
    m_spatialDirty = true;
}

u32 Scene::UpdateWorldTransforms() {
    if (!m_hierarchyDirty) {
        m_lastDirtyUpdates = 0;
        return 0;
    }

    const size_t n = m_entities.size();
    std::vector<u8> state(n, 0); // 0 = unvisited, 1 = visiting, 2 = resolved
    std::vector<u8> changed(n, 0);
    u32 updatedCount = 0;

    auto resolveIndex = [&](auto& self, size_t idx, i32 depth) -> void {
        if (idx >= n || state[idx] == 2 || depth > 32) return;
        state[idx] = 1;

        Entity& e = m_entities[idx];
        bool parentChanged = false;
        bool hasParent = false;
        size_t parentIdx = 0;

        if (e.parentId != 0) {
            const auto pIt = m_idToIndex.find(e.parentId);
            if (pIt != m_idToIndex.end() && pIt->second < n) {
                parentIdx = pIt->second;
                hasParent = true;
                if (state[parentIdx] == 0) {
                    self(self, parentIdx, depth + 1);
                }
                parentChanged = (changed[parentIdx] != 0);
            }
        }

        const bool needUpdate = e.transformDirty || parentChanged;
        if (needUpdate) {
            const Mat4 local = e.transform.GetModelMatrix();
            if (hasParent) {
                e.cachedWorldMatrix = m_entities[parentIdx].cachedWorldMatrix * local;
                e.worldVisible = m_entities[parentIdx].worldVisible && e.visible;
            } else {
                e.cachedWorldMatrix = local;
                e.worldVisible = e.visible;
            }
            e.transformDirty = false;
            changed[idx] = 1;
            ++updatedCount;
        } else if (hasParent) {
            // Keep visibility propagation cheap even if transform itself didn't move.
            e.worldVisible = m_entities[parentIdx].worldVisible && e.visible;
        } else {
            e.worldVisible = e.visible;
        }

        state[idx] = 2;
    };

    for (size_t i = 0; i < n; ++i) {
        if (state[i] == 0) {
            resolveIndex(resolveIndex, i, 0);
        }
    }

    m_hierarchyDirty = false;
    m_lastDirtyUpdates = updatedCount;
    return updatedCount;
}

Mat4 Scene::GetWorldMatrix(u32 entityId) const {
    const Entity* e = FindEntity(entityId);
    if (!e) return Mat4::Identity();
    if (!m_hierarchyDirty && !e->transformDirty) {
        return e->cachedWorldMatrix;
    }

    Mat4 result = e->transform.GetModelMatrix();
    u32 parentId = e->parentId;
    i32 depth = 0;
    while (parentId != 0 && depth++ < 32) {
        const Entity* p = FindEntity(parentId);
        if (!p) break;
        result = p->transform.GetModelMatrix() * result;
        parentId = p->parentId;
    }
    return result;
}

bool Scene::IsEffectivelyVisible(u32 entityId) const {
    const Entity* e = FindEntity(entityId);
    if (!e) return false;
    if (!m_hierarchyDirty) {
        return e->worldVisible;
    }
    if (!e->visible) return false;
    u32 parentId = e->parentId;
    i32 depth = 0;
    while (parentId != 0 && depth++ < 32) {
        const Entity* p = FindEntity(parentId);
        if (!p) break;
        if (!p->visible) return false;
        parentId = p->parentId;
    }
    return true;
}

void Scene::RebuildSpatialIndex() {
    m_spatialGrid.ClearWithLargeReset(3.0f);
    for (const Entity& e : m_entities) {
        if (e.type == EntityType::Group || !IsEffectivelyVisible(e.id)) continue;
        const Mat4 world = GetWorldMatrix(e.id);
        const Vec3 center = world.GetTranslation();
        if (e.type == EntityType::Plane) {
            const f32 halfX = 7.0f * std::fabs(e.transform.scale.x);
            const f32 halfZ = 7.0f * std::fabs(e.transform.scale.z);
            m_spatialGrid.Insert(
                e.id,
                {center.x - halfX, center.y - 0.15f, center.z - halfZ},
                {center.x + halfX, center.y + 0.15f, center.z + halfZ}
            );
        } else {
            const f32 maxScale = std::max({
                std::fabs(e.transform.scale.x),
                std::fabs(e.transform.scale.y),
                std::fabs(e.transform.scale.z)
            });
            const f32 r = (e.type == EntityType::PointLight || e.type == EntityType::SpotLight ||
                           e.type == EntityType::DirectionalLight || IsEnvironmentEntityType(e.type))
                ? 0.55f
                : (e.type == EntityType::SkinnedMesh ? 1.45f * maxScale
                    : (e.type == EntityType::Capsule ? 1.05f * maxScale : 0.95f * maxScale));
            const Vec3 c = (e.type == EntityType::SkinnedMesh)
                ? Vec3{center.x, center.y + 0.95f * std::fabs(e.transform.scale.y), center.z}
                : center;
            m_spatialGrid.Insert(
                e.id,
                {c.x - r, c.y - r, c.z - r},
                {c.x + r, c.y + r, c.z + r}
            );
        }
    }
    m_spatialDirty = false;
}

u32 Scene::PickEntity(const Ray& ray) const {
    u32 bestId = 0;
    f32 bestDist = 1e9f;

    auto testEntity = [&](const Entity& e) {
        if (e.type == EntityType::Group || !IsEffectivelyVisible(e.id)) return;
        const Mat4 world = GetWorldMatrix(e.id);
        Vec3 center = world.GetTranslation();

        if (e.type == EntityType::Plane) {
            const f32 halfX = 7.0f * std::fabs(e.transform.scale.x);
            const f32 halfZ = 7.0f * std::fabs(e.transform.scale.z);
            f32 dist = 0.0f;
            if (IntersectRayAABB(ray,
                {center.x - halfX, center.y - 0.1f, center.z - halfZ},
                {center.x + halfX, center.y + 0.05f, center.z + halfZ},
                dist)) {
                if (dist + 0.15f < bestDist) {
                    bestDist = dist + 0.15f;
                    bestId = e.id;
                }
            }
            return;
        }

        const f32 maxScale = std::max({
            std::fabs(e.transform.scale.x),
            std::fabs(e.transform.scale.y),
            std::fabs(e.transform.scale.z)
        });
        f32 radius = (e.type == EntityType::Capsule) ? (1.05f * maxScale) : (0.9f * maxScale);
        if (e.type == EntityType::SkinnedMesh) {
            center.y += 0.95f * std::fabs(e.transform.scale.y);
            radius = 1.15f * maxScale;
        } else if (e.type == EntityType::PointLight || e.type == EntityType::SpotLight ||
                   e.type == EntityType::DirectionalLight || IsEnvironmentEntityType(e.type)) {
            radius = 0.50f;
        }

        f32 dist = 0.0f;
        if (IntersectRaySphere(ray, center, radius, dist)) {
            if (dist < bestDist) {
                bestDist = dist;
                bestId = e.id;
            }
        }
    };

    if (!m_spatialDirty && m_spatialGrid.GetEntryCount() > 0) {
        std::vector<u32> candidates;
        m_spatialGrid.QueryRay(ray, 150.0f, candidates);
        for (u32 id : candidates) {
            if (const Entity* e = FindEntity(id)) {
                testEntity(*e);
            }
        }
        return bestId;
    }

    for (const Entity& e : m_entities) {
        testEntity(e);
    }
    return bestId;
}

void Scene::SavePlaySnapshot() {
    m_playSnapshot = m_entities;
}

void Scene::RestorePlaySnapshot() {
    if (!m_playSnapshot.empty()) {
        m_entities = m_playSnapshot;
        m_playSnapshot.clear();
        RebuildIndexMap();
        MarkAllTransformsDirty();
        SanitizeSelection();
    }
}

void Scene::ReplaceEntities(const std::vector<Entity>& entities, u32 selectedId, u32 nextId) {
    m_entities = entities;
    m_selectedEntityId = selectedId;
    m_selectedIds.clear();
    if (selectedId != 0) {
        m_selectedIds.push_back(selectedId);
    }
    m_nextEntityId = std::max(1u, nextId);
    for (auto& e : m_entities) {
        e.transformDirty = true;
        if (e.id >= m_nextEntityId) {
            m_nextEntityId = e.id + 1;
        }
    }
    RebuildIndexMap();
    SanitizeSelection();
    m_hierarchyDirty = true;
    m_spatialDirty = true;
}

} // namespace asta
