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

function validQuotaPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    freeScanUsed: false,
    creditsRemaining: 0,
    dailyScanCount: 0,
    dailyWindowDate: "2026-12-27",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAnalysisPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  const eightChecks = [
    "IP Assignment",
    "Payment Terms",
    "Non-compete",
    "Indemnification",
    "Liability Cap",
    "Termination/Kill Fee",
    "Unlimited Revisions",
    "Auto-renewal",
  ].map((category) => ({
    category,
    status: "PASS",
    severity: "NONE",
    originalQuote: "Sample quoted clause.",
    explanation: "Balanced clause.",
    freelancerImpact: "Low risk.",
    saferAlternative: "No change needed.",
  }));

  return {
    userId: uid,
    originalFilename: "client_msa.pdf",
    fileDeleted: true,
    documentTypeDetected: "Freelance Service Agreement",
    riskScore: 85,
    verdict: "LOOKS_BALANCED",
    summary: "Agreement appears generally balanced with minor items to clarify.",
    money: {
      totalFee: "$5,000",
      currency: "USD",
      paymentDue: "Net 15",
      killFee: "25%",
      lateFee: "NOT_FOUND",
    },
    deadlines: {
      dates: "Jan 15, 2027",
      noticePeriods: "14 days",
      renewalTerms: "NOT_FOUND",
      missedDeadlineConsequences: "NOT_FOUND",
    },
    checks: eightChecks,
    missingClauses: ["Late Fee"],
    negotiationScripts: [],
    createdAt: now,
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

test("Unauthenticated users cannot read or write quota profiles or analyses", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validQuotaPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("analyses").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("analyses").doc("a1").set(
      validAnalysisPayload(ALICE_UID)
    )
  );
});

test("Owner can initialize quota profile, consume free scan, and cannot reset freeScanUsed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Path 1: Zero-state create (unscanned)
  await assertSucceeds(userRef.set(validQuotaPayload(ALICE_UID)));

  // Consume free scan
  await assertSucceeds(
    userRef.update({
      freeScanUsed: true,
      dailyScanCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Path 2: Direct first-scan atomic reservation on non-existent document
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const bobRef = bobDb.collection("users").doc(BOB_UID);
  await assertSucceeds(
    bobRef.set(validQuotaPayload(BOB_UID, {
      freeScanUsed: true,
      dailyScanCount: 1,
      creditsRemaining: 0,
    }))
  );

  // Cannot reset freeScanUsed back to false
  await assertFails(
    userRef.update({
      freeScanUsed: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cannot exceed dailyScanCount cap or credits cap
  await assertFails(
    userRef.update({
      dailyScanCount: 99,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    userRef.update({
      creditsRemaining: 500,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Owner can create, list, get, and delete analyses; updates and raw source text fields are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const analysesCol = aliceDb.collection("users").doc(ALICE_UID).collection("analyses");

  // Valid create (no @DocumentId `id` field, fileDeleted === true)
  await assertSucceeds(analysesCol.doc("analysis_1").set(validAnalysisPayload(ALICE_UID)));

  // Matches Kotlin query: orderBy("createdAt", DESCENDING)
  await assertSucceeds(analysesCol.orderBy("createdAt", "desc").get());
  await assertSucceeds(analysesCol.doc("analysis_1").get());

  // Reject immutable updates
  await assertFails(analysesCol.doc("analysis_1").update({ riskScore: 100 }));

  // Reject storing source contract text / ghost fields
  await assertFails(
    analysesCol.doc("analysis_2").set(
      validAnalysisPayload(ALICE_UID, { contractText: "Leaked source document" })
    )
  );

  // Reject fileDeleted == false
  await assertFails(
    analysesCol.doc("analysis_3").set(
      validAnalysisPayload(ALICE_UID, { fileDeleted: false })
    )
  );

  // Reject tampered future timestamp
  await assertFails(
    analysesCol.doc("analysis_4").set(
      validAnalysisPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );

  // Owner can delete analysis
  await assertSucceeds(analysesCol.doc("analysis_1").delete());
});

test("Cross-user isolation: Bob cannot read, list, create, or delete Alice's records", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validQuotaPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("analyses").doc("a1").set(
      validAnalysisPayload(ALICE_UID)
    );
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("analyses").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("analyses").doc("a1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("analyses").doc("a1").delete());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("analyses").doc("a2").set(
      validAnalysisPayload(BOB_UID)
    )
  );
});
