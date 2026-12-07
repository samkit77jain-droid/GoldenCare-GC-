const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const PATIENT_1 = "patient_dad";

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

test("Unauthenticated user cannot read or write any CareDose document", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("patients").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("medications").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("patients").doc(PATIENT_1).set({
      userId: ALICE_UID,
      patientName: "Hack",
      patientAge: "65",
      conditionName: "BP",
      doctorName: "Dr. Rao",
      doctorSpecialty: "Cardio",
      doctorPhone: "9999999999",
      clinicName: "City Clinic",
      gracePeriodMinutes: 15,
      autoSmsEnabled: true,
      autoCallPromptEnabled: true,
      customSmsTemplate: "Missed {medicine}",
      languageCode: "en",
      selected: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage multiple unique PatientProfiles; shadow fields & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const pRef = aliceDb.collection("users").doc(ALICE_UID).collection("patients").doc(PATIENT_1);
  await assertSucceeds(
    pRef.set({
      userId: ALICE_UID,
      patientName: "Ramesh Sharma",
      patientAge: "68",
      conditionName: "Diabetes & Hypertension",
      doctorName: "Dr. Meera Patel",
      doctorSpecialty: "General Physician",
      doctorPhone: "+919876543210",
      clinicName: "CarePlus Clinic",
      gracePeriodMinutes: 15,
      autoSmsEnabled: true,
      autoCallPromptEnabled: true,
      customSmsTemplate: "Alert: {patient} missed {medicine} ({dosage}) at {time}.",
      languageCode: "en",
      selected: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update preserving createdAt succeeds
  await assertSucceeds(
    pRef.update({
      doctorName: "Dr. Arvind Kapoor",
      gracePeriodMinutes: 20,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt tamper
  await assertFails(
    pRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject cross-user read/write
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("patients").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("patients").doc(PATIENT_1).update({
      patientName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Medications: patient-scoped create, list, stock update, and ghost-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const medRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("medications")
    .doc("med_1");

  await assertSucceeds(
    medRef.set({
      userId: ALICE_UID,
      patientId: PATIENT_1,
      name: "Metformin",
      dosage: "500 mg",
      form: "TABLET",
      colorHex: "#0F6B66",
      mealRelation: "AFTER_FOOD",
      scheduleTimes: ["08:00", "20:00"],
      daysOfWeek: [1, 2, 3, 4, 5, 6, 7],
      doctorName: "Dr. Meera Patel",
      conditionTag: "Diabetes",
      instructions: "Take with warm water",
      stockCount: 30,
      refillThreshold: 5,
      notifyCaretakerOnMiss: true,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medications").get()
  );

  await assertSucceeds(
    medRef.update({
      stockCount: 29,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field `id`
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("medications")
      .doc("med_bad")
      .set({
        id: "med_bad",
        userId: ALICE_UID,
        patientId: PATIENT_1,
        name: "Aspirin",
        dosage: "75 mg",
        form: "TABLET",
        colorHex: "#D96B43",
        mealRelation: "AFTER_FOOD",
        scheduleTimes: ["09:00"],
        daysOfWeek: [1, 2, 3, 4, 5, 6, 7],
        doctorName: "",
        conditionTag: "",
        instructions: "",
        stockCount: 10,
        refillThreshold: 2,
        notifyCaretakerOnMiss: true,
        active: true,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("medications").get()
  );
});

test("Caretakers and DoseLogs: patient-scoped owner flow & cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const ctRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("caretakers")
    .doc("ct_1");

  await assertSucceeds(
    ctRef.set({
      userId: ALICE_UID,
      patientId: PATIENT_1,
      name: "Priya Sharma",
      relationship: "Daughter",
      phoneNumber: "+919811122233",
      primaryContact: true,
      smsAlertsEnabled: true,
      callAlertsEnabled: true,
      notes: "Call if evening dose missed",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ctRef.update({
      primaryContact: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const logRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("doseLogs")
    .doc("med_1_2026-12-06_0800");

  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      patientId: PATIENT_1,
      medicationId: "med_1",
      medicationName: "Metformin",
      dosage: "500 mg",
      dateKey: "2026-12-06",
      scheduledTime: "08:00",
      status: "MISSED",
      caretakerNotified: true,
      escalationChannel: "SMS",
      caretakerName: "Priya Sharma",
      note: "Auto SMS dispatched after 15m grace period",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    logRef.update({
      status: "TAKEN",
      note: "Taken late",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    logRef.update({
      status: "INVALID_STATUS",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("caretakers").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("doseLogs").get()
  );
});
