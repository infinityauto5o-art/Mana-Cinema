const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const USER_UID = "viewer_alice";
const OTHER_UID = "viewer_bob";
const ADMIN_UID = "admin_root";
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

test("Unauthenticated users cannot read or write protected collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(USER_UID).get());
  await assertFails(db.collection("apiSources").get());
  await assertFails(db.collection("adminAuditLogs").get());
});

test("Standard user creates profile only with USER/ACTIVE/FREE and cannot self-escalate", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(USER_UID).set({
      userId: USER_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoUrl: "",
      role: "USER",
      status: "ACTIVE",
      membership: "FREE",
      preferredLanguage: "English",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-escalation to ADMIN
  await assertFails(
    aliceDb.collection("users").doc(USER_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user profile creation/read
  const bobDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  await assertFails(bobDb.collection("users").doc(USER_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Normal user cannot create API sources, edit visibility policy, or view audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    aliceDb.collection("apiSources").doc("evil_api").set({
      name: "Evil API",
      adapterType: "CUSTOM_REST",
      baseUrl: "https://evil.example.com/",
      enabled: true,
      priority: 1,
      categories: ["MOVIES"],
      healthStatus: "UNKNOWN",
      createdBy: USER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("contentVisibilityPolicies").doc("global").set({
      globalHidden: true,
      hiddenCategories: ["MOVIE"],
      generation: 2,
      updatedBy: USER_UID,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("adminAuditLogs").get());
});

test("User watchlist and downloads are isolated to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(USER_UID).firestore();
  const bobDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(USER_UID).collection("watchlist").doc("movie_1").set({
      userId: USER_UID,
      canonicalId: "movie_1",
      providerId: "cinedheu_primary",
      contentUrl: "https://example.com/movie",
      title: "Sample Film",
      type: "MOVIE",
      posterUrl: "",
      year: "2024",
      rating: "8.2",
      quality: "4K",
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(USER_UID).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(USER_UID).collection("watchlist").get());
});

test("Server-verified admin can manage API sources, visibility policy, and audit logs", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ role: "SUPER_ADMIN" });
  });
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("apiSources").doc("cinedheu_primary").set({
      name: "CineDheu API",
      adapterType: "CINEDHEU",
      baseUrl: "https://code9xstudio.foxapp.workers.dev/api/",
      enabled: true,
      priority: 1,
      categories: ["MOVIES", "SERIES", "ANIME"],
      healthStatus: "ONLINE",
      lastLatencyMs: 240,
      lastError: "",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject insecure http:// URL even for admin
  await assertFails(
    adminDb.collection("apiSources").doc("bad_http").set({
      name: "Insecure",
      adapterType: "CUSTOM_REST",
      baseUrl: "http://insecure.example.com/",
      enabled: true,
      priority: 2,
      categories: ["MOVIES"],
      healthStatus: "UNKNOWN",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("contentVisibilityPolicies").doc("global").set({
      globalHidden: false,
      hiddenCategories: [],
      generation: 1,
      updatedBy: ADMIN_UID,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("adminAuditLogs").doc("log_1").set({
      actorUid: ADMIN_UID,
      actorEmail: "admin@example.com",
      action: "CREATE_API_SOURCE",
      target: "cinedheu_primary",
      outcome: "SUCCESS",
      details: "Registered default CineDheu endpoint",
      createdAt: now,
    })
  );

  // Audit logs are immutable
  await assertFails(
    adminDb.collection("adminAuditLogs").doc("log_1").update({ action: "TAMPERED" })
  );
  await assertFails(adminDb.collection("adminAuditLogs").doc("log_1").delete());
});

test("Verified admin email claims without /admins doc work only when email_verified is true", async () => {
  const verifiedPrimary = testEnv.authenticatedContext("boot_uid", {
    email: "infinityauto5o@gmail.com",
    email_verified: true,
  }).firestore();
  const verifiedSecondary = testEnv.authenticatedContext("admin2_uid", {
    email: "ArepallyJashwanth08@gmail.com",
    email_verified: true,
  }).firestore();
  const spoofedPrimary = testEnv.authenticatedContext("spoof_uid", {
    email: "infinityauto5o@gmail.com",
    email_verified: false,
  }).firestore();
  const spoofedSecondary = testEnv.authenticatedContext("spoof2_uid", {
    email: "arepallyjashwanth08@gmail.com",
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    verifiedPrimary.collection("downloadPolicies").doc("global").set({
      enabled: true,
      moviesEnabled: true,
      seriesEnabled: true,
      animeEnabled: false,
      maxConcurrent: 3,
      maxFileSizeGb: 5,
      blockedSourceIds: [],
      updatedBy: "boot_uid",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    verifiedSecondary.collection("downloadPolicies").doc("global").set({
      enabled: true,
      moviesEnabled: true,
      seriesEnabled: true,
      animeEnabled: true,
      maxConcurrent: 3,
      maxFileSizeGb: 5,
      blockedSourceIds: [],
      updatedBy: "admin2_uid",
      updatedAt: now,
    })
  );

  await assertFails(
    spoofedPrimary.collection("downloadPolicies").doc("global").set({
      enabled: false,
      moviesEnabled: false,
      seriesEnabled: false,
      animeEnabled: false,
      maxConcurrent: 1,
      maxFileSizeGb: 1,
      blockedSourceIds: [],
      updatedBy: "spoof_uid",
      updatedAt: now,
    })
  );

  await assertFails(
    spoofedSecondary.collection("downloadPolicies").doc("global").set({
      enabled: false,
      moviesEnabled: false,
      seriesEnabled: false,
      animeEnabled: false,
      maxConcurrent: 1,
      maxFileSizeGb: 1,
      blockedSourceIds: [],
      updatedBy: "spoof2_uid",
      updatedAt: now,
    })
  );
});
