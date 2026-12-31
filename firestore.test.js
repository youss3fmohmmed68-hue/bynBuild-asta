const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "hbhbhbvhhvb@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any ASTA Cloud collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("asta_engine_news").where("published", "==", true).get());
  await assertFails(unauthDb.collection("engine_releases").where("published", "==", true).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("asta_engine_news").doc("news_unauth").set({
      userId: ALICE_UID,
      title: "Unauth",
      description: "Denied",
      fullContent: "Denied body",
      category: "ENGINE_UPDATES",
      publishedAtMillis: Date.now(),
      imageSource: "preset:rendering",
      author: "Anon",
      sample: false,
      published: true,
      official: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User profile: owner CRUD works; PII email and profile writes blocked for non-owners; shadow fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Dev",
      email: "alice@example.com",
      preferredChannel: "Production",
      lastEngineVersion: "0.11",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds while preserving createdAt and userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastEngineVersion: "0.11",
      preferredChannel: "Beta",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-owner cannot read Bob's PII email or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijacked" }));

  // Shadow / ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User personal cloud news (/users/{uid}/news/{newsId}): owner read/write & strict isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("news").doc("draft_1").set({
      userId: ALICE_UID,
      title: "ASTA 0.11 Cloud Sync Draft",
      description: "Testing owner subcollection sync",
      fullContent: "Full body for personal cloud draft.",
      category: "NEW_FEATURES",
      publishedAtMillis: 1735680000000,
      imageSource: "preset:editor",
      author: "Alice Dev",
      sample: false,
      published: false,
      engineVersion: "0.11",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner unfiltered list on user subcollection succeeds even when empty or populated
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("news").get());
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("news").get());

  // Cross-user access fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("news").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("news").doc("draft_1").get());

  // Including @DocumentId `id` field in map fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("news").doc("draft_2").set({
      id: "draft_2",
      userId: ALICE_UID,
      title: "Bad ID payload",
      description: "Should fail",
      fullContent: "Body",
      category: "BUG_FIXES",
      publishedAtMillis: 1735680000000,
      imageSource: "preset:rendering",
      author: "Alice Dev",
      sample: false,
      published: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Shared cloud news (/asta_engine_news): filtered query parity, partial updates, and official escalation protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 8000);

  // Regular user can create published user news (official MUST be false)
  await assertSucceeds(
    aliceDb.collection("asta_engine_news").doc("alice_news_01").set({
      userId: ALICE_UID,
      title: "Community Vehicle Scene",
      description: "Published via Launcher Cloud",
      fullContent: "Built with ASTA ENGINE 0.11 and Firebase Storage.",
      category: "COMMUNITY_NEWS",
      publishedAtMillis: 1735685000000,
      imageSource: "https://firebasestorage.googleapis.com/v0/b/demo/o/news.jpg",
      storagePath: "users/alice_123/news_images/cover.jpg",
      author: "Alice Dev",
      sample: false,
      published: true,
      official: false,
      engineVersion: "0.11",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Regular user cannot spoof official = true
  await assertFails(
    aliceDb.collection("asta_engine_news").doc("fake_official").set({
      userId: ALICE_UID,
      title: "Fake Official",
      description: "Privilege escalation attempt",
      fullContent: "Should fail.",
      category: "ENGINE_UPDATES",
      publishedAtMillis: 1735685000000,
      imageSource: "preset:rendering",
      author: "Alice",
      sample: false,
      published: true,
      official: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Matches Kotlin repository query: where("published", "==", true)
  await assertSucceeds(
    bobDb.collection("asta_engine_news").where("published", "==", true).get()
  );

  // Unfiltered list query MUST be rejected by rules
  await assertFails(bobDb.collection("asta_engine_news").get());

  // Cross-user mutation rejected
  await assertFails(
    bobDb.collection("asta_engine_news").doc("alice_news_01").update({
      title: "Hijacked title",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("asta_engine_news").doc("alice_news_01").update({
      title: "Updated Vehicle Showcase",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("asta_engine_news").doc("alice_news_01").update({
      title: "Future spoof",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Engine releases (/engine_releases): verified admin only writes, spoofed email fails, published query succeeds", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 6000);

  const releasePayload = {
    version: "0.11",
    versionCode: 110,
    title: "ASTA ENGINE 0.11 — Realistic Characters & Cloud Sync",
    summary: "Project Browser, skeletal character pipeline, and Firebase Cloud integration.",
    changelog: [
      "Firebase Auth, Firestore, Storage & Remote Config",
      "Unified 0.1 to 0.11 release catalog",
      "Offline cache fallback for News and Remote Config",
    ],
    releaseDate: "2026-12-31",
    imageSource: "preset:animation",
    downloadSizeLabel: "148 MB",
    channel: "Production",
    published: true,
    latest: true,
    createdAt: created,
    updatedAt: created,
  };

  // Verified admin succeeds
  await assertSucceeds(adminDb.collection("engine_releases").doc("asta_0_11").set(releasePayload));

  // Unverified spoofed email MUST fail (Email Spoofing Test)
  await assertFails(
    spoofedAdminDb.collection("engine_releases").doc("asta_0_11_spoof").set(releasePayload)
  );

  // Regular user cannot write release notes
  await assertFails(aliceDb.collection("engine_releases").doc("asta_0_11_user").set(releasePayload));

  // Matches Kotlin query: where("published", "==", true)
  await assertSucceeds(
    aliceDb.collection("engine_releases").where("published", "==", true).get()
  );

  // Unfiltered query fails
  await assertFails(aliceDb.collection("engine_releases").get());
});
