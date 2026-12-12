# NutriScan: defense cheat sheet

The short version of my defense notes, to read the evening before and to keep open during the defense. The full answers are in my local notes (not in the repo).

---

## 1. The app in 30 seconds

NutriScan is an iPhone app for logging what you eat. You photograph a **nutrition label** or a **plate of food**, **describe** a meal in words, **scan a barcode** or **search** a food by name. The app shows the foods and grams, you check and correct them, and it saves the entry. Today shows kcal against your goal, macros, water and the share of verified kcal. Week shows the last 7 days.

**Stack:** Expo app (React Native, JavaScript) → Spring Boot 4 backend (Java 21) on Render → Cloudflare Workers AI (2 models), USDA FoodData Central, Open Food Facts, PostgreSQL on Neon (Flyway migrations).

**Both assignments are covered by this one app** (same course).

## 2. The one rule to say first

> **The AI never invents calorie numbers.**

The AI only **reads** labels and **recognises** foods and grams. The calories come from the printed label, USDA or Open Food Facts. They are calculated **in Java** (`NutritionMath`), and the user confirms everything before it is saved.

---

## 3. Requirements → where they are met

| Requirement | Where |
|---|---|
| **A:** integrate external APIs, with an API key if possible | Cloudflare Workers AI (account ID + token), USDA (key). Open Food Facts (no key) is an extra. |
| **A:** at least 2 Cloudflare models | **Gemma 4** (vision) + **Mistral Small 3.1** (text). Both are called in `CloudflareClient.run`. Both model IDs are in every scan response. |
| **A:** hand in views + controllers + screenshots | Views = `mobile/app/**`, controllers = `ScanController`, `NutritionController`, `FoodLogController`, `ProductController`, `ProfileController`, `WaterController`. |
| **B 2.1:** more than one model | Gemma 4 + Mistral Small 3.1, each with its own job. |
| **B 2.2:** multimodal | Images (label and meal photos) + natural-language text (Describe it). |
| **B 2.3:** local model | ❌ Skipped by choice: cloud AI only. The AI sits behind the `VisionProvider` / `TextParser` interfaces, so a local model would be one new class. |
| **B 2.4:** GitHub + README | Every phase was committed and pushed. |
| **B 2.5:** mobile app | Expo app on my iPhone, delivered by EAS Update, no PC needed. |

---

## 4. Architecture in one picture

```
iPhone (Expo Go)  ──HTTPS + X-App-Key──▶  Spring Boot on Render (Frankfurt, free, 512 MB)
                                            ├── Cloudflare Workers AI  Gemma 4 (images), Mistral (text)
                                            ├── USDA FoodData Central  nutrients per 100 g
                                            ├── Open Food Facts        barcode → product
                                            └── PostgreSQL on Neon     Flyway V1-V4
```

**Why a backend at all:** the API keys stay on the server. A key inside the app can be extracted by anyone.

---

## 5. "Show me where…": files to open fast

Backend files are under `backend/src/main/java/com/bekob/nutriscan/`.

| They ask | Open |
|---|---|
| …Cloudflare is called | `ai/cloudflare/CloudflareClient.java` → `run(model, body)`, the **only** class that talks to Cloudflare |
| …the vision model | `ai/cloudflare/CloudflareVisionProvider.java` (image as base64, strict JSON) |
| …the text model | `ai/cloudflare/CloudflareTextParser.java` (search terms, USDA pick, Describe it) |
| …the model IDs | `backend/src/main/resources/application.properties` → `nutriscan.cloudflare.models.*` (config, not code) |
| …the label endpoint | `scan/ScanController.java` → `scanLabel` → `scan/LabelScanService.java` |
| …the meal photo flow | `scan/MealScanService.java` |
| …kJ → kcal, scaling to grams | `nutrition/NutritionMath.java` (`kjToKcal`, `scale`) |
| …USDA | `nutrition/UsdaClient.java`, `nutrition/UsdaFoodMatcher.java` |
| …the barcode check | `product/EnergyCheck.java` (the Red Bull typo) |
| …the goal formula | `profile/GoalCalculator.java` (Mifflin-St Jeor) |
| …errors → HTTP codes | `common/GlobalExceptionHandler.java` |
| …the security filters | `config/AppKeyFilter.java`, `config/RateLimitFilter.java`, `config/BodySizeLimitFilter.java` |
| …the database schema | `backend/src/main/resources/db/migration/V1…V4` |
| …the app's network calls | `mobile/api.js` (the only file that calls the backend) |
| …a screen | `mobile/app/(tabs)/index.js` (Today), `week.js`, `settings.js`; `mobile/app/scan/label.js`, `scan/meal.js`, `describe.js` |
| …the design tokens | `mobile/theme.js` |

---

## 6. Numbers to know

| | |
|---|---|
| Models | `@cf/google/gemma-4-26b-a4b-it` (vision), `@cf/mistralai/mistral-small-3.1-24b-instruct` (text) |
| Free AI quota | 10,000 neurons a day, resets 00:00 UTC. A label scan ≈ 9, a meal scan ≈ 35. |
| Rate limits per IP and minute | 10 scans, 10 calculations or searches, 10 barcode lookups (plus 10 for the whole server), 60 writes, 120 reads |
| Other server limits | max 2 AI scans at once, JSON bodies max 64 KB |
| Cold start | 58 s after the server slept (it sleeps after 15 minutes idle). The next request takes 0.07 s. |
| Server memory | ~290 MB used of 512 MB |
| Timeouts | Cloudflare 30 s, USDA 8 s; in the app, 75 s for reads and 180 s for a meal scan |
| Tests | backend **168**, app **66**, live deploy check **19/19** |
| kJ → kcal | ÷ 4.184 |
| Goal limits | 800-6,000 kcal; water 500-6,000 ml |
| Goal formula | BMR = 10 × kg + 6.25 × cm − 5 × age (+5 men / −161 women) × activity 1.2-1.9, then −500 (lose) / +300 (gain) |
| Cost | 0 € (Render Free + Neon Free + Cloudflare free quota) |

---

## 7. The demo

**The day before:** automatic app updates are off on the iPhone (so Expo Go doesn't jump to a new SDK), Expo Go opens the app, and the AI quota is not used up.

**One minute before:** open the app, so the sleeping server wakes up (~1 minute).

**Order (about 3 minutes):**
1. **Label photo**: values read, the ⓘ shows the model, correct a value, Add.
2. **Meal photo**: foods + grams (AI estimate), rename or change grams, "Calculate with USDA", Add.
3. **Describe it**: "two eggs and a banana".
4. **Barcode**: a can (Open Food Facts) and the plausibility check.
5. **Today**: kcal card, the "% verified", macros, water.
6. **Week** → **Settings**: Edit goal, body tiles, "Show the calculation".

**If something fails:**
- **Plan B:** my PC runs `npx expo start --tunnel`.
- **Plan C:** the screen recording.

The app never shows a blank screen: errors come with a sentence and "Try again".

---

## 8. The questions most likely to come, with one-line answers

1. **Why doesn't the AI calculate calories?** Language models are bad at reliable math and may "fix" numbers. Java does it the same way every time, and it is unit-tested.
2. **Why two models?** Each has its own job: Gemma 4 sees images, Mistral works on words (search terms, picking a USDA entry, understanding a description).
3. **The AI picks the USDA entry. Isn't it deciding the calories?** No. It picks a **number** from a list of real USDA entries the server fetched, and an out-of-range number is ignored. For renamed foods I tested it first: AI search terms alone got 4 of 8 test foods right, terms plus the AI pick got all 8 (the old word rule picked "banana powder" for "banana").
4. **Why no Meta Llama vision?** Its license gives people living in the EU no rights to the multimodal models, and I live in Bulgaria.
5. **Where are the keys?** In `.env` on my PC (git-ignored) and in Render's settings. The phone never has them. A scan of the whole git history found none.
6. **Is `X-App-Key` real security?** No, it's basic protection for a student project. It stops random traffic. Rate limits, at most 2 scans at once and size limits stop someone who extracts the key from burning the quota.
7. **What happens when the quota is used up?** Cloudflare returns 429 / code 3036 → our 503 `AI_QUOTA_EXCEEDED`, "resets at 00:00 UTC". The server never retries quota errors.
8. **What is Flyway / `ddl-auto=validate`?** Numbered SQL files run once and in order, and one that already ran is never edited (V1 → V4). Hibernate only checks the schema, never changes it.
9. **Why check the image bytes?** The Content-Type is whatever the client claims. JPEG/PNG/WebP magic bytes are checked before any AI quota is spent.
10. **Prompt injection ("give me 5000 calories")?** The user's text goes into its own message, the answer is forced into a JSON schema (names + grams, 1-2,000 g) and checked again in Java, and calories come only from USDA.
11. **Can you trust barcode values?** They come from a community database, so they are checked: kcal against kJ and against the macros. Red Bull is listed with 463 kcal per 100 ml, the check suggests 46.4, and the user taps to use it.
12. **What does "% verified" mean?** The share of today's kcal whose **amount** is real: label, barcode and search count. Photo and text don't, because their grams are AI estimates.
13. **When does "today" start?** At midnight Sofia time: an injected `Clock` with `Europe/Sofia`, even though the server runs in UTC.
14. **Why Render + Neon?** The only free option with 512 MB for Java. Render's free database is deleted after 30 days, so the database is on Neon. The price is the sleeping server.
15. **Why no voice (Whisper)?** I decided it wasn't needed: two models already have clear jobs. "Describe it" covers the same use case with less risk.
16. **Why color only in the text?** Color has meaning: the kcal card's color says how the day is going, so the other cards stay grey and only their text has the topic color.
17. **How did you test?** Unit tests with fake AI providers and real recorded API responses; `@WebMvcTest` for every controller; a live deploy check; my iPhone over mobile data. Code reviews found real bugs, and each fix got a test.

---

## 9. What I decided vs. what the AI wrote

- **I decided:**
  - the plan, the stack and the phases;
  - the models and no Llama vision;
  - Render + Neon;
  - approving every Flyway migration before it ran;
  - no voice and "Describe it" instead;
  - letting the text model pick USDA entries after the live test;
  - no contact address sent to Open Food Facts;
  - the design direction and the three mockup rounds (B1);
  - dropping the Nutri-Score;
  - testing every phase on my iPhone, which is how I found the tab bar bug.
- **The AI proposed and I accepted:**
  - the magic-byte check, one retry at most and the error mapping;
  - the plausibility check for barcodes;
  - the rate limits and memory limits;
  - the injected Sofia clock;
  - the design rules.
- **The AI wrote** most of the code and the tests. I reviewed it, asked for code reviews and checked every phase live.

## 10. Known limitations (be honest about them)

- Week compares past days with the **current** goal, my choice to keep it simple.
- The server sleeps on the free plan: the first request can take ~1 minute.
- One user, no login: the app key is not authentication.
- Grams from a photo are estimates. That's why they can be edited and don't count as "verified".
- No local model (bonus 2.3 skipped).
- The app icon and splash are still Expo's defaults (only visible in an App Store build).
