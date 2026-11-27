# PROGRESS — NutriScan

> Read this first in every new session, together with `PLAN.md`.
> Repo: https://github.com/BekoBBV/NutriTrackerApp · local folder `C:\Users\User\Desktop\NutriScanApp`

## Current status
**Phase 0 — Test run: IN PROGRESS** (started 2026-11-27)

| Phase | Target date | Status |
|---|---|---|
| 0 Test run | TBD (deadline not given yet) | in progress |
| 1 Backend + label photo | TBD | — |
| 2 Meal photo + USDA + text LLM | TBD | — |
| 3 Food log backend | TBD | — |
| 4 Deploy backend | TBD | — |
| 5 Expo app core (**submittable line**) | TBD | — |
| 6 Voice | TBD | — |
| 7 Barcode, water, goal | TBD | — |
| 8 Polish + submission | TBD | — |

## Phase 0 checklist
- [x] Accounts: Cloudflare (token verified active, test model call OK), USDA key, Expo account, GitHub repo, JDK 21
- [x] Models chosen (see below), checked against the live catalog on 2026-11-27
- [x] Repo skeleton: `.gitignore`, `.env.example`, `PLAN.md`, `docs/design-reference.png`, `samples/`
- [x] `backend/`: Spring Boot 4.2.0, Java 21, Web only, temporary `GET /hello` — builds, test passes, answers locally
- [x] `mobile/`: Expo SDK 58 (expo 58.1.0, RN 0.88.1), JavaScript, expo-router, `app/index.js` fetches `/hello` — expo-doctor 20/20
- [x] Vision curl test on the Bulgarian label (`scripts/test-vision.ps1 -NoThinking`) — all values correct
- [x] Windows Firewall: inbound TCP 8080 (backend) and 8081 (Expo Metro), Private profile; network is Private
- [ ] ~~Whisper curl test~~ — **skipped by Berk's decision**, moved to the start of Phase 6 (see Decisions)
- [ ] iPhone shows "hello" from the PC over Wi-Fi
- [ ] EAS Update test (Plan A: phone only) — result written below
- [ ] Deadline → target dates
- [ ] Commit + push

## Models (Cloudflare Workers AI)
| Role | Model ID | Why |
|---|---|---|
| Vision (label + meal photo) | `@cf/google/gemma-4-26b-a4b-it` | Google, not Meta → no EU multimodal license problem. Free tier, cheap (~9k neurons / M input tokens), `response_format` JSON, 256k context. **Image input format not documented** → proven by the Phase 0 curl test. |
| Text LLM (name normalization, voice parsing) | `@cf/mistralai/mistral-small-3.1-24b-instruct` | `guided_json` = JSON schema enforced by the server → fits the "strict JSON" rule. Not Meta. Free tier. |
| Speech | `@cf/openai/whisper-large-v3-turbo` | Current Whisper, ~47 neurons per audio minute, takes base64 audio. |

Fallback vision models if Gemma fails: `@cf/qwen/qwen3.8-27b`, then `@cf/moondream/moondream3.1-9B-A2B` (documented base64 input, but no JSON mode).
Ruled out: Meta Llama vision (EU license), `@cf/llava-hf/llava-1.5-7b-hf` (deprecated 2026-11-20), Kimi / GLM / DeepSeek / Inkling (paid plan only).

## Test results
### Vision (label) — ✅ PASSED (2026-11-27)
- **Request format that works:** OpenAI-style `messages`, content = `[{type:"text"}, {type:"image_url", image_url:{url:"data:image/jpeg;base64,..."}}]`. Response is OpenAI-style: `result.choices[0].message.content`, plus `result.usage` with **`neurons`**.
- **Gemma 4 is a reasoning model.** Run 1 (`max_tokens` 400, thinking on): all 400 tokens went into `reasoning_content`, `content` was empty, `finish_reason=length`. → **Always send `chat_template_kwargs: {enable_thinking: false}`** and check `finish_reason` in Java (a `length` finish = treat as invalid JSON).
- Run 2 (thinking off): **all 8 per-100 ml values exactly correct**, `productName` null (no name on that side of the carton), `servingSize` null (missed the "1 порция = 250 ml" footnote → ask explicitly in Phase 1). 708 tokens in / 101 out, **3.1 s, 9.2 neurons** (~1,000 scans/day fit in the free quota).
- Returned model name is `@cf/google/gemma-4-26b-a4b-it-external`; we still report the ID we *called*.
- Windows PowerShell 5.1 decodes the reply as Latin-1 (Cyrillic looks garbled) → the script decodes UTF-8 itself. Not a problem in Java.

Sample: `samples/label-bg-banana-juice.jpg` (570×760, 74 KB; converted from the WebP Berk sent).
Ground truth per 100 ml: energy 74 kJ / 17.6 kcal, fat 0 g, saturated 0 g, carbs 10 g, sugars 4.3 g, protein 0.56 g, salt 0 g. Portion = 250 ml.
⚠️ The label is internally inconsistent: 10 g carbs + 0.56 g protein ≈ 42 kcal, but it prints 17.6 kcal. kJ↔kcal agree (74 / 4.184 = 17.7).

### Expo Go over Wi-Fi
_Pending._ PC LAN IP: `192.168.1.13` (in `mobile/.env`).

### EAS Update (Plan A)
_Pending._ Note: the current Expo docs (read 2026-11-27) only describe loading EAS updates in **development builds**, not Expo Go. So Plan A is uncertain until tested.

## Decisions (who decided, why)
- **Berk:** skip the Whisper/voice test in Phase 0. Voice is Phase 6 (after the submittable line), so it doesn't block anything. Risk carried forward: the iOS recording format must be tested at the start of Phase 6.
- **Berk:** GitHub repo is `BekoBBV/NutriTrackerApp` (the app is still called NutriScan in code).
- **Claude (approved by Berk):** Gemma 4 for vision, Mistral Small 3.1 for text, Whisper large-v3-turbo for speech.
- **Claude:** the real `backend/` and `mobile/` projects are created now instead of throwaway spikes. Only `HelloController.java` and `mobile/app/index.js` are temporary.
- **Claude:** Spring Boot **4.2.0** (current default on start.spring.io). In Boot 4 the web starter is `spring-boot-starter-webmvc` (Boot 3: `spring-boot-starter-web`).
- **Claude:** Expo routes live in `mobile/app/` (not `src/app/`): fewer folders, both are supported.

## Environment notes
- JDK 21 is at `C:\Users\User\.jdks\openjdk-21.0.2` but **not on PATH** (`java -version` shows 19). Until fixed, run Maven with:
  `$env:JAVA_HOME = "C:\Users\User\.jdks\openjdk-21.0.2"` then `.\mvnw spring-boot:run` (in `backend/`).
- PostgreSQL 19 installed (`C:\Program Files\PostgreSQL\19`), `psql` not on PATH (pgAdmin is used).
- Windows PowerShell 5.1: use `curl.exe` not `curl`; send JSON bodies as UTF-8 bytes (see `scripts/test-vision.ps1`).

## Ideas / known problems
- Phase 1 idea: a "label looks inconsistent" warning when printed kcal differs a lot from 4·carbs + 4·protein + 9·fat (the banana juice is a real example). The app still stores the **printed** value; it only warns.
- `mobile/.claude/settings.json` and `mobile/AGENTS.md` were created by the Expo template (not by Berk or Claude). Not committed until Berk decides.

## Next
Finish the open Phase 0 items above, then stop and wait for "next phase".
