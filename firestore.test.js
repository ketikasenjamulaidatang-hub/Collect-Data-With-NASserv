const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_jarot";
const TECH_ALICE = "tech_alice";
const TECH_BOB = "tech_bob";
const ADMIN_EMAIL = "ketikasenjamulaidatang@gmail.com";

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
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("technicians").get());
  await assertFails(unauth.collection("seats").get());
  await assertFails(unauth.collection("photo_categories").where("active", "==", true).get());
  await assertFails(unauth.collection("roster_names").where("active", "==", true).get());
  await assertFails(unauth.collection("app_settings").doc("global").get());
  await assertFails(unauth.collection("users").doc(TECH_ALICE).collection("photo_records").get());
});

test("Technician registration enforces 13-seat capacity and blocks 14th user and role escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(TECH_ALICE, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Atomic batch: claim seat 1 + create technician profile
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("seats").doc("1"), {
    seatNumber: "1",
    uid: TECH_ALICE,
    fullName: "Alice Teknisi",
    email: "alice@gmail.com",
    createdAt: now,
  });
  batch.set(aliceDb.collection("technicians").doc(TECH_ALICE), {
    userId: TECH_ALICE,
    email: "alice@gmail.com",
    fullName: "Alice Teknisi",
    techCode: "TKN-01",
    phone: "08123456789",
    team: "Tim Barat",
    seatNumber: "1",
    role: "TEKNISI",
    active: true,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // 13th seat ("13") must succeed for user 13
  const user13Db = testEnv.authenticatedContext("user_13", {
    email: "u13@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    user13Db.collection("seats").doc("13").set({
      seatNumber: "13",
      uid: "user_13",
      fullName: "User Tiga Belas",
      email: "u13@gmail.com",
      createdAt: now,
    })
  );

  // 14th seat ("14") must strictly fail
  const user14Db = testEnv.authenticatedContext("user_14", {
    email: "u14@gmail.com",
    email_verified: true,
  }).firestore();
  await assertFails(
    user14Db.collection("seats").doc("14").set({
      seatNumber: "14",
      uid: "user_14",
      fullName: "User Empat Belas",
      email: "u14@gmail.com",
      createdAt: now,
    })
  );

  // Escalation to ADMIN via create must fail
  const bobDb = testEnv.authenticatedContext(TECH_BOB, {
    email: "bob@gmail.com",
    email_verified: true,
  }).firestore();
  const badBatch = bobDb.batch();
  badBatch.set(bobDb.collection("seats").doc("2"), {
    seatNumber: "2",
    uid: TECH_BOB,
    fullName: "Bob",
    email: "bob@gmail.com",
    createdAt: now,
  });
  badBatch.set(bobDb.collection("technicians").doc(TECH_BOB), {
    userId: TECH_BOB,
    email: "bob@gmail.com",
    fullName: "Bob",
    techCode: "TKN-02",
    phone: "",
    team: "Tim",
    seatNumber: "2",
    role: "ADMIN",
    active: true,
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(badBatch.commit());

  // Cross-user PII read must fail
  await assertFails(bobDb.collection("technicians").doc(TECH_ALICE).get());
  await assertFails(bobDb.collection("technicians").get());
  await assertFails(bobDb.collection("seats").doc("1").get());
});

test("Bootstrapped Admin email_verified check & Admin Panel category/settings CRUD", async () => {
  const spoofAdmin = testEnv.authenticatedContext("spoof", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    spoofAdmin.collection("app_settings").doc("global").set({
      appTitle: "Hacked",
      subtitle: "v1",
      driveRootFolderName: "Root",
      driveParentFolderId: "",
      maxUsers: 13,
      requireSelfieCheckIn: true,
      updatedBy: "spoof",
      createdAt: now,
      updatedAt: now,
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("app_settings").doc("global").set({
      appTitle: "Collect Data Foto FTTH",
      subtitle: "by mas jarot v1",
      driveRootFolderName: "Collect Data Foto FTTH",
      driveParentFolderId: "1abcDriveFolderId",
      maxUsers: 13,
      requireSelfieCheckIn: true,
      updatedBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("photo_categories").doc("cat_tiang").set({
      code: "A",
      title: "Foto Tiang",
      driveFolderName: "Foto Tiang",
      requiresAssetId: true,
      assetIdLabel: "ID Tiang",
      sortOrder: 1,
      active: true,
      items: ["Tinggi cor", "Lebar cor", "Label tiang"],
      createdAt: now,
      updatedAt: now,
    })
  );

  const aliceDb = testEnv.authenticatedContext(TECH_ALICE, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("photo_categories").where("active", "==", true).get()
  );
  await assertFails(aliceDb.collection("photo_categories").get());
  await assertFails(
    aliceDb.collection("photo_categories").doc("cat_hack").set({
      code: "Z",
      title: "Hack",
      driveFolderName: "Hack",
      requiresAssetId: false,
      assetIdLabel: "",
      sortOrder: 9,
      active: true,
      items: ["X"],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User-scoped attendance and FTTH photo_records create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(TECH_ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(TECH_BOB).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(TECH_ALICE).collection("attendance").doc("2026-12-17").set({
      userId: TECH_ALICE,
      technicianName: "Alice Teknisi",
      googleEmail: "alice@gmail.com",
      workLocation: "Jl. Merdeka Cluster A",
      dateKey: "2026-12-17",
      latitude: -6.2,
      longitude: 106.8,
      driveFolderPath: "Absen_Selfie",
      localPath: "/data/user/0/app/files/selfie.jpg",
      uploadStatus: "PENDING",
      capturedAtText: "17/12/2026 08:15:00",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(TECH_ALICE).collection("photo_records").doc("rec_1").set({
      userId: TECH_ALICE,
      technicianName: "Alice Teknisi",
      googleEmail: "alice@gmail.com",
      workLocation: "Jl. Merdeka Cluster A",
      categoryCode: "A",
      categoryTitle: "Foto Tiang",
      assetId: "TG-001",
      itemTitle: "Tinggi cor",
      driveFolderPath: "Foto Tiang/TG-001",
      localPath: "/data/user/0/app/files/tg001.jpg",
      uploadStatus: "PENDING",
      latitude: -6.2,
      longitude: 106.8,
      capturedAtText: "17/12/2026 08:20:00",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(TECH_ALICE).collection("photo_records").doc("rec_1").update({
      driveFileId: "drive_file_123",
      driveWebLink: "https://drive.google.com/file/d/drive_file_123/view",
      uploadStatus: "UPLOADED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(bobDb.collection("users").doc(TECH_ALICE).collection("photo_records").get());
  await assertFails(bobDb.collection("users").doc(TECH_ALICE).collection("attendance").get());
});
