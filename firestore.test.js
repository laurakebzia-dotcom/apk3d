const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_cine3d_123";
const BOB_UID = "bob_cine3d_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function validProjectPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Neon Rain Tokyo",
    prompt: "Cinematic aerial drone flying through rain-soaked cyberpunk towers",
    directorNotes: "Low-key cyan key lighting with warm amber street reflections.",
    scenePreset: "neon_cyber_city",
    durationSeconds: 30,
    resolution: "UHD_4K",
    fps: 60,
    cameraMode: "drone",
    sceneSpecJson: JSON.stringify({ preset: "neon_cyber_city", palette: { primaryHex: "#00E5FF" } }),
    cloudSynced: true,
    storageBytesEstimate: 245000000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validRenderPayload(uid, projectId = "proj_001", overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    projectId,
    projectTitle: "Neon Rain Tokyo",
    resolution: "UHD_4K",
    codec: "H264_HIGH",
    fps: 60,
    durationSeconds: 30,
    fileSizeBytes: 18500000,
    renderMode: "OFFLINE_LOCAL",
    status: "COMPLETED",
    localAvailable: true,
    localFileName: "cine3d_neon_001.mp4",
    sceneSpecJson: JSON.stringify({ preset: "neon_cyber_city" }),
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID)));
  await assertFails(db.collection(`users/${ALICE_UID}/renders`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/settings/preferences`).get());
});

test("Owner can create, list, partially update, and delete 3D video projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.doc(`users/${ALICE_UID}/projects/proj_001`);

  // Empty subcollection list works safely
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(ref.set(validProjectPayload(ALICE_UID)));

  // Valid partial update preserving createdAt and userId
  await assertSucceeds(
    ref.update({
      title: "Neon Rain Tokyo v2",
      durationSeconds: 60,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_002`).set(
      validProjectPayload(ALICE_UID, { id: "proj_002" })
    )
  );

  // Reject duration > 60s
  await assertFails(
    ref.update({
      durationSeconds: 90,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    ref.update({
      title: "Tampered Clock",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to projects, renders, and preferences is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${BOB_UID}/projects/bob_proj`).set(validProjectPayload(BOB_UID));
    await adminDb.doc(`users/${BOB_UID}/renders/bob_ren`).set(validRenderPayload(BOB_UID, "bob_proj"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/projects`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).update({ title: "Hijacked" }));
  await assertFails(aliceDb.doc(`users/${BOB_UID}/renders/bob_ren`).delete());
});

test("Owner can archive local render record keeping cloud metadata", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.doc(`users/${ALICE_UID}/renders/ren_001`);

  await assertSucceeds(ref.set(validRenderPayload(ALICE_UID)));
  await assertSucceeds(
    ref.update({
      status: "ARCHIVED",
      localAvailable: false,
      localFileName: "",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject changing projectId on update
  await assertFails(
    ref.update({
      projectId: "proj_other",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can save and update storage preferences with bounded values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const prefRef = aliceDb.doc(`users/${ALICE_UID}/settings/preferences`);

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      storageBudgetMb: 2048,
      autoCleanCache: true,
      offlineOnlyMode: false,
      defaultResolution: "UHD_4K",
      defaultFps: 60,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(
    prefRef.update({
      storageBudgetMb: 4096,
      offlineOnlyMode: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid fps > 60
  await assertFails(
    prefRef.update({
      defaultFps: 240,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
