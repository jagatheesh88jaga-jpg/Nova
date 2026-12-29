// The one place that knows which AI service is used. Keys come only from the environment.

export function chooseProvider(env) {
  if (env.NOVA_PROVIDER) return env.NOVA_PROVIDER.trim().toLowerCase();
  return env.GEMINI_API_KEY ? "gemini" : "openai";
}

const failure = (message, status) => Object.assign(new Error(message), { status });

async function gemini({ instructions, text, imageBase64, schema }, env, fetcher) {
  const model = env.GEMINI_MODEL || "gemini-3.5-flash-lite";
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
export async function generate(request, env = process.env, fetcher = fetch) {
  const provider = chooseProvider(env);
  if (provider === "gemini") return gemini(request, env, fetcher);
  if (provider === "openai") return openai(request, env);
  throw failure(`Unknown NOVA_PROVIDER: ${provider}`, 500);
}
