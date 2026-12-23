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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("profiles").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("addons").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("iptvSources").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("profiles").doc("p1").set({
      name: "Guest",
      avatarColorHex: "#38BDF8",
      avatarIcon: "face",
      pinHash: "",
      kidsMode: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Household user doc: owner create/update succeeds; cross-user & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Household",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Living Room",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Ghost field & future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Profiles & isolated subcollections: owner CRUD succeeds; cross-user & orphan writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  // Orphan watchHistory before profile exists must fail
  await assertFails(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchHistory").doc("tt12345")
      .set({
        mediaId: "tt12345",
        mediaType: "movie",
        title: "Orphan Movie",
        posterUrl: "",
        backdropUrl: "",
        episodeId: "",
        episodeTitle: "",
        seasonNumber: 0,
        episodeNumber: 0,
        positionMs: 12000,
        durationMs: 7200000,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  // Create profile (no @DocumentId id key)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_1").set({
      name: "Mike",
      avatarColorHex: "#38BDF8",
      avatarIcon: "movie",
      pinHash: "",
      kidsMode: false,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // List profiles succeeds for owner, fails for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("profiles").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profiles").get());

  // Partial update on profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_1").update({
      name: "Mike TV",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Valid liveSportsPrefs update on profile succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_1").update({
      liveSportsPrefs: {
        enabled: true,
        selectedSports: ["football", "soccer", "baseball"],
        liveGamesOnly: true,
        includePrimetimeFallback: false,
        favoriteTeams: ["Detroit Lions", "New York Yankees"],
      },
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Invalid liveSportsPrefs payload (unknown key or oversized list) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_1").update({
      liveSportsPrefs: {
        enabled: true,
        selectedSports: ["football"],
        liveGamesOnly: false,
        includePrimetimeFallback: true,
        favoriteTeams: [],
        rogueKey: true,
      },
      updatedAt: new Date(Date.now() - 1400),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("profiles").doc("prof_1").update({
      liveSportsPrefs: {
        enabled: false,
        selectedSports: [],
        liveGamesOnly: false,
        includePrimetimeFallback: false,
        favoriteTeams: [],
      },
      updatedAt: new Date(Date.now() - 1300),
    })
  );

  // Create & update watchHistory under prof_1
  await assertSucceeds(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchHistory").doc("tt12345")
      .set({
        mediaId: "tt12345",
        mediaType: "movie",
        title: "Cosmos",
        posterUrl: "https://example.com/poster.jpg",
        backdropUrl: "https://example.com/bg.jpg",
        episodeId: "",
        episodeTitle: "",
        seasonNumber: 0,
        episodeNumber: 0,
        positionMs: 30000,
        durationMs: 5400000,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchHistory").doc("tt12345")
      .update({
        positionMs: 95000,
        completed: true,
        watchedEpisodeIds: ["tt12345:1:1", "tt12345:1:2"],
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Invalid watchedEpisodeIds type must fail
  await assertFails(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchHistory").doc("tt12345")
      .update({
        watchedEpisodeIds: "not-a-list",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Create watchlist & iptvFavorites under prof_1
  await assertSucceeds(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchlist").doc("tt99999")
      .set({
        mediaId: "tt99999",
        mediaType: "series",
        title: "Planet Earth",
        posterUrl: "https://example.com/pe.jpg",
        releaseYear: "2006",
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("iptvFavorites").doc("ch_101")
      .set({
        channelKey: "ch_101",
        sourceId: "src_1",
        channelName: "News HD",
        logoUrl: "https://example.com/news.png",
        streamUrl: "http://stream.example.com/live/101.m3u8",
        groupTitle: "News",
        createdAt: t0,
        updatedAt: t0,
      })
  );

  // Cross-user access to profile subcollections denied
  await assertFails(
    bobDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchHistory").get()
  );
  await assertFails(
    bobDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("watchlist").get()
  );
  await assertFails(
    bobDb
      .collection("users").doc(ALICE_UID)
      .collection("profiles").doc("prof_1")
      .collection("iptvFavorites").get()
  );
});

test("Addons and IPTV sources: owner CRUD succeeds; invalid types or @DocumentId id key fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("cinemeta").set({
      addonKey: "com.linvo.cinemeta",
      name: "Cinemeta",
      manifestUrl: "https://v3-cinemeta.strem.io/manifest.json",
      description: "Official catalog metadata",
      logoUrl: "",
      types: ["movie", "series"],
      resources: ["catalog", "meta"],
      enabled: true,
      assignedProfileIds: [],
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Updating catalogPlacement to discover / both succeeds; invalid placement fails
  const t1 = new Date(Date.now() - 4000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("cinemeta").update({
      catalogPlacement: "discover",
      updatedAt: t1,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("cyberflix").set({
      addonKey: "com.example.cyberflix",
      name: "Streaming Catalogs",
      manifestUrl: "https://catalog.example.com/manifest.json",
      description: "Streaming catalog rows",
      logoUrl: "",
      types: ["movie", "series"],
      resources: ["catalog"],
      enabled: true,
      assignedProfileIds: [],
      catalogPlacement: "both",
      enabledCatalogIds: ["bo_net_netflix_movie", "bo_net_hbo_max_series"],
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("cyberflix").update({
      enabledCatalogIds: ["bo_top20_movie", "bo_net_apple_tv_plus_series"],
      updatedAt: t1,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("cyberflix").update({
      enabledCatalogIds: "not_a_list",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("cinemeta").update({
      catalogPlacement: "invalid_tab",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Extra id key must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("addons").doc("bad_addon").set({
      id: "bad_addon",
      addonKey: "bad",
      name: "Bad",
      manifestUrl: "https://example.com/manifest.json",
      description: "",
      logoUrl: "",
      types: ["movie"],
      resources: ["stream"],
      enabled: true,
      assignedProfileIds: [],
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("iptvSources").doc("src_xtream").set({
      name: "Living Room IPTV",
      sourceType: "xtream",
      serverUrl: "http://iptv.example.com:8080",
      username: "mike",
      password: "secret",
      m3uUrl: "",
      epgUrl: "",
      enabled: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("iptvSources").doc("src_web").set({
      name: "Browser TV Portal",
      sourceType: "web",
      serverUrl: "https://portal.example.com/#/login",
      username: "",
      password: "",
      m3uUrl: "",
      epgUrl: "",
      enabled: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Invalid sourceType fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("iptvSources").doc("src_bad").set({
      name: "Invalid",
      sourceType: "apk",
      serverUrl: "",
      username: "",
      password: "",
      m3uUrl: "",
      epgUrl: "",
      enabled: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("addons").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("iptvSources").get());
});

function sampleAutoPlayConfig(overrides = {}) {
  return {
    autoPlayEnabled: true,
    autoFallbackEnabled: true,
    maxResolution: "UHD_4K",
    videoFormatPriority: ["DOLBY_VISION", "HDR10_PLUS", "HDR10", "HLG", "SDR"],
    maxMovieSizeGb: 25,
    maxEpisodeSizeGb: 8,
    remuxPolicy: "ALLOW_WITHIN_LIMITS",
    networkBandwidthCapMbps: 0,
    networkSafetyMarginPercent: 25,
    bitrateHeadroomMultiplier: 1.35,
    sustainedBufferingFallbackSec: 12,
    audioFormatPriority: ["DOLBY_ATMOS", "DOLBY_TRUEHD", "DTS_HD_MA", "EAC3", "AC3", "DTS", "AAC"],
    preferredAudioLanguages: ["en"],
    excludedAudioLanguages: ["ru"],
    unknownAudioLanguagePolicy: "ALLOW",
    preferredSubtitleLanguage: "en",
    subtitleMode: "FORCED_ONLY",
    preferSubtitlesMatchingAudio: false,
    ...overrides,
  };
}

function sampleHardwareSummary(overrides = {}) {
  return {
    maxDisplayWidth: 3840,
    maxDisplayHeight: 2160,
    supportsDolbyVision: true,
    supportedDolbyVisionProfiles: [5, 7, 8],
    supportsHdr10: true,
    supportsHdr10Plus: false,
    supportsHlg: true,
    supportsHevcHardware: true,
    supportsAv1Hardware: true,
    supportsVp9Hardware: true,
    supportedAudioFormats: ["DOLBY_ATMOS", "EAC3", "AC3", "AAC"],
    supportsAudioPassthrough: true,
    probedAtMs: Date.now() - 2000,
    ...overrides,
  };
}

test("Account AutoPlay defaults: owner create/update succeeds; wrong docId, ghost field, cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const t0 = new Date(Date.now() - 8000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("accountDefaults").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("accountDefaults").set({
      config: sampleAutoPlayConfig(),
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("accountDefaults").update({
      config: sampleAutoPlayConfig({ maxMovieSizeGb: 40, remuxPolicy: "PRIORITIZE_WHEN_SUITABLE" }),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Wrong doc ID denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("otherDoc").set({
      config: sampleAutoPlayConfig(),
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("accountDefaults").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("accountDefaults").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("accountDefaults").update({
      config: sampleAutoPlayConfig({ autoPlayEnabled: false }),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Multi-device playback profiles: isolated owner CRUD succeeds; immutable deviceId, invalid config & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const t0 = new Date(Date.now() - 10000);

  const upstairsId = "dev_upstairs_tv01";
  const downstairsId = "dev_downstairs_tv02";

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("devices").get());

  // Register two independent devices under same account
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).set({
      deviceId: upstairsId,
      displayName: "Upstairs TV",
      deviceType: "tv",
      measuredSpeedMbps: 35.5,
      speedMeasuredAtMs: Date.now() - 3000,
      hardwareSummary: sampleHardwareSummary({
        maxDisplayWidth: 1920,
        maxDisplayHeight: 1080,
        supportsDolbyVision: false,
        supportedDolbyVisionProfiles: [],
      }),
      config: sampleAutoPlayConfig({ maxResolution: "FHD_1080P", maxMovieSizeGb: 10, maxEpisodeSizeGb: 3 }),
      lastActiveAtMs: Date.now() - 1000,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(downstairsId).set({
      deviceId: downstairsId,
      displayName: "Downstairs TV",
      deviceType: "tv",
      measuredSpeedMbps: 220.0,
      speedMeasuredAtMs: Date.now() - 3000,
      hardwareSummary: sampleHardwareSummary(),
      config: sampleAutoPlayConfig({ maxMovieSizeGb: 60, remuxPolicy: "PRIORITIZE_WHEN_SUITABLE" }),
      lastActiveAtMs: Date.now() - 1000,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // List devices succeeds for owner, fails for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());

  // Rename device succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).update({
      displayName: "Upstairs 32-inch TV",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mutating deviceId must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).update({
      deviceId: "dev_hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid remuxPolicy / value poisoning must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).update({
      config: sampleAutoPlayConfig({ remuxPolicy: "INVALID_POLICY" }),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/update/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).update({
      displayName: "Hacked TV",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc(upstairsId).delete());

  // Owner can delete device
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(downstairsId).delete());
});
