"use strict";

/**
 * Sign-in with a one-time code sent by email.
 *
 *  - requestEmailCode: makes a 6 digit code, keeps only a salted scrypt hash of it, and mails it.
 *  - verifyEmailCode:  checks the code and answers with a Firebase custom token.
 *
 * Both are open to people who are not signed in, so they are strict:
 *  - a code lives 10 minutes, works once, and dies after 5 wrong tries;
 *  - one mail a minute, 5 an hour and 10 a day per address, and a limit per internet address;
 *  - the answer never tells whether an address has an account.
 * Everything is stored under email-codes/, which only the Admin SDK can read.
 */

const crypto = require("crypto");

const CODE_TTL_MS = 10 * 60 * 1000;
const MAX_TRIES = 5;
const RESEND_MS = 60 * 1000;
const HOUR = 60 * 60 * 1000;
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,24}$/;

const sha = (text) => crypto.createHash("sha256").update(text).digest("hex");
const hashCode = (code, salt) => crypto.scryptSync(code, salt, 32).toString("hex");

function sameHash(a, b) {
  const x = Buffer.from(String(a), "hex");
  const y = Buffer.from(String(b), "hex");
  return x.length === y.length && x.length > 0 && crypto.timingSafeEqual(x, y);
}

function mail(code, hebrew) {
  const minutes = CODE_TTL_MS / 60000;
  const title = hebrew ? "קוד הכניסה שלכם" : "Your sign-in code";
  const line = hebrew
    ? `הקוד תקף ל-${minutes} דקות ולכניסה אחת. לא ביקשתם אותו? אפשר להתעלם מהמייל, ואל תמסרו את הקוד לאף אחד.`
    : `The code is valid for ${minutes} minutes and for one sign-in. If you did not ask for it, ignore this email, and never give the code to anyone.`;
  return {
    subject: hebrew ? `${code} הוא קוד הכניסה ל-MogoMarket` : `${code} is your MogoMarket sign-in code`,
    text: `${title}: ${code}\n\n${line}\n`,
    html: `<div dir="${hebrew ? "rtl" : "ltr"}" style="font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;color:#111827;">`
      + `<div style="font-size:18px;font-weight:bold;">${title}</div>`
      + `<div dir="ltr" style="font-size:36px;font-weight:bold;letter-spacing:8px;margin:18px 0;">${code}</div>`
      + `<div style="font-size:14px;color:#6b7280;">${line}</div></div>`,
  };
}

module.exports = function build({ admin, onCall, HttpsError, secrets, sendMail, now = Date.now, pause }) {
  const db = () => admin.database();
  const wait = pause || ((ms) => new Promise((done) => setTimeout(done, ms)));
  /** The app shows its own text, in the user's language, for each reason. */
  const refuse = (code, reason) => new HttpsError(code, reason, { reason });

  function readEmail(data) {
    const email = String((data && data.email) || "").trim().toLowerCase();
    if (!EMAIL_RE.test(email)) throw refuse("invalid-argument", "bad-email");
    return email;
  }

  /** Counts one use in a fixed window; false when the limit is reached. */
  async function allow(path, max, windowMs) {
    const at = now();
    const result = await db().ref(path).transaction((current) => {
      const state = current && at - current.start <= windowMs ? current : { start: at, n: 0 };
      if (state.n >= max) return undefined;
      return { start: state.start, n: state.n + 1 };
    });
    return result.committed;
  }

  const ipKey = (request) => sha(String((request.rawRequest && request.rawRequest.ip) || "unknown"));

  const requestEmailCode = onCall({ secrets, maxInstances: 5, timeoutSeconds: 60 }, async (request) => {
    const email = readEmail(request.data);
    const id = sha(email);
    const started = now();
    if (!(await allow(`email-codes/limits/ip-${ipKey(request)}`, 20, HOUR))) {
      throw refuse("resource-exhausted", "too-many");
    }
    if (!(await allow(`email-codes/limits/minute-${id}`, 1, RESEND_MS))) {
      throw refuse("resource-exhausted", "wait");
    }
    if (!(await allow(`email-codes/limits/hour-${id}`, 5, HOUR))
      || !(await allow(`email-codes/limits/day-${id}`, 10, 24 * HOUR))) {
      throw refuse("resource-exhausted", "too-many");
    }

    let user = null;
    try {
      user = await admin.auth().getUserByEmail(email);
    } catch (e) {
      if (e.code !== "auth/user-not-found") throw refuse("unavailable", "not-sent");
    }
    if (user && !user.disabled) {
      const code = String(crypto.randomInt(0, 1000000)).padStart(6, "0");
      const salt = crypto.randomBytes(16).toString("hex");
      const ref = db().ref(`email-codes/pending/${id}`);
      await ref.set({ hash: hashCode(code, salt), salt, expires: now() + CODE_TTL_MS, tries: 0 });
      try {
        await sendMail({ to: email, ...mail(code, request.data.language === "he") });
      } catch (e) {
        await ref.remove();
        console.error("requestEmailCode", e.message);
        throw refuse("unavailable", "not-sent");
      }
    }
    // The same answer after the same time, whether or not there is such an account.
    await wait(Math.max(0, 4000 - (now() - started)));
    return { ok: true, minutes: CODE_TTL_MS / 60000 };
  });

  const verifyEmailCode = onCall({ maxInstances: 5, timeoutSeconds: 30 }, async (request) => {
    const email = readEmail(request.data);
    const code = String((request.data && request.data.code) || "").replace(/\D/g, "");
    if (code.length !== 6) throw refuse("invalid-argument", "wrong-code");
    if (!(await allow(`email-codes/limits/verify-${ipKey(request)}`, 40, HOUR))) {
      throw refuse("resource-exhausted", "too-many");
    }

    // The try is counted before the code is compared, so parallel guesses cannot slip through.
    const ref = db().ref(`email-codes/pending/${sha(email)}`);
    let entry = null;
    const counted = await ref.transaction((current) => {
      entry = current;
      if (current === null) return current; // not loaded yet: the SDK retries with the real value
      if (current.expires < now() || current.tries >= MAX_TRIES) return undefined;
      return { ...current, tries: current.tries + 1 };
    });
    if (!entry) throw refuse("failed-precondition", "expired");
    if (!counted.committed) {
      const used = entry.expires >= now();
      await ref.remove();
      throw used ? refuse("resource-exhausted", "too-many-tries") : refuse("failed-precondition", "expired");
    }
    if (!sameHash(hashCode(code, entry.salt), entry.hash)) {
      if (entry.tries + 1 >= MAX_TRIES) {
        await ref.remove();
        throw refuse("resource-exhausted", "too-many-tries");
      }
      throw refuse("permission-denied", "wrong-code");
    }
    await ref.remove(); // one use
    try {
      const user = await admin.auth().getUserByEmail(email);
      return { token: await admin.auth().createCustomToken(user.uid) };
    } catch (e) {
      console.error("verifyEmailCode", e.message);
      throw refuse("internal", "server");
    }
  });

  return { requestEmailCode, verifyEmailCode };
};
