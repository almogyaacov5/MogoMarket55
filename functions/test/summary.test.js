"use strict";
const test = require("node:test");
const assert = require("node:assert");
const { dueDay } = require("../summary");

const entry = { hour: 8, minute: 30, timeZone: "Asia/Jerusalem" };
const at = (iso) => Date.parse(iso);

test("due at the chosen minute in the user's own time zone", () => {
  // Tuesday 5 January 2027, 08:30 in Jerusalem is 06:30 UTC.
  assert.strictEqual(dueDay(entry, at("2027-01-05T06:30:00Z")), "2027-01-05");
  assert.strictEqual(dueDay(entry, at("2027-01-05T06:29:00Z")), null);
  assert.strictEqual(dueDay({ ...entry, timeZone: "America/New_York" }, at("2027-01-05T06:30:00Z")), null);
});

test("only Tuesday to Saturday", () => {
  const days = [3, 4, 5, 6, 7, 8, 9].map((d) => dueDay(entry, at(`2027-01-0${d}T06:35:00Z`)) !== null);
  // Sunday, Monday, Tuesday ... Saturday
  assert.deepStrictEqual(days, [false, false, true, true, true, true, true]);
});

test("once a day, and not hours late", () => {
  assert.strictEqual(dueDay({ ...entry, lastDay: "2027-01-05" }, at("2027-01-05T06:35:00Z")), null);
  assert.strictEqual(dueDay(entry, at("2027-01-05T07:31:00Z")), null);
});

test("follows daylight saving time", () => {
  assert.strictEqual(dueDay(entry, at("2027-07-06T05:30:00Z")), "2027-07-06");
});

test("bad data is ignored", () => {
  assert.strictEqual(dueDay(null, Date.now()), null);
  assert.strictEqual(dueDay({ hour: 8, minute: 0, timeZone: "Nowhere/None" }, at("2027-01-05T08:00:00Z")), null);
});
