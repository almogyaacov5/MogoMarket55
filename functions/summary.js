"use strict";

/**
 * Wakes the user's phones at the hour they chose for the daily summary.
 *
 * The phone builds and sends the summary itself (see DailySummaryEmailService in the app), and
 * normally its own alarm starts that. Many phones delay the alarm of an app that has not been
 * opened for a while; a high priority push is let through, so it is sent as a second trigger.
 * The app sends one summary a day whichever of the two arrives first.
 *
 *  - syncSummarySchedule (callable): the app saves the hour and the phone's time zone.
 *  - wakeForSummary      (scheduled, every 5 minutes): pushes to everyone whose hour has come.
 */

const PUSH_TTL_MS = 3 * 60 * 60 * 1000;
const LATE_MINUTES = 60; // a run that was missed is still made up within the hour
const DAYS = ["Tue", "Wed", "Thu", "Fri", "Sat"];

/** {weekday, day, minutes} in a time zone, or null for a zone that does not exist. */
function localTime(now, timeZone) {
  try {
    const parts = {};
    for (const p of new Intl.DateTimeFormat("en-US", {
      timeZone, weekday: "short", year: "numeric", month: "2-digit", day: "2-digit",
      hour: "2-digit", minute: "2-digit", hourCycle: "h23",
    }).formatToParts(new Date(now))) parts[p.type] = p.value;
    return {
      weekday: parts.weekday,
      day: `${parts.year}-${parts.month}-${parts.day}`,
      minutes: Number(parts.hour) * 60 + Number(parts.minute),
    };
  } catch (e) {
    return null;
  }
}

/** The local day to mark as done when the push is due now, else null. */
function dueDay(entry, now) {
  if (!entry || !Number.isInteger(entry.hour) || !Number.isInteger(entry.minute)) return null;
  const local = localTime(now, entry.timeZone);
  if (!local || !DAYS.includes(local.weekday) || entry.lastDay === local.day) return null;
  const late = local.minutes - (entry.hour * 60 + entry.minute);
  return late >= 0 && late < LATE_MINUTES ? local.day : null;
}

function build({ admin, onCall, HttpsError, onSchedule, requireAuth }) {
  const db = () => admin.database();

  const syncSummarySchedule = onCall({ maxInstances: 5, timeoutSeconds: 20 }, async (request) => {
    const uid = requireAuth(request);
    const data = request.data || {};
    const ref = db().ref(`summary-schedule/${uid}`);
    if (data.enabled !== true) {
      await ref.remove();
      return { ok: true };
    }
    const hour = Number(data.hour);
    const minute = Number(data.minute);
    const timeZone = String(data.timeZone || "").slice(0, 60);
    if (!Number.isInteger(hour) || hour < 0 || hour > 23
      || !Number.isInteger(minute) || minute < 0 || minute > 59
      || !timeZone || !localTime(Date.now(), timeZone)) {
      throw new HttpsError("invalid-argument", "Bad time.");
    }
    await ref.update({ hour, minute, timeZone });
    return { ok: true };
  });

  const wakeForSummary = onSchedule(
    { schedule: "every 5 minutes", timeoutSeconds: 120, memory: "256MiB", maxInstances: 1 },
    async () => {
      const all = (await db().ref("summary-schedule").get()).val() || {};
      const now = Date.now();
      let sent = 0;
      for (const uid of Object.keys(all)) {
        const day = dueDay(all[uid], now);
        if (!day) continue;
        try {
          const tokens = Object.keys((await db().ref(`fcm-tokens/${uid}`).get()).val() || {});
          if (tokens.length) {
            await admin.messaging().sendEachForMulticast({
              tokens,
              data: { type: "daily_summary" },
              android: { priority: "high", ttl: PUSH_TTL_MS },
            });
            sent += 1;
          }
          await db().ref(`summary-schedule/${uid}`).update({ lastDay: day });
        } catch (e) {
          console.error("wakeForSummary", uid, e);
        }
      }
      if (sent) console.log(`woke the phones of ${sent} users`);
    }
  );

  return { syncSummarySchedule, wakeForSummary };
}

module.exports = build;
module.exports.dueDay = dueDay;
