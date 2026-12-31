"use strict";
const test = require("node:test");
const assert = require("node:assert");
const build = require("../alerts");

/** A tiny in-memory Realtime Database: just the calls alerts.js makes. */
function fakeAdmin(initial, pushResult) {
  const data = JSON.parse(JSON.stringify(initial));
  const sent = [];
  const parts = (path) => path.split("/").filter(Boolean);
  function read(path) {
    let node = data;
    for (const p of parts(path)) {
      if (node === null || typeof node !== "object" || !(p in node)) return null;
      node = node[p];
    }
    return node === undefined ? null : JSON.parse(JSON.stringify(node));
  }
  function write(path, value) {
    const ps = parts(path);
    let node = data;
    for (let i = 0; i < ps.length - 1; i++) {
      if (typeof node[ps[i]] !== "object" || node[ps[i]] === null) node[ps[i]] = {};
      node = node[ps[i]];
    }
    const last = ps[ps.length - 1];
    if (value === null || value === undefined) delete node[last];
    else node[last] = JSON.parse(JSON.stringify(value));
    // The real database does not keep empty nodes.
    for (let n = ps.length - 1; n > 0; n--) {
      let parent = data;
      for (let i = 0; i < n - 1; i++) parent = parent[ps[i]];
      const child = parent[ps[n - 1]];
      if (child && typeof child === "object" && Object.keys(child).length === 0) delete parent[ps[n - 1]];
    }
    if (ps.length === 1 && value === null) delete data[ps[0]];
  }
  const ref = (path = "") => ({
    get: async () => ({ val: () => read(path) }),
    set: async (v) => write(path, v),
    remove: async () => write(path, null),
    update: async (u) => {
      for (const k of Object.keys(u)) write(path + "/" + k, u[k]);
    },
    transaction: async (fn) => {
      const first = fn(read(path));
      let next = fn(read(path));
      void first;
      if (next === undefined) return { committed: false };
      write(path, next);
      return { committed: true };
    },
  });
  return {
    data,
    sent,
    admin: {
      database: () => ({ ref }),
      messaging: () => ({
        sendEachForMulticast: async (msg) => {
          sent.push(msg);
          const ok = pushResult !== "fail";
          return {
            successCount: ok ? msg.tokens.length : 0,
            responses: msg.tokens.map(() => (ok ? {} : { error: { code: "messaging/internal-error" } })),
          };
        },
      }),
    },
  };
}

function setup(initial, pushResult) {
  const f = fakeAdmin(initial, pushResult);
  const fns = build({
    admin: f.admin,
    onCall: (opts, handler) => handler,
    HttpsError: class extends Error {},
    onSchedule: (opts, handler) => handler,
    FINNHUB_KEY: { value: () => "key" },
    secretValue: (s) => s.value(),
    requireAuth: (req) => req.auth.uid,
  });
  return { ...f, fns };
}

const stock = (over) => ({ symbol: "AAPL", alertEnabled: true, alertTriggered: false, alertTargetPrice: 200, alertDirection: "ABOVE", ...over });
const entry = { symbol: "AAPL", provider: "finnhub", id: "AAPL", target: 200, dir: "ABOVE" };

function mockFetch(prices) {
  global.fetch = async (url) => {
    const u = String(url);
    const m = u.match(/finnhub\.io.*symbol=([^&]+)/);
    if (m && prices[decodeURIComponent(m[1])] !== undefined) {
      return { ok: true, status: 200, json: async () => ({ c: prices[decodeURIComponent(m[1])] }) };
    }
    return { ok: false, status: 404, json: async () => ({}) };
  };
}

test("a reached alert is marked triggered, removed from the index and pushed", async () => {
  const t = setup({
    "alert-index": { u1: { k1: entry } },
    "fcm-tokens": { u1: { tok1: 1 } },
    users: { u1: { "watchlist-stocks": { k1: stock() } } },
  });
  mockFetch({ AAPL: 201.5 });
  await t.fns.checkPriceAlerts();
  const s = t.data.users.u1["watchlist-stocks"].k1;
  assert.strictEqual(s.alertTriggered, true);
  assert.strictEqual(s.alertEnabled, false);
  assert.strictEqual(t.data["alert-index"], undefined);
  assert.strictEqual(t.sent.length, 1);
  assert.deepStrictEqual(t.sent[0].tokens, ["tok1"]);
  assert.strictEqual(t.sent[0].data.type, "price_alert");
  assert.strictEqual(t.sent[0].data.price, "201.5");
  assert.strictEqual(t.sent[0].android.priority, "high");
});

test("a price short of the level does nothing", async () => {
  const t = setup({
    "alert-index": { u1: { k1: entry } },
    "fcm-tokens": { u1: { tok1: 1 } },
    users: { u1: { "watchlist-stocks": { k1: stock() } } },
  });
  mockFetch({ AAPL: 150 });
  await t.fns.checkPriceAlerts();
  assert.strictEqual(t.data.users.u1["watchlist-stocks"].k1.alertEnabled, true);
  assert.strictEqual(t.sent.length, 0);
  assert.ok(t.data["alert-index"].u1.k1);
});

test("a user with no push token is left to the phone's own check", async () => {
  const t = setup({
    "alert-index": { u1: { k1: entry } },
    users: { u1: { "watchlist-stocks": { k1: stock() } } },
  });
  mockFetch({ AAPL: 250 });
  await t.fns.checkPriceAlerts();
  assert.strictEqual(t.data.users.u1["watchlist-stocks"].k1.alertEnabled, true);
  assert.strictEqual(t.sent.length, 0);
});

test("an alert the user already removed is dropped from the index without a push", async () => {
  const t = setup({
    "alert-index": { u1: { k1: entry } },
    "fcm-tokens": { u1: { tok1: 1 } },
    users: { u1: { "watchlist-stocks": { k1: stock({ alertEnabled: false }) } } },
  });
  mockFetch({ AAPL: 250 });
  await t.fns.checkPriceAlerts();
  assert.strictEqual(t.sent.length, 0);
  assert.strictEqual(t.data["alert-index"], undefined);
});

test("when no phone accepts the push the alert is given back", async () => {
  const t = setup({
    "alert-index": { u1: { k1: entry } },
    "fcm-tokens": { u1: { tok1: 1 } },
    users: { u1: { "watchlist-stocks": { k1: stock() } } },
  }, "fail");
  mockFetch({ AAPL: 250 });
  await t.fns.checkPriceAlerts();
  const s = t.data.users.u1["watchlist-stocks"].k1;
  assert.strictEqual(s.alertEnabled, true);
  assert.strictEqual(s.alertTriggered, false);
  assert.ok(t.data["alert-index"].u1.k1);
});

test("syncAlerts stores the token and replaces the user's alerts", async () => {
  const t = setup({ "alert-index": { u1: { old: entry } } });
  const token = "dXyz123abc_-:APA91bFakeTokenValue0123456789";
  const res = await t.fns.syncAlerts({
    auth: { uid: "u1" },
    data: { token, alerts: [{ key: "k9", symbol: "BTC", provider: "binance", id: "BTCUSDT", target: 70000, dir: "ABOVE" }] },
  });
  assert.strictEqual(res.alerts, 1);
  assert.ok(t.data["fcm-tokens"].u1[token]);
  assert.deepStrictEqual(Object.keys(t.data["alert-index"].u1), ["k9"]);
  // no alerts: the index goes away, the token stays
  await t.fns.syncAlerts({ auth: { uid: "u1" }, data: { token, alerts: [] } });
  assert.strictEqual(t.data["alert-index"], undefined);
  assert.ok(t.data["fcm-tokens"].u1[token]);
  // removing the token (log out)
  await t.fns.syncAlerts({ auth: { uid: "u1" }, data: { token, removeToken: true, alerts: [] } });
  assert.strictEqual(t.data["fcm-tokens"], undefined);
});

test("syncAlerts refuses a bad token", async () => {
  const t = setup({});
  await assert.rejects(() => t.fns.syncAlerts({ auth: { uid: "u1" }, data: { token: "../x" } }));
});

test("an alert of a stock that is not on the watchlist fires from price-alerts", async () => {
  const t = setup({
    "alert-index": { u1: { k1: entry } },
    "fcm-tokens": { u1: { tok1: 1 } },
    users: { u1: { "price-alerts": { k1: stock() } } },
  });
  mockFetch({ AAPL: 201.5 });
  await t.fns.checkPriceAlerts();
  assert.strictEqual(t.data.users.u1["price-alerts"].k1.alertTriggered, true);
  assert.strictEqual(t.data.users.u1["watchlist-stocks"], undefined);
  assert.strictEqual(t.sent.length, 1);
});
