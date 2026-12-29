// Dependency-free request guards and response schemas, so they can be tested with `node --test`.
import { createHash, timingSafeEqual } from "node:crypto";

export const MIN_TOKEN_LENGTH = 24;

const digest = (value) => createHash("sha256").update(value).digest();

/** Returns an HTTP status: 200 allowed, 401 wrong token, 503 server not configured. */
export function checkAuth(header, expected) {
  if (!expected || expected.length < MIN_TOKEN_LENGTH) return 503;
  const match = /^Bearer (.+)$/.exec(header || "");
  if (!match) return 401;
  return timingSafeEqual(digest(match[1]), digest(expected)) ? 200 : 401;
}

/** Fixed window limit for the whole server: NOVA has a single user. */
export function createRateLimiter(limit, windowMs, clock = Date.now) {
  let start = clock();
  let count = 0;
  return () => {
    const now = clock();
    if (now - start >= windowMs) {
      start = now;
      count = 0;
    }
    count += 1;
    return count <= limit;
  };
}

export const ACTIONS = [
  "OPEN_APP", "TAP", "LONG_PRESS", "TYPE_TEXT", "CLEAR_TEXT", "SUBMIT", "SCROLL", "SWIPE",
  "BACK", "HOME", "RECENTS", "WAIT", "SCREENSHOT", "READ_SCREEN", "ASK_USER", "REPORT"
];

const nullableString = { type: ["string", "null"] };

const object = (properties) => ({
  type: "object",
  additionalProperties: false,
  required: Object.keys(properties),
  properties
});

export const PLAN_SCHEMA = object({
  message: { type: "string" },
  steps: {
    type: "array",
    items: object({
      action: { type: "string", enum: ACTIONS },
      target: nullableString,
      value: nullableString,
      expected_result: { type: "string" },
      timeout_ms: { type: "integer" },
      max_retries: { type: "integer" },
      verify: { type: "boolean" },
      needs_confirmation: { type: "boolean" }
    })
  }
});

export const VERIFY_SCHEMA = object({
  status: { type: "string", enum: ["SUCCESS", "RETRY", "ASK"] },
  message: { type: "string" }
});

export const jsonFormat = (name, schema) => ({
  format: { type: "json_schema", name, strict: true, schema }
});
