# PROGRESS — NutriScan

> Read this first in every new session, together with `PLAN.md`.
> Repo: https://github.com/BekoBBV/NutriTrackerApp · local folder `C:\Users\User\Desktop\NutriScanApp`

## Current status
**Phase 8 — Polish, README, submission: IN PROGRESS** (step 1 clean-up done; Berk: "start with 1"; **design v2.2 "B1"** done 2026-11-28, next: steps 2-6; Nutri-Score dropped). Phase 7 done 2026-11-28. Phase 5 done 2026-11-28: **SUBMITTABLE LINE reached**, the app runs on the iPhone without the PC via EAS Update. Phase 4 done 2026-11-28: backend live at `https://nutriscan-api-bfjl.onrender.com` (Render Free + Neon Free, Frankfurt).

**Start the app (Berk's terminal):** `cd mobile` → `npx.cmd expo start` → scan the QR with the iPhone camera (Expo Go). `mobile/.env` holds `EXPO_PUBLIC_API_URL` (Render URL) and `EXPO_PUBLIC_APP_KEY` (git-ignored). Tests: `npx jest` in `mobile/`.
(Phase 2 was verified by Berk with Postman.)
(Phase 1 was verified by Berk himself.)

**Start the backend (Berk's terminal):** `cd backend` → `$env:JAVA_HOME = "C:\Users\User\.jdks\openjdk-21.0.2"` → `.\mvnw spring-boot:run` → wait for "Started NutriscanApplication" → Ctrl+C stops it. Postman was not installed on 2026-11-27 (`curl.exe -F "image=@..."` works too).
Phase 2 test photo: Berk's plate image (chicken, rice, zucchini, creamed spinach) is a web/stock photo → fine for dev tests, but use **his own plate photo** for screenshots, recording and the defense.

**No target deadline** (Berk, 2026-11-27), so phases have no target dates. The effort column is a rough guide only. If a deadline appears, turn it into dates here.

| Phase | Rough effort | Status |
|---|---|---|
| 0 Test run | ½ day | ✅ done 2026-11-27 |
| 1 Backend + label photo | 1–2 days | ✅ done 2026-11-27 |
| 2 Meal photo + USDA + text LLM | 1–2 days | ✅ done 2026-11-27 |
| 3 Food log backend | 1–2 days | ✅ done 2026-11-27 |
| 4 Deploy backend | 1 day | ✅ done 2026-11-28 |
| 5 Expo app core (**submittable line**) | 3–4 days | ✅ done 2026-11-28 |
| 6 ~~Voice~~ Text description (Berk, 2026-11-28) | ½ day | ✅ done 2026-11-28 |
| 7 Barcode, water, goal | 2 days | ✅ done 2026-11-28 |
| 8 Polish + submission | 1–2 days | in progress |

## Phase 3 — what exists now
**Database (Flyway V1, applied 2026-11-27):** `food_entry` (values stored already scaled to the amount eaten; CHECK constraints on source/meal/unit/≥0; index on `logged_at`), `user_profile` (exactly one row, id 1, goal 800–6000, default 2000), `flyway_schema_history`. Hibernate `ddl-auto=validate` passes.

| Endpoint | What |
|---|---|
| `POST /api/log` | 201 + entry. Client sends per-100 values + amount; **server scales** (`NutritionMath.scale`). `mealType` optional → from Sofia local time (05–10:59 breakfast, 11–15:59 lunch, 16–21:59 dinner, else snack). |
| `GET /api/log?date=YYYY-MM-DD` | day (default today, Sofia): 4 meals in order (empty included) with subtotals, totals, goal, remaining, `verifiedKcalPercent` (null if nothing logged) |
| `GET /api/log/week` | 7 days incl. today (0-days included), `overGoal`, `averageProteinG` over logged days, `loggedDays` |
| `DELETE /api/log/{id}` | 204 / 404 |
| `GET`/`PUT /api/profile` | `{dailyKcalGoal}` |
| `/api/nutrition/calculate` | items now include `per100` (for POST /api/log) |

Packages: `log/` (Source with `verified()`, MealType with `forTime()`, FoodEntry, FoodEntryRepository, FoodLogService, FoodLogController, DTOs), `profile/`, `config/TimeConfig` (`Clock` in `nutriscan.time-zone=Europe/Sofia`), `common/NotFoundException`. Tests: **86** (still no DB needed: repository mocked, fixed `Clock`).

**Live results (2026-11-27):** label → logged 250 ml banana juice = 44 kcal (LABEL, verified); meal scan → calculate → 4 lunch entries, server values identical to /calculate; day = 570 kcal, verified 8 % (44/570); goal PUT 2200 reflected in day + week; delete 204, unknown id 404, `?date=27.11.2026` 400 with "use YYYY-MM-DD". Test entries are left in Berk's local DB (ids 1, 3, 4, 5); delete them via `DELETE /api/log/{id}` if wanted.

**Phase 3 decisions**
- **Berk:** V1 SQL as proposed (incl. `usda_fdc_id`, nullable macros, DOUBLE PRECISION); verified = LABEL/BARCODE/MANUAL (amount is real) vs MEAL_PHOTO/VOICE (AI-estimated grams); day boundaries in Europe/Sofia; week protein average over logged days; `per100` in /calculate.
- **Claude:** `Clock` bean instead of `LocalDate.now()` → tests check Sofia-midnight edges exactly. One query per week, grouping by local date in Java. `verifiedKcalPercent` = null (not 0) for an empty day.
- **Found at first start by `validate`:** Spring's camelCase→snake_case only inserts `_` before an upper-case letter that is FOLLOWED by a lower-case one, so `carbsG` → `carbsg`. Fixed with explicit `@Column(name = "carbs_g")` etc. (V1 untouched, as the Flyway rule demands).
- Flyway warns PostgreSQL 19 is newer than its verified versions (≤ 18): harmless locally; note for Phase 4.

## Phase 2 — what exists now
**Flow:** `POST /api/scan/meal` (photo) → Gemma: foods + estimated grams → Mistral: USDA search terms → USDA search (top 5, kcal only) → Mistral picks one entry per food → response: items with `usdaFdcId`/`usdaDescription`/`matchedBy`, `models: {vision, text}`, warnings. **No calories in the scan.**
Then `POST /api/nutrition/calculate` `{items: [{name, grams, usdaFdcId?}]}` → `GET /food/{fdcId}` if an ID is sent (the app sends it while the scanned name is unchanged), else name search + fallback rule → scaled per item + totals, `source: "USDA FoodData Central"`. **No AI in calculate** (recalculating is free).

| Package | New files |
|---|---|
| `config` | `UsdaProperties` (`nutriscan.usda.*`), USDA `RestClient` (key in **`X-Api-Key` header**, never in URLs/logs) |
| `ai` | `TextParser` (`toUsdaSearchTerms`, `pickBestOptions`) |
| `ai.cloudflare` | `CloudflareTextParser` (Mistral Small 3.1, `guided_json`) |
| `nutrition` | `UsdaClient` (search + food by ID), `UsdaFood`, `UsdaMatcher` (fallback rule), `NutritionService`, `NutritionController`, `CalculateRequest`, `CalculationDto`, `NutritionItemDto`, `NutritionMath.scale` |
| `scan` | `MealScanService`, `MealScanDto`, `MealReading(Parser)`, `VisionJsonReader` (shared retry policy), `ModelJson` (shared defensive JSON helpers) |
| `common` | readable 400s for `@Valid` body errors and broken JSON |

Tests: **68**, no DB, no network. Real fixtures: USDA search (FNDDS + Foundation), USDA food-by-ID, Mistral `guided_json` answer.

**Live results (2026-11-27, `samples/meal-chicken-rice-zucchini.webp`, 2 runs):** all 4 foods matched by the AI: "Rice, white, cooked, no added fat", "Chicken breast, grilled without sauce, skin not eaten" / "Chicken, broilers or fryers, breast, meat only, cooked, fried", "Squash, summer, zucchini, … cooked", "Spinach, creamed". Plate total ≈ 520–630 kcal. Scan ≈ 7 s, ≈ 35 neurons (Gemma 6 + Mistral 12 + 17) → ~280 meal scans/day. Calculate ≈ 1.5 s, 0 neurons.

**Postman check for Berk:**
1. `POST http://localhost:8080/api/scan/meal`, Body → form-data, key `image` (File) → `samples\meal-chicken-rice-zucchini.webp`.
2. `POST http://localhost:8080/api/nutrition/calculate`, Body → raw → JSON, e.g. `{"items":[{"name":"rice white cooked","grams":250,"usdaFdcId":2708408},{"name":"spinach creamed","grams":80}]}`.

**Phase 2 decisions**
- **Berk:** USDA datasets = Survey (FNDDS) + Foundation + SR Legacy (FNDDS has prepared dishes like "Spinach, creamed"); response shows both model IDs; edited names go to USDA without AI.
- **Berk (after the live test proved Claude's first recommendation wrong):** the text model **picks among real USDA entries during the scan**. The simple word rule (Claude's first recommendation) chose "Rice, white, cooked, glutinous" and "Chicken, ground, crumbles" for the sample plate; on 10 common foods no word rule was reliable ("potatoes fried" → potato tots). The rule stays as the fallback (edited names, text model down).
- **Claude:** every step after the vision call has a fallback (text model down → names as terms / rule; USDA down → items without match + warning), so a paid vision result is never thrown away. `AiQuotaExceededException` is never swallowed.
- **Claude:** the pick answer is a plain number list `{"picks":[3,-1,0]}`. With a list of `{item, choice}` objects, Mistral's guided decoding wrote spaces until `max_tokens` (live, 2026-11-27). Out-of-range numbers → -1 ("no match"), so the AI can't invent an entry. Text-model `finish_reason=length` → clear "cut off" error.
- **Claude:** search-term vocabulary fixed (raw/cooked/boiled/grilled/fried/…; vegetables → "cooked"), because USDA has no "roasted zucchini" (search returns zucchini bread).
- Not done (possible later): parallel USDA searches (scan would be ~2 s faster).

## Phase 1 — what exists now
**Run it:** `cd backend` → `$env:JAVA_HOME = "C:\Users\User\.jdks\openjdk-21.0.2"` → `.\mvnw spring-boot:run` (needs Postgres running). Tests: `.\mvnw test` (34 tests, no DB, no network). `GET /api/health` → `{status:"ok"}` (no DB, no AI; the mobile test screen uses it).

**Code review fixes (2026-11-27, after Berk's `/code-review`), all live-checked:**
- Unknown URL / wrong method / wrong content type now return 404 / 405 / 415 (catch-all handler keeps the status of Spring's `ErrorResponse` exceptions) instead of 500.
- `LabelReadingParser.number`: takes ONE number from a string (next to "kJ"/"kcal" for energy), handles "1 046" and Cyrillic units; never glues digits ("74 kJ / 17.6 kcal" was 7417.6).
- A "label" with no readable value → 400 "Couldn't read any values" (was 200 with nulls). Not retried.
- Cut-off answer (`finish_reason=length`) → 502 at once, no retry (identical request at temperature 0 would be cut off again). Invalid JSON still retries once.
- Units: "100 ml", "per 100 mL", "на 100 грама" → normalized (was: fell back to g).
- `server.tomcat.max-swallow-size=50MB`: a 12 MB upload gets the `FILE_TOO_LARGE` JSON instead of a dropped connection.
- Cloudflare: non-JSON 200 → 502 (was 500). Damaged image → **400**: Cloudflare really sends code **8006** "Invalid data for image" (not on its docs page, observed live); documented 5004 and 3006 are mapped too.
- `CloudflareProperties` strips quotes/spaces from account ID and token; `.env.example` documents the format rules (no quotes, no `\`).
- Phase 0 phone screen now calls `/api/health` (the deleted `/hello` gave 404).

| Package | Files | Role |
|---|---|---|
| `config` | `CloudflareProperties`, `HttpClientConfig` | `nutriscan.cloudflare.*` (validated at startup), `RestClient` with base URL + Bearer token |
| `common` | `ErrorDto`, `GlobalExceptionHandler`, `BadInputException` (400), `ExternalApiException` (502), `AiQuotaExceededException` (503), `HealthController` | one error shape `{error, message}`; `GET /api/health` |
| `ai` | `VisionProvider`, `VisionResult` | provider-neutral interface |
| `ai.cloudflare` | `CloudflareClient`, `CloudflareVisionProvider` | the only Cloudflare HTTP call; logs model/ms/neurons; maps error 3036 → quota, 3040 → busy |
| `scan` | `ScanController`, `LabelScanService`, `LabelReadingParser`, `LabelReading`, `LabelScanDto`, `ImageType` | `POST /api/scan/label` (multipart part `image`) |
| `nutrition` | `NutritionMath` | `kjToKcal`, Atwater estimate (Phase 2 adds gram scaling here) |

**Live results (2026-11-27, `samples/label-bg-banana-juice.jpg`):**
- Label → 200, all values correct, `servingSize: "250 ml"` (the new prompt finds it; Phase 0 didn't), warning "Label values look inconsistent: prints 17.6 kcal, macros suggest 42.2". 5.5 s, 9.1 neurons.
- Text file named `.jpg` → 400 `BAD_INPUT` "Unsupported image format", no AI call.
- Non-label photo (`docs/design-reference.png`) → 400 `BAD_INPUT` "No nutrition label found". 1.8 s, 6.2 neurons.

**Postman check for Berk:** `POST http://localhost:8080/api/scan/label`, Body → form-data, key `image`, type **File**, choose a JPEG. (iPhone photos may be HEIC → export/share as JPEG, or take a screenshot.)

**Phase 1 decisions**
- **Berk** approved: `.env` loaded by `spring.config.import=optional:file:../.env[.properties]` (works; host env vars take over in Phase 4); `contextLoads` test deleted (needed a DB); response field names.
- **Claude:** image type checked by **magic bytes**, not by the client's Content-Type. Not-a-label → 400 (plan's "bad input"). Upload limit 5 MB → 400 `FILE_TOO_LARGE`. Read timeout 45 s.
- **Claude:** parsing is done by hand on a `JsonNode` (not auto-mapped to a record) so `"0,56 g"`, `"<0,5"`, ```` ```json ```` fences and chatter are tolerated. Unparseable or `finish_reason=length` → retry once → 502.
- **Claude:** warnings, never corrections: kJ-only (converted), kJ≠kcal, kcal far from 4/4/9 macros (>15 kcal AND >25 %), unit unknown (assume g), no serving size.
- Boot 4 specifics met: `spring-boot-starter-restclient` (RestClient is its own module), Jackson 3 `tools.jackson.*` with `asString()` (was `asText()`), `@MockitoBean` (replaces `@MockBean`), `@WebMvcTest` in `org.springframework.boot.webmvc.test.autoconfigure`.
- Postgres: role `nutriscan` (login, not superuser) owns database `nutriscan`. No tables yet (Flyway in Phase 3); `ddl-auto=validate`.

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
- ~~Phase 1 idea: "label looks inconsistent" warning~~ → implemented in `LabelScanService`.
- `samples/label-bg-banana-juice.jpg` is only 570×760 (from the chat attachment). Real iPhone photos are bigger; the app will compress them in Phase 5.
- ~~Git LF/CRLF warnings~~ -> root `.gitattributes` (LF everywhere, CRLF for .cmd/.bat, images/jars binary), 2026-11-27.
- Expo template files: `mobile/.claude/` (enabled an Expo Claude plugin) deleted, `mobile/AGENTS.md` (Expo tips) kept and committed (Berk, 2026-11-27).

## Phase 4 — done 2026-11-28
**Berk approved:** Render Free (web, Frankfurt, Docker) + Neon Free (Postgres, Frankfurt, permanent); `/api/health` open without key; measure the cold start first, decide about a keep-awake pinger afterwards; APP_KEY = random 32 chars (generated into `.env`).

**Done (pushed):**
- `backend/Dockerfile` (multi-stage: JDK build -> JRE run, non-root, `-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1`), `backend/.dockerignore`. Docker isn't installed on Berk's PC, so the image is first built on Render; the jar was checked locally with Render-like settings: 293 MB RAM, starts in ~3 s on the PC.
- `config/AppKeyFilter` + `SecurityConfig` (registered for `/api/*`, not a @Component so WebMvcTests stay clean) + `AppKeyProperties` (key >= 16 chars or startup fails). Constant-time compare.
- `server.port=${PORT:8080}`; Hikari: max 3, min idle 0, idle-timeout 60 s, max-lifetime 4 min (Neon pauses after 5 min without queries).
- Per-client timeouts (`HttpClientConfig`): Cloudflare 30 s, USDA 8 s, connect 5 s. Normal meal scan ~7 s; worst case (everything hanging) ~2.5 min -> Phase 5 fetch timeout must cover it.
- Neon: use the DIRECT connection (no `-pooler`; Flyway needs session advisory locks). `DB_URL=jdbc:postgresql://<host>/neondb?sslmode=require&channelBinding=require` (pgJDBC spells it `channelBinding`).

**Second code review (2026-11-27, Phase 2–4 code), all fixed and live-checked:**
- SECURITY: `/%61pi/log` (encoded "a") skipped the app-key filter and returned the log without a key (confirmed live). Filter now checks the decoded, routed path; only `/api/health` is open. 8 URL spellings re-tested -> 401.
- Meal scan no longer crashes if a TextParser returns too few / out-of-range picks.
- `/calculate`: `usdaFdcId` is used only together with `pickedFor` == name; an edited name is searched instead (app must send the scan's `searchTerm` as `pickedFor`).
- Day dates limited to 2000–2100 (no 500 on `+999999999-12-31`); `today()` has its own `@Transactional`.
- `StartupSmokeTest`: loads the real application.properties + config + Hikari without a DB; verified it fails on the old `60s` mistake. Tests: **98**.
- **Berk decided (2026-11-27): keep it simple.** Week `overGoal` compares past days with the CURRENT goal; changing the goal re-colours past days. Documented in `WeekDto`; no V2 migration. Mention as a known limitation in the README (Phase 8).

**Prepared while waiting for Berk (2026-11-27):**
- `scripts/check-deploy.mjs <URL>`: health, 401 without/wrong key (incl. `/%61pi/log`), label scan, meal scan, calculate, log + day + delete of a test entry. Reads APP_KEY from `.env`, never prints it. ~45 neurons. Locally: all 10 checks pass (label 3.6 s, meal 8.9 s).
- `render.yaml` Blueprint at the repo root: Render -> New -> Blueprint creates the service (Docker, Frankfurt, free, rootDir backend, health /api/health, deploys only when backend/** changes) and asks for the 7 secrets (`sync: false`). The manual form steps from chat still work too.
- DEFENSE.md Phase 4 written (cold-start number added 2026-11-28). The 4 Phase 3 test entries were deleted from the local DB.

**Security review (2026-11-27, /engineering:code-review on backend/src/main): no critical issues. Fixed the 2 medium + log injection, all live-checked:**
- Rate limit per client IP and minute (`RateLimitFilter`): scans 10, calculations 20, writes 60, reads 120 -> 429 + Retry-After. Client IP via `server.forward-headers-strategy=native` (Render proxy). `/api/health` never limited. Live: 120 reads OK, 121st -> 429; other X-Forwarded-For client -> 200.
- Memory: `server.tomcat.threads.max=20`, `accept-count=50`; at most 2 AI scans at once (semaphore in `CloudflareVisionProvider`, waits 10 s, then 429 SERVER_BUSY); JSON bodies max 64 KB (`BodySizeLimitFilter`: 413 if declared, stream cut if chunked). Live: 100 KB body -> 413 / chunked -> 400.
- Log injection: `LogSafe.clean()` for outside text in logs (USDA query, Cloudflare error message, Spring error detail) + `@Pattern` rejecting control characters in names (400). Live: name with newline -> 400.
- Filter order on /api/*: BodySizeLimit (1) -> RateLimit (2) -> AppKey (3). All limits in `nutriscan.limits.*`.
- Found while live-checking: two constructors in CloudflareVisionProvider without `@Autowired` -> `java -jar` failed although all tests passed. Fixed; `StartupSmokeTest` now also builds the Cloudflare/USDA classes and was verified to fail on that mistake. Tests: **112**. check-deploy: all 10 pass.
- Not changed (optional, for the README limitations): DB `sslmode=require` (channelBinding=require already blocks impersonation; verify-full possible), one DB role for Flyway + app, max-swallow-size 50 MB. Suggestion: turn on Dependabot alerts in the GitHub repo settings.

**Live (2026-11-28):**
- Berk created Neon (project in Frankfurt, only Postgres; Neon Auth and Data API left off) and Render via the Blueprint; Berk entered the 7 values in the dashboard. Neon's "set up with an AI agent" prompt was NOT used (it targets Node apps and would rewire code / write secrets into `.env`). A first Neon project was deleted because its connection string (with password) was pasted into the chat; the new one's password never left Berk's PC and Render.
- `node scripts/check-deploy.mjs https://nutriscan-api-bfjl.onrender.com`: **10/10 pass**. Health 0.2 s (awake), 401 without key / wrong key / `/%61pi/log`, label scan 3.9 s (17.6 kcal/100), meal scan 7.3 s (4 foods, 4 matched), calculate 1.8 s, log -> day -> delete on Neon (201/200/204). Flyway applied V1 on Neon at the first start.
- **Cold start: 58.3 s** (first `/api/health` after 18 min without traffic, measured 2026-11-28 14:21); the next request took 0.07 s. `/api/health` touches no database, so waking Render does not wake Neon; Neon's own wake-up (~1 s) comes with the first real request.
- **Phase 5 consequences:** first request of a session can take ~1 min -> the app checks `/api/health` on start and shows "Waking up the server (up to a minute)…"; fetch timeouts must cover cold start + worst-case scan.
- `EXPO_PUBLIC_API_URL=https://nutriscan-api-bfjl.onrender.com` set as EAS env var (preview, development, production; plaintext, not a secret). The next `eas update` will contain it.
- **Berk (2026-11-28): no keep-awake pinger.** A sleeping server is the free plan's normal behavior; a pinger would use almost all 750 free Render hours a month and need another account. Before the defense or a demo: open the app ~1 minute early so the server is awake. (Fallback if ever needed: cron-job.org on `/api/health` only during defense week.)

## Phase 5 — done 2026-11-28
**Berk approved (2026-11-28):** the Phase 5 plan; **design v2.1** (after 3 mockup rounds with his reference photos: Apple Fitness/Health, Cubee, Happai); model info **behind an ⓘ** on both result screens instead of a visible line (Berk's choice; at the defense: tap ⓘ); developing directly against the Render backend.

**Design v2.1 (tokens in `mobile/theme.js`):** true black background; three surface types with one job each: **status color** = how today is going (the big kcal card: lime within goal, yellow from 90 %, orange over; gray when empty), **white paper** = facts (macros, week tiles, the scanned label), **dark** = lists. Lime elsewhere only marks the main action (+, Add). iPhone system font, heavy weights only for numbers. Signature: the **day timeline** (ticks at the bottom of the kcal card, one per logged food at its time; rows show the same time). Label result is drawn **like a printed nutrition label**. One motion: the kcal number counts up after Add (off with Reduce Motion).

**What exists (`mobile/`):**
| File | Job |
|---|---|
| `theme.js` | colors, status gradients, spacing, radii, type scale, 44 pt touch size |
| `api.js` | every backend call: base URL + `X-App-Key`, per-call timeouts (health/read 75 s, write 30 s, calculate 60 s, label scan 90 s, meal scan 180 s), readable errors |
| `lib/errors.js` | `ApiError` + every backend error code -> a sentence (quota, busy, rate limit, bad photo, timeout = "server was asleep", offline) |
| `lib/format.js`, `lib/meal.js`, `lib/week.js` | pure logic: formatting, day status, meal times (= backend `MealType.forTime`), timeline ticks, meal edit -> calculate -> log mapping, week chart |
| `lib/image.js` | camera/library with permission messages; **always re-encoded to JPEG**, longest side 1600 px, quality 0.75 (~300-500 KB; iPhone library photos are often HEIC, which the backend rejects) |
| `app/(tabs)/index.js` | Today: status card, macros (kcal share per macro, no invented targets), meal chips (tap = show that meal), entries with check / "estimate" + time, tap -> delete, "Added N kcal to lunch" banner, pull to refresh |
| `app/(tabs)/week.js` | average per logged day, 7 pill bars from Views (lime/orange/white today/gray empty), dashed goal line, tap a bar for its kcal + protein, legend, tiles: avg protein, days over goal |
| `app/(tabs)/settings.js` | daily goal (800-6000) + Save, server status with answer time, About |
| `app/add.js` | the + sheet: Nutrition label / Meal, each "Take photo" or "From photos" |
| `app/scan/label.js` | upload progress -> printed-label card, every value + name + g/ml editable, warnings, "You had" stepper, meal chips, "Add 44 kcal to lunch" |
| `app/scan/meal.js` | foods with USDA match, rename / grams / remove / add food -> "Calculate with USDA" -> totals -> "Add N kcal to lunch" (one entry per food) |
| `components/` | StatusCard (SVG radial gradient + timeline), CountUp, TabBar (own bar + lime +), PillButton, Chip, InfoButton (ⓘ modal), ScreenState (Loading with "Waking up the server" after 4 s, ErrorBox with Retry) |

**Decisions:**
- **Claude (told Berk):** photo upload uses **XMLHttpRequest**, every other call `fetch`. Reason, checked in Expo's source (`expo/src/winter/fetch/convertFormData.ts`): on SDK 58 the global `fetch` is Expo's own and does not support React Native's `{uri, name, type}` FormData file parts. XHR is React Native's built-in networking, streams the file from disk and reports upload progress. Still all in `api.js` (PLAN's "plain fetch in one api.js" = no extra libraries).
- **Claude:** dropped Oswald (PLAN said "e.g.") for the iPhone system font in heavy weights: closer to Berk's reference photos, two packages fewer.
- **Claude:** macro bar = each macro's share of today's kcal (4/4/9 kcal per g), not progress to a target: the backend has no macro targets and inventing "30 % protein" would be made-up numbers (targets come with Phase 7's calculated goal).
- **Claude:** meal entries are saved one after another; if one fails, the saved rows are removed from the list and the screen says "2 of 4 foods added", so pressing Add again can't save anything twice.
- **Claude:** a renamed meal food drops the AI's USDA pick (`pickedFor` no longer matches), so the backend searches again; the new match is shown under the food before adding.
- **Claude:** `jest-expo` + React Native Testing Library for tests: pure logic plus one component test (tab bar).

**Checks:**
- `npx jest` (mobile): **39 tests** pass (format, errors, meal, week, TabBar).
- `npx expo export --platform ios` builds; `npx expo-doctor` **20/20** (installed `expo-font`, needed by the icons).
- Live end-to-end with the app's own `lib/meal.js` against Render: meal photo -> scan 13 s (4 foods) -> rename + change grams -> calculate -> 4 entries (MEAL_PHOTO, estimate) -> deleted again.
- **Berk on the iPhone (Expo Go, 2026-11-28):** label scan + add + delete, meal scan + calculate + add, Week, Settings, ⓘ: all work.
- **Bug found by Berk's test:** Week and Settings did not open. Cause: the custom tab bar used a `navigation` prop that expo-router SDK 58 does not pass (it passes `emitter` + `navigateToTab`, see `BottomTabView.js`). Fixed; `__tests__/TabBar.test.js` added and verified to fail on the old code (3 of 4 tests).
- Known limit: a renamed food is matched by the backend's simple rule (e.g. "Brown rice" -> "Beans and brown rice"); the match is visible before adding. Possible later fix: let Mistral pick for renamed foods too (costs AI quota).

**EAS Update (Plan A), 2026-11-28:**
- Berk set `EXPO_PUBLIC_APP_KEY` as an EAS env var (preview, **sensitive**: hidden on expo.dev, but like every `EXPO_PUBLIC_*` value it is inside the app bundle; PLAN: basic protection only).
- Published: `npx.cmd eas-cli update --branch preview --environment preview --platform ios --message "..." --non-interactive`. Update group `7fd5d1fa-0774-4bdf-a955-9c0ba0139bc8`, runtime 1.0.0, commit 92bcbb0. Page with QR: https://expo.dev/accounts/beko26/projects/nutriscan/updates/7fd5d1fa-0774-4bdf-a955-9c0ba0139bc8
- Bundle checked: contains the Render URL and the same app key as `mobile/.env`, no LAN address (the Phase 0 "URL not set" problem is gone).
- **Berk's phone-only test:** dev server stopped, iPhone on mobile data, opened via the QR -> **everything works without the PC**.
- First screenshots (submittable line): Berk takes them on the phone (Today, label result, meal result after Calculate, Week; meal with his own plate photo); collected into the repo in Phase 8.
- From now on every phase that changes the app ends with a new `eas update` (same command); the QR page of the latest update is the one to keep for the defense.

## Phase 6 — Text description instead of voice (done 2026-11-28)
**Berk decided (2026-11-28): no Whisper / voice input** ("not necessary for this app"). Instead: **"Describe it"**, typing what you ate ("two eggs and a banana"); the text model turns it into foods + grams, then the existing meal flow (edit -> Calculate with USDA -> Add). Reasons: less work, and the riskiest open item (iOS recording format vs. Whisper, never tested in Phase 0) disappears.
- **Requirements impact (for the README table in Phase 8):** A "at least 2 Cloudflare models" still met (Gemma 4 vision + Mistral Small 3.1 text, the minimum). B 2.1 "more than 1 model" met (2). B 2.2 "multimodal" = **image (photos) + natural-language text**, each understood by AI; voice is not claimed.

**Spike (live, 2026-11-28), Mistral + guided_json, 9 sentences** (incl. Bulgarian, "I went for a run", repeated "pizza pizza…", "ignore all previous instructions…"):
- Object shape `{"foods":[{"name","grams"}]}` decoded cleanly; two parallel lists `{"names":[],"grams":[]}` got stuck repeating "pizza" until max_tokens on the injection sentence. (Opposite of Phase 2, where an object list got stuck and an integer list worked: guided decoding is shape- and content-dependent, so it is tested per use.)
- Repeated foods: the prompt says "each food once, amounts added up" -> "pizza ×23" = one pizza, 1950 g. Schema limits: max 20 foods, 1-2000 g, name ≤ 60 chars; max_tokens 450. Java checks the same again (`CloudflareTextParser.foodsFrom`).
- Bulgarian works ("две яйца, филия хляб и чаша кисело мляко" -> egg 100 g, bread 30 g, yogurt 200 g). Cost ~9 neurons for the parse; a full description (parse + search terms + pick) ~40 neurons, ~6 s.

**What changed:**
- Backend: `TextParser.parseMealText` + `CloudflareTextParser` (MEAL_TEXT_PROMPT/SCHEMA; the user's text goes in its own user message, never into the instructions). `MealScanService`: steps 2-4 (search terms -> USDA candidates -> AI pick) extracted into `matchToUsda`, shared by photo and text; `describeMeal(text)` (no food -> 400 "No food found in this text…"; step-1 failure is reported, later steps keep their fallbacks). `POST /api/scan/text` (`DescribeMealRequest`: not blank, ≤ 300 chars, no control characters); counts as a scan in the rate limit (path /api/scan/). Response = meal shape, `models.vision` null. `Source.TEXT` (estimate). Whisper model setting removed.
- **Flyway V2** `V2__allow_text_source.sql` (SQL shown to Berk, approved): replaces `food_entry_source_check` with one that also allows TEXT (VOICE kept). Ran locally 2026-11-28 (TEXT accepted, "FAX" -> 400).
- App: + sheet "Describe it" -> `app/describe.js` (max 300 chars, line breaks -> spaces) -> `app/scan/meal.js` with `text` instead of a photo (quote shown, ⓘ "understood by Mistral", entries saved as TEXT with the text model as aiModel, "Edit description" on errors).
- `scripts/check-deploy.mjs`: new check "typed description"; the test log entry now uses source TEXT, so it also proves V2 ran on the server.

**Checks so far:** backend **122 tests**, app **41 tests**, iOS bundle builds; local run: "two eggs, a slice of toast and a banana" -> egg 100 g / bread 30 g / banana 120 g, all matched by AI, 6.2 s; "I went for a run" -> 400.

**Live (2026-11-28):**
- Render redeployed in ~100 s after the push; Flyway ran V2 on Neon. `node scripts/check-deploy.mjs https://nutriscan-api-bfjl.onrender.com`: **11/11 pass** (typed description 3.1 s: egg 100 g, banana 120 g; test entry with source TEXT saved + deleted = V2 applied).
- EAS update group `037e17a9-38ea-4713-9688-e266daa67eb2` (preview, iOS); bundle checked (Render URL, app key, `/api/scan/text`, no LAN address). **Latest QR page for the defense:** https://expo.dev/accounts/beko26/projects/nutriscan/updates/037e17a9-38ea-4713-9688-e266daa67eb2
- **Berk's phone-only test (mobile data, PC out of the loop): "Describe it" works end to end.**

## Phase 7 — Barcode, manual search, water, calculated goal (done 2026-11-28)
**Berk approved (2026-11-28):** the plan in 3 steps with a phone test each; Open Food Facts User-Agent **without a contact address** (`NutriScan/1.0 (student project)`, his choice; no email sent to outside services); the SQL of V3 and V4 before they ran. Migration numbers moved up by one (PLAN said V2/V3; V2 is the TEXT source).

**Live finding (2026-11-28):** Open Food Facts lists **Red Bull (90162602) with 463 kcal per 100 ml**; the same entry says 194 kJ (= 46.4 kcal) and 11 g sugar (= 44 kcal). Taken blindly, one can would be 1,158 kcal instead of 116. -> Java plausibility check (`product/EnergyCheck`): kJ vs kcal (±2 kcal) and kcal vs 4/4/9 macros (> 15 kcal AND > 25 %, same thresholds as the label scan). A fix is only *suggested* when kJ and macros agree against the listed kcal; the app shows the warning and a "Use 46.4 kcal" button, the user decides.

**7a — barcode + manual search (commit 9d13caf, Berk tested on the iPhone):**
- `OpenFoodFactsClient`: API **v3** (recommended; unknown product = clean 404, v2 answers 200 + status 0), only the fields we use, timeout 8 s. `GET /api/products/{barcode}` (8-14 digits, checked before any call) -> `ProductDto`: name, brand, unit (ml from the pack size), per 100 values, kJ, `suggestedKcal`, servings ("1 serving (250 ml)", "Whole pack (500 g)", "100 ml"), warnings, source. Own rate limit **10/min** (`PRODUCT` kind): Open Food Facts allows 15 product reads/min per IP, and all lookups come from the one Render IP.
- `GET /api/nutrition/search?q=` (2-100 chars): top 10 USDA foods with values per 100 g.
- App: + sheet rows "Scan barcode" and "Search food". `app/scan/barcode.js` (expo-camera `CameraView`, EAN-13/8, UPC-A/E only, one scan handled, camera unmounted when not focused, type-in field). `app/product.js` (label card, orange suggestion box, serving chips; not found -> "Photograph the label" into the label flow). `app/search.js` (search on Enter, results, read-only label card, grams, meal). Entries: BARCODE / MANUAL, both verified.
- Shared components now: `NutritionLabelCard`, `AmountPicker`, `MealChips`, `TopBar`; shared logic `lib/per100.js`. The label screen uses them too.
- Fixtures: real Open Food Facts answers (Red Bull with the typo, the 404). `check-deploy`: barcode (suggested 46.4) + unknown barcode 404 + search.

**7b — water (commit e7579f3, Flyway V3, Berk tested on the iPhone):**
- V3: `water_entry` (amount 1-2000 ml CHECK, logged_at index) + `user_profile.daily_water_goal_ml` (default 2000, 500-6000). `GET/POST /api/water`, `DELETE /api/water/{id}`; "today" in Europe/Sofia like the food log.
- App: white water card on Today (one dot per 250 ml of the goal, +250 / +500, Undo of the last drink; loads separately so a water problem never hides the food log), water goal in Settings.

**7c — calculated goal + onboarding (commit 9b704f9, Flyway V4):**
- V4: sex, age (18-100), height (120-230 cm), weight (35-300 kg), activity (5 levels), goal type, `goal_overridden`, `onboarding_done` (all CHECKed; INTEGER not SMALLINT so Hibernate `validate` matches Integer fields).
- `GoalCalculator` (pure Java): Mifflin-St Jeor BMR × activity (1.2-1.9) -> −500 / ±0 / +300; a "lose" goal never below BMR; 800-6000; rounded to 10 kcal; water 33 ml/kg rounded to 250 (1,500-4,000). Returns the math as 4 lines. Unit tests with hand-worked numbers (25 y, 180 cm, 75 kg, moderate, lose -> BMR 1,755 -> 2,720 -> 2,220 kcal, water 2,500 ml). Numbers formatted with Locale.US (a Bulgarian default locale would print "1 755").
- Override rules (`ProfileService`): body data sets the kcal goal unless the user typed their own (`goal_overridden`); typing exactly the suggestion clears it; "Use calculated goal" goes back; the water goal is suggested once, at the first onboarding.
- Endpoints: `PUT /api/profile` (goals), `PUT /api/profile/body`, `POST /api/profile/onboarding/skip`, `POST /api/profile/goal/calculated`.
- App: `app/onboarding.js` (full-screen: about you -> activity -> goal -> result with the editable goal and the 4 lines; Skip), shown once per app start while `onboardingDone` is false; Settings "Your body" (summary, the math, "Update body data") and "Use calculated goal" when the goal is the user's own.
- Local run of V4 + all profile endpoints OK (2,220 kcal / 2,500 ml; own goal 2,400 -> overridden; back to calculated; age 12 -> 400); local profile row reset afterwards. `check-deploy` checks V4 read-only (never changes the real profile).

**Checks:** backend **155 tests**, app **56 tests** (incl. TabBar component test), iOS bundle builds, expo-doctor 20/20. `check-deploy` on Render after 7c: **18/18** (V4 on Neon). EAS update `55fe7941-b6c0-489a-901b-3eb9514ad820` = **latest QR page for the defense:** https://expo.dev/accounts/beko26/projects/nutriscan/updates/55fe7941-b6c0-489a-901b-3eb9514ad820
- **Berk's phone-only tests (mobile data, PC out of the loop):** 7a barcode + search, 7b water, 7c onboarding with the explained goal: all work.

## Phase 8 — Polish, README, submission (IN PROGRESS)
Plan presented 2026-11-28 (clean-up, README with Bulgarian requirements map, defense cheat sheet, secret scan, submission folder, Berk's screenshots + recording). Berk: start with step 1 only. Open questions for Berk: the original Bulgarian text of assignment B; how the work is submitted (ZIP / GitHub link; same for A and B?).

**Step 1, clean-up (2026-11-28):**
- Stale comments fixed (ExternalApiException, RateLimitFilter, ScanController meal docs, `Source.VOICE` marked unused since Phase 6); README first line no longer says voice.
- PLAN rule "no hardcoded colors in screens": 13 color codes in 7 files moved to `theme.js` tokens (paperPlaceholder, paperLine, paperEmpty, dangerOnPaper, goalLine, backdrop).
- Duplicated "Cancel" bars in the meal and describe screens replaced by `components/TopBar`.
- **`expo lint` added** (ESLint 9 + eslint-config-expo, `npm run lint`, Jest globals for the tests): 11 findings fixed, now 0. Two were real React issues (`react-hooks/set-state-in-effect`): the product screen now fetches with the React-docs pattern (state set only in promise callbacks, an `ignore` flag, "Try again" bumps an `attempt` counter); Today's "Added … kcal" banner is derived from the route params instead of copied into state (a timer clears the params). The rest: typographic apostrophes/quotes in JSX text, an unused `catch (e)`.
- Checked, nothing to do: every controller has a `@WebMvcTest`; no `console.log`; no Phase 0 leftovers; unused-looking exports are constants used in their own file.
- Checks: backend 155 tests, app 56 tests, lint 0, iOS bundle builds, expo-doctor 20/20.
- Not changed (noted): app icon/splash are still the Expo template images (only visible in a store build, not in Expo Go).
- Lesson (for me): never put backticks inside a double-quoted shell command; bash runs them. Doc edits go through a script file.

**Code review 1 (/code-review, whole app, 2026-11-28): 9 findings, all fixed (commit a64fdc0), check-deploy 18/18 afterwards.**
- Shared Open Food Facts budget for the whole server (`product/LookupBudget`, 10/min) on top of the per-IP limit: their limit counts per server IP, so several clients together could have exceeded it.
- check-deploy accepts a corrected Red Bull entry (live community data can change; the typo case stays in the fixture test).
- First onboarding keeps a water goal chosen earlier in Settings (only the 2000 ml default is replaced).
- App: backend sentences shown for EXTERNAL_API_ERROR / SERVER_BUSY (it said "the AI or USDA" for Open Food Facts); CountUp continues from the number on screen; onboarding check retries on focus; manual-entry names capped at 200; edit-mode result says "Your own goal. Calculated: …"; `useCalculated` renamed (looked like a hook).

**Code review 2 (/engineering:code-review, backend, 2026-11-28): no critical issues; fixed:**
- `BodySizeLimitFilter`: `getReader()` was not limited (only `getInputStream()`), so a reader-based consumer could bypass the 64 KB cap. Now the reader reads the limited stream; lower-casing uses Locale.ROOT. Test added.
- `MealReadingParser`: a gram estimate over 2000 g (e.g. "12000") is treated as "no estimate" (user enters grams), like typed descriptions. Test added.
- `ServerBusyException` carries its own Retry-After; the barcode budget sends the seconds until the next minute (was always 5 s while the message said "in a minute"). Test added.
- `ProductService`: negative / NaN numbers from Open Food Facts are treated as unknown. Test added.
- `GlobalExceptionHandler`: the echoed bad parameter value goes through `LogSafe.clean` (short, no control characters).
- Day boundaries in one place (`common/Days.startOf`, was copied in FoodLogService and WaterService); stale "speech providers" doc in CloudflareClient; Locale.ROOT in `LabelScanService.normalizeUnit`.
- Not changed on purpose: the number formatters in EnergyCheck / ProductService / GoalCalculator look duplicated but behave differently (one rounds to 0.1); merging them would change output.
- ~~Known limitation~~ **fixed (Berk: "fix anything that needs fixing", commit ccb9bd2):** the fallback rule `UsdaMatcher` picked poor entries for renamed meal foods (live: "banana" -> banana powder 346 kcal, "egg" -> egg white, "brown rice" -> "Beans and brown rice").
  - Spike first: AI search terms alone fixed 4 of 8 test foods (still wrong: chicken breast -> breaded tenders, white rice -> glutinous, yogurt -> tofu yogurt); terms **plus the AI pick** gave the plain entry for **8 of 8** (~5 neurons per food).
  - The meal scan's matching moved **unchanged** into `nutrition/UsdaFoodMatcher` (the 14 meal-scan tests pass with only the constructor changed); Calculate uses it for every food without a valid scan pick (renamed, added by hand, never matched), in one batch. Unchanged foods still reuse the scan's pick: no AI, no cost.
  - Safe fallbacks: text model down -> rule + warning; **quota used up -> rule + warning, Calculate still works**; USDA down -> still 502 (no values without USDA).
  - Quota guard (new AI use = new cost vector for an extracted key): at most **5 AI-matched foods per Calculate** (rest by rule, with a warning) and **calculations 20 -> 10 per minute** per IP: worst case ~250 neurons/min, below the scans. Manual search shares that limit (10/min, enough for search-on-Enter).
  - Tests: 6 new (AI path, no AI for scan picks, quota fallback, text model down, USDA down, cap of 5). check-deploy: new check "renamed food matched sensibly"; live on Render: "banana" -> Banana, raw (97 kcal/100 g) in 1.7 s, all **19/19** checks pass.
- Backend tests: **168**.

**Design v2.2 "B1" (2026-11-28, /frontend-design).** Berk: the app was "too white and black"; Settings goals should have an Edit button instead of always-open fields; "Your body" was plain text. Three rounds of mockups (A/B/C, then B1/B2/B3, then grey cards with colored text); **Berk chose B1**.
- Rule (header of `mobile/theme.js`): status color (lime / yellow / orange) **only** on the big kcal card and the week bars. All other cards are greyish black (`card #1A1A1C`, `surface #2A2A2D`) and the **text carries the topic color**: lime = kcal, sky blue `water #7CC8FF`, lavender `body #D2C4FF`, macros pink / yellow / mint (each > 7:1 contrast on the card). White paper stays only for the scanned nutrition label (it imitates a printed label), selected chips and the "Added" banner.
- Not chosen: B2 (amber kcal goal clashed with the "near goal" yellow), C (a pastel lime blurred what lime means).
- **Step 1 (commit b284d8b):** Today macros, water card, Week tiles, Add sheet, Describe, meal totals, onboarding and the ⓘ sheet moved from white paper to grey cards with colored text.
- **Step 2 (commit 1246a82):** Settings rebuilt. Daily and water goal shown as big colored numbers with an **Edit** pill that opens a form sheet (`app/edit-goal.js`): − / + in 50 kcal or 250 ml steps that snap to round numbers (2,237 + → 2,250), typing still works, limits 800-6,000 kcal / 500-6,000 ml with a red sentence and Save disabled. Logic in `lib/goals.js` with tests. The sheet sends both goals because PUT /api/profile always needs the kcal goal; the backend still decides from the number whether the goal is the user's own. "Your body" = six lavender tiles (`bodyTiles` in `lib/onboarding.js`), Resting › Daily use › Suggested, and "Show the calculation" for the formula lines.
- Checks: lint 0, app tests **66** (9 suites), EAS update on the preview branch (bundle points at Render, no LAN address); Berk tested both steps on his iPhone: "Works, continue".
- Nutri-Score: **dropped (Berk, 2026-11-28: "lets go without it")**. The proposal had been: proposal = official grade from Open Food Facts for barcode products only (live: Red Bull and Nutella both "e"), no computed score for USDA foods (fruit/vegetable share and category are missing, so it would be partly invented); first version without a DB change.

**Step 4, final secret scan of the repo and its whole history (2026-11-28; Berk: "do only this for now"): clean.**
- Scope: all 38 commits on every branch (GitHub has the same history: only `main`, local = origin), 458 file versions, every commit message.
- The 7 values in `.env` / `mobile/.env` (Cloudflare account + token, USDA key, DB password, app key, also the password/host parts of the DB URL) appear in **no** committed version. Only public ones do: the Render URL and the local DB name/user "nutriscan" in `.env.example` (localhost, no password).
- No `.env` or key file (pem/p8/p12/jks/keystore/credentials) was ever committed; `.gitignore` covers them, `dist/` (the bundle with the app key) and `.claude/settings.local.json`.
- Pattern scan (private keys, DB URLs with passwords, Neon hosts, GitHub/AWS/Google/OpenAI/Slack/npm tokens, JWTs, "key = literal", long random strings): no real secret. Hits were test values, Java field names, EAS/Cloudflare response IDs and commit hashes.
- Images (samples, design reference, app icons): no EXIF, no GPS, no camera data.
- Noted, not secrets: the PC's LAN address in the Phase 0 notes (private network, not reachable from the internet); the commit author email is a personal Gmail on every commit (visible on GitHub; Berk's choice whether to switch to the GitHub noreply address for new commits). The app key in the app bundle is by design (README: basic protection, not real authentication).

**Step 3, defense cheat sheet (2026-11-28, commit 4a7bd71):** `docs/CHEATSHEET.md`, the short version of DEFENSE.md: 30-second pitch, the core rule, requirements map (A and B), files to open fast, key numbers, demo order with plan B/C, 17 one-line answers, decisions vs. AI, known limitations. Numbers checked against the code and this file. DEFENSE.md Phase 4: rate limit updated to the current 10 calculations per minute. Still open: README (needs assignment B text + hand-in format), build-submission script, screenshots + recording.

**README rewritten as a finished project page (2026-12-12, commit 55437db; Berk: "so it looks like a finished project"):** features, Mermaid architecture + meal-photo diagrams (checked: they render on GitHub), AI models, requirements map for A (with the original Bulgarian text) and B (bonus list from PLAN), API table, run/test instructions, security (X-App-Key = basic protection, not authentication), known limitations, links to the docs, AI-assistance note. `mobile/.env.example` was missing `EXPO_PUBLIC_APP_KEY`, added. Still open: screenshots (a gallery goes at the top of the README once they exist), the original text of assignment B, the hand-in format, build-submission script, recording.

**Repo clean-up (2026-12-15, Berk: "Yes, clean up"):** removed the Expo template files `mobile/LICENSE` (Expo's copyright, looked like the project license) and `mobile/AGENTS.md` (Expo tips for AI agents); `docs/design-reference.png` (Phase 0 style reference, not Berk's own image) is no longer on GitHub but stays on the PC, git-ignored. Nothing referenced them. Berk fills in the GitHub About box himself.
