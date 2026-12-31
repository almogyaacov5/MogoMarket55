"use strict";
const test = require("node:test");
const assert = require("node:assert");
const build = require("../emailCode");

function setup() {
  const data = {};
  const mails = [];
  const clock = { now: 1_800_000_000_000 };
  const ref = (path) => ({
    set: async (v) => { data[path] = v; },
    remove: async () => { delete data[path]; },
    transaction: async (fn) => {
      const next = fn(path in data ? { ...data[path] } : null);
      if (next === undefined) return { committed: false };
      if (next !== null) data[path] = next;
      return { committed: true };
    },
  });
  class HttpsError extends Error {
    constructor(code, message, details) { super(message); this.code = code; this.details = details; }
  }
  const fns = build({
    admin: {
      database: () => ({ ref }),
      auth: () => ({
        getUserByEmail: async (email) => {
          if (email !== "user@example.com") throw Object.assign(new Error("none"), { code: "auth/user-not-found" });
          return { uid: "u1" };
        },
        createCustomToken: async (uid) => "token-for-" + uid,
      }),
    },
    onCall: (opts, handler) => handler,
    HttpsError,
    secrets: [],
    sendMail: async (m) => { mails.push(m); },
    now: () => clock.now,
    pause: async () => {},
  });
  let ip = 0;
  const call = (fn, body, sameIp) => fn({ data: body, rawRequest: { ip: sameIp || "10.0.0." + (ip += 1) } });
  return {
    data, mails, clock,
    request: (email, more) => call(fns.requestEmailCode, { email, ...more }),
    verify: (email, code) => call(fns.verifyEmailCode, { email, code }),
    code: () => mails[mails.length - 1].text.match(/\d{6}/)[0],
  };
}
const reason = (r) => (e) => e.details && e.details.reason === r;
const other = (code) => (code === "123456" ? "654321" : "123456");

test("the right code signs in, once", async () => {
  const s = setup();
  await s.request(" User@Example.com ");
  assert.deepStrictEqual(await s.verify("user@example.com", s.code()), { token: "token-for-u1" });
  await assert.rejects(s.verify("user@example.com", s.code()), reason("expired"));
});

test("the code itself is never stored", async () => {
  const s = setup();
  await s.request("user@example.com");
  assert.ok(!JSON.stringify(s.data).includes(s.code()));
  assert.ok(!JSON.stringify(s.data).includes("example.com"));
});

test("a code expires after ten minutes", async () => {
  const s = setup();
  await s.request("user@example.com");
  s.clock.now += 10 * 60 * 1000 + 1;
  await assert.rejects(s.verify("user@example.com", s.code()), reason("expired"));
});

test("five wrong tries kill the code, even for the right one after them", async () => {
  const s = setup();
  await s.request("user@example.com");
  for (let i = 0; i < 4; i++) {
    await assert.rejects(s.verify("user@example.com", other(s.code())), reason("wrong-code"));
  }
  await assert.rejects(s.verify("user@example.com", other(s.code())), reason("too-many-tries"));
  await assert.rejects(s.verify("user@example.com", s.code()), reason("expired"));
});

test("mails are limited per address", async () => {
  const s = setup();
  await s.request("user@example.com");
  await assert.rejects(s.request("user@example.com"), reason("wait"));
  for (let i = 0; i < 4; i++) {
    s.clock.now += 61 * 1000;
    await s.request("user@example.com");
  }
  s.clock.now += 61 * 1000;
  await assert.rejects(s.request("user@example.com"), reason("too-many"));
  assert.strictEqual(s.mails.length, 5);
});

test("an unknown address gets the same answer and no mail", async () => {
  const s = setup();
  const known = await s.request("user@example.com");
  assert.deepStrictEqual(await s.request("nobody@example.com"), known);
  assert.strictEqual(s.mails.length, 1);
});

test("the mail follows the app's language", async () => {
  const s = setup();
  await s.request("user@example.com", { language: "he" });
  assert.ok(s.mails[0].subject.includes("קוד הכניסה"));
  await assert.rejects(s.request("not an address"), reason("bad-email"));
});
