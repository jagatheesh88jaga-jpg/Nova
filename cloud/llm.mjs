// The one place that knows which AI service is used. Keys come only from the environment.

export function chooseProvider(env) {
  if (env.NOVA_PROVIDER) return env.NOVA_PROVIDER.trim().toLowerCase();
  return env.GEMINI_API_KEY ? "gemini" : "openai";
}

const failure = (message, status) => Object.assign(new Error(message), { status });

const BUSY = new Set([500, 503]);
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** A busy model often answers a moment later, and if not, another model usually can. */
async function gemini(request, env, fetcher, pause) {
  const first = env.GEMINI_MODEL || "gemini-3.5-flash-lite";
  const backup = env.GEMINI_FALLBACK_MODEL || "gemini-3.1-flash-lite";
  const models = [first, first, backup];
  for (let attempt = 0; ; attempt += 1) {
    try {
      return await askGemini(models[attempt], request, env, fetcher);
    } catch (error) {
      if (!BUSY.has(error.status) || attempt === models.length - 1) throw error;
      console.warn(`${models[attempt]} busy (${error.status}), trying again`);
      await pause(1500 * (attempt + 1));
    }
  }
}

async function askGemini(model, { instructions, text, imageBase64, schema }, env, fetcher) {
  const parts = [{ text }];
  if (imageBase64) parts.push({ inlineData: { mimeType: "image/jpeg", data: imageBase64 } });

  const response = await fetcher(
    `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY ?? "" },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: instructions }] },
        contents: [{ role: "user", parts }],
        generationConfig: { responseMimeType: "application/json", responseJsonSchema: schema }
      }),
      signal: AbortSignal.timeout(75_000)
    }
  );

  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw failure(body.error?.message ?? "Gemini request failed", response.status);

  const output = (body.candidates?.[0]?.content?.parts ?? [])
    .filter((part) => !part.thought)
    .map((part) => part.text ?? "")
    .join("");
  if (!output) throw failure("Gemini returned no answer", 502);
  return JSON.parse(output);
}

async function openai({ instructions, text, imageBase64, name, schema }, env) {
  const { default: OpenAI } = await import("openai");
  const client = new OpenAI({ apiKey: env.OPENAI_API_KEY });
  const content = [{ type: "input_text", text }];
  if (imageBase64) {
    content.push({ type: "input_image", image_url: `data:image/jpeg;base64,${imageBase64}` });
  }
  const response = await client.responses.create({
    model: env.NOVA_MODEL || "gpt-6.3-astra",
    instructions,
    input: [{ role: "user", content }],
    text: { format: { type: "json_schema", name, strict: true, schema } },
    store: false
  });
  return JSON.parse(response.output_text);
}

/** Returns the parsed JSON answer. Errors carry the service's HTTP status. */
export async function generate(request, env = process.env, fetcher = fetch, pause = sleep) {
  const provider = chooseProvider(env);
  if (provider === "gemini") return gemini(request, env, fetcher, pause);
  if (provider === "openai") return openai(request, env);
  throw failure(`Unknown NOVA_PROVIDER: ${provider}`, 500);
}
