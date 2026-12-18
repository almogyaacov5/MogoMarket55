"use strict";
const test = require("node:test");
const assert = require("node:assert");
const a = require("../alertsCore");

test("reached: above needs price at or over the target, below at or under", () => {
  assert.strictEqual(a.reached("ABOVE", 100, 100), true);
  assert.strictEqual(a.reached("ABOVE", 100, 99.99), false);
  assert.strictEqual(a.reached(undefined, 100, 101), true); // old alerts have no direction
  assert.strictEqual(a.reached("BELOW", 100, 100), true);
  assert.strictEqual(a.reached("BELOW", 100, 100.01), false);
});

test("cleanAlerts keeps good alerts and drops bad ones", () => {
  const out = a.cleanAlerts([
    { key: "-Nabc_1", symbol: "AAPL", provider: "finnhub", id: "AAPL", target: 200, dir: "BELOW" },
    { key: "k2", symbol: "BTC", provider: "binance", id: "BTCUSDT", target: "65000.5", dir: "x" },
    { key: "bad key", provider: "finnhub", id: "AAPL", target: 1 },
    { key: "k4", provider: "nope", id: "AAPL", target: 1 },
    { key: "k5", provider: "yahoo", id: "AAPL", target: 0 },
    { key: "k6", provider: "yahoo", id: "a b", target: 5 },
    null,
  ]);
  assert.deepStrictEqual(Object.keys(out), ["-Nabc_1", "k2"]);
  assert.strictEqual(out.k2.dir, "ABOVE");
  assert.strictEqual(out.k2.target, 65000.5);
  assert.strictEqual(out["-Nabc_1"].dir, "BELOW");
});

test("cleanAlerts caps the number of alerts and survives a non-list", () => {
  const many = [];
  for (let i = 0; i < 500; i++) many.push({ key: "k" + i, provider: "yahoo", id: "X", target: 1 });
  assert.strictEqual(Object.keys(a.cleanAlerts(many)).length, a.MAX_ALERTS_PER_USER);
  assert.deepStrictEqual(a.cleanAlerts("nope"), {});
});

test("groupBySource fetches one price for everybody waiting for the same symbol", () => {
  const index = {
    u1: { k1: { provider: "finnhub", id: "AAPL", target: 1, dir: "ABOVE" } },
    u2: {
      k2: { provider: "finnhub", id: "AAPL", target: 2, dir: "BELOW" },
      k3: { provider: "binance", id: "BTCUSDT", target: 3, dir: "ABOVE" },
      k4: { provider: "weird", id: "X", target: 3, dir: "ABOVE" },
    },
  };
  const g = a.groupBySource(index);
  assert.deepStrictEqual([...g.keys()].sort(), ["binance|BTCUSDT", "finnhub|AAPL"]);
  assert.strictEqual(g.get("finnhub|AAPL").length, 2);
  assert.strictEqual(g.get("finnhub|AAPL")[1].uid, "u2");
  assert.strictEqual(a.groupBySource(null).size, 0);
});

test("pickRotating returns everything when under the cap, and covers all ids over time", () => {
  const ids = ["C", "A", "B"];
  assert.deepStrictEqual(a.pickRotating(ids, 5, 7), ["C", "A", "B"]);
  const many = [];
  for (let i = 0; i < 120; i++) many.push("S" + i);
  const seen = new Set();
  for (let minute = 0; minute < 3; minute++) {
    const picked = a.pickRotating(many, 50, minute);
    assert.strictEqual(picked.length, 50);
    picked.forEach((p) => seen.add(p));
  }
  assert.strictEqual(seen.size, 120); // three minutes are enough to see all 120
});

test("push tokens look like FCM tokens", () => {
  assert.strictEqual(a.TOKEN_RE.test("dXyz123abc_-:APA91bFakeTokenValue0123456789"), true);
  assert.strictEqual(a.TOKEN_RE.test("short"), false);
  assert.strictEqual(a.TOKEN_RE.test("has space in it 0123456789012345"), false);
  assert.strictEqual(a.TOKEN_RE.test("bad/../path/0123456789012345678"), false);
});
