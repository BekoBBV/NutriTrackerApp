# Defense prep — NutriScan

Likely examiner questions per phase, with short answers in plain words.

---

## Phase 0 — Test run

**Q: Why did you start with a "test run" instead of writing the app?**
A: The risky parts are outside my code: can the AI model read a Bulgarian label, can my iPhone reach my backend, can the app run without my laptop. If one of those fails, the whole plan changes, so I tested them first with small scripts before building on top of them.

**Q: Which Cloudflare models do you use, and why not Meta's Llama vision model?**
A: Vision: Google's Gemma 4 (`@cf/google/gemma-4-26b-a4b-it`). Text: Mistral Small 3.1. Speech: OpenAI Whisper large-v3-turbo. Meta's Llama 3.2/4 license does not give people living in the EU rights to the multimodal (image) models, and I live in Bulgaria. Text-only Llama would be fine, but I didn't need it. I picked from the live catalog, not from memory, because models get deprecated (LLaVA was deprecated on 20 Nov 2026).

**Q: How do you keep your API keys safe?**
A: They live only in a `.env` file on my PC (git-ignored, checked with `git check-ignore`) and later in the host's environment settings. `.env.example` lists only the names. The phone never gets the keys: it talks to my backend, and the backend calls Cloudflare and USDA. The Cloudflare token has only "Workers AI Read + Edit" on my account, so a leak can't touch anything else.

**Q: Why can't the app use `localhost` to reach the backend?**
A: On the phone, `localhost` is the phone itself. The app uses my PC's Wi-Fi IP during development (and the deployed URL later). Windows Firewall must allow port 8080 on the private network.

**Q: What is the free AI quota and how does it limit you?**
A: 10,000 "neurons" per day, reset at 00:00 UTC. After that, calls fail. One label scan costs very little (images are small and answers are short JSON), so normal use fits easily, but the app must show a clear error instead of crashing when the quota is gone.

**What I decided vs. what the AI wrote (Phase 0)**
- I decided: the whole plan and stack, skipping the voice test until Phase 6, the GitHub repo, which label to test with.
- I approved the AI's suggestions: the three models, creating the real backend/mobile folders right away.
- The AI wrote: `.gitignore`, `.env.example`, `scripts/test-vision.ps1`, `HelloController.java`, the Expo hello screen, and the first drafts of PROGRESS.md and this file.

---

## Phase 1 — Backend skeleton, Cloudflare, label photo

**Q: Show me where Cloudflare is called.**
A: `backend/src/main/java/com/bekob/nutriscan/ai/cloudflare/CloudflareClient.java`, method `run(model, body)`. It sends `POST /accounts/{accountId}/ai/run/{model}` with the Bearer token. It's the only class that talks to Cloudflare. `CloudflareVisionProvider` builds the vision request (image as a base64 data URI, thinking off) and calls `run`. The entry point is `ScanController.scanLabel` → `LabelScanService.scanLabel`.

**Q: Walk me through a label photo, from upload to response.**
A: (1) `ScanController` gets the multipart file, checks it isn't empty and that its first bytes really are JPEG/PNG/WebP. (2) `LabelScanService` sends the image with a prompt that says "read only, don't calculate, answer only JSON, null if missing". (3) `LabelReadingParser` cuts out the `{...}`, tolerates comma decimals. If the answer is unusable or cut off, we retry once, then return 502. (4) If the model says it's not a label → 400. (5) Java fills kcal from kJ if needed and adds warnings. (6) The response `LabelScanDto` includes `model`, so you can see which AI read it.

**Q: Where is kJ converted, and why not by the AI?**
A: In `NutritionMath.kjToKcal` (kJ ÷ 4.184), called from `LabelScanService`. Language models are bad at reliable arithmetic and may "fix" numbers. The prompt forbids converting, and Java does it the same way every time, and it's unit-tested. Example: my banana-juice label prints 17.6 kcal, but its macros suggest ~42 kcal. The app keeps the printed value and only shows a warning, because the label is the verified source.

**Q: What does the `VisionProvider` interface buy you?**
A: The scan logic depends on "something that can analyze an image", not on Cloudflare. In tests I plug in a fake provider with scripted answers, so I can test retries, "not a label" and the kJ rules without network or quota. A local model would be one new class implementing the interface.

**Q: What happens when the free AI quota runs out?**
A: Cloudflare answers HTTP 429 with error code 3036. `CloudflareClient.translateError` turns that into `AiQuotaExceededException`, and `GlobalExceptionHandler` returns 503 `AI_QUOTA_EXCEEDED` with "resets at 00:00 UTC". We retry at most once and only for a bad answer, never for quota errors, so the app can't burn the quota in a loop. Every call logs its neuron cost (a label scan ≈ 9 of 10,000 per day).

**Q: Why check the file's bytes instead of its Content-Type?**
A: The Content-Type is whatever the client claims. A text file renamed to `.jpg` would pass. JPEG always starts with `FF D8 FF`, PNG with `89 50 4E 47`, WebP with `RIFF....WEBP`. Checking that is cheap and stops junk before it costs AI quota.

**Q: How did you find bugs that the tests didn't catch?**
A: I ran a code review over the Phase 1 code. It found 10 issues. Two examples: (1) my catch-all error handler turned a simple typo in the URL into a 500 instead of a 404. Spring's own errors know their status, so the handler now keeps it. (2) The number parser glued digits together, so "74 kJ / 17.6 kcal" became 7417.6; now it takes one number next to its unit. Each fix got a test. Then I checked them live, and that live check found something new: for a damaged image Cloudflare sends error code 8006, which isn't on its docs page. So: tests prove the logic, live calls prove my assumptions about the outside API.

**What I decided vs. what the AI wrote (Phase 1)**
- I decided/approved: loading secrets from `.env` via `spring.config.import`, deleting the DB-dependent `contextLoads` test, the response field names, creating the `nutriscan` role (not superuser) and database in pgAdmin.
- The AI proposed and I accepted: magic-byte image check, the warning rules and thresholds, hand-written defensive JSON parsing, one retry max, mapping Cloudflare codes 3036/3040.
- The AI wrote: all Phase 1 Java classes and the 25 tests. The parser test uses a real Cloudflare response captured with the test script.
