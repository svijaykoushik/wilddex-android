const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trainer_123";
const BOB_UID = "bob_trainer_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCreaturePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    speciesKey: "vulpes_vulpes",
    commonName: "Red Fox",
    scientificName: "Vulpes vulpes",
    rarity: "UNCOMMON",
    habitat: "Forests and Grasslands",
    diet: "Omnivore",
    shortDescription: "A clever, adaptable forest runner known for its bright russet coat.",
    abilities: [
      { name: "Agility", level: 0.85 },
      { name: "Night Vision", level: 0.7 },
    ],
    moves: [
      { name: "Pounce", type: "Agile" },
      { name: "Quick Dash", type: "Speed" },
    ],
    lore: {
      scientific: "Widespread across Northern Hemisphere woodlands and meadows.",
      folklore: "Known in stories worldwide for quick wit and clever escapes.",
      poetic: "A flicker of amber flame moving silently through twilight trees.",
    },
    favorite: false,
    sourceType: "sample",
    drawableKey: "img_red_fox",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write creatures or preferences", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("creatures").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("creatures")
      .doc("fox_1")
      .set(validCreaturePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("shortcuts").get()
  );
});

test("Authenticated owner can create, list, favorite-toggle, rename, and release creatures", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const creaturesRef = aliceDb.collection("users").doc(ALICE_UID).collection("creatures");

  // Empty subcollection list succeeds
  await assertSucceeds(creaturesRef.get());

  // Create valid creature (no @DocumentId `id` field)
  await assertSucceeds(creaturesRef.doc("vulpes_vulpes").set(validCreaturePayload(ALICE_UID)));

  // List populated collection succeeds
  await assertSucceeds(creaturesRef.get());

  // Partial update: favorite toggle
  await assertSucceeds(
    creaturesRef.doc("vulpes_vulpes").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update: rename commonName + favorite
  await assertSucceeds(
    creaturesRef.doc("vulpes_vulpes").update({
      commonName: "Crimson Fox",
      favorite: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Release (delete) succeeds
  await assertSucceeds(creaturesRef.doc("vulpes_vulpes").delete());
});

test("Rejects immutable field mutation, shadow fields, future timestamps, and @DocumentId id key", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const creaturesRef = aliceDb.collection("users").doc(ALICE_UID).collection("creatures");

  await assertSucceeds(creaturesRef.doc("fox_1").set(validCreaturePayload(ALICE_UID)));

  // Reject immutable createdAt modification
  await assertFails(
    creaturesRef.doc("fox_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    creaturesRef.doc("fox_2").set(validCreaturePayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject @DocumentId `id` key in payload
  await assertFails(
    creaturesRef.doc("fox_3").set(validCreaturePayload(ALICE_UID, { id: "fox_3" }))
  );

  // Reject future timestamp
  await assertFails(
    creaturesRef.doc("fox_4").set(
      validCreaturePayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Reject invalid rarity enum
  await assertFails(
    creaturesRef.doc("fox_5").set(validCreaturePayload(ALICE_UID, { rarity: "MYTHICAL" }))
  );

  // Accept valid aiSource badges (OBSERVER, SCOUT, RANGER, GEMMA_LOCAL, GEMINI_NANO, GEMINI_CLOUD)
  for (const source of ["OBSERVER", "SCOUT", "RANGER", "GEMMA_LOCAL", "GEMINI_NANO", "GEMINI_CLOUD"]) {
    await assertSucceeds(
      creaturesRef
        .doc(`scanned_${source.toLowerCase()}`)
        .set(validCreaturePayload(ALICE_UID, { sourceType: "scanned", aiSource: source }))
    );
  }

  // Reject invalid aiSource value
  await assertFails(
    creaturesRef
      .doc("scanned_bad")
      .set(validCreaturePayload(ALICE_UID, { sourceType: "scanned", aiSource: "UNKNOWN_ENGINE" }))
  );

  // Accept scanned creature with local photoUri and capped-resolution photoData
  const scannedWithPhoto = validCreaturePayload(ALICE_UID, {
    sourceType: "scanned",
    aiSource: "GEMMA_LOCAL",
    photoUri: "file:///data/user/0/com.aistudio.wilddex.retro/files/captured_photos/scan_1.jpg",
    photoData: "A".repeat(1024),
  });
  delete scannedWithPhoto.drawableKey;
  await assertSucceeds(creaturesRef.doc("scanned_with_photo").set(scannedWithPhoto));

  // Subsequent favorite toggle on a creature with photoData succeeds
  await assertSucceeds(
    creaturesRef.doc("scanned_with_photo").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject oversized photoData (> 200,000 chars)
  await assertFails(
    creaturesRef.doc("scanned_oversized_photo").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "GEMMA_LOCAL",
        photoData: "A".repeat(200001),
      })
    )
  );

  // Reject non-string photoData
  await assertFails(
    creaturesRef.doc("scanned_bad_photo_type").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "GEMMA_LOCAL",
        photoData: 12345,
      })
    )
  );

  // Accept optional confidenceScore in [0, 1] for offline scans & allow subsequent favorite update
  await assertSucceeds(
    creaturesRef.doc("scanned_confidence_valid").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "GEMMA_LOCAL",
        confidenceScore: 0.75,
      })
    )
  );
  await assertSucceeds(
    creaturesRef.doc("scanned_confidence_valid").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range or non-numeric confidenceScore
  await assertFails(
    creaturesRef.doc("scanned_confidence_negative").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "GEMMA_LOCAL",
        confidenceScore: -0.01,
      })
    )
  );
  await assertFails(
    creaturesRef.doc("scanned_confidence_over_one").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "GEMMA_LOCAL",
        confidenceScore: 1.01,
      })
    )
  );
  await assertFails(
    creaturesRef.doc("scanned_confidence_string").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "GEMMA_LOCAL",
        confidenceScore: "0.85",
      })
    )
  );

  // Accept optional backdated capturedAt independently of createdAt/updatedAt and preserve on update
  const originalCaptureDate = new Date(Date.now() - 3600 * 1000);
  await assertSucceeds(
    creaturesRef.doc("offline_claimed_fox").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "OBSERVER",
        capturedAt: originalCaptureDate,
      })
    )
  );
  await assertSucceeds(
    creaturesRef.doc("offline_claimed_fox").update({
      commonName: "OfflineClaimedFox",
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject mutating capturedAt on update
  await assertFails(
    creaturesRef.doc("offline_claimed_fox").update({
      capturedAt: new Date(Date.now() - 1000),
      favorite: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Reject future capturedAt on create
  await assertFails(
    creaturesRef.doc("future_capture_fox").set(
      validCreaturePayload(ALICE_UID, {
        capturedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Accept optional structured identificationDetails & preserve immutability on updates
  await assertSucceeds(
    creaturesRef.doc("scanned_with_provenance").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "SCOUT",
        confidenceScore: 0.86,
        identificationDetails: {
          schemaVersion: 1,
          modelName: "Scout",
          modelKey: "SCOUT",
          topLabel: "red fox, Vulpes vulpes",
          topScore: 0.86,
          candidates: [
            { rawLabel: "red fox, Vulpes vulpes", score: 0.86, role: "selected" },
            { rawLabel: "kit fox, Vulpes macrotis", score: 0.08, role: "supporting" },
          ],
          mapping: {
            originalClassification: "red fox, Vulpes vulpes",
            indexEntryName: "Red Fox",
            resolvedCommonName: "Red Fox",
            resolvedScientificName: "Vulpes vulpes",
            mappingRelation: "Direct index match",
            resolutionSummary: "Matched model output directly to WildDex index entry Red Fox.",
            taxonomicRank: "Species",
            sourceIndexName: "ImageNet-1K",
          },
        },
      })
    )
  );
  await assertSucceeds(
    creaturesRef.doc("scanned_with_provenance").update({
      commonName: "Forest Rusty",
      favorite: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    creaturesRef.doc("scanned_with_provenance").update({
      favorite: false,
      updatedAt: new Date(Date.now() - 300),
      identificationDetails: {
        schemaVersion: 1,
        modelName: "Tampered",
        candidates: [],
      },
    })
  );
  await assertFails(
    creaturesRef.doc("scanned_bad_provenance_score").set(
      validCreaturePayload(ALICE_UID, {
        sourceType: "scanned",
        aiSource: "SCOUT",
        identificationDetails: {
          schemaVersion: 1,
          modelName: "Scout",
          candidates: [{ rawLabel: "red fox", score: 1.5, role: "selected" }],
        },
      })
    )
  );
});

test("Cross-user isolation blocks Bob from reading, updating, or deleting Alice's creatures", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("creatures")
      .doc("fox_1")
      .set(validCreaturePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCreatures = bobDb.collection("users").doc(ALICE_UID).collection("creatures");

  await assertFails(aliceCreatures.get());
  await assertFails(aliceCreatures.doc("fox_1").get());
  await assertFails(
    aliceCreatures.doc("fox_1").update({ favorite: true, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(aliceCreatures.doc("fox_1").delete());
});

test("Owner can create and update shortcut preferences while blocking cross-user and oversized lists", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const prefRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("preferences")
    .doc("shortcuts");
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      pinnedShortcuts: ["PICK_PHOTO", "TRY_SAMPLE", "FAVORITES", "GUIDE"],
      showScannerTips: true,
      autoSaveScans: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    prefRef.update({
      pinnedShortcuts: ["PICK_PHOTO", "FAVORITES"],
      showScannerTips: false,
      autoSaveScans: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Oversized shortcuts list fails
  await assertFails(
    prefRef.update({
      pinnedShortcuts: ["A", "B", "C", "D", "E", "F", "G"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("shortcuts").get()
  );
});
