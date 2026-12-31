"use strict";

/**
 * Price alerts that work while the app is closed.
 *
 *  - syncAlerts        (callable): the app sends its phone's push token and the user's active price
 *                      alerts; they are stored under alert-index/<uid> and fcm-tokens/<uid>.
 *  - checkPriceAlerts  (scheduled, every minute): fetches the price of every symbol somebody waits
 *                      for, and when a level is reached marks the alert as triggered (the same
 *                      fields the app uses) and sends a push message to the user's phones.
 *
 * Both nodes are written only here, through the Admin SDK, so the database rules do not need to
 * allow the app to touch them.
 */

const core = require("./alertsCore");

const FETCH_TIMEOUT_MS = 8000;
const FINNHUB_CAP = 50; // the free Finnhub plan allows 60 calls a minute for the whole key
const YAHOO_CAP = 20;
const TOKEN_TTL_MS = 60 * 60 * 1000; // an alert older than an hour is not worth showing

module.exports = function build({ admin, onCall, HttpsError, onSchedule, FINNHUB_KEY, secretValue, requireAuth }) {
  const db = () => admin.database();

  // -------------------------------------------------------------------------------------------
  // Prices

  async function getJson(url, headers) {
    const res = await fetch(url, { headers, signal: AbortSignal.timeout(FETCH_TIMEOUT_MS) });
    if (!res.ok) throw new Error("HTTP " + res.status);
    return res.json();
  }

  /** Binance prices for many pairs in as few calls as possible. Map(pair -> price). */
  async function binancePrices(pairs) {
    const prices = new Map();
    for (let i = 0; i < pairs.length; i += 100) {
      const chunk = pairs.slice(i, i + 100);
      const query = "symbols=" + encodeURIComponent(JSON.stringify(chunk));
      let rows = null;
      // data-api.binance.vision is the public market-data host and is not blocked in the US.
      for (const host of ["https://data-api.binance.vision", "https://api.binance.com"]) {
        try {
          rows = await getJson(`${host}/api/v3/ticker/price?${query}`);
          break;
        } catch (e) {
          console.warn("binance", host, e.message);
        }
      }
      for (const row of rows || []) {
        const price = Number(row.price);
        if (row.symbol && price > 0) prices.set(row.symbol, price);
      }
    }
    return prices;
  }

  async function yahooPrice(id) {
    const url = "https://query1.finance.yahoo.com/v8/finance/chart/" + encodeURIComponent(id)
      + "?range=2d&interval=1d";
    const json = await getJson(url, { "User-Agent": "Mozilla/5.0" });
    const result = json && json.chart && json.chart.result && json.chart.result[0];
    const price = result && result.meta ? Number(result.meta.regularMarketPrice) : NaN;
    return price > 0 ? price : null;
  }

  async function finnhubPrice(id, key) {
    const json = await getJson(`https://finnhub.io/api/v1/quote?symbol=${encodeURIComponent(id)}&token=${key}`);
    return Number(json.c) > 0 ? Number(json.c) : null;
  }

  /** Runs `task` over `items`, `limit` at a time. */
  async function inBatches(items, limit, task) {
    for (let i = 0; i < items.length; i += limit) {
      await Promise.all(items.slice(i, i + limit).map(task));
    }
  }

  /** Map("provider|id" -> price) for every source somebody is waiting for. */
  async function fetchPrices(groups, minute) {
    const ids = { binance: [], yahoo: [], finnhub: [] };
    for (const source of groups.keys()) {
      const [provider, id] = source.split("|");
      ids[provider].push(id);
    }
    const out = new Map();

    if (ids.binance.length) {
      const prices = await binancePrices(ids.binance);
      for (const [pair, price] of prices) out.set("binance|" + pair, price);
    }

    const finnhubKey = secretValue(FINNHUB_KEY);
    const yahooIds = core.pickRotating(ids.yahoo, YAHOO_CAP, minute);
    const stockIds = core.pickRotating(ids.finnhub, FINNHUB_CAP, minute);
    await inBatches(stockIds, 8, async (id) => {
      let price = null;
      if (finnhubKey) {
        try { price = await finnhubPrice(id, finnhubKey); } catch (e) { console.warn("finnhub", id, e.message); }
      }
      if (price === null) {
        // Finnhub has no quote for it (for example Israeli shares): Yahoo might.
        try { price = await yahooPrice(id); } catch (e) { console.warn("yahoo", id, e.message); }
      }
      if (price !== null) out.set("finnhub|" + id, price);
    });
    await inBatches(yahooIds, 4, async (id) => {
      try {
        const price = await yahooPrice(id);
        if (price !== null) out.set("yahoo|" + id, price);
      } catch (e) {
        console.warn("yahoo", id, e.message);
      }
    });
    return out;
  }

  // -------------------------------------------------------------------------------------------
  // Triggering

  async function userTokens(uid) {
    const snap = await db().ref(`fcm-tokens/${uid}`).get();
    return Object.keys(snap.val() || {});
  }

  async function dropTokens(uid, tokens) {
    const updates = {};
    for (const t of tokens) updates[`fcm-tokens/${uid}/${t}`] = null;
    if (tokens.length) await db().ref().update(updates);
  }

  /** Sends the push; resolves to how many phones accepted it. Dead tokens are forgotten. */
  async function pushAlert(uid, tokens, stock, price) {
    const response = await admin.messaging().sendEachForMulticast({
      tokens,
      data: {
        type: "price_alert",
        symbol: String(stock.symbol || ""),
        target: String(stock.alertTargetPrice),
        price: String(price),
        direction: stock.alertDirection === "BELOW" ? "BELOW" : "ABOVE",
      },
      android: { priority: "high", ttl: TOKEN_TTL_MS },
    });
    const dead = [];
    response.responses.forEach((r, i) => {
      const code = r.error && r.error.code;
      if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") {
        dead.push(tokens[i]);
      }
    });
    await dropTokens(uid, dead);
    return response.successCount;
  }

  /** Fires one alert if the stock still has it and the price is really there. */
  async function trigger(uid, key, entry, price) {
    const indexRef = db().ref(`alert-index/${uid}/${key}`);
    // An alert lives on the watchlist entry, or in price-alerts when the stock is not followed.
    let stockRef = null;
    let stock = null;
    for (const node of ["watchlist-stocks", "price-alerts"]) {
      const ref = db().ref(`users/${uid}/${node}/${key}`);
      const value = (await ref.get()).val();
      if (value && value.alertEnabled && !value.alertTriggered && value.alertTargetPrice > 0) {
        stockRef = ref;
        stock = value;
        break;
      }
    }
    if (!stock) {
      await indexRef.remove(); // the user removed or already got this alert
      return false;
    }
    if (!core.reached(stock.alertDirection, stock.alertTargetPrice, price)) {
      // The user changed the level and the app has not synced yet: follow the stock.
      await indexRef.update({ target: stock.alertTargetPrice, dir: stock.alertDirection === "BELOW" ? "BELOW" : "ABOVE" });
      return false;
    }
    // Only for phones that can receive the push; everyone else is left to the phone's own check.
    const tokens = await userTokens(uid);
    if (!tokens.length) return false;

    const result = await stockRef.transaction((current) => {
      if (current === null) return current; // not loaded yet: the SDK retries with the real value
      if (!current.alertEnabled || current.alertTriggered
        || !core.reached(current.alertDirection, current.alertTargetPrice, price)) return undefined;
      current.alertEnabled = false;
      current.alertTriggered = true;
      return current;
    });
    if (!result.committed) return false;

    await indexRef.remove();
    let delivered = 0;
    try {
      delivered = await pushAlert(uid, tokens, stock, price);
    } catch (e) {
      console.error("push", uid, e);
    }
    if (delivered === 0) {
      // Nobody got it: give the alert back so the phone's own check or the next minute can try.
      await stockRef.update({ alertEnabled: true, alertTriggered: false });
      await indexRef.set(entry);
      return false;
    }
    return true;
  }

  const checkPriceAlerts = onSchedule(
    { schedule: "every 1 minutes", timeoutSeconds: 55, memory: "256MiB", maxInstances: 1, secrets: [FINNHUB_KEY] },
    async () => {
      const index = (await db().ref("alert-index").get()).val() || {};
      const groups = core.groupBySource(index);
      if (groups.size === 0) return;
      const minute = Math.floor(Date.now() / 60000);
      const prices = await fetchPrices(groups, minute);
      let fired = 0;
      for (const [source, waiting] of groups) {
        const price = prices.get(source);
        if (price === undefined) continue;
        for (const { uid, key, entry } of waiting) {
          if (!core.reached(entry.dir, entry.target, price)) continue;
          try {
            if (await trigger(uid, key, entry, price)) fired += 1;
          } catch (e) {
            console.error("trigger", uid, key, e);
          }
        }
      }
      console.log(`checked ${groups.size} sources, ${prices.size} prices, ${fired} alerts fired`);
    }
  );

  // -------------------------------------------------------------------------------------------
  // The app's side

  const syncAlerts = onCall({ maxInstances: 10, timeoutSeconds: 20 }, async (request) => {
    const uid = requireAuth(request);
    const data = request.data || {};
    const token = typeof data.token === "string" ? data.token : "";
    if (token && !core.TOKEN_RE.test(token)) throw new HttpsError("invalid-argument", "Bad push token.");

    const updates = {};
    if (token && data.removeToken === true) {
      updates[`fcm-tokens/${uid}/${token}`] = null;
    } else if (token) {
      updates[`fcm-tokens/${uid}/${token}`] = Date.now();
      // Keep only the newest few phones of one user.
      const known = (await db().ref(`fcm-tokens/${uid}`).get()).val() || {};
      const others = Object.keys(known).filter((t) => t !== token).sort((a, b) => known[b] - known[a]);
      for (const old of others.slice(core.MAX_TOKENS_PER_USER - 1)) updates[`fcm-tokens/${uid}/${old}`] = null;
    }
    let count;
    if (data.alerts !== undefined) {
      const alerts = core.cleanAlerts(data.alerts);
      count = Object.keys(alerts).length;
      updates[`alert-index/${uid}`] = count ? alerts : null;
    }
    if (Object.keys(updates).length) await db().ref().update(updates);
    return { ok: true, alerts: count === undefined ? null : count };
  });

  return { syncAlerts, checkPriceAlerts };
};
