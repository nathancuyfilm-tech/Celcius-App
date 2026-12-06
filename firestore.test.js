const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CLASS_ID = "kelas_c";

const ADMIN_UID = "uid_admin";
const ANGGOTA_UID = "uid_anggota";
const ANGGOTA2_UID = "uid_anggota_2";
const BENDAHARA_UID = "uid_bendahara";
const PDD_UID = "uid_pdd";
const SEKRETARIS_UID = "uid_sekretaris";
const WAKIL_UID = "uid_wakil";
const UNCLAIMED_UID = "uid_unclaimed";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(ms = 2000) {
  return new Date(Date.now() - ms);
}

function futureDate(ms = 60000) {
  return new Date(Date.now() + ms);
}

async function seedRosterAndClaims() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate(5000);

    await db.collection("class_config").doc("main").set({
      classId: CLASS_ID,
      className: "Kelas C",
      ownerUid: ADMIN_UID,
      firstAdminRosterId: "r_admin",
      initialized: true,
      createdAt: now,
    });

    await db.collection("class_meta").doc("officers").set({
      classId: CLASS_ID,
      primaryOfficerId: "r_admin",
      count: 1,
      updatedAt: now,
    });

    const members = [
      { id: "r_admin", uid: ADMIN_UID, name: "Admin Pertama", norm: "admin pertama", nim: "001", role: "admin" },
      { id: "r_anggota", uid: ANGGOTA_UID, name: "Budi Santoso", norm: "budi santoso", nim: "041", role: "anggota" },
      { id: "r_anggota2", uid: ANGGOTA2_UID, name: "Citra Dewi", norm: "citra dewi", nim: "042", role: "anggota" },
      { id: "r_bendahara", uid: BENDAHARA_UID, name: "Dina Kartika", norm: "dina kartika", nim: "043", role: "bendahara" },
      { id: "r_pdd", uid: PDD_UID, name: "Eko Prasetyo", norm: "eko prasetyo", nim: "044", role: "pdd" },
      { id: "r_sekretaris", uid: SEKRETARIS_UID, name: "Fani Rahma", norm: "fani rahma", nim: "045", role: "sekretaris" },
      { id: "r_wakil", uid: WAKIL_UID, name: "Gilang Ramadhan", norm: "gilang ramadhan", nim: "046", role: "wakil" },
    ];

    for (const m of members) {
      await db.collection("roster").doc(m.id).set({
        classId: CLASS_ID,
        fullName: m.name,
        normalisedName: m.norm,
        nimSuffix: m.nim,
        role: m.role,
        createdAt: now,
        updatedAt: now,
      });
      await db.collection("directory").doc(m.id).set({
        classId: CLASS_ID,
        rosterId: m.id,
        fullName: m.name,
        role: m.role,
        claimedUid: m.uid,
        optedIn: false,
        updatedAt: now,
      });
      await db.collection("identity_claims").doc(m.uid).set({
        classId: CLASS_ID,
        userId: m.uid,
        rosterId: m.id,
        claimedName: m.norm,
        claimedNimSuffix: m.nim,
        claimedAt: now,
      });
      await db.collection("roster_claims").doc(m.id).set({
        classId: CLASS_ID,
        rosterId: m.id,
        userId: m.uid,
        claimedAt: now,
      });
    }
  });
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

test("1. Signed-in user with no claim reads zero rows from every class collection", async () => {
  await seedRosterAndClaims();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate();
    await db.collection("schedules").doc("s1").set({
      classId: CLASS_ID, courseName: "Algoritma", lecturer: "Dr. Adi", room: "R101",
      dayOfWeek: 1, startMinutes: 480, endMinutes: 600, createdByUid: ADMIN_UID, createdAt: now, updatedAt: now,
    });
    await db.collection("announcements").doc("a1").set({
      classId: CLASS_ID, title: "Info", body: "Detail info", category: "umum", pinned: false,
      createdByUid: ADMIN_UID, createdByName: "Admin Pertama", createdAt: now, updatedAt: now,
    });
  });

  const unclaimedDb = testEnv.authenticatedContext(UNCLAIMED_UID).firestore();
  const collections = [
    "roster", "directory", "schedules", "assignments", "announcements",
    "materials", "documentation", "ledger", "ledger_deletions", "polls", "posts",
  ];
  for (const col of collections) {
    await assertFails(unclaimedDb.collection(col).where("classId", "==", CLASS_ID).get());
  }
});

test("2. Bootstrap first admin works once on empty DB and locks permanently afterward", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = pastDate();

  const batch1 = adminDb.batch();
  batch1.set(adminDb.collection("class_config").doc("main"), {
    classId: CLASS_ID,
    className: "Kelas C",
    ownerUid: ADMIN_UID,
    firstAdminRosterId: "r_admin",
    initialized: true,
    createdAt: now,
  });
  batch1.set(adminDb.collection("class_meta").doc("officers"), {
    classId: CLASS_ID,
    primaryOfficerId: "r_admin",
    count: 1,
    updatedAt: now,
  });
  batch1.set(adminDb.collection("roster").doc("r_admin"), {
    classId: CLASS_ID,
    fullName: "Admin Pertama",
    normalisedName: "admin pertama",
    nimSuffix: "001",
    role: "admin",
    createdAt: now,
    updatedAt: now,
  });
  batch1.set(adminDb.collection("directory").doc("r_admin"), {
    classId: CLASS_ID,
    rosterId: "r_admin",
    fullName: "Admin Pertama",
    role: "admin",
    optedIn: false,
    updatedAt: now,
  });
  await assertSucceeds(batch1.commit());

  // Second user cannot re-bootstrap class_config/main
  const attackerDb = testEnv.authenticatedContext(UNCLAIMED_UID).firestore();
  await assertFails(
    attackerDb.collection("class_config").doc("main").set({
      classId: CLASS_ID,
      className: "Hijacked",
      ownerUid: UNCLAIMED_UID,
      firstAdminRosterId: "r_hijack",
      initialized: true,
      createdAt: now,
    })
  );
});

test("3. Claim identity: first claim wins, wrong NIM rejected, blocking frees slot", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate();
    await db.collection("class_config").doc("main").set({
      classId: CLASS_ID, className: "Kelas C", ownerUid: ADMIN_UID,
      firstAdminRosterId: "r_admin", initialized: true, createdAt: now,
    });
    await db.collection("class_meta").doc("officers").set({
      classId: CLASS_ID, primaryOfficerId: "r_admin", count: 1, updatedAt: now,
    });
    await db.collection("roster").doc("r_admin").set({
      classId: CLASS_ID, fullName: "Admin Pertama", normalisedName: "admin pertama",
      nimSuffix: "001", role: "admin", createdAt: now, updatedAt: now,
    });
    await db.collection("identity_claims").doc(ADMIN_UID).set({
      classId: CLASS_ID, userId: ADMIN_UID, rosterId: "r_admin",
      claimedName: "admin pertama", claimedNimSuffix: "001", claimedAt: now,
    });
    await db.collection("roster_claims").doc("r_admin").set({
      classId: CLASS_ID, rosterId: "r_admin", userId: ADMIN_UID, claimedAt: now,
    });
    await db.collection("roster").doc("r_budi").set({
      classId: CLASS_ID, fullName: "Budi Santoso", normalisedName: "budi santoso",
      nimSuffix: "041", role: "anggota", createdAt: now, updatedAt: now,
    });
    await db.collection("roster").doc("r_nonim").set({
      classId: CLASS_ID, fullName: "Tanpa Nim", normalisedName: "tanpa nim",
      nimSuffix: "", role: "anggota", createdAt: now, updatedAt: now,
    });
  });

  const user1Db = testEnv.authenticatedContext(ANGGOTA_UID).firestore();
  const user2Db = testEnv.authenticatedContext(ANGGOTA2_UID).firestore();
  const now = pastDate();

  // Wrong NIM rejected
  const wrongBatch = user1Db.batch();
  wrongBatch.set(user1Db.collection("roster_claims").doc("r_budi"), {
    classId: CLASS_ID, rosterId: "r_budi", userId: ANGGOTA_UID, claimedAt: now,
  });
  wrongBatch.set(user1Db.collection("identity_claims").doc(ANGGOTA_UID), {
    classId: CLASS_ID, userId: ANGGOTA_UID, rosterId: "r_budi",
    claimedName: "budi santoso", claimedNimSuffix: "999", claimedAt: now,
  });
  await assertFails(wrongBatch.commit());

  // Missing NIM roster entry cannot be claimed
  const noNimBatch = user1Db.batch();
  noNimBatch.set(user1Db.collection("roster_claims").doc("r_nonim"), {
    classId: CLASS_ID, rosterId: "r_nonim", userId: ANGGOTA_UID, claimedAt: now,
  });
  noNimBatch.set(user1Db.collection("identity_claims").doc(ANGGOTA_UID), {
    classId: CLASS_ID, userId: ANGGOTA_UID, rosterId: "r_nonim",
    claimedName: "tanpa nim", claimedNimSuffix: "", claimedAt: now,
  });
  await assertFails(noNimBatch.commit());

  // Valid first claim succeeds
  const validBatch = user1Db.batch();
  validBatch.set(user1Db.collection("roster_claims").doc("r_budi"), {
    classId: CLASS_ID, rosterId: "r_budi", userId: ANGGOTA_UID, claimedAt: now,
  });
  validBatch.set(user1Db.collection("identity_claims").doc(ANGGOTA_UID), {
    classId: CLASS_ID, userId: ANGGOTA_UID, rosterId: "r_budi",
    claimedName: "budi santoso", claimedNimSuffix: "041", claimedAt: now,
  });
  await assertSucceeds(validBatch.commit());

  // Second account cannot claim same rosterId
  const secondBatch = user2Db.batch();
  secondBatch.set(user2Db.collection("roster_claims").doc("r_budi"), {
    classId: CLASS_ID, rosterId: "r_budi", userId: ANGGOTA2_UID, claimedAt: now,
  });
  secondBatch.set(user2Db.collection("identity_claims").doc(ANGGOTA2_UID), {
    classId: CLASS_ID, userId: ANGGOTA2_UID, rosterId: "r_budi",
    claimedName: "budi santoso", claimedNimSuffix: "041", claimedAt: now,
  });
  await assertFails(secondBatch.commit());

  // Admin blocks user1 and frees roster_claims/r_budi
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const blockBatch = adminDb.batch();
  blockBatch.set(adminDb.collection("blocked_users").doc(ANGGOTA_UID), {
    classId: CLASS_ID, userId: ANGGOTA_UID, rosterId: "r_budi",
    reason: "Akun salah klaim", blockedByUid: ADMIN_UID, createdAt: now,
  });
  blockBatch.delete(adminDb.collection("roster_claims").doc("r_budi"));
  await assertSucceeds(blockBatch.commit());

  // User1 is now blocked and loses read access
  await assertFails(user1Db.collection("directory").where("classId", "==", CLASS_ID).get());

  // Real person (user2) can now claim r_budi
  const reclaimBatch = user2Db.batch();
  reclaimBatch.set(user2Db.collection("roster_claims").doc("r_budi"), {
    classId: CLASS_ID, rosterId: "r_budi", userId: ANGGOTA2_UID, claimedAt: now,
  });
  reclaimBatch.set(user2Db.collection("identity_claims").doc(ANGGOTA2_UID), {
    classId: CLASS_ID, userId: ANGGOTA2_UID, rosterId: "r_budi",
    claimedName: "budi santoso", claimedNimSuffix: "041", claimedAt: now,
  });
  await assertSucceeds(reclaimBatch.commit());
});

test("4. Editing roster NIM invalidates claim; last admin/ketua cannot be deleted or demoted", async () => {
  await seedRosterAndClaims();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const anggotaDb = testEnv.authenticatedContext(ANGGOTA_UID).firestore();
  const now = pastDate();

  // Anggota initially can read directory
  await assertSucceeds(anggotaDb.collection("directory").where("classId", "==", CLASS_ID).get());

  // Admin edits anggota's NIM from 041 to 099 -> anggota immediately loses access
  const editBatch = adminDb.batch();
  editBatch.update(adminDb.collection("roster").doc("r_anggota"), {
    nimSuffix: "099", updatedAt: now,
  });
  editBatch.update(adminDb.collection("class_meta").doc("officers"), {
    primaryOfficerId: "r_admin", count: 1, updatedAt: now,
  });
  await assertSucceeds(editBatch.commit());

  await assertFails(anggotaDb.collection("directory").where("classId", "==", CLASS_ID).get());

  // Admin tries to demote themselves (last admin/ketua) -> rejected by class_meta/officers check!
  const demoteBatch = adminDb.batch();
  demoteBatch.update(adminDb.collection("roster").doc("r_admin"), {
    role: "anggota", updatedAt: now,
  });
  demoteBatch.update(adminDb.collection("class_meta").doc("officers"), {
    primaryOfficerId: "r_admin", count: 1, updatedAt: now,
  });
  await assertFails(demoteBatch.commit());

  // Admin tries to delete themselves -> rejected!
  const deleteBatch = adminDb.batch();
  deleteBatch.delete(adminDb.collection("roster").doc("r_admin"));
  deleteBatch.update(adminDb.collection("class_meta").doc("officers"), {
    primaryOfficerId: "r_admin", count: 1, updatedAt: now,
  });
  await assertFails(deleteBatch.commit());
});

test("5. Role permission matrix enforced on server", async () => {
  await seedRosterAndClaims();
  const now = pastDate();

  const anggotaDb = testEnv.authenticatedContext(ANGGOTA_UID).firestore();
  const bendaharaDb = testEnv.authenticatedContext(BENDAHARA_UID).firestore();
  const pddDb = testEnv.authenticatedContext(PDD_UID).firestore();
  const sekretarisDb = testEnv.authenticatedContext(SEKRETARIS_UID).firestore();
  const wakilDb = testEnv.authenticatedContext(WAKIL_UID).firestore();

  // Anggota cannot write schedules, announcements, documentation, ledger, or polls
  await assertFails(anggotaDb.collection("schedules").doc("s1").set({
    classId: CLASS_ID, courseName: "Matematika", lecturer: "Dr. B", room: "R1",
    dayOfWeek: 1, startMinutes: 480, endMinutes: 540, createdByUid: ANGGOTA_UID, createdAt: now, updatedAt: now,
  }));
  await assertFails(anggotaDb.collection("polls").doc("p1").set({
    classId: CLASS_ID, question: "Pilih hari?", options: ["Senin", "Selasa"],
    createdByUid: ANGGOTA_UID, createdByName: "Budi Santoso", createdAt: now,
  }));

  // Bendahara can create ledger entry, but cannot create schedule or edit roster
  await assertSucceeds(bendaharaDb.collection("ledger").doc("l1").set({
    classId: CLASS_ID, type: "INCOME", amount: 50000, category: "Kas", description: "Saldo awal",
    entryDate: "2026-12-01", entryMonth: "2026-12", createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika", createdAt: now,
  }));
  await assertFails(bendaharaDb.collection("schedules").doc("s1").set({
    classId: CLASS_ID, courseName: "Matematika", lecturer: "Dr. B", room: "R1",
    dayOfWeek: 1, startMinutes: 480, endMinutes: 540, createdByUid: BENDAHARA_UID, createdAt: now, updatedAt: now,
  }));
  await assertFails(bendaharaDb.collection("roster").doc("r_new").set({
    classId: CLASS_ID, fullName: "Baru", normalisedName: "baru", nimSuffix: "123",
    role: "anggota", createdAt: now, updatedAt: now,
  }));

  // PDD can create announcements, materials, documentation, but not assignments or ledger
  await assertSucceeds(pddDb.collection("announcements").doc("a1").set({
    classId: CLASS_ID, title: "Foto Kegiatan", body: "Sudah diunggah", category: "kegiatan", pinned: false,
    createdByUid: PDD_UID, createdByName: "Eko Prasetyo", createdAt: now, updatedAt: now,
  }));
  await assertSucceeds(pddDb.collection("materials").doc("m1").set({
    classId: CLASS_ID, course: "Basis Data", title: "Slide Pertemuan 1", description: "PDF",
    link: "https://example.com/slide.pdf", createdByUid: PDD_UID, createdByName: "Eko Prasetyo", createdAt: now, updatedAt: now,
  }));
  await assertFails(pddDb.collection("assignments").doc("t1").set({
    classId: CLASS_ID, course: "Basis Data", title: "Tugas 1", description: "Kerjakan",
    deadline: futureDate(), createdByUid: PDD_UID, createdAt: now, updatedAt: now,
  }));

  // Sekretaris can manage schedules/assignments, but NOT documentation
  await assertSucceeds(sekretarisDb.collection("schedules").doc("s1").set({
    classId: CLASS_ID, courseName: "Basis Data", lecturer: "Dr. S", room: "R2",
    dayOfWeek: 2, startMinutes: 600, endMinutes: 720, createdByUid: SEKRETARIS_UID, createdAt: now, updatedAt: now,
  }));
  await assertFails(sekretarisDb.collection("documentation").doc("d1").set({
    classId: CLASS_ID, title: "Dok", activityName: "Makrab", activityDate: "2026-12-01",
    link: "https://drive.google.com/drive/folders/abc", createdByUid: SEKRETARIS_UID, createdByName: "Fani Rahma", createdAt: now, updatedAt: now,
  }));

  // Wakil can create polls, but cannot manage roster
  await assertSucceeds(wakilDb.collection("polls").doc("p1").set({
    classId: CLASS_ID, question: "Jam pengganti?", options: ["Pagi", "Sore"],
    createdByUid: WAKIL_UID, createdByName: "Gilang Ramadhan", createdAt: now,
  }));
  await assertFails(wakilDb.collection("roster").doc("r_anggota").update({
    role: "admin", updatedAt: now,
  }));
});

test("6. Ledger reversal, atomic deletion audit, and immutability", async () => {
  await seedRosterAndClaims();
  const bendaharaDb = testEnv.authenticatedContext(BENDAHARA_UID).firestore();
  const now = pastDate();

  await assertSucceeds(bendaharaDb.collection("ledger").doc("l1").set({
    classId: CLASS_ID, type: "INCOME", amount: 100000, category: "Iuran", description: "Iuran awal",
    entryDate: "2026-12-01", entryMonth: "2026-12", createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika", createdAt: now,
  }));

  // Direct update of amount is forbidden
  await assertFails(bendaharaDb.collection("ledger").doc("l1").update({ amount: 999999 }));

  // Direct delete without audit log is forbidden
  await assertFails(bendaharaDb.collection("ledger").doc("l1").delete());

  // Reversal succeeds once atomically
  const revBatch = bendaharaDb.batch();
  revBatch.set(bendaharaDb.collection("ledger").doc("l1_rev"), {
    classId: CLASS_ID, type: "EXPENSE", amount: 100000, category: "Iuran",
    description: "Balik: Iuran awal", entryDate: "2026-12-01", entryMonth: "2026-12",
    createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika",
    reversalOf: "l1", reversalReason: "Salah input nominal", createdAt: now,
  });
  revBatch.update(bendaharaDb.collection("ledger").doc("l1"), { reversedBy: "l1_rev" });
  await assertSucceeds(revBatch.commit());

  // Cannot reverse twice
  const revTwiceBatch = bendaharaDb.batch();
  revTwiceBatch.set(bendaharaDb.collection("ledger").doc("l1_rev2"), {
    classId: CLASS_ID, type: "EXPENSE", amount: 100000, category: "Iuran",
    description: "Balik kedua", entryDate: "2026-12-01", entryMonth: "2026-12",
    createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika",
    reversalOf: "l1", reversalReason: "Coba balik dua kali", createdAt: now,
  });
  revTwiceBatch.update(bendaharaDb.collection("ledger").doc("l1"), { reversedBy: "l1_rev2" });
  await assertFails(revTwiceBatch.commit());

  // Cannot reverse a reversal
  const revOfRevBatch = bendaharaDb.batch();
  revOfRevBatch.set(bendaharaDb.collection("ledger").doc("l1_rev_rev"), {
    classId: CLASS_ID, type: "INCOME", amount: 100000, category: "Iuran",
    description: "Balik reversal", entryDate: "2026-12-01", entryMonth: "2026-12",
    createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika",
    reversalOf: "l1_rev", reversalReason: "Coba balik pembalikan", createdAt: now,
  });
  revOfRevBatch.update(bendaharaDb.collection("ledger").doc("l1_rev"), { reversedBy: "l1_rev_rev" });
  await assertFails(revOfRevBatch.commit());

  // Atomic delete of pair with audit log succeeds; audit log cannot be modified/deleted
  const delBatch = bendaharaDb.batch();
  delBatch.delete(bendaharaDb.collection("ledger").doc("l1"));
  delBatch.delete(bendaharaDb.collection("ledger").doc("l1_rev"));
  delBatch.set(bendaharaDb.collection("ledger_deletions").doc("l1"), {
    classId: CLASS_ID, deletedEntryId: "l1", entryType: "INCOME", amount: 100000,
    category: "Iuran", description: "Iuran awal", entryDate: "2026-12-01",
    reason: "Salah input transaksi", deletedByUid: BENDAHARA_UID, deletedByName: "Dina Kartika", deletedAt: now,
  });
  delBatch.set(bendaharaDb.collection("ledger_deletions").doc("l1_rev"), {
    classId: CLASS_ID, deletedEntryId: "l1_rev", entryType: "EXPENSE", amount: 100000,
    category: "Iuran", description: "Balik: Iuran awal", entryDate: "2026-12-01",
    reason: "Salah input transaksi", deletedByUid: BENDAHARA_UID, deletedByName: "Dina Kartika", deletedAt: now,
  });
  await assertSucceeds(delBatch.commit());
  await assertFails(bendaharaDb.collection("ledger_deletions").doc("l1").delete());
});

test("7. Dues (iuran_locks): prevents double payment for same person and month", async () => {
  await seedRosterAndClaims();
  const bendaharaDb = testEnv.authenticatedContext(BENDAHARA_UID).firestore();
  const now = pastDate();

  const payBatch = bendaharaDb.batch();
  payBatch.set(bendaharaDb.collection("iuran_locks").doc("r_anggota_2026-12"), {
    classId: CLASS_ID, rosterId: "r_anggota", iuranMonth: "2026-12", ledgerEntryId: "l_iuran_1", createdAt: now,
  });
  payBatch.set(bendaharaDb.collection("ledger").doc("l_iuran_1"), {
    classId: CLASS_ID, type: "INCOME", amount: 25000, category: "Iuran", description: "Iuran Desember - Budi Santoso",
    entryDate: "2026-12-05", entryMonth: "2026-12", createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika",
    iuranRosterId: "r_anggota", iuranMonth: "2026-12", createdAt: now,
  });
  await assertSucceeds(payBatch.commit());

  // Double payment rejected
  const dupBatch = bendaharaDb.batch();
  dupBatch.set(bendaharaDb.collection("iuran_locks").doc("r_anggota_2026-12"), {
    classId: CLASS_ID, rosterId: "r_anggota", iuranMonth: "2026-12", ledgerEntryId: "l_iuran_2", createdAt: now,
  });
  dupBatch.set(bendaharaDb.collection("ledger").doc("l_iuran_2"), {
    classId: CLASS_ID, type: "INCOME", amount: 25000, category: "Iuran", description: "Iuran Desember - Budi Santoso",
    entryDate: "2026-12-05", entryMonth: "2026-12", createdByUid: BENDAHARA_UID, createdByName: "Dina Kartika",
    iuranRosterId: "r_anggota", iuranMonth: "2026-12", createdAt: now,
  });
  await assertFails(dupBatch.commit());
});

test("8. Polls: single vote enforced, expired poll rejected, cross-poll option rejected", async () => {
  await seedRosterAndClaims();
  const now = pastDate();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("polls").doc("poll_active").set({
      classId: CLASS_ID, question: "Pilih tempat?", options: ["Aula", "Kelas"],
      expiresAt: futureDate(600000), createdByUid: ADMIN_UID, createdByName: "Admin Pertama", createdAt: now,
    });
    await db.collection("polls").doc("poll_expired").set({
      classId: CLASS_ID, question: "Sudah tutup", options: ["Ya", "Tidak"],
      expiresAt: pastDate(10000), createdByUid: ADMIN_UID, createdByName: "Admin Pertama", createdAt: now,
    });
  });

  const anggotaDb = testEnv.authenticatedContext(ANGGOTA_UID).firestore();

  // Option from another poll rejected
  await assertFails(
    anggotaDb.collection("polls").doc("poll_active").collection("votes").doc(ANGGOTA_UID).set({
      classId: CLASS_ID, pollId: "poll_active", optionId: "poll_expired_0",
      optionIndex: 0, userId: ANGGOTA_UID, createdAt: now,
    })
  );

  // Valid vote succeeds
  await assertSucceeds(
    anggotaDb.collection("polls").doc("poll_active").collection("votes").doc(ANGGOTA_UID).set({
      classId: CLASS_ID, pollId: "poll_active", optionId: "poll_active_0",
      optionIndex: 0, userId: ANGGOTA_UID, createdAt: now,
    })
  );

  // Second vote / changing vote rejected
  await assertFails(
    anggotaDb.collection("polls").doc("poll_active").collection("votes").doc(ANGGOTA_UID).set({
      classId: CLASS_ID, pollId: "poll_active", optionId: "poll_active_1",
      optionIndex: 1, userId: ANGGOTA_UID, createdAt: now,
    })
  );

  // Expired poll rejected
  await assertFails(
    anggotaDb.collection("polls").doc("poll_expired").collection("votes").doc(ANGGOTA_UID).set({
      classId: CLASS_ID, pollId: "poll_expired", optionId: "poll_expired_0",
      optionIndex: 0, userId: ANGGOTA_UID, createdAt: now,
    })
  );
});

test("9. Task progress is private to owner (invisible to other members and officers)", async () => {
  await seedRosterAndClaims();
  const anggotaDb = testEnv.authenticatedContext(ANGGOTA_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const anggota2Db = testEnv.authenticatedContext(ANGGOTA2_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    anggotaDb.collection("users").doc(ANGGOTA_UID).collection("task_progress").doc("assign_1").set({
      userId: ANGGOTA_UID, assignmentId: "assign_1", status: "SEDANG_DIKERJAKAN", updatedAt: now,
    })
  );

  await assertFails(anggota2Db.collection("users").doc(ANGGOTA_UID).collection("task_progress").get());
  await assertFails(adminDb.collection("users").doc(ANGGOTA_UID).collection("task_progress").get());
  await assertFails(adminDb.collection("users").doc(ANGGOTA_UID).collection("task_progress").doc("assign_1").get());
});

test("10. Documentation links allow only official Google hosts and reject lookalikes", async () => {
  await seedRosterAndClaims();
  const pddDb = testEnv.authenticatedContext(PDD_UID).firestore();
  const now = pastDate();

  await assertSucceeds(pddDb.collection("documentation").doc("d_ok_1").set({
    classId: CLASS_ID, title: "Foto Makrab", activityName: "Makrab 2026", activityDate: "2026-12-01",
    link: "https://drive.google.com/drive/folders/12345",
    createdByUid: PDD_UID, createdByName: "Eko Prasetyo", createdAt: now, updatedAt: now,
  }));
  await assertSucceeds(pddDb.collection("documentation").doc("d_ok_2").set({
    classId: CLASS_ID, title: "Album", activityName: "Wisuda", activityDate: "2026-12-02",
    link: "https://photos.app.goo.gl/xyz123",
    createdByUid: PDD_UID, createdByName: "Eko Prasetyo", createdAt: now, updatedAt: now,
  }));

  // Lookalike & http rejected
  await assertFails(pddDb.collection("documentation").doc("d_bad_1").set({
    classId: CLASS_ID, title: "Phish", activityName: "Test", activityDate: "2026-12-01",
    link: "https://drive.google.com.evil.com/drive/folders/12345",
    createdByUid: PDD_UID, createdByName: "Eko Prasetyo", createdAt: now, updatedAt: now,
  }));
  await assertFails(pddDb.collection("documentation").doc("d_bad_2").set({
    classId: CLASS_ID, title: "HTTP", activityName: "Test", activityDate: "2026-12-01",
    link: "http://drive.google.com/drive/folders/12345",
    createdByUid: PDD_UID, createdByName: "Eko Prasetyo", createdAt: now, updatedAt: now,
  }));
});

test("11. Email webhook config & email subscriptions protect privacy and enforce roles", async () => {
  await seedRosterAndClaims();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const pddDb = testEnv.authenticatedContext(PDD_UID).firestore();
  const bendaharaDb = testEnv.authenticatedContext(BENDAHARA_UID).firestore();
  const anggotaDb = testEnv.authenticatedContext(ANGGOTA_UID).firestore();
  const anggota2Db = testEnv.authenticatedContext(ANGGOTA2_UID).firestore();
  const unclaimedDb = testEnv.authenticatedContext(UNCLAIMED_UID).firestore();
  const now = pastDate();

  // Only admin/ketua can configure email_webhook; http:// and short secrets rejected
  await assertFails(adminDb.collection("class_meta").doc("email_webhook").set({
    classId: CLASS_ID,
    webhookUrl: "http://script.google.com/macros/s/abc/exec",
    secret: "rahasia123",
    enabled: true,
    updatedByUid: ADMIN_UID,
    updatedAt: now,
  }));
  await assertFails(pddDb.collection("class_meta").doc("email_webhook").set({
    classId: CLASS_ID,
    webhookUrl: "https://script.google.com/macros/s/abc/exec",
    secret: "rahasia123",
    enabled: true,
    updatedByUid: PDD_UID,
    updatedAt: now,
  }));
  await assertSucceeds(adminDb.collection("class_meta").doc("email_webhook").set({
    classId: CLASS_ID,
    webhookUrl: "https://script.google.com/macros/s/abc/exec",
    secret: "rahasia123",
    enabled: true,
    updatedByUid: ADMIN_UID,
    updatedAt: now,
  }));

  // Publishers (e.g., PDD) can read email_webhook, while anggota & bendahara cannot
  await assertSucceeds(pddDb.collection("class_meta").doc("email_webhook").get());
  await assertFails(anggotaDb.collection("class_meta").doc("email_webhook").get());
  await assertFails(bendaharaDb.collection("class_meta").doc("email_webhook").get());

  // Claimed member can create/update their own email subscription; invalid email or cross-user fails
  await assertFails(anggotaDb.collection("email_subscriptions").doc(ANGGOTA_UID).set({
    classId: CLASS_ID,
    userId: ANGGOTA_UID,
    email: "not-an-email",
    fullName: "Budi Santoso",
    enabled: true,
    updatedAt: now,
  }));
  await assertFails(anggotaDb.collection("email_subscriptions").doc(ANGGOTA2_UID).set({
    classId: CLASS_ID,
    userId: ANGGOTA2_UID,
    email: "citra@gmail.com",
    fullName: "Citra Dewi",
    enabled: true,
    updatedAt: now,
  }));
  await assertFails(unclaimedDb.collection("email_subscriptions").doc(UNCLAIMED_UID).set({
    classId: CLASS_ID,
    userId: UNCLAIMED_UID,
    email: "unclaimed@gmail.com",
    fullName: "Tanpa Klaim",
    enabled: true,
    updatedAt: now,
  }));
  await assertSucceeds(anggotaDb.collection("email_subscriptions").doc(ANGGOTA_UID).set({
    classId: CLASS_ID,
    userId: ANGGOTA_UID,
    email: "budi.santoso@gmail.com",
    fullName: "Budi Santoso",
    enabled: true,
    updatedAt: now,
  }));

  // Ordinary members & bendahara cannot list other members' emails; publishers can list to dispatch emails
  await assertFails(anggota2Db.collection("email_subscriptions").where("classId", "==", CLASS_ID).get());
  await assertFails(bendaharaDb.collection("email_subscriptions").where("classId", "==", CLASS_ID).get());
  await assertSucceeds(pddDb.collection("email_subscriptions").where("classId", "==", CLASS_ID).get());
});

