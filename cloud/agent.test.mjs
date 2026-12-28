import test from "node:test";
import assert from "node:assert/strict";
import { checkAuth, createRateLimiter, PLAN_SCHEMA } from "./agent.mjs";

const token = "a".repeat(32);

test("auth", () => {
  assert.equal(checkAuth(`Bearer ${token}`, token), 200);
  assert.equal(checkAuth("Bearer wrong", token), 401);
  assert.equal(checkAuth(undefined, token), 401);
  assert.equal(checkAuth(`Bearer ${token}`, undefined), 503);
  assert.equal(checkAuth("Bearer short", "short"), 503);
});

test("rate limit resets after the window", () => {
  let now = 0;
  const allow = createRateLimiter(2, 1000, () => now);
  assert.deepEqual([allow(), allow(), allow()], [true, true, false]);
  now = 1000;
  assert.equal(allow(), true);
});

test("strict schema lists every property as required", () => {
  const step = PLAN_SCHEMA.properties.steps.items;
  assert.deepEqual(step.required, Object.keys(step.properties));
  assert.equal(step.additionalProperties, false);
});
