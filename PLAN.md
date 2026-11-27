# NutriScan — Build Plan (v2, after council review)

> Working name, rename freely. This file is the brief for Claude Code.
> Put it in the project root and start with: **"Read PLAN.md and start Phase 0."**

---

## 0. How to work with me (read first)

I'm Berk, a 3rd-year CS student. This is a university project I have to **defend in person**, so I must understand every line.

- **One phase at a time.** Finish the current phase, show me how to verify its "Done when" checks, then **stop and wait** for me to say "next phase". Never jump ahead.
- **Explain before you build.** At the start of each phase, give a short plan: which files, why, and any tradeoff in 2–3 lines. Let me confirm before you write code.
- **Clean, well-commented code.** Comments explain *why*, not just *what*. Prefer simple, readable code over clever code.
- **Teach, don't dump.** After each phase, give me a short summary of the key concepts used (e.g. "why a DTO here", "how multipart upload works") so I can explain them at the defense.
- **Stack is fixed:** Java 21 + **Spring Boot 4**, Maven, JPA, **PostgreSQL**, **Flyway**, and React Native with **Expo** in **JavaScript** (not TypeScript). Don't introduce other languages or frameworks without asking.
- **Secrets:** API keys come from **environment variables only**. Never hardcode them, never commit them. Check `.gitignore` before the first commit.
- **Verify external APIs.** Before writing a client for an external API (Open Food Facts, USDA, Cloudflare, Expo/EAS), check its current docs. Model IDs and endpoints change, so keep them in config, not in code.
- If something in this plan is wrong or there's a clearly better way, **say so and ask**. Don't silently deviate.

### Rules for every phase (no exceptions)
1. **Commit and push** to GitHub at the end of the phase, with a clear message. Small commits during the phase are welcome.
2. **Update `PROGRESS.md`**: what's done, what's next, decisions made and why, known problems. A new Claude Code session must be able to continue from this file alone. **Read it at the start of every session.**
3. **Add to `docs/DEFENSE.md`**: 3–5 likely examiner questions about this phase, with short answers in plain words. Include what *I* decided versus what the AI wrote.
4. **Target date:** each phase has a target date in `PROGRESS.md`, set in Phase 0 from my deadline. If a phase runs late, say so and suggest what to cut.

### Fixed decisions
- **This is a brand-new app built from scratch.** Nothing is copied from my older projects.
- **Cloud AI only (Cloudflare Workers AI).** No local model, so bonus 2.3 is skipped by choice. AI calls still go through interfaces (`VisionProvider`, `SpeechProvider`, `TextParser`), so a local implementation could be added later as one class.
- **No Meta Llama vision models.** I live in the EU (Bulgaria), and Meta's Llama 3.2/3.3/4 license doesn't grant EU-domiciled individuals rights to its **multimodal** models. Pick a **non-Meta vision model** from the current Cloudflare catalog and tell me which one and why. Text-only models are fine.
- **Free AI quota:** Workers AI gives **10,000 Neurons per day** for free (resets 00:00 UTC), and calls fail after that. So: compress images before upload, retry invalid JSON at most once, never loop on retries, and log which model was called. Show me where to watch usage in the Cloudflare dashboard.
- **UI language: English.** All screens, labels and AI prompts are in English. Food labels may be in **Bulgarian (Cyrillic)**, and the AI must handle them.
- **Test device: iPhone** with **Expo Go** from the App Store. Expo Go only supports the **latest Expo SDK**, so create the project with the current SDK and don't pin an older one. No Android work.
- **No laptop at the defense.** The backend is **deployed online** (Phase 4). The app should run from the phone alone if possible (see "Demo strategy", decided in Phase 0).
- **iOS permissions:** the camera, photo library and microphone each need a usage description in `app.json`, or iOS will block the feature. Add each one in the phase that first needs it.
- **Both assignments are for the same course**, so one app covers both. The README must state this clearly.
- **Database: PostgreSQL everywhere.** It's installed natively on my Windows PC (with pgAdmin) for development, and the host's managed Postgres is used when deployed. No H2 at all. Unit tests and `@WebMvcTest` tests don't need a database. If a repository test is really needed, use a separate `nutriscan_test` database.
- **Spring Boot 4** (current generation). It uses Jackson 3, so most imports are `tools.jackson...` instead of `com.fasterxml.jackson...`. When an example online is for Spring Boot 3.x, adapt it and point out the difference to me.
- **Schema via Flyway migrations** (`src/main/resources/db/migration/V1__...sql`). Hibernate runs with `ddl-auto=validate`: it only checks, never changes the schema.
- **Mobile data fetching: plain `fetch`** in one `api.js`. No React Query, Redux or other state libraries.
- **Design:** the dark dashboard style from `docs/design-reference.png` (see 3a).
- **Priority order:** graded AI features first. Everything that earns no points (barcode, water, calculated goal) comes **after the submittable line**.

---

## 1. What the app does

A **mobile app** that tracks calories and macros (protein, carbs, fat) from photos, voice and barcodes:

| Input | How it works | Source badge | Phase |
|---|---|---|---|
| **Nutrition label photo** | Photograph a label (also Bulgarian). A Cloudflare vision model **reads** the printed numbers. | 🏷️ Label | 1 |
| **Meal photo** | Photograph a plate. AI **recognizes the foods and estimates grams**. The **user confirms/edits grams**, then **USDA** calculates the nutrition. | 🤖 Estimate | 2 |
| **Voice** | Say "two eggs and a slice of toast". Whisper transcribes it, the LLM parses it into foods + grams, the user confirms, USDA calculates. | 🎤 Voice | 6 |
| **Barcode scan** | Scan a product. Look it up in Open Food Facts → exact label values. Not found → "photograph the label instead". | 📦 Barcode | 7 |
| **Manual** | Search USDA by name and enter grams. | ✍️ Manual | 7 |

**Core design rule (important for the defense):** the AI **never invents calorie numbers**. AI is used for *recognition* (what food, how much) and for *reading* printed labels. Calories always come from a *verified source* (the label itself, Open Food Facts or USDA). Unit conversions (e.g. a label that only shows **kJ** → kcal = kJ ÷ 4.184) are done **in Java code**, not by the AI.

**Make the AI visible:** every AI response DTO includes the **model ID** that produced it, and result screens show a small "Read by `@cf/...`" line. The Today screen shows **"X% of today's kcal from verified sources"** (label/barcode/USDA vs. AI-estimated grams).

**History:** every logged item is stored. Today (grouped by meal, total vs. daily goal) and Last 7 days (kcal per day + average protein).

---

## 2. University requirements this must satisfy

The README must map each requirement to where it's met (Phase 8).

**Assignment A — external API integration** (original: "Създайте софтуерно приложение, което да интегрира външни API услуги. По възможност, услугите да изискват API Key. Използвайте поне 2 модела от Cloudflare Workers API.")
- External APIs with a key → USDA FoodData Central (key) + Cloudflare Workers AI (token). Open Food Facts (keyless) is an extra.
- **At least 2 Cloudflare models** → **vision model** (Phase 1) + **text LLM** (Phase 2, **required**, not optional). Whisper (Phase 6) is the third.
- Submission = **view + controller code + screenshots**. Views = Expo screens, controllers = Spring `@RestController`s. Because services are hidden from the grader, controllers and their DTOs must make the AI visible (the `model` field, clear names like `ScanController.scanLabel`).

**Assignment B — AI-integrated app (bonuses)**
- 2.1 More than 1 model ✅ (vision + text LLM + Whisper)
- 2.2 Multimodal communication ✅ (images + voice + text)
- 2.3 Local model ❌ *(skipped by choice; optional extra)*
- 2.4 On GitHub with `README.md` ✅ (pushed every phase)
- 2.5 Mobile app ✅

---

## 3. Architecture

```
📱 Expo app (React Native, JS) on iPhone
        │  HTTPS/JSON + multipart uploads, X-App-Key header
        ▼
☕ Spring Boot 4 backend (Java 21), deployed online
   ├── Cloudflare Workers AI (vision, text LLM, whisper; account id + API token)
   ├── USDA FoodData Central (food name → nutrients per 100 g, API key)
   ├── Open Food Facts   (barcode → product, keyless)
   └── PostgreSQL via JPA + Flyway (local install for dev, managed Postgres in production)
```

Why a backend at all: API keys stay on the server. A key shipped inside the app can be extracted by anyone.

### Repository layout
```
nutriscan/
├── backend/                 Spring Boot (package: com.bekob.nutriscan)
│   └── src/main/java/com/bekob/nutriscan/
│       ├── config/          RestClient beans, properties classes, app-key filter
│       ├── common/          GlobalExceptionHandler, shared DTOs
│       ├── ai/              VisionProvider, SpeechProvider, TextParser interfaces
│       │   └── cloudflare/  CloudflareClient + Cloudflare implementations
│       ├── scan/            ScanController (label photo, meal photo, voice)
│       ├── nutrition/       USDA client, NutritionService, NutritionMath, NutritionController
│       ├── log/             FoodEntry, WaterEntry, repositories, service, controller
│       ├── profile/         UserProfile, GoalCalculator, ProfileController
│       └── product/         Open Food Facts client + ProductController (Phase 7)
├── mobile/                  Expo app (JavaScript, expo-router)
├── docs/                    design-reference.png, screenshots/, DEFENSE.md
├── PROGRESS.md
├── .gitignore
└── README.md
```

### Backend conventions
- DTOs are Java `record`s. Entities are never returned directly from controllers.
- Controllers stay readable for the grader: validate input → call a service → return a DTO that includes `model` for AI results. Name endpoints and methods so the AI integration is obvious.
- One `@RestControllerAdvice` maps errors to `{ "error": "...", "message": "..." }`. Not found → 404, bad input → 400, external API down → 502, AI quota exhausted → 503 with a clear message.
- External HTTP calls use Spring `RestClient` with sensible timeouts.
- **Flyway rules:** never edit a migration that has already run. Every schema change is a **new** numbered file. Show me the SQL before running it.
- Config via `@ConfigurationProperties` (`nutriscan.usda.api-key`, `nutriscan.cloudflare.account-id`, `nutriscan.cloudflare.api-token`, `nutriscan.cloudflare.models.vision`, `.text`, `.whisper`, `nutriscan.app-key`). Values come from env vars: `USDA_API_KEY`, `CF_ACCOUNT_ID`, `CF_API_TOKEN`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `APP_KEY`.
- Single-user app: no user accounts. All `/api/**` requests require the `X-App-Key` header (a filter returns 401 otherwise). The README explains that this is basic protection for a student project, not real authentication.

### Data model (starting point; adjust if needed and explain why)
**FoodEntry**: `id`, `name`, `brand` (nullable), `barcode` (nullable), `source` (enum: LABEL, MEAL_PHOTO, VOICE, BARCODE, MANUAL), `aiModel` (nullable, which model was involved), `mealType` (BREAKFAST, LUNCH, DINNER, SNACK; pre-selected from the time of day), `amount` + `unit` (g or ml), `kcal`, `proteinG`, `carbsG`, `fatG`, `sugarG` (nullable), `loggedAt`.
→ Store the **calculated values for the amount eaten**, so history never changes if the source data changes.

**WaterEntry** (Phase 7): `id`, `amountMl`, `loggedAt`.

**UserProfile** (single row): `dailyKcalGoal` (editable number from Phase 3). In Phase 7 it gets `sex`, `age`, `heightCm`, `weightKg`, `activityLevel`, `goalType`, `dailyWaterGoalMl`, a `goalOverridden` flag, and the calculated goal.

### 3a. Design
Reference image: `docs/design-reference.png`, a dark dashboard shot found online. Use it for **style only**: don't copy its logo, text or layout one-to-one. Adapt the look to a phone.

**Design tokens** (all in `mobile/theme.js`; no hardcoded colors in screens):

| Token | Value (approx.) | Use |
|---|---|---|
| `bg` | `#0B0B0B` | screen background |
| `card` | `#1C1C1C` | cards |
| `surface` | `#2A2A2A` | pill buttons, inputs, tab bar |
| `lime` | `#B8F15C` | primary accent, on-track, protein |
| `orange` | `#F7A23B` | secondary accent, carbs, over goal / warnings |
| `white` | `#FFFFFF` | main text, fat |
| `muted` | `#8C8C8C` | labels, secondary text |
| radius | cards `24`, pills `999` | |
| spacing | 8-pt scale (8, 16, 24, 32) | |

**Typography:** headings and big numbers in a condensed bold uppercase font (e.g. Oswald via `@expo-google-fonts/oswald`). Body text in a clean sans or the system font.

**Components:** dark rounded cards with an uppercase title and a big condensed number; pill buttons/chips; a Week chart of vertical rounded pill bars (lime = within goal, orange = over); macros as three small pill progress bars; a water dot grid (Phase 7, each dot = 250 ml); a bottom tab bar plus a floating round **+** button that opens Label photo / Meal photo / Voice / Barcode / Manual (only the inputs that exist so far).

### Mobile conventions
- Expo with **expo-router**, JavaScript, functional components + hooks.
- One `api.js` holds every backend call (plain `fetch`, the `X-App-Key` header, one error-reading helper). Screens never call `fetch` directly.
- Screens manage their own `loading` / `error` / `data` state. Today and Week reload with `useFocusEffect` when you return to them.
- Backend URL from `EXPO_PUBLIC_API_URL` (local PC IP during development, the deployed URL for demo). **Never `localhost`**: on a phone, that's the phone itself.
- Small, focused components in `components/`. No giant files.
- Every screen handles loading and error states. No blank screens on failure.

### Demo strategy (decided in Phase 0)
Expo Go doesn't contain the app. It downloads the JavaScript from somewhere:
- **Plan A (goal): phone only.** Publish the app with **EAS Update** and open it in Expo Go, with the backend deployed. No computer needed. Phase 0 tests whether this works with the current Expo Go.
- **Plan B:** my **home PC** runs `npx expo start --tunnel` during the defense, while I bring only the phone. The PC must stay on and online.
- **Plan C (always):** a 2–3 minute **screen recording** of the full flow, made in Phase 8.
- In the week of the defense: turn off **automatic app updates** on the iPhone (iOS only allows this for all apps), so Expo Go doesn't jump to a new SDK. Don't upgrade the Expo SDK in that week either.

---

## 4. Phases

Each phase ends with **Done when** checks, then the rules for every phase (commit + push, PROGRESS.md, DEFENSE.md). Stop after each phase.

### Phase 0 — Test run (about half a day)
Goal: test every risky unknown before building anything on top of it.
- **Accounts and keys:** USDA FoodData Central key, Cloudflare account ID + API token (Workers AI template), Expo account, GitHub repo. Put the keys in a local `.env` that is git-ignored.
- **Pick the models** from the current Cloudflare catalog: a **non-Meta vision model**, a text LLM and Whisper. Write the IDs and reasons in `PROGRESS.md`.
- **curl tests** (no Java yet):
  - the vision model reads a photo of a **real Bulgarian nutrition label** → do the numbers come back correctly? Is kJ handled?
  - Whisper transcribes a short **voice memo recorded on my iPhone** (check that the iOS audio format is accepted; if not, note which format the app must record in).
- **Expo test:** create a blank Expo app (latest SDK, JavaScript, expo-router), open it on my iPhone in Expo Go, and fetch one "hello" endpoint from a minimal Spring Boot app on my PC over Wi-Fi. Remind me about Windows Firewall (port 8080, private network).
- **Demo-strategy test:** publish the blank app with **EAS Update** and try to open it in Expo Go **with the PC's dev server stopped and the phone on mobile data**. Record whether Plan A works. If it doesn't, explain Plan B.
- Ask me for my deadline and write target dates for every phase into `PROGRESS.md`.

**Done when:** both curl tests return sensible results, the iPhone shows "hello" from my PC, the EAS Update test result is written down, the models are chosen, and the repo is pushed with `PROGRESS.md`.

### Phase 1 — Backend skeleton + Cloudflare + label photo (AI model #1)
- Spring Boot 4 project (Web, Data JPA, PostgreSQL Driver, Validation). Walk me through creating a `nutriscan` database and a dedicated `nutriscan` user in pgAdmin.
- `.gitignore` for Java, Node, Expo and `.env`. `GlobalExceptionHandler`.
- `CloudflareClient`: one generic method to run a model by ID (`POST /accounts/{accountId}/ai/run/{model}`, Bearer token).
- `VisionProvider` → `CloudflareVisionProvider`.
- `POST /api/scan/label` (multipart image) → `LabelScanDto` with per-100 values, the `model` field, and a `warnings` list (e.g. "only kJ found, converted"). Prompt for **strict JSON only**, parse defensively, retry once on invalid JSON, then return a clear error. kJ → kcal conversion in Java.
- Unit tests: JSON parsing of a saved model response, and the kJ conversion.

**Done when:** in Postman, uploading my Bulgarian label photo returns correct per-100 values plus the model ID, a bad image returns a clean error, and `./mvnw test` passes.

### Phase 2 — Meal photo + USDA + text LLM (AI model #2)
- `UsdaClient`: search foods by name, read kcal, protein, carbs and fat per 100 g (check the current FoodData Central docs for nutrient identifiers). Prefer generic data types (Foundation / SR Legacy) over branded ones.
- `NutritionMath`: scale per-100 values to grams eaten. Unit-tested.
- `POST /api/scan/meal` (multipart image) → the vision model returns `[{ name, estimatedGrams }]` in strict JSON. **No calories from the AI.**
- **Required text LLM step** (`TextParser` → `CloudflareTextParser`): normalize each detected food name into a USDA-friendly search term (e.g. "grilled chicken breast"). Return both models' IDs in the response.
- `POST /api/nutrition/calculate` → takes the confirmed `[{ name, grams }]` list, returns per-item + total nutrition from USDA.

**Done when:** in Postman, a photo of a simple plate (rice + chicken + salad) gives a sensible item list with both model IDs, and calculating it with edited grams returns realistic kcal from USDA.

### Phase 3 — Food log backend
- Add **Flyway** (the correct Flyway starter for Spring Boot 4, plus Flyway's separate PostgreSQL module). Write `V1__` migrations for `food_entry` and `user_profile`. Set `ddl-auto=validate`. Show me the SQL first.
- `FoodEntry` entity + repository + `FoodLogService`.
- Endpoints:
  - `POST /api/log`: create an entry (client sends name, source, aiModel, mealType, amount, unit, per-100 values; the **server** calculates the totals).
  - `GET /api/log?date=YYYY-MM-DD`: entries grouped by meal with subtotals, day totals, the goal, and the **% of kcal from verified sources**.
  - `GET /api/log/week`: last 7 days, one row per day (including 0-days) + average protein.
  - `DELETE /api/log/{id}`.
- `GET/PUT /api/profile`: for now just an editable `dailyKcalGoal`.

**Done when:** via Postman I can log a label-scanned product as breakfast and a meal-photo item as lunch, see today grouped by meal with totals and the verified-% figure, see the 7-day summary, and delete an entry. Tests pass.

### Phase 4 — Deploy the backend (early, so hosting problems show up now)
- Compare 2–3 current hosts with a free or student tier (e.g. Render, Railway, Fly.io). Check **current** pricing, limits, sleep-after-inactivity, and free Postgres expiry. Recommend one, and let me choose.
- Managed PostgreSQL. Flyway runs the same migrations there.
- Package the backend for the host (Dockerfile or buildpack, whichever is simpler).
- `X-App-Key` filter: every `/api/**` request without the right key → 401. Keys and secrets live in the host's env settings.
- If the free tier sleeps: measure the cold-start time, and make sure the mobile `fetch` timeout and loading UI can handle it.
- From now on, every phase ends with a redeploy.

**Done when:** Postman calls to the deployed URL work for label scan, meal scan and logging, requests without the key get 401, and the cold-start time is written in `PROGRESS.md`.

### Phase 5 — Expo app core
- Expo app (latest SDK, JavaScript, expo-router). `theme.js` from the design reference first. `api.js` with the `X-App-Key` header and the API URL from env.
- Screens:
  - **Today**: kcal vs. goal, macros, entries grouped by meal with source badges, the verified-% line, delete per entry.
  - **+ menu** → **Label photo** and **Meal photo** (`expo-image-picker` camera, **resize/compress** with `expo-image-manipulator` before upload).
  - **Label result**: editable values, "Read by `@cf/...`", choose meal + amount, live totals, Add.
  - **Meal result**: editable list (rename, change grams, remove, add item) → Calculate → totals → Add (one entry per item).
  - **Week**: pill-bar chart of the last 7 days + average protein (bars built from `View`s, no heavy chart library).
  - **Settings**: edit the daily kcal goal.
- Publish with EAS Update if Plan A worked in Phase 0.

**Done when:** on my iPhone, against the **deployed** backend, I can photograph a label and a meal, confirm them, see them on Today with badges and the model line, and see the Week chart. Errors (backend asleep, quota exceeded, bad photo) show readable messages, and the screens follow the design reference.

> ### ✅ SUBMITTABLE LINE
> After Phase 5, both assignments can be handed in: 2 Cloudflare models working in a mobile app, an external API with a key, multimodal input, and code on GitHub. Take the first set of screenshots now. Everything below adds polish and bonus strength.

### Phase 6 — Voice input (AI model #3: Whisper)
- `SpeechProvider` → `CloudflareWhisperProvider`.
- `POST /api/scan/voice` (multipart audio) → transcript → the text LLM parses it into `[{ name, grams }]` (amounts like "two eggs" become grams, labelled as estimates) → same confirm → calculate → log flow as the meal photo, with a 🎤 badge. Return the model IDs.
- Mobile: hold-to-record button (check the current recommended Expo audio library, and record in the format that worked in Phase 0). Show the transcript.

**Done when:** I say "two eggs and a banana" and see the transcript, an editable item list and both model IDs, and can log it.

### Phase 7 — Barcode, water and calculated goal
- **Barcode:** `OpenFoodFactsClient` (custom User-Agent as Open Food Facts asks) → `GET /api/products/{barcode}` → `ProductDto` or 404. Mobile: barcode scanner (`expo-camera`) → product screen with serving presets ("1 can", "1 scoop") → Add. If not found → "Photograph the label instead?" → the Phase 5 label flow.
- **Manual:** search USDA by name + grams.
- **Water:** `V2__` migration for `water_entry`, `POST /api/water`, `DELETE /api/water/{id}`, a water card with a dot grid and +250 / +500 ml buttons, and a water goal.
- **Calculated goal:** `V3__` migration for the profile fields. `GoalCalculator` (Mifflin–St Jeor BMR × activity multiplier, moderate lose/gain adjustment; explain the numbers) with unit tests. First-launch onboarding → shows the estimate → editable. Saving the profile recalculates the goal unless I've overridden it.

**Done when:** I can scan a real energy drink can, add water, complete onboarding and see a sensible calculated goal, all on the deployed backend.

### Phase 8 — Polish, README, submission
- Clean up: dead code, naming, comments. Backend tests pass. Add `@WebMvcTest` tests for the main controllers.
- `README.md`:
  - What the app does + screenshots.
  - A note that one app is submitted for **both** course assignments.
  - Architecture diagram + why the AI never invents calories.
  - **Requirements map:** each requirement **quoted in the original Bulgarian**, next to its evidence (file + endpoint + screenshot).
  - Setup: keys and env vars, local Postgres, running backend and app, deployment notes.
  - API endpoint table. Known limitations (estimates are approximate, basic app-key protection, free AI quota).
- **Screen recording** (2–3 min) of the full flow: label → meal → voice → barcode → Today → Week.
- **Submission folder:** assemble exactly what gets handed in for Assignment A (views + controllers + screenshots). Re-read it as a stranger: is the Cloudflare usage obvious?
- Finalize `docs/DEFENSE.md`, and practise opening "the file where Cloudflare is called" quickly.
- Final secret scan of the repo and its history.

**Done when:** a stranger could check every requirement from the README alone, the recording exists, the submission folder is ready, and no secrets are in the repo.

### Optional (only after Phase 8, ask first)
- Auto-delete old entries (`@Scheduled`), editing an entry's amount, favorites/recent products.
- `OllamaTextParser` for bonus 2.3 (only works when the backend runs on a machine with Ollama).
- A one-line "today insight" from the text LLM based on the verified totals.

---

## 5. Defense prep (built up every phase in `docs/DEFENSE.md`)
Must include, among the per-phase questions:
- Walk through a meal photo from camera to database.
- Why does the AI never calculate calories directly? Where is kJ converted?
- Which Cloudflare models are used, where are they called, and why not Meta's Llama vision model?
- Why is there a backend instead of calling APIs from the phone? How is it protected, and what are the limits?
- What does the `VisionProvider` interface buy us?
- What is Flyway, and what does `ddl-auto=validate` do?
- How does the free AI quota affect the app?
- **Which parts did the AI write, and what did you decide?**
