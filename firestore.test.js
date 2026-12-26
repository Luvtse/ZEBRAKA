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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("userSettings").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("dreams").get());
  await assertFails(unauthDb.collection("stories").get());
  await assertFails(
    unauthDb.collection("stories").doc("s1").set({
      userId: ALICE_UID,
      originalDreamText: "Test dream",
      finalSceneTitle: "Title",
      finalSceneDescription: "Description",
      finalMood: "calm",
      choicesMadeJson: "[]",
      inputLanguage: "en",
      outputLanguage: "en",
      status: "completed",
      sceneCount: 3,
      maxScenes: 3,
      source: "cloud",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("User profile: owner CRUD works, privilege escalation & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  // Valid create (matches CloudIdentityRepository.bootstrapUserProfile)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      displayName: "Alice Dreamer",
      email: "alice@example.com",
      preferredLanguage: "en",
      accountStatus: "active",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject client-assigned role/credit fields
  await assertFails(
    aliceDb.collection("users").doc("admin_attempt").set({
      preferredLanguage: "en",
      accountStatus: "active",
      role: "SUPER_ADMIN",
      credits: 9999,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject @DocumentId ghost 'id' field on fresh doc create
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      preferredLanguage: "en",
      accountStatus: "active",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "am",
      updatedAt: pastDate(1000),
    })
  );

  // Reject changing createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "en",
      updatedAt: futureDate(),
    })
  );

  // Cross-user read/write/list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Owner can mark pending_deletion and delete own profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "pending_deletion",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("UserSettings: language sync, optional override & migration timestamp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("userSettings").doc(ALICE_UID).set({
      interfaceLanguage: "am",
      autoSyncEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("userSettings").doc(ALICE_UID).update({
      outputLanguageOverride: "en",
      localHistoryMigratedAt: pastDate(2000),
      updatedAt: pastDate(1000),
    })
  );

  // Invalid language code fails
  await assertFails(
    aliceDb.collection("userSettings").doc(ALICE_UID).update({
      interfaceLanguage: "fr",
      updatedAt: pastDate(500),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("userSettings").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("userSettings").get());
});

test("Stories, dreams & scenes: Kotlin-mirrored writes, filtered queries & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);
  const storyId = "local_1";

  // Dream doc create
  await assertSucceeds(
    aliceDb.collection("dreams").doc("dream_1").set({
      userId: ALICE_UID,
      dreamText: "በብርጭቆ ቤተ መጽሐፍት ላይ እየተንሳፈፍኩ ነበር",
      inputLanguage: "am",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Story doc create (mirrors CloudDreamHistoryRepository.buildStoryMap)
  await assertSucceeds(
    aliceDb.collection("stories").doc(storyId).set({
      userId: ALICE_UID,
      dreamId: "dream_1",
      originalDreamText: "በብርጭቆ ቤተ መጽሐፍት ላይ እየተንሳፈፍኩ ነበር",
      finalSceneTitle: "የብርሃን ከተማ",
      finalSceneDescription: "በሰማይ ላይ የሚያበሩ መብራቶች ተገለጹ።",
      finalMood: "calm",
      choicesMadeJson: "[]",
      inputLanguage: "am",
      outputLanguage: "am",
      status: "completed",
      sceneCount: 3,
      maxScenes: 3,
      source: "local_migration",
      localRoomId: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scene subcollection create with denormalized userId
  await assertSucceeds(
    aliceDb
      .collection("stories")
      .doc(storyId)
      .collection("scenes")
      .doc("scene_3")
      .set({
        userId: ALICE_UID,
        storyId,
        sceneNumber: 3,
        sceneTitle: "የብርሃን ከተማ",
        sceneDescription: "በሰማይ ላይ የሚያበሩ መብራቶች ተገለጹ።",
        mood: "calm",
        selectedChoiceText: "ወደ ሰማይ ውጣ",
        selectedAction: "explore",
        isFinalScene: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Filtered Kotlin repository queries succeed
  await assertSucceeds(
    aliceDb.collection("stories").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("dreams").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb
      .collection("stories")
      .doc(storyId)
      .collection("scenes")
      .where("userId", "==", ALICE_UID)
      .get()
  );

  // Unfiltered top-level list queries MUST fail
  await assertFails(aliceDb.collection("stories").get());
  await assertFails(aliceDb.collection("dreams").get());

  // Cross-user read/list/delete denied
  await assertFails(bobDb.collection("stories").doc(storyId).get());
  await assertFails(
    bobDb.collection("stories").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(bobDb.collection("stories").doc(storyId).delete());
  await assertFails(
    bobDb
      .collection("stories")
      .doc(storyId)
      .collection("scenes")
      .where("userId", "==", ALICE_UID)
      .get()
  );

  // Mismatched storyId or userId in scene rejected
  await assertFails(
    aliceDb
      .collection("stories")
      .doc(storyId)
      .collection("scenes")
      .doc("bad_scene")
      .set({
        userId: ALICE_UID,
        storyId: "other_story",
        sceneNumber: 1,
        sceneTitle: "Bad",
        sceneDescription: "Mismatch",
        mood: "calm",
        isFinalScene: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Invalid mood / source rejected
  await assertFails(
    aliceDb.collection("stories").doc("bad_mood").set({
      userId: ALICE_UID,
      originalDreamText: "Test",
      finalSceneTitle: "Title",
      finalSceneDescription: "Desc",
      finalMood: "sleepy",
      choicesMadeJson: "[]",
      inputLanguage: "en",
      outputLanguage: "en",
      status: "completed",
      sceneCount: 3,
      maxScenes: 3,
      source: "cloud",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner cannot mutate userId or createdAt on update
  await assertFails(
    aliceDb.collection("stories").doc(storyId).update({
      userId: BOB_UID,
      updatedAt: pastDate(500),
    })
  );

  // Owner can delete scenes, story, and dream (account deletion flow)
  await assertSucceeds(
    aliceDb
      .collection("stories")
      .doc(storyId)
      .collection("scenes")
      .doc("scene_3")
      .delete()
  );
  await assertSucceeds(aliceDb.collection("stories").doc(storyId).delete());
  await assertSucceeds(aliceDb.collection("dreams").doc("dream_1").delete());
});

test("Phase 4 freemium: owner read-only access, cross-user denied, ALL client writes blocked", async () => {
  const ts = pastDate(10000);
  const futurePeriod = futureDate(30 * 24 * 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("creditWallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      planTier: "premium",
      availableCredits: 32,
      membershipAllowanceRemaining: 27,
      membershipAllowanceLimit: 30,
      purchasedCreditsAvailable: 5,
      reservedCredits: 1,
      membershipPeriodEndsAt: futurePeriod,
      updatedAt: ts,
    });
    await adminDb.collection("creditTransactions").doc("tx_alice_1").set({
      userId: ALICE_UID,
      transactionType: "PURCHASE",
      creditPool: "purchased_credits",
      amount: 5,
      referenceType: "credit_pack",
      referenceId: "pack_starter",
      idempotencyKey: "idem_1",
      status: "committed",
      reason: "Test credit pack",
      createdAt: ts,
    });
    await adminDb.collection("subscriptions").doc("sub_alice_1").set({
      userId: ALICE_UID,
      planTier: "premium",
      status: "active",
      periodEndsAt: futurePeriod,
      updatedAt: ts,
    });
    await adminDb.collection("entitlements").doc("free").set({
      planTier: "free",
      monthlyStoryGenerations: 3,
      scenesPerStory: 3,
      watermarkFreeSharing: false,
      premiumThemesEnabled: false,
      advancedStoryStylesEnabled: false,
      extendedHistoryEnabled: false,
    });
    await adminDb.collection("systemSettings").doc("freemiumConfig").set({
      storyCreditCost: 1,
      rateLimitPerMinute: 6,
    });
    await adminDb.collection("systemSettings").doc("privateSecrets").set({
      secretFlag: true,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Owner read allowed
  await assertSucceeds(aliceDb.collection("creditWallets").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("creditTransactions").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("subscriptions").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(aliceDb.collection("entitlements").get());
  await assertSucceeds(aliceDb.collection("systemSettings").doc("freemiumConfig").get());

  // Unfiltered ledger/subscription list denied
  await assertFails(aliceDb.collection("creditTransactions").get());
  await assertFails(aliceDb.collection("subscriptions").get());
  await assertFails(aliceDb.collection("creditWallets").get());

  // Non-public systemSettings doc denied
  await assertFails(aliceDb.collection("systemSettings").doc("privateSecrets").get());
  await assertFails(aliceDb.collection("systemSettings").get());

  // Cross-user and unauthenticated reads denied
  await assertFails(bobDb.collection("creditWallets").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("creditTransactions").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("subscriptions").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(unauthDb.collection("entitlements").get());

  // ALL client writes denied (even by wallet owner!)
  await assertFails(
    aliceDb.collection("creditWallets").doc(ALICE_UID).update({
      purchasedCreditsAvailable: 99999,
      availableCredits: 99999,
    })
  );
  await assertFails(
    aliceDb.collection("creditTransactions").doc("tx_fake").set({
      userId: ALICE_UID,
      transactionType: "PURCHASE",
      creditPool: "purchased_credits",
      amount: 1000,
      referenceType: "hack",
      referenceId: "hack",
      idempotencyKey: "fake_1",
      status: "committed",
      createdAt: ts,
    })
  );
  await assertFails(aliceDb.collection("creditTransactions").doc("tx_alice_1").delete());
  await assertFails(
    aliceDb.collection("subscriptions").doc("sub_alice_1").update({ planTier: "premium" })
  );
  await assertFails(
    aliceDb.collection("entitlements").doc("free").update({ monthlyStoryGenerations: 999 })
  );
  await assertFails(
    aliceDb.collection("systemSettings").doc("freemiumConfig").update({ storyCreditCost: 0 })
  );
});

test("Phase 5 payments: catalog read, owner history isolation, webhook blackout & zero client writes", async () => {
  const ts = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("pricingPackages").doc("starter_credits").set({
      packageId: "starter_credits",
      version: 1,
      active: true,
      kind: "credit_pack",
      nameEn: "Starter Credits (5)",
      nameAm: "መጀመሪያ ክሬዲቶች (5)",
      creditsGranted: 5,
      pricesByCurrency: { ETB: 5000, USD: 99 },
      updatedAt: ts,
    });
    await adminDb.collection("paymentOrders").doc("ord_alice_1").set({
      userId: ALICE_UID,
      packageId: "starter_credits",
      packageVersion: 1,
      provider: "chapa",
      merchantReference: "zbr_test_001",
      amountMinor: 5000,
      currency: "ETB",
      status: "succeeded",
      mode: "sandbox",
      paymentMethod: "telebirr",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("paymentTransactions").doc("ptx_alice_1").set({
      orderId: "ord_alice_1",
      userId: ALICE_UID,
      merchantReference: "zbr_test_001",
      providerReference: "chapa_ref_1",
      type: "charge",
      status: "succeeded",
      amountMinor: 5000,
      currency: "ETB",
      mode: "sandbox",
      paymentMethod: "telebirr",
      createdAt: ts,
    });
    await adminDb.collection("paymentWebhookEvents").doc("wh_1").set({
      provider: "chapa",
      txRef: "zbr_test_001",
      status: "processed",
      signatureVerified: true,
      receivedAt: ts,
    });
    await adminDb.collection("systemSettings").doc("paymentConfig").set({
      sandboxMode: true,
      usdEnabled: false,
      internationalCardsEnabled: false,
      paypalEnabled: false,
      enabledMethods: ["telebirr", "cbe_birr"],
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Signed-in catalog & paymentConfig read allowed; owner filtered queries allowed
  await assertSucceeds(aliceDb.collection("pricingPackages").get());
  await assertSucceeds(aliceDb.collection("systemSettings").doc("paymentConfig").get());
  await assertSucceeds(aliceDb.collection("paymentOrders").doc("ord_alice_1").get());
  await assertSucceeds(
    aliceDb.collection("paymentOrders").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("paymentTransactions").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered lists denied
  await assertFails(aliceDb.collection("paymentOrders").get());
  await assertFails(aliceDb.collection("paymentTransactions").get());

  // Cross-user & unauthenticated denied
  await assertFails(bobDb.collection("paymentOrders").doc("ord_alice_1").get());
  await assertFails(
    bobDb.collection("paymentOrders").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("paymentTransactions").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(unauthDb.collection("pricingPackages").get());
  await assertFails(unauthDb.collection("systemSettings").doc("paymentConfig").get());

  // paymentWebhookEvents strictly denied for ALL clients (even signed-in owner)
  await assertFails(aliceDb.collection("paymentWebhookEvents").doc("wh_1").get());
  await assertFails(aliceDb.collection("paymentWebhookEvents").get());
  await assertFails(
    aliceDb.collection("paymentWebhookEvents").doc("wh_fake").set({
      provider: "chapa",
      txRef: "zbr_fake",
      status: "processed",
      signatureVerified: true,
      receivedAt: ts,
    })
  );

  // ALL client writes to pricingPackages, paymentOrders, paymentTransactions, paymentConfig denied
  await assertFails(
    aliceDb.collection("pricingPackages").doc("starter_credits").update({
      pricesByCurrency: { ETB: 100 },
    })
  );
  await assertFails(
    aliceDb.collection("paymentOrders").doc("ord_alice_1").update({
      status: "succeeded",
      amountMinor: 1,
    })
  );
  await assertFails(
    aliceDb.collection("paymentOrders").doc("ord_fake").set({
      userId: ALICE_UID,
      packageId: "starter_credits",
      packageVersion: 1,
      provider: "chapa",
      merchantReference: "zbr_hack",
      amountMinor: 1,
      currency: "ETB",
      status: "succeeded",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("paymentOrders").doc("ord_alice_1").delete());
  await assertFails(
    aliceDb.collection("paymentTransactions").doc("ptx_fake").set({
      orderId: "ord_alice_1",
      userId: ALICE_UID,
      merchantReference: "zbr_hack",
      type: "charge",
      status: "succeeded",
      amountMinor: 5000,
      currency: "ETB",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("systemSettings").doc("paymentConfig").update({
      sandboxMode: false,
      usdEnabled: true,
    })
  );
});

