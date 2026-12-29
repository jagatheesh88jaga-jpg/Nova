import test from "node:test";
import assert from "node:assert/strict";
import { chooseProvider, generate } from "./llm.mjs";

const request = { instructions: "rules", text: "goal", imageBase64: "abc", name: "n", schema: { type: "object" } };
const reply = (status, body) => ({ ok: status < 300, status, json: async () => body });

test("provider choice", () => {
  assert.equal(chooseProvider({ GEMINI_API_KEY: "k", OPENAI_API_KEY: "o" }), "gemini");
  assert.equal(chooseProvider({ GEMINI_API_KEY: "k", NOVA_PROVIDER: "openai" }), "openai");
  assert.equal(chooseProvider({}), "openai");
});

test("gemini request and answer", async () => {
  let sent;
  const answer = { candidates: [{ content: { parts: [{ text: "x", thought: true }, { text: '{"a":1}' }] } }] };
  const result = await generate(request, { GEMINI_API_KEY: "k" }, async (url, options) => {
    sent = { url, options, body: JSON.parse(options.body) };
    return reply(200, answer);
  });
  assert.deepEqual(result, { a: 1 });
  assert.ok(sent.url.endsWith("/models/gemini-3.5-flash-lite:generateContent"));
  assert.equal(sent.options.headers["x-goog-api-key"], "k");
  assert.equal(sent.body.contents[0].parts[1].inlineData.data, "abc");
  assert.deepEqual(sent.body.generationConfig.responseJsonSchema, request.schema);
});

test("gemini errors keep their status", async () => {
  await assert.rejects(
    generate(request, { GEMINI_API_KEY: "k" }, async () => reply(429, { error: { message: "quota" } })),
    { status: 429, message: "quota" }
  );
});

test("a busy model is retried, then the backup is used", async () => {
  const urls = [];
  const answer = { candidates: [{ content: { parts: [{ text: "{}" }] } }] };
  await generate(request, { GEMINI_API_KEY: "k" }, async (url) => {
    urls.push(url);
    return urls.length < 3 ? reply(503, {}) : reply(200, answer);
  }, async () => {});
  assert.equal(urls.length, 3);
  assert.ok(urls[2].includes("gemini-3.1-flash-lite"));
});
