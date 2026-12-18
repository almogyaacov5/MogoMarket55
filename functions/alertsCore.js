"use strict";

/**
 * The pure part of the server-side price alerts: no network, no Firebase, so it can be tested.
 * The app resolves every alert to a quote source (provider + id) before it sends it, the server
 * only checks the numbers.
 */

const PROVIDERS = ["binance", "yahoo", "finnhub"];
const KEY_RE = /^[-\w]{1,64}$/;
const ID_RE = /^[A-Za-z0-9.^=:_-]{1,24}$/;
const TOKEN_RE = /^[-\w:]{20,400}$/;

const MAX_ALERTS_PER_USER = 200;
const MAX_TOKENS_PER_USER = 10;

/** True when the price has reached the alert level in the chosen direction. */
function reached(direction, target, price) {
  return direction === "BELOW" ? price <= target : price >= target;
}

/** One alert as the app sent it, cleaned; null when anything about it is off. */
function cleanAlert(raw) {
  if (!raw || typeof raw !== "object") return null;
  const key = String(raw.key || "");
  const provider = String(raw.provider || "");
  const id = String(raw.id || "");
  const target = Number(raw.target);
  if (!KEY_RE.test(key) || !PROVIDERS.includes(provider) || !ID_RE.test(id)) return null;
  if (!Number.isFinite(target) || target <= 0) return null;
  const symbol = String(raw.symbol || id).slice(0, 30);
  const dir = raw.dir === "BELOW" ? "BELOW" : "ABOVE";
  return { key, entry: { symbol, provider, id, target, dir } };
}

/** The index of one user: { stockKey: entry }, at most MAX_ALERTS_PER_USER of them. */
function cleanAlerts(list) {
  const out = {};
  if (!Array.isArray(list)) return out;
  for (const raw of list.slice(0, MAX_ALERTS_PER_USER)) {
    const c = cleanAlert(raw);
    if (c) out[c.key] = c.entry;
  }
  return out;
}

/**
 * Groups the whole index ({ uid: { stockKey: entry } }) by quote source, so each price is fetched
 * once however many users wait for it: Map("provider|id" -> [{ uid, key, entry }]).
 */
function groupBySource(index) {
  const groups = new Map();
  for (const uid of Object.keys(index || {})) {
    const alerts = index[uid] || {};
    for (const key of Object.keys(alerts)) {
      const entry = alerts[key];
      if (!entry || !PROVIDERS.includes(entry.provider) || !ID_RE.test(String(entry.id))) continue;
      const source = entry.provider + "|" + entry.id;
      if (!groups.has(source)) groups.set(source, []);
      groups.get(source).push({ uid, key, entry });
    }
  }
  return groups;
}

/**
 * At most `cap` ids per run, rotating with the minute so that, when there are more ids than the
 * cap, every id is still checked every few minutes.
 */
function pickRotating(ids, cap, minute) {
  if (ids.length <= cap) return ids.slice();
  const sorted = ids.slice().sort();
  const start = (minute * cap) % sorted.length;
  const out = [];
  for (let i = 0; i < cap; i++) out.push(sorted[(start + i) % sorted.length]);
  return out;
}

module.exports = {
  reached, cleanAlert, cleanAlerts, groupBySource, pickRotating,
  TOKEN_RE, MAX_TOKENS_PER_USER, MAX_ALERTS_PER_USER,
};
