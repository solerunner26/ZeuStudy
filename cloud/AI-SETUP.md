# Automatic writing: setting up the AI services

Content > Create > "Or let ZeuStudy write the days" sends the PDF text to these services, in this order:

1. **Google Gemini**: the main one. Free tier, used through a key you create.
2. **Cloudflare Workers AI**: the fallback, already part of your Cloudflare account. It needs no key. The free allowance is 10,000 Neurons a day, which is roughly 4 or 5 day files with Llama 3.3 70B. Its window is small (24,000 tokens), so it only helps with short PDFs or a few pages.

Nothing reaches students automatically. The finished days go through the same Check and Push as before.
Free tiers may use what you send to improve their models. The owner agreed to this on 2026-12-21.

## 1. Create a Gemini key (once)
1. Open https://aistudio.google.com/ and sign in with the Google account that should own the key.
2. Click **Get API key**, then **Create API key**, then copy the key.
3. Keep it private. Do not paste it into chat, email or any file in this folder.

## 2. Give the key to the live server (once)
In a terminal:
```
cd C:\Users\jaldi\ZeuStudy-Rebuild\cloud
npx wrangler secret put GEMINI_API_KEY -c wrangler.live.toml
```
Paste the key when it asks. It is stored encrypted on Cloudflare and never shown again.
To replace it later, run the same command again.

## 3. Check
After the server has the new code (see SESSION-CHECKPOINT.md, Phase 5), open Content > Create > "Or let ZeuStudy write the days" > **Test AI services**. Each service shows "works" or the reason it failed.

## Optional settings (vars in wrangler.live.toml, no secrets)
- `GEMINI_MODEL`: default `gemini-flash-latest`, which always points to Google's current Flash model.
- `AI_ORDER`: default `gemini,workersai,groq,openrouter`. Groq (`GROQ_API_KEY`) and OpenRouter (`OPENROUTER_API_KEY` plus `OPENROUTER_MODEL`) are used only if you add their keys.
- `WORKERS_AI_MODEL`: default `@cf/meta/llama-3.3-70b-instruct-fp8-fast`.

## When the free limits run out
The job waits and tries again by itself: after 10 minutes, then hourly, then every 6 hours. Gemini's daily limit resets at midnight Pacific time, which is 13:30 India time. You can close the page while it waits. Stop ends the job.
