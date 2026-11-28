// Checks a running NutriScan backend end to end: health, app key, label scan, meal scan,
// typed meal description, calculate, barcode product, manual search, logging, day view. Use it after every deploy and right before the defense.
//
//   node scripts/check-deploy.mjs https://nutriscan-api-xxxx.onrender.com
//   node scripts/check-deploy.mjs http://localhost:8080
//
// The app key is read from .env (APP_KEY) or the APP_KEY environment variable; it is never printed.
// Cost: one label scan + one meal scan + one typed description, about 70 Cloudflare neurons (of 10,000 free per day).
// It logs one test entry and deletes it again at the end.
import { readFileSync, existsSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const base = (process.argv[2] ?? "").replace(/\/+$/, "");
if (!/^https?:\/\//.test(base)) {
  console.error("Usage: node scripts/check-deploy.mjs <backend URL>");
  process.exit(2);
}

function appKey() {
  if (process.env.APP_KEY) return process.env.APP_KEY.trim();
  const envFile = join(root, ".env");
  if (existsSync(envFile)) {
    const line = readFileSync(envFile, "utf8").split(/\r?\n/).find((l) => l.startsWith("APP_KEY="));
    if (line) return line.slice("APP_KEY=".length).trim();
  }
  console.error("No APP_KEY found in .env or the environment.");
  process.exit(2);
}
const KEY = appKey();

let failures = 0;
function check(name, ok, detail = "") {
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? "  - " + detail : ""}`);
  if (!ok) failures++;
}

async function call(method, path, { body, form, key = KEY, timeoutMs = 180_000 } = {}) {
  const headers = {};
  if (key) headers["X-App-Key"] = key;
  let payload;
  if (form) payload = form;
  else if (body) { payload = JSON.stringify(body); headers["Content-Type"] = "application/json"; }
  const started = Date.now();
  const res = await fetch(base + path, { method, headers, body: payload, signal: AbortSignal.timeout(timeoutMs) });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { /* not JSON */ }
  return { status: res.status, json, seconds: ((Date.now() - started) / 1000).toFixed(1) };
}

function image(file, type) {
  const form = new FormData();
  form.append("image", new Blob([readFileSync(join(root, "samples", file))], { type }), file);
  return form;
}

console.log(`Checking ${base}\n`);

// 1. Health: open without key. On Render's free plan the first call may wake the server (~1 min).
const health = await call("GET", "/api/health", { key: null });
check("health without key", health.status === 200 && health.json?.status === "ok",
  `${health.status} in ${health.seconds}s (a long time here = cold start)`);

// 2. App key protection, including the encoded-path trick found in code review.
for (const path of ["/api/log", "/%61pi/log"]) {
  const r = await call("GET", path, { key: null });
  check(`401 without key: ${path}`, r.status === 401 && r.json?.error === "UNAUTHORIZED", String(r.status));
}
const wrong = await call("GET", "/api/log", { key: "wrong-key" });
check("401 with wrong key", wrong.status === 401, String(wrong.status));

// 3. Label scan (vision model).
const label = await call("POST", "/api/scan/label", { form: image("label-bg-banana-juice.jpg", "image/jpeg") });
check("label scan", label.status === 200 && label.json?.energyKcal === 17.6,
  `${label.status} in ${label.seconds}s, model=${label.json?.model}, kcal/100=${label.json?.energyKcal}`);

// 4. Meal scan (vision + text model + USDA) and calculate.
const meal = await call("POST", "/api/scan/meal", { form: image("meal-chicken-rice-zucchini.webp", "image/webp") });
const items = meal.json?.items ?? [];
check("meal scan", meal.status === 200 && items.length > 0 && meal.json?.models?.vision && meal.json?.models?.text,
  `${meal.status} in ${meal.seconds}s, ${items.length} foods, matched: ${items.filter((i) => i.usdaFdcId).length}`);

const calc = await call("POST", "/api/nutrition/calculate", {
  body: { items: items.map((i) => ({ name: i.searchTerm, grams: i.estimatedGrams ?? 100, usdaFdcId: i.usdaFdcId, pickedFor: i.searchTerm })) },
});
check("calculate", calc.status === 200 && calc.json?.totals?.kcal > 0,
  `${calc.status} in ${calc.seconds}s, total ${calc.json?.totals?.kcal} kcal`);

// 4b. A renamed food (Phase 8 code review): matched with AI search term + AI pick, not the bare rule,
//     which chose "Bananas, dehydrated, or banana powder" (346 kcal/100 g) for "banana". ~5 neurons.
const renamed = await call("POST", "/api/nutrition/calculate", { body: { items: [{ name: "banana", grams: 100 }] } });
const banana = renamed.json?.items?.[0];
check("renamed food matched sensibly", renamed.status === 200 && banana?.found && banana.per100?.kcal < 150,
  `${renamed.status} in ${renamed.seconds}s, ${banana?.usdaDescription} (${banana?.per100?.kcal} kcal/100 g)`);

// 5. Typed description (Phase 6): text model only, same shape as the meal scan.
const described = await call("POST", "/api/scan/text", { body: { text: "two eggs and a banana" } });
const dItems = described.json?.items ?? [];
check("typed description", described.status === 200 && dItems.length >= 2 && described.json?.models?.text
    && !described.json?.models?.vision,
  `${described.status} in ${described.seconds}s, ${dItems.map((i) => `${i.detectedName} ${i.estimatedGrams} g`).join(", ")}`);

// 6. Barcode (Open Food Facts, Phase 7). Red Bull was listed with a kcal typo (463 instead of 46).
//    Live community data can be corrected any day, so either outcome must give ~46 kcal per 100 ml:
//    still wrong -> the backend suggests ~46.4; corrected -> the listed value itself is ~46.
//    (The exact typo case is covered by ProductServiceTest with the saved real answer.)
const product = await call("GET", "/api/products/90162602");
const listedKcal = product.json?.per100?.kcal ?? 0;
const usableKcal = product.json?.suggestedKcal ?? listedKcal;
check("barcode product", product.status === 200 && product.json?.per100Unit === "ml" && Math.abs(usableKcal - 46) < 3,
  `${product.status} in ${product.seconds}s, ${product.json?.name}, listed ${product.json?.per100?.kcal} kcal, suggested ${product.json?.suggestedKcal}`);
const unknown = await call("GET", "/api/products/0000000000017");
check("unknown barcode = 404", unknown.status === 404 && unknown.json?.error === "NOT_FOUND", String(unknown.status));

// 7. Manual search (USDA, no AI).
const searched = await call("GET", "/api/nutrition/search?q=oatmeal");
check("manual search", searched.status === 200 && Array.isArray(searched.json) && searched.json.length > 0 && searched.json[0].per100?.kcal > 0,
  `${searched.status} in ${searched.seconds}s, ${searched.json?.length} foods, first: ${searched.json?.[0]?.description}`);

// 8. Log one entry (database write), read the day, delete it again. Source TEXT only exists
//    after migration V2, so this also proves V2 ran on the server's database.
const logged = await call("POST", "/api/log", {
  body: { name: "check-deploy test entry", source: "TEXT", mealType: "SNACK", amount: 100, unit: "g",
          per100: { kcal: 100, proteinG: 1, carbsG: 1, fatG: 1 } },
});
check("log entry (database write, source TEXT = V2 applied)", logged.status === 201 && logged.json?.kcal === 100, String(logged.status));

const day = await call("GET", "/api/log");
const found = day.json?.meals?.some((m) => m.entries.some((e) => e.id === logged.json?.id));
check("day view contains it", day.status === 200 && found, `${day.status}, total ${day.json?.totals?.kcal} kcal`);

if (logged.json?.id) {
  const del = await call("DELETE", `/api/log/${logged.json.id}`);
  check("delete test entry", del.status === 204, String(del.status));
}

// 9. Water (Phase 7b, table from migration V3): add, read today, undo.
const drink = await call("POST", "/api/water", { body: { amountMl: 250 } });
const waterDay = await call("GET", "/api/water");
const drinkSeen = waterDay.json?.entries?.some((e) => e.id === drink.json?.id);
check("water add + today (V3 applied)", drink.status === 201 && waterDay.status === 200 && drinkSeen,
  `${drink.status}/${waterDay.status}, today ${waterDay.json?.totalMl} of ${waterDay.json?.goalMl} ml`);
if (drink.json?.id) {
  const undo = await call("DELETE", `/api/water/${drink.json.id}`);
  check("water undo", undo.status === 204, String(undo.status));
}

// 10. Profile with body data (Phase 7c, migration V4). Read-only on purpose: saving body data here
//     would change Berk's real goal. One invalid request proves the new endpoint and its limits.
const prof = await call("GET", "/api/profile");
check("profile (V4 applied)", prof.status === 200 && typeof prof.json?.onboardingDone === "boolean",
  `${prof.status}, goal ${prof.json?.dailyKcalGoal} kcal, onboarding done: ${prof.json?.onboardingDone}`);
const badBody = await call("PUT", "/api/profile/body", {
  body: { sex: "MALE", age: 12, heightCm: 180, weightKg: 75, activityLevel: "MODERATE", goalType: "LOSE" },
});
check("body data limits (age 12 -> 400)", badBody.status === 400, `${badBody.status} ${badBody.json?.message ?? ""}`);

console.log(`\n${failures === 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED"}`);
process.exit(failures === 0 ? 0 : 1);
