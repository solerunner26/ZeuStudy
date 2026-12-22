// Outside AI services for automatic pack generation, tried in order until one answers.
// Each service is used only when its key (or, for Workers AI, the AI binding) is set, so the chain works with any subset.
// Keys come from Worker secrets only. They are never logged, stored or sent to the browser.

export const DEFAULT_ORDER = ['gemini', 'workersai', 'groq', 'openrouter'];
const TIMEOUT_MS = 240_000;

/**
 * kind says what the chain does next:
 *   limit   free quota or rate limit used up  -> next service
 *   auth    key wrong or not allowed          -> next service
 *   down    5xx, network, timeout             -> next service
 *   refused the request itself was refused (too long, bad model) -> next service
 *   cut     the reply stopped at the length limit -> next service
 *   empty   no text came back                 -> next service
 *   none    every service failed              -> the stage fails and can be retried later
 */
export class AiError extends Error {
  constructor(kind, message, provider = '') { super(message); this.kind = kind; this.provider = provider; }
}

const kindOf = (status) => (status === 429 || status === 402 ? 'limit' : status === 401 || status === 403 ? 'auth' : status >= 500 ? 'down' : 'refused');
const short = (s) => String(s ?? '').replace(/\s+/g, ' ').slice(0, 200);

async function post(fetcher, url, headers, body, name) {
  let res;
  try {
    res = await fetcher(url, { method: 'POST', headers: { 'content-type': 'application/json', ...headers }, body: JSON.stringify(body), signal: AbortSignal.timeout(TIMEOUT_MS) });
  } catch (e) {
    throw new AiError('down', `${name} could not be reached (${short(e?.message || e)})`, name);
  }
  const raw = await res.text();
  if (!res.ok) {
    let msg = raw;
    try { const j = JSON.parse(raw); msg = j.error?.message || j.error || j.message || raw; } catch { /* keep text */ }
    throw new AiError(kindOf(res.status), `${name} answered ${res.status}: ${short(msg)}`, name);
  }
  try { return JSON.parse(raw); } catch { throw new AiError('down', `${name} sent a reply that is not JSON`, name); }
}

/**
 * Google Gemini (AI Studio key). Roles are user/model; the system text goes in systemInstruction.
 * GEMINI_MODEL may list several models, comma-separated. When one is overloaded (503), out of its own quota (429)
 * or unknown (404), the next is tried. Free quotas are counted per model, so the list also stretches the free use.
 */
export const GEMINI_MODELS = 'gemini-flash-latest,gemini-2.5-flash,gemini-flash-lite-latest';
// Newer Flash models think before they answer, and the thinking counts towards maxOutputTokens: leave room for it.
const THINKING_ROOM = 16384, GEMINI_MAX_OUT = 65536;
function gemini(env, fetcher) {
  const models = String(env.GEMINI_MODEL || GEMINI_MODELS).split(',').map((x) => x.trim()).filter(Boolean);
  const base = (env.GEMINI_BASE_URL || 'https://generativelanguage.googleapis.com').replace(/\/+$/, '');
  const key = { 'x-goog-api-key': env.GEMINI_API_KEY };
  async function one(model, { system, messages, maxTokens }) {
    const url = `${base}/v1beta/models/${encodeURIComponent(model)}:generateContent`;
    const j = await post(fetcher, url, key, {
      systemInstruction: { parts: [{ text: system }] },
      contents: messages.map((m) => ({ role: m.role === 'assistant' ? 'model' : 'user', parts: [{ text: m.content }] })),
      generationConfig: { maxOutputTokens: Math.min(maxTokens + THINKING_ROOM, GEMINI_MAX_OUT), temperature: 0.4 },
    }, `gemini ${model}`);
    const c = j.candidates?.[0];
    if (!c) throw new AiError(j.promptFeedback?.blockReason ? 'refused' : 'empty', `gemini ${model} sent no answer${j.promptFeedback?.blockReason ? ' (blocked: ' + j.promptFeedback.blockReason + ')' : ''}`, 'gemini');
    const text = (c.content?.parts || []).filter((p) => !p.thought).map((p) => p.text || '').join('');
    if (c.finishReason === 'MAX_TOKENS') throw new AiError('cut', `gemini ${model} stopped at its length limit`, 'gemini');
    return text;
  }
  return {
    name: 'gemini', model: models[0],
    async complete(request) {
      const failed = [];
      for (const model of models) {
        try { return { text: await one(model, request), model }; } catch (e) {
          if (!(e instanceof AiError) || e.kind === 'auth') throw e; // a wrong key is wrong for every model
          failed.push(e);
        }
      }
      const last = failed.at(-1);
      throw new AiError(failed.every((e) => e.kind === 'limit') ? 'limit' : last.kind, failed.map((e) => e.message).join(' | '), 'gemini');
    },
    /** The Flash models this key can use, for the owner's test. */
    async models() {
      try {
        const r = await fetcher(`${base}/v1beta/models?pageSize=200`, { headers: key, signal: AbortSignal.timeout(20000) });
        if (!r.ok) return [];
        const j = await r.json();
        return (j.models || []).filter((m) => (m.supportedGenerationMethods || []).includes('generateContent') && /flash/.test(m.name))
          .map((m) => m.name.replace(/^models\//, ''));
      } catch { return []; }
    },
  };
}

/** OpenAI-style chat services: Groq and OpenRouter. */
function openaiStyle(name, url, key, model, extra = {}) {
  return (env, fetcher) => ({
    name, model,
    async complete({ system, messages, maxTokens }) {
      const j = await post(fetcher, url, { authorization: `Bearer ${key(env)}`, ...extra }, {
        model, temperature: 0.4, max_tokens: maxTokens, messages: [{ role: 'system', content: system }, ...messages],
      }, name);
      const c = j.choices?.[0];
      if (c?.finish_reason === 'length') throw new AiError('cut', `${name} stopped at its length limit`, name);
      return c?.message?.content || '';
    },
  });
}

/** Cloudflare Workers AI through the AI binding: no key, uses the account's free daily allowance. */
// Its context window (prompt + answer) is small: 24,000 tokens for Llama 3.3 70B. A request that cannot fit is refused
// here, without spending the daily free allowance (10,000 Neurons, roughly four or five day files).
function workersai(env) {
  const model = env.WORKERS_AI_MODEL || '@cf/meta/llama-3.3-70b-instruct-fp8-fast';
  const window = Number(env.WORKERS_AI_CONTEXT) || 24000;
  return {
    name: 'workersai', model,
    async complete({ system, messages, maxTokens }) {
      const prompt = [system, ...messages.map((m) => m.content)].join('\n');
      // About 3 characters per token for English; Hindi and JSON use more tokens, so this errs on the safe side.
      const room = Math.floor(window - prompt.length / 3 - 500);
      if (room < Math.min(maxTokens, 3000)) throw new AiError('refused', `workersai: the PDF text is too long for this model (about ${Math.ceil(prompt.length / 3)} tokens). Choose fewer pages.`, 'workersai');
      let j;
      try {
        j = await env.AI.run(model, { messages: [{ role: 'system', content: system }, ...messages], max_tokens: Math.min(maxTokens, room), temperature: 0.4 });
      } catch (e) {
        const m = String(e?.message || e);
        const kind = /limit|quota|neuron|3036|429|capacity/i.test(m) ? 'limit' : /context|too long|token/i.test(m) ? 'refused' : 'down';
        throw new AiError(kind, `workersai: ${short(m)}`, 'workersai');
      }
      if (typeof j?.response === 'string') return j.response;
      if (j?.response && typeof j.response === 'object') return JSON.stringify(j.response);
      const c = j?.choices?.[0];
      if (c?.finish_reason === 'length') throw new AiError('cut', 'workersai stopped at its length limit', 'workersai');
      return c?.message?.content || '';
    },
  };
}

const MAKERS = {
  gemini: { ready: (env) => Boolean(env.GEMINI_API_KEY), make: gemini },
  workersai: { ready: (env) => Boolean(env.AI?.run), make: workersai },
  groq: { ready: (env) => Boolean(env.GROQ_API_KEY),
    make: (env, f) => openaiStyle('groq', 'https://api.groq.com/openai/v1/chat/completions', (e) => e.GROQ_API_KEY, env.GROQ_MODEL || 'llama-3.3-70b-versatile')(env, f) },
  // OpenRouter's free model names change often, so the model must be chosen on purpose (OPENROUTER_MODEL).
  openrouter: { ready: (env) => Boolean(env.OPENROUTER_API_KEY && env.OPENROUTER_MODEL),
    make: (env, f) => openaiStyle('openrouter', 'https://openrouter.ai/api/v1/chat/completions', (e) => e.OPENROUTER_API_KEY, env.OPENROUTER_MODEL, { 'x-title': 'ZeuStudy' })(env, f) },
};

/** The services this server can use, in the order it tries them. Safe to show the owner: no keys. */
export function providerList(env) {
  const order = String(env.AI_ORDER || DEFAULT_ORDER.join(',')).split(',').map((s) => s.trim().toLowerCase()).filter((s) => MAKERS[s]);
  return [...new Set(order)].map((name) => ({ name, ready: MAKERS[name].ready(env) }));
}

/**
 * A chain over the ready services. complete() returns {text, provider, model, tried};
 * tried lists every failed attempt before it, so the job log shows why a service was skipped.
 * fetcher is injectable for tests; the Worker passes the global fetch.
 */
export function makeChain(env, fetcher = (...a) => fetch(...a)) {
  const services = providerList(env).filter((p) => p.ready).map((p) => MAKERS[p.name].make(env, fetcher));
  return {
    names: services.map((s) => s.name),
    async complete(request) {
      const tried = [];
      if (!services.length) throw Object.assign(new AiError('none', 'No AI service is set up. Add a key (for example GEMINI_API_KEY) as a Worker secret.'), { tried });
      for (const s of services) {
        try {
          const got = await s.complete(request);
          const text = typeof got === 'string' ? got : got.text, model = typeof got === 'string' ? s.model : got.model;
          if (!String(text).trim()) throw new AiError('empty', `${s.name} sent an empty answer`, s.name);
          return { text, provider: s.name, model, tried };
        } catch (e) {
          const err = e instanceof AiError ? e : new AiError('down', `${s.name}: ${short(e?.message || e)}`, s.name);
          tried.push({ provider: s.name, model: s.model, kind: err.kind, note: err.message });
        }
      }
      throw Object.assign(new AiError('none', 'Every AI service failed: ' + tried.map((t) => `${t.provider} (${t.kind})`).join(', ')), { tried });
    },
  };
}

/** Sends a one-line request to each ready service on its own, so the owner can see which keys and models work. */
export async function testProviders(env, fetcher = (...a) => fetch(...a)) {
  const out = [];
  for (const p of providerList(env)) {
    if (!p.ready) { out.push({ name: p.name, ready: false, ok: false, note: 'not set up' }); continue; }
    const s = MAKERS[p.name].make(env, fetcher), t = Date.now();
    const models = s.models ? await s.models() : undefined;
    try {
      const got = await s.complete({ system: 'Answer with one word.', messages: [{ role: 'user', content: 'Say OK.' }], maxTokens: 20 });
      const text = typeof got === 'string' ? got : got.text;
      out.push({ name: p.name, model: got.model || s.model, ready: true, ok: Boolean(String(text).trim()), note: String(text).trim().slice(0, 40), ms: Date.now() - t, models });
    } catch (e) {
      out.push({ name: p.name, model: s.model, ready: true, ok: false, kind: e.kind || 'down', note: String(e.message).slice(0, 300), ms: Date.now() - t, models });
    }
  }
  return out;
}
