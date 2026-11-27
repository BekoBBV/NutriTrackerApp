# PROGRESS — NutriScan

> Read this first in every new session, together with `PLAN.md`.
> Repo: https://github.com/BekoBBV/NutriTrackerApp · local folder `C:\Users\User\Desktop\NutriScanApp`

## Current status
**Phase 0 — Test run: ✅ DONE** (2026-11-27). Next: Phase 1, waiting for Berk's "next phase".

**No target deadline** (Berk, 2026-11-27), so phases have no target dates. The effort column is a rough guide only. If a deadline appears, turn it into dates here.

| Phase | Rough effort | Status |
|---|---|---|
| 0 Test run | ½ day | ✅ done 2026-11-27 |
| 1 Backend + label photo | 1–2 days | — |
| 2 Meal photo + USDA + text LLM | 1–2 days | — |
| 3 Food log backend | 1–2 days | — |
| 4 Deploy backend | 1 day | — |
| 5 Expo app core (**submittable line**) | 3–4 days | — |
| 6 Voice | 1 day | — |
| 7 Barcode, water, goal | 2 days | — |
| 8 Polish + submission | 1–2 days | — |

## Phase 0 checklist
- [x] Accounts: Cloudflare (token verified active, test model call OK), USDA key, Expo account, GitHub repo, JDK 21
- [x] Models chosen (see below), checked against the live catalog on 2026-11-27
- [x] Repo skeleton: `.gitignore`, `.env.example`, `PLAN.md`, `docs/design-reference.png`, `samples/`
- [x] `backend/`: Spring Boot 4.2.0, Java 21, Web only, temporary `GET /hello` — builds, test passes, answers locally
- [x] `mobile/`: Expo SDK 58 (expo 58.1.0, RN 0.88.1), JavaScript, expo-router, `app/index.js` fetches `/hello` — expo-doctor 20/20
- [x] Vision curl test on the Bulgarian label (`scripts/test-vision.ps1 -NoThinking`) — all values correct
- [x] Windows Firewall: inbound TCP 8080 (backend) and 8081 (Expo Metro), Private profile; network is Private
- [ ] ~~Whisper curl test~~ — **skipped by Berk's decision**, moved to the start of Phase 6 (see Decisions)
- [x] iPhone shows "hello" from the PC over Wi-Fi
- [x] EAS Update test (Plan A: phone only) — **works**, see below
- [x] Deadline → no target deadline (Berk's decision), effort estimates instead
- [x] Commit + push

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

### Expo Go over Wi-Fi — ✅ PASSED (2026-11-27)
iPhone (Expo Go, SDK 58) showed "hello from NutriScan backend" from the PC at `http://192.168.1.13:8080` (in `mobile/.env`). PC is on Ethernet, phone on Wi-Fi of the same router: fine.
- Windows PowerShell blocks `npx` (`npx.ps1`, execution policy). Use **`npx.cmd`** (e.g. `npx.cmd expo start`), or Berk may set `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

### EAS Update (Plan A) — ✅ WORKS (2026-11-27)
- Expo project: `@beko26/nutriscan` (projectId `6307b7ab-1c4c-467a-8f0e-9ac2e88ab313`), `updates.url` + `runtimeVersion {policy: appVersion}` = `1.0.0`.
- Published: `npx eas-cli@latest update --branch preview --environment preview --platform ios --message "..."`.
- Test: dev server stopped, iPhone on **5G (no Wi-Fi)**, scanned the QR on the expo.dev update page → **the app opened in Expo Go**. → **Plan A (phone only) is viable.** (The docs only mention dev builds, but Expo Go loaded it.)
- ⚠️ **Finding:** the published bundle had **no `EXPO_PUBLIC_API_URL`** (screen said "not set", fetch hit `undefined/hello` → 404). With `--environment preview`, EAS takes `EXPO_PUBLIC_*` from **EAS environment variables on expo.dev**, not from `mobile/.env`; `eas env:list --environment preview` showed none. **Fix in Phase 4/5:** `eas env:create --environment preview --name EXPO_PUBLIC_API_URL --value <deployed URL> --visibility plaintext`, then republish.
- Defense week: keep the update on the expo.dev page and a screenshot of its QR on the phone.

## Decisions (who decided, why)
- **Berk:** skip the Whisper/voice test in Phase 0. Voice is Phase 6 (after the submittable line), so it doesn't block anything. Risk carried forward: the iOS recording format must be tested at the start of Phase 6.
- **Berk:** GitHub repo is `BekoBBV/NutriTrackerApp` (the app is still called NutriScan in code).
- **Claude (approved by Berk):** Gemma 4 for vision, Mistral Small 3.1 for text, Whisper large-v3-turbo for speech.
- **Claude:** the real `backend/` and `mobile/` projects are created now instead of throwaway spikes. Only `HelloController.java` and `mobile/app/index.js` are temporary.
- **Claude:** Spring Boot **4.2.0** (current default on start.spring.io). In Boot 4 the web starter is `spring-boot-starter-webmvc` (Boot 3: `spring-boot-starter-web`).
- **Claude:** Expo routes live in `mobile/app/` (not `src/app/`): fewer folders, both are supported.
- **Claude:** installed `react-dom@19.3.0` explicitly. Without it, npm picks the newest `react-dom` (19.3.1, an optional peer of expo-router), which wants `react@19.3.1` while SDK 58 pins `react@19.3.0` → every `npx expo install` fails with ERESOLVE. Chosen over `--legacy-peer-deps`, which would hide real conflicts.

## Environment notes
- JDK 21 is at `C:\Users\User\.jdks\openjdk-21.0.2` but **not on PATH** (`java -version` shows 19). Until fixed, run Maven with:
  `$env:JAVA_HOME = "C:\Users\User\.jdks\openjdk-21.0.2"` then `.\mvnw spring-boot:run` (in `backend/`).
- PostgreSQL 19 installed (`C:\Program Files\PostgreSQL\19`), `psql` not on PATH (pgAdmin is used).
- Windows PowerShell 5.1: use `curl.exe` not `curl`; send JSON bodies as UTF-8 bytes (see `scripts/test-vision.ps1`).

## Ideas / known problems
- Phase 1 idea: a "label looks inconsistent" warning when printed kcal differs a lot from 4·carbs + 4·protein + 9·fat (the banana juice is a real example). The app still stores the **printed** value; it only warns.
- `mobile/.claude/settings.json` and `mobile/AGENTS.md` were created by the Expo template (not by Berk or Claude). Not committed until Berk decides.

## Next — Phase 1 (do not start until Berk says "next phase")
1. Explain the Phase 1 plan first and get Berk's OK.
2. Delete `HelloController.java`; add Data JPA, PostgreSQL driver, Validation to `backend/pom.xml`.
3. pgAdmin walkthrough: `nutriscan` database + `nutriscan` user (password into `.env` → `DB_PASSWORD`).
4. `CloudflareClient` + `CloudflareVisionProvider` using the request format proven in Phase 0 (`image_url` data URI, `chat_template_kwargs.enable_thinking=false`, check `finish_reason`).
5. `POST /api/scan/label` → `LabelScanDto` (+ ask explicitly for the serving size), kJ→kcal in Java, unit tests.
