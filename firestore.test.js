const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_wealth_123";
const BOB_UID = "bob_wealth_456";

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

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users are denied all access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      txnDate: "2026-12-23",
      monthKey: "2026-12",
      type: "EXPENSE",
      amountPaise: 50000,
      accountId: "acc_1",
      accountName: "HDFC Savings",
      categoryId: "cat_food",
      categoryName: "Dining",
      merchant: "Swiggy",
      note: "",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Cross-user reads and writes are denied across subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("accounts").doc("bob_acc").set({
      userId: BOB_UID,
      name: "Bob ICICI",
      type: "BANK",
      institution: "ICICI",
      accountLast4: "4321",
      balancePaise: 15000000,
      liability: false,
      colorKey: "navy",
      createdAt: pastDate(10000),
      updatedAt: pastDate(10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_acc").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_acc").update({
      balancePaise: 0,
      updatedAt: pastDate(),
    })
  );
});

test("Owner can create and partially update profile, accounts, and transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(15000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Aarav Mehta",
      email: "aarav@example.com",
      hideAmounts: false,
      appLockEnabled: false,
      biometricEnabled: false,
      darkMode: "SYSTEM",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      hideAmounts: true,
      updatedAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_hdfc").set({
      userId: ALICE_UID,
      name: "HDFC Salary",
      type: "BANK",
      institution: "HDFC Bank",
      accountLast4: "1234",
      balancePaise: 24500000,
      liability: false,
      colorKey: "teal",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_100").set({
      userId: ALICE_UID,
      txnDate: "2026-12-23",
      monthKey: "2026-12",
      type: "EXPENSE",
      amountPaise: 125000,
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      categoryId: "cat_dining",
      categoryName: "Dining",
      merchant: "Swiggy",
      note: "Dinner",
      utrRrn: "435612349876",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad").set({
      id: "tx_bad",
      userId: ALICE_UID,
      txnDate: "2026-12-23",
      monthKey: "2026-12",
      type: "EXPENSE",
      amountPaise: 1000,
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      categoryId: "cat_dining",
      categoryName: "Dining",
      merchant: "Bad",
      note: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject negative/zero transaction amount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_zero").set({
      userId: ALICE_UID,
      txnDate: "2026-12-23",
      monthKey: "2026-12",
      type: "EXPENSE",
      amountPaise: 0,
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      categoryId: "cat_dining",
      categoryName: "Dining",
      merchant: "Zero",
      note: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_future").set({
      userId: ALICE_UID,
      txnDate: "2026-12-23",
      monthKey: "2026-12",
      type: "INCOME",
      amountPaise: 1000,
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      categoryId: "cat_salary",
      categoryName: "Salary",
      merchant: "Employer",
      note: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: pastDate(),
    })
  );
});

test("Monthly archives are immutable after creation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const archiveRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("monthlyArchives")
    .doc("2026-11");

  await assertSucceeds(
    archiveRef.set({
      userId: ALICE_UID,
      monthKey: "2026-11",
      incomePaise: 18000000,
      expensePaise: 9200000,
      netSavingsPaise: 8800000,
      savingsRatePct: 48.89,
      netWorthPaise: 125000000,
      totalBudgetedPaise: 8500000,
      totalSpentPaise: 7800000,
      totalCarryForwardNextPaise: 700000,
      budgetCount: 4,
      createdAt: created,
    })
  );

  await assertFails(
    archiveRef.update({
      incomePaise: 99999999,
    })
  );
});

test("Holdings and cashflows enforce schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("holdings").doc("h_mf_1").set({
      userId: ALICE_UID,
      assetClass: "MUTUAL_FUND",
      symbolOrIsin: "INF179K01BE2",
      name: "HDFC Flexi Cap Direct",
      quantity: 120.5,
      avgCostPaise: 152000,
      currentValuePaise: 24500000,
      interestRateBps: 0,
      lastValuedDate: "2026-12-23",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cashflows").doc("cf_1").set({
      userId: ALICE_UID,
      holdingId: "h_mf_1",
      flowDate: "2025-01-10",
      flowType: "SIP",
      amountPaise: -2500000,
      units: 15.2,
      navOrPricePaise: 164474,
      note: "Monthly SIP",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cashflows").doc("cf_bad").set({
      userId: ALICE_UID,
      holdingId: "h_mf_1",
      flowDate: "2025-01-10",
      flowType: "SIP",
      amountPaise: 0,
      units: 1,
      navOrPricePaise: 100,
      note: "Zero flow invalid",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Counterparty entries and settlements enforce ownership, schema, and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Naran electricity bill example: ₹2,000 receivable
  const entryRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("counterpartyEntries")
    .doc("entry_naran");

  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      direction: "RECEIVABLE",
      personName: "Naran",
      mobileNumber: "9876543210",
      txnDate: "2026-12-20",
      amountPaise: 200000,
      settledPaise: 0,
      purpose: "Electricity Bill",
      expectedDueDate: "2026-12-30",
      customReminderDate: "2026-12-28",
      autoRemind3Days: true,
      autoRemindOnDue: true,
      status: "PENDING",
      ledgerSynced: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial settlement: Naran returns ₹500
  const settlementRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settlements")
    .doc("settle_naran_1");

  await assertSucceeds(
    settlementRef.set({
      userId: ALICE_UID,
      entryId: "entry_naran",
      direction: "RECEIVABLE",
      personName: "Naran",
      amountPaise: 50000,
      paymentDate: "2026-12-23",
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      note: "Partial UPI return",
      ledgerTxnId: "tx_settle_1",
      createdAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    entryRef.update({
      settledPaise: 50000,
      status: "PARTIALLY_SETTLED",
      updatedAt: pastDate(1000),
    })
  );

  // Settlements are immutable payment history records
  await assertFails(settlementRef.update({ amountPaise: 10000 }));

  // Bob cannot read or mutate Alice's entries or settlements
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("counterpartyEntries").doc("entry_naran").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settlements").get()
  );
});

test("Phase 5 loans, income sources, subscriptions, and commitment payments enforce rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const loanRef = aliceDb.collection("users").doc(ALICE_UID).collection("loans").doc("loan_home");
  await assertSucceeds(
    loanRef.set({
      userId: ALICE_UID,
      loanName: "Home Loan",
      lender: "HDFC Bank",
      principalPaise: 500000000,
      interestRateBps: 850,
      emiAmountPaise: 4339100,
      tenureMonths: 240,
      paidPaise: 0,
      paidInstallments: 0,
      nextDueDate: "2026-12-26",
      autoRemind3Days: true,
      note: "Auto-debit ECS",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("incomeSources").doc("inc_rent").set({
      userId: ALICE_UID,
      sourceName: "Flat Rental",
      sourceType: "Rental Income",
      amountPaise: 2200000,
      frequency: "MONTHLY",
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      nextDate: "2027-01-05",
      notes: "Tenant NEFT",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subscriptions").doc("sub_jio").set({
      userId: ALICE_UID,
      serviceName: "Jio Prepaid 84d",
      category: "Mobile Recharge",
      amountPaise: 85900,
      billingDate: "2026-10-03",
      renewalDate: "2026-12-26",
      frequency: "DAYS_84",
      status: "ACTIVE",
      autoRemind3Days: true,
      notes: "Primary SIM",
      createdAt: created,
      updatedAt: created,
    })
  );

  const payRef = aliceDb.collection("users").doc(ALICE_UID).collection("commitmentPayments").doc("cp_1");
  await assertSucceeds(
    payRef.set({
      userId: ALICE_UID,
      kind: "LOAN_EMI",
      itemId: "loan_home",
      title: "Home Loan",
      amountPaise: 4339100,
      paymentDate: "2026-12-23",
      accountId: "acc_hdfc",
      accountName: "HDFC Salary",
      note: "Installment #1",
      createdAt: pastDate(2000),
    })
  );

  // Payment history is immutable
  await assertFails(payRef.update({ amountPaise: 100 }));

  // Invalid negative/zero loan principal rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("loans").doc("loan_bad").set({
      userId: ALICE_UID,
      loanName: "Bad",
      lender: "Bank",
      principalPaise: 0,
      interestRateBps: 850,
      emiAmountPaise: 1000,
      tenureMonths: 12,
      paidPaise: 0,
      paidInstallments: 0,
      nextDueDate: "2026-12-26",
      autoRemind3Days: true,
      note: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("loans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("subscriptions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("incomeSources").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("commitmentPayments").get());
});

