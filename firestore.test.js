const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_quant_01";
const BOB_UID = "bob_quant_02";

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

test("Unauthenticated user cannot read or write any trading collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("positions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("strategies").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("signal_scans").get());
});

test("Account creation, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("primary").set({
      userId: ALICE_UID,
      cashBalance: 100000.0,
      initialCapital: 100000.0,
      realizedPnl: 0.0,
      maxDailyDrawdownPct: 10.0,
      defaultRiskPerTradePct: 2.0,
      killSwitchEnabled: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("primary").update({
      killSwitchEnabled: true,
      maxDailyDrawdownPct: 7.5,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("primary").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("primary").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("accounts").doc("primary").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("accounts").get());
});

test("Positions enforce schema, OPEN creation, terminal CLOSED lock, and no @DocumentId field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_1").set({
      userId: ALICE_UID,
      symbol: "BTC/USDT",
      assetClass: "CRYPTO",
      side: "LONG",
      quantity: 0.25,
      entryPrice: 95000.0,
      leverage: 2.0,
      strategyName: "Manual",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject redundant id field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_2").set({
      id: "pos_2",
      userId: ALICE_UID,
      symbol: "BTC/USDT",
      assetClass: "CRYPTO",
      side: "LONG",
      quantity: 0.25,
      entryPrice: 95000.0,
      leverage: 2.0,
      strategyName: "Manual",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Update SL/TP and Trailing Stop while OPEN succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_1").update({
      stopLoss: 93800.0,
      takeProfit: 98500.0,
      trailingStopPct: 1.5,
      peakPrice: 95400.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject out-of-range trailingStopPct or invalid closeReason
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_1").update({
      trailingStopPct: 80.0,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_1").update({
      status: "CLOSED",
      exitPrice: 98500.0,
      realizedPnl: 875.0,
      closeReason: "INVALID_REASON",
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Close position with TAKE_PROFIT closeReason succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_1").update({
      status: "CLOSED",
      exitPrice: 96500.0,
      realizedPnl: 375.0,
      closeReason: "TAKE_PROFIT",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock prevents modifying CLOSED position
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("positions").doc("pos_1").update({
      realizedPnl: 999999.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Orders, Strategies, and Backtests enforce validation and user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").set({
      userId: ALICE_UID,
      symbol: "EUR/USD",
      assetClass: "FOREX",
      side: "BUY",
      orderType: "LIMIT",
      quantity: 10000.0,
      limitPrice: 1.052,
      stopLoss: 1.048,
      takeProfit: 1.061,
      strategyName: "Manual Limit",
      leverage: 5.0,
      status: "PENDING",
      source: "MANUAL",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Modifying PENDING limit price, quantity, SL, and TP succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      limitPrice: 1.051,
      quantity: 12000.0,
      stopLoss: 1.047,
      takeProfit: 1.062,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot update cancelled order
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ord_1").update({
      status: "FILLED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_1").set({
      userId: ALICE_UID,
      name: "Nautilus EMA Cross",
      engine: "NAUTILUS",
      symbol: "BTC/USDT",
      timeframe: "15m",
      fastPeriod: 9,
      slowPeriod: 21,
      rsiBuyThreshold: 32.0,
      rsiSellThreshold: 70.0,
      stopLossPct: 2.0,
      takeProfitPct: 4.5,
      riskPerTradePct: 10.0,
      active: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_1").update({
      active: true,
      lastSharpe: 1.84,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("backtests").doc("bt_1").set({
      userId: ALICE_UID,
      strategyName: "Nautilus EMA Cross",
      engine: "NAUTILUS",
      symbol: "BTC/USDT",
      timeframe: "15m",
      totalReturnPct: 12.4,
      sharpeRatio: 1.84,
      sortinoRatio: 2.15,
      maxDrawdownPct: 4.2,
      winRatePct: 62.5,
      profitFactor: 2.1,
      totalTrades: 16,
      equityCurveSummary: [100000.0, 102500.0, 112400.0],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Backtests are immutable
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("backtests").doc("bt_1").update({
      totalReturnPct: 999.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("strategies").doc("strat_bad").set({
      userId: ALICE_UID,
      name: "Future Cheat",
      engine: "NAUTILUS",
      symbol: "BTC/USDT",
      timeframe: "15m",
      fastPeriod: 9,
      slowPeriod: 21,
      rsiBuyThreshold: 32.0,
      rsiSellThreshold: 70.0,
      stopLossPct: 2.0,
      takeProfitPct: 4.5,
      riskPerTradePct: 10.0,
      active: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Signal scans enforce schema, immutable history, array caps, and user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const validScan = {
    userId: ALICE_UID,
    symbol: "EUR/USD",
    assetClass: "FOREX",
    timeframe: "10m",
    signal: "BUY",
    confidencePct: 92,
    confluenceCount: 6,
    backtestAccuracyPct: 91.7,
    totalSignalsTested: 12,
    winningSignals: 11,
    entryPrice: 1.0842,
    stopLoss: 1.0815,
    takeProfit: 1.0875,
    sharpeRatio: 2.34,
    profitFactor: 3.1,
    nautilusVote: "BUY",
    freqtradeVote: "BUY",
    jesseVote: "HOLD",
    qlibVote: "BUY",
    backtestingPyVote: "BUY",
    dayTraderVote: "BUY",
    tradingAgentsVote: "BUY",
    aiTraderVote: "BUY",
    tradingBotVote: "BUY",
    xTechnicalVote: "BUY",
    mlForexVote: "BUY",
    mlForecastUpPct: 71.5,
    timeMachineWinProbPct: 78.4,
    newsImpactLevel: "MEDIUM",
    newsHeadline: "USD: Core Retail Sales m/m",
    equityCurveSummary: [100000.0, 100420.0, 101120.0],
    qualified90Pct: true,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_1").set(validScan)
  );

  // Reject invalid newsImpactLevel & out-of-range mlForecastUpPct
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_bad_news").set({
      ...validScan,
      newsImpactLevel: "EXTREME",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_bad_ml").set({
      ...validScan,
      mlForecastUpPct: 120.0,
    })
  );

  // Reject immutable updates
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_1").update({
      backtestAccuracyPct: 99.9,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject redundant id field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_2").set({
      ...validScan,
      id: "scan_2",
    })
  );

  // Reject invalid vote
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_3").set({
      ...validScan,
      nautilusVote: "LONG",
    })
  );

  // Reject oversized equityCurveSummary (> 45)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_4").set({
      ...validScan,
      equityCurveSummary: Array(50).fill(100000.0),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("signal_scans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_1").delete());

  // Owner delete allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signal_scans").doc("scan_1").delete()
  );
});
