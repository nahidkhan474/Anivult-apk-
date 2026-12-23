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
const ADMIN_EMAIL = "tasmimkhanom567@gmail.com";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function past(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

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

function validProfile(uid, email = "alice@example.com") {
  const t = past(5000);
  return {
    userId: uid,
    displayName: "Alice",
    email,
    preferredAudio: "sub",
    preferredSubtitleLang: "English",
    preferredQuality: "Auto",
    notificationsEnabled: true,
    autoPlayNext: true,
    skipIntroEnabled: true,
    accountStatus: "active",
    createdAt: t,
    updatedAt: t,
  };
}

function validAd(active = true) {
  const t = past(5000);
  return {
    title: "Crunchy Anime Sale",
    adType: "BANNER",
    placement: "HOME_TOP",
    imageUrl: "https://example.com/banner.jpg",
    targetUrl: "https://example.com/offer",
    ctaLabel: "Learn More",
    description: "Official merch drop",
    active,
    priority: 10,
    impressionCount: 0,
    clickCount: 0,
    createdAt: t,
    updatedAt: t,
  };
}

function validSettings() {
  const t = past(5000);
  return {
    adsEnabled: true,
    bannerAdsEnabled: true,
    popupAdsEnabled: false,
    popupCooldownMinutes: 30,
    downloadsEnabled: true,
    maintenanceMode: false,
    maintenanceMessage: "",
    announcementText: "Welcome to AniVault",
    announcementActive: false,
    apiBaseUrl: "https://renime-api-7z3a.onrender.com",
    defaultAudioType: "sub",
    defaultSubtitleLang: "English",
    minAppVersion: "1.0.0",
    authorizedDownloadMalIds: [],
    createdAt: t,
    updatedAt: t,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertFails(db.collection("ads").where("active", "==", true).get());
  await assertFails(db.collection("settings").doc("app").get());
  await assertFails(db.collection("announcements").where("active", "==", true).get());
});

test("User profile lifecycle, PII isolation, and self-suspension block", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    displayName: "Alice Otaku",
    preferredAudio: "dub",
    updatedAt: past(1000),
  }));

  // Cannot suspend self or list other users
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    accountStatus: "suspended",
    updatedAt: past(1000),
  }));
  await assertFails(aliceDb.collection("users").get());
  // Cross-user PII read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: past(1000) }));
  // Reject future timestamp & ghost fields
  await assertFails(bobDb.collection("users").doc(BOB_UID).set({
    ...validProfile(BOB_UID, "bob@example.com"),
    isAdmin: true,
  }));
  await assertFails(bobDb.collection("users").doc(BOB_UID).set({
    ...validProfile(BOB_UID, "bob@example.com"),
    createdAt: new Date(Date.now() + 60000),
  }));
});

test("Watchlist and History subcollections enforce owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = past(4000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("16498").set({
    malId: 16498,
    title: "Attack on Titan",
    coverImage: "https://cdn.myanimelist.net/images/anime/10/47347.jpg",
    episodesCount: 25,
    format: "TV",
    listStatus: "WATCHING",
    createdAt: t,
    updatedAt: t,
  }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get());

  // History entry
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("mal_16498_ep_1").set({
    malId: 16498,
    animeTitle: "Attack on Titan",
    coverImage: "https://cdn.myanimelist.net/images/anime/10/47347.jpg",
    episodeNumber: 1,
    episodeTitle: "To You, 2,000 Years in the Future",
    audioType: "sub",
    subtitleLang: "English",
    positionMs: 120000,
    durationMs: 1440000,
    progressPercent: 8,
    completed: false,
    createdAt: t,
    updatedAt: t,
  }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("mal_16498_ep_1").update({
    positionMs: 500000,
    progressPercent: 35,
    updatedAt: past(1000),
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("mal_16498_ep_1").update({
    malId: 999,
    updatedAt: past(1000),
  }));
  // Reject @DocumentId `id` field
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("20").set({
    id: "20",
    malId: 20,
    title: "Naruto",
    coverImage: "https://cdn.myanimelist.net/images/anime/13/17405.jpg",
    listStatus: "PLAN_TO_WATCH",
    createdAt: t,
    updatedAt: t,
  }));
});

test("Ads & Settings: verified admin manages all; users only read active & increment counters", async () => {
  const adminDb = testEnv.authenticatedContext("admin_1", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_1", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const userDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  // Spoofed unverified admin email rejected
  await assertFails(spoofAdminDb.collection("ads").doc("ad_1").set(validAd(true)));
  await assertFails(spoofAdminDb.collection("settings").doc("app").set(validSettings()));

  // Real verified admin creates active & inactive ads and settings
  await assertSucceeds(adminDb.collection("ads").doc("ad_active").set(validAd(true)));
  await assertSucceeds(adminDb.collection("ads").doc("ad_hidden").set(validAd(false)));
  await assertSucceeds(adminDb.collection("settings").doc("app").set(validSettings()));
  await assertSucceeds(adminDb.collection("ads").get());

  // Regular user cannot create/delete ads, change non-https URL, or list hidden ads
  await assertFails(userDb.collection("ads").doc("ad_evil").set(validAd(true)));
  await assertFails(userDb.collection("ads").get());
  await assertFails(userDb.collection("ads").doc("ad_hidden").get());
  await assertSucceeds(userDb.collection("ads").doc("ad_active").get());
  await assertSucceeds(userDb.collection("ads").where("active", "==", true).get());
  await assertSucceeds(userDb.collection("settings").doc("app").get());
  await assertFails(userDb.collection("settings").doc("app").update({ adsEnabled: false, updatedAt: past(1000) }));

  // Regular user can increment impressionCount by exactly +1
  await assertSucceeds(userDb.collection("ads").doc("ad_active").update({
    impressionCount: 1,
    updatedAt: past(1000),
  }));
  // Cannot jump impressionCount by +10 or tamper with targetUrl
  await assertFails(userDb.collection("ads").doc("ad_active").update({
    impressionCount: 11,
    updatedAt: past(1000),
  }));
  await assertFails(userDb.collection("ads").doc("ad_active").update({
    targetUrl: "https://phishing.example.com",
    updatedAt: past(1000),
  }));
  // Reject javascript: or http:// URLs even for admin
  await assertFails(adminDb.collection("ads").doc("ad_bad_url").set({
    ...validAd(true),
    targetUrl: "javascript:alert(1)",
  }));
  await assertFails(adminDb.collection("ads").doc("ad_http").set({
    ...validAd(true),
    imageUrl: "http://insecure.example.com/a.jpg",
  }));
});

test("Admin can list users and update accountStatus", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({
    accountStatus: "suspended",
    updatedAt: past(1000),
  }));
});

test("Announcements & Notifications follow rules", async () => {
  const adminDb = testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t = past(4000);

  await assertSucceeds(adminDb.collection("announcements").doc("ann_1").set({
    title: "New Season Live",
    message: "Fall 2026 episodes are now synced!",
    active: true,
    createdAt: t,
    updatedAt: t,
  }));
  await assertSucceeds(aliceDb.collection("announcements").where("active", "==", true).get());
  await assertFails(aliceDb.collection("announcements").doc("ann_2").set({
    title: "Fake",
    message: "Unauthorized",
    active: true,
    createdAt: t,
    updatedAt: t,
  }));

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_1").set({
    title: "Episode 1 Ready",
    body: "Attack on Titan Ep 1 is ready to stream.",
    category: "EPISODE",
    malId: 16498,
    readFlag: false,
    createdAt: t,
    updatedAt: t,
  }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_1").update({
    readFlag: true,
    updatedAt: past(1000),
  }));
});
