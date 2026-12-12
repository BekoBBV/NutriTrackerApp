# NutriScan

**Log what you eat by photographing it.** NutriScan is an iPhone app that reads nutrition labels, recognises meals on a plate, understands typed descriptions and scans barcodes. It then turns all of them into calories and macros you can trust.

![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Flyway-336791)
![Expo SDK 58](https://img.shields.io/badge/Expo-SDK%2058-000020)
![Cloudflare Workers AI](https://img.shields.io/badge/Cloudflare-Workers%20AI-F38020)
![Tests](https://img.shields.io/badge/tests-168%20backend%20%C2%B7%2066%20app-brightgreen)

> **The AI never invents calorie numbers.** AI is used only to *read* printed labels and to *recognise* foods and their amounts. Every calorie value comes from a verified source: the label itself, [USDA FoodData Central](https://fdc.nal.usda.gov/) or [Open Food Facts](https://world.openfoodfacts.org/). It is calculated in Java on the server, and the user confirms each entry before it is saved.

This is a university project. **One app is submitted for two assignments of the same course** (see [Assignments](#university-assignments)).

---

## Features

**Five ways to log food**

| | How it works | Where the numbers come from |
|---|---|---|
| 📷 **Nutrition label** | Photograph the label; the vision model reads every value, including Bulgarian (Cyrillic) labels and kJ-only labels. | The printed label (kJ → kcal in Java) |
| 🍽️ **Meal photo** | Photograph your plate; the vision model lists the foods and estimates grams, and the text model finds each one in USDA. | USDA, scaled to your grams |
| ✍️ **Describe it** | Type "two eggs and a banana"; the text model turns it into foods and grams. | USDA |
| 🛒 **Barcode** | Scan a packaged product. The backend checks the community data for typos (kcal against kJ and against the macros). | Open Food Facts |
| 🔍 **Search** | Search USDA by name and enter the grams yourself. | USDA |

**Everything else**
- **Today**: kcal against your daily goal on a card whose color shows how the day is going (lime within the goal, yellow from 90 %, orange over), plus macros, water and a timeline of the day's entries. It also shows how much of today's kcal is *verified*, meaning the amount was not guessed by AI.
- **Week**: the last 7 days as a bar chart (within goal, over, today), with the average protein and the number of days over the goal.
- **Calculated goal**: Mifflin-St Jeor from your body data and activity level, with every step of the math shown. You can always set your own goal instead.
- **Water tracking** with an undo button.
- Every result can be edited before saving. The ⓘ button shows which AI model produced it.

---

## How it works

```mermaid
flowchart LR
    App["📱 Expo app<br/>(iPhone, Expo Go)"] -- "HTTPS + X-App-Key" --> API["☕ Spring Boot 4 API<br/>(Java 21, Render)"]
    API --> CF["Cloudflare Workers AI<br/>Gemma 4 · Mistral Small 3.1"]
    API --> USDA["USDA FoodData Central"]
    API --> OFF["Open Food Facts"]
    API --> DB[("PostgreSQL<br/>Neon · Flyway")]
```

The app never talks to an external API directly. **All API keys stay on the server**, because a key shipped inside an app can be extracted by anyone.

**A meal photo, step by step:**

```mermaid
sequenceDiagram
    participant U as App
    participant B as Backend
    participant V as Gemma 4 (vision)
    participant T as Mistral (text)
    participant D as USDA
    U->>B: POST /api/scan/meal (photo)
    B->>V: Which foods, how many grams? (JSON only, no calories)
    V-->>B: [{name, estimatedGrams}]
    B->>T: Turn each name into a USDA search term
    B->>D: Search (top 5 real entries per food)
    B->>T: Pick the best entry by number
    B-->>U: Foods, grams, USDA matches, both model IDs
    U->>B: POST /api/nutrition/calculate (after the user edits)
    B-->>U: kcal and macros, scaled in Java
```

### AI models

| Model | Job | Code |
|---|---|---|
| `@cf/google/gemma-4-26b-a4b-it` | **Vision**: reads nutrition labels, recognises foods and grams on a plate | [`CloudflareVisionProvider`](backend/src/main/java/com/bekob/nutriscan/ai/cloudflare/CloudflareVisionProvider.java) |
| `@cf/mistralai/mistral-small-3.1-24b-instruct` | **Text**: USDA search terms, picking the right USDA entry, understanding typed descriptions | [`CloudflareTextParser`](backend/src/main/java/com/bekob/nutriscan/ai/cloudflare/CloudflareTextParser.java) |

Both go through one class, [`CloudflareClient`](backend/src/main/java/com/bekob/nutriscan/ai/cloudflare/CloudflareClient.java) (`POST /accounts/{id}/ai/run/{model}`). The model IDs live in config, not in code. A non-Meta vision model was chosen on purpose: Meta's Llama license does not grant EU residents rights to its multimodal models.

---

## University assignments

### Assignment A: integrating external APIs
> *"Създайте софтуерно приложение, което да интегрира външни API услуги. По възможност, услугите да изискват API Key. Използвайте поне 2 модела от Cloudflare Workers API."*

| Requirement | Where it is met |
|---|---|
| External API services | Cloudflare Workers AI, USDA FoodData Central, Open Food Facts |
| Services that need an API key | Cloudflare (account ID + API token), USDA (API key). Open Food Facts needs none and is an extra. |
| At least 2 Cloudflare models | Gemma 4 (vision) + Mistral Small 3.1 (text). Every scan response names the models it used (`model` / `models` fields). |
| Views | Expo screens in [`mobile/app/`](mobile/app) |
| Controllers | [`ScanController`](backend/src/main/java/com/bekob/nutriscan/scan/ScanController.java), [`NutritionController`](backend/src/main/java/com/bekob/nutriscan/nutrition/NutritionController.java), [`ProductController`](backend/src/main/java/com/bekob/nutriscan/product/ProductController.java), [`FoodLogController`](backend/src/main/java/com/bekob/nutriscan/log/FoodLogController.java), [`ProfileController`](backend/src/main/java/com/bekob/nutriscan/profile/ProfileController.java), [`WaterController`](backend/src/main/java/com/bekob/nutriscan/water/WaterController.java) |

### Assignment B: AI-integrated application

| Bonus | Status |
|---|---|
| 2.1 More than one AI model | ✅ A vision model and a text model, each with its own job |
| 2.2 Multimodal communication | ✅ Images (label and meal photos) and natural-language text (Describe it) |
| 2.3 Local model | ➖ Not included: cloud AI only, by choice. The AI sits behind the `VisionProvider` / `TextParser` interfaces, so a local model would be one new class. |
| 2.4 On GitHub with a README | ✅ This repository |
| 2.5 Mobile application | ✅ iPhone app built with Expo (React Native) |

---

## API

Every `/api/**` request except `/api/health` needs the `X-App-Key` header.

| Method | Endpoint | What it does |
|---|---|---|
| `POST` | `/api/scan/label` | Label photo → values per 100 g/ml, warnings, model ID |
| `POST` | `/api/scan/meal` | Meal photo → foods, grams, USDA matches, both model IDs |
| `POST` | `/api/scan/text` | Typed description → foods, grams, USDA matches |
| `POST` | `/api/nutrition/calculate` | Confirmed foods + grams → kcal and macros from USDA |
| `GET` | `/api/nutrition/search?q=` | Search USDA by name |
| `GET` | `/api/products/{barcode}` | Product from Open Food Facts, with the plausibility check |
| `POST` / `GET` / `DELETE` | `/api/log`, `/api/log/{id}` | Save an entry, read a day, delete an entry |
| `GET` | `/api/log/week` | The last 7 days |
| `GET` / `PUT` | `/api/profile`, `/api/profile/body` | Goals and body data |
| `POST` | `/api/profile/goal/calculated` | Switch back to the calculated goal |
| `GET` / `POST` / `DELETE` | `/api/water`, `/api/water/{id}` | Today's water, add, undo |
| `GET` | `/api/health` | Health check (open, no database) |

Errors always have the same shape, `{ "error": "...", "message": "..." }`: 400 bad input, 401 missing or wrong app key, 404 not found, 413 body too large, 429 too many requests, 502 an external API failed, 503 the daily AI quota is used up.

---

## Running it yourself

**You need:** Java 21, PostgreSQL, Node.js, a [Cloudflare](https://dash.cloudflare.com/) account (Workers AI), a free API key from [USDA FoodData Central](https://fdc.nal.usda.gov/) and the Expo Go app on an iPhone.

**1. Backend**
```bash
cp .env.example .env          # fill in your keys, database login and an app key of your choice
cd backend
./mvnw spring-boot:run        # Flyway creates the tables on first start
```
The backend reads `.env` from the project root. The file is git-ignored, so keys never reach GitHub.

**2. App**
```bash
cd mobile
cp .env.example .env          # the backend URL (your PC's LAN IP or the deployed URL) + the same app key
npm install
npx expo start                # scan the QR code with the iPhone camera
```

**3. Tests**
```bash
cd backend && ./mvnw test                     # 168 tests, no database or network needed
cd mobile && npm test && npm run lint         # 66 tests, lint
node scripts/check-deploy.mjs <backend URL>   # live end-to-end check of a running backend
```

**Deployment:** the backend runs as a Docker container on Render's free plan ([`render.yaml`](render.yaml), [`backend/Dockerfile`](backend/Dockerfile)), and the database runs on Neon's free plan. The app reaches the phone through EAS Update, so no computer is needed to use it.

---

## Security

- **API keys** come from environment variables only: `.env` locally (git-ignored) and the host's settings in production. The whole git history has been scanned: no secrets.
- **`X-App-Key` is basic protection for a student project, not real authentication.** The key ships inside the app and could be extracted. It keeps random internet traffic away from the AI quota and the database.
- Because the key can be extracted, the server also limits what a client can do:
  - rate limits per client and minute (10 scans, 10 calculations, 60 writes, 120 reads);
  - at most 2 AI scans at a time;
  - JSON bodies of at most 64 KB;
  - uploads are checked by their file bytes (JPEG / PNG / WebP), not by the type the client claims.
- User text is sent to the model as data, never as instructions, and the answers are forced into a JSON schema and checked again in Java.

## Known limitations

- **One user, no accounts.** This is a personal tracker, not a multi-user service.
- **The free server sleeps** after 15 minutes without traffic. The first request then takes about a minute, and the app shows "Waking up the server…".
- **Gram estimates from a photo are estimates.** That is why they are editable and don't count as "verified".
- **The Week view** colors past days against the *current* goal.
- **Free AI quota:** 10,000 neurons a day (a label scan ≈ 9, a meal scan ≈ 35). When it runs out, the app says so clearly.

---

## Project structure

```
backend/    Spring Boot API: controllers, services, Cloudflare/USDA/Open Food Facts clients, Flyway migrations
mobile/     Expo app: screens (app/), components, pure logic with tests (lib/), the only network file (api.js)
docs/       defense notes and the cheat sheet
scripts/    live deploy check, vision test script
samples/    test images (a Bulgarian nutrition label, a plate of food)
```

**Project documents:**
- [`PLAN.md`](PLAN.md): the original plan.
- [`PROGRESS.md`](PROGRESS.md): what was built in each phase, with decisions and test results.
- [`docs/DEFENSE.md`](docs/DEFENSE.md): questions and answers about every part.
- [`docs/CHEATSHEET.md`](docs/CHEATSHEET.md): the short version.

**Built with AI assistance (Claude Code).** For every phase, [`docs/DEFENSE.md`](docs/DEFENSE.md) records what I decided, what the AI proposed and what it wrote.
