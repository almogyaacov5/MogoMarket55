"use strict";
const test = require("node:test");
const assert = require("node:assert");
const { cleanAnswer } = require("../chartLines");

test("keeps good lines and drops broken ones", () => {
  const out = cleanAnswer(JSON.stringify({ symbol: "AAPL", lines: [
    { type: "horizontal", p1: 180.5, color: "RED" },
    { type: "trend", p1: 150, p2: 190, d1: "2026-01-05", d2: "2026-06-01" },
    { type: "trend", p1: 150, p2: 190 },
    { type: "fib", p1: 200 },
    { type: "circle", p1: 1, p2: 2 },
    { type: "horizontal", p1: -3 },
  ] }));
  assert.strictEqual(out.symbol, "AAPL");
  assert.deepStrictEqual(out.lines.map((l) => l.type), ["horizontal", "trend"]);
  assert.strictEqual(out.lines[0].color, "red");
});

test("accepts a fenced answer and rejects text", () => {
  assert.deepStrictEqual(cleanAnswer('```json\n{"lines": []}\n```').lines, []);
  assert.throws(() => cleanAnswer("no lines here"));
});
