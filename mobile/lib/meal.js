// Pure logic for the meal result screen (no React, no network), unit-tested.
//
// Flow: scan (AI: foods + grams + a USDA pick per food) -> user edits -> calculate (USDA values,
// no AI) -> add (one log entry per food). The AI never produces calories.

export const MAX_ITEMS = 20; // CalculateRequest @Size(max = 20)
export const MAX_NAME = 100; // CalculateRequest.Item name @Size(max = 100)
export const MAX_GRAMS = 5000;

let nextKey = 1;
const newKey = () => `item-${nextKey++}`;

const capitalize = (s) => (s ? s.charAt(0).toUpperCase() + s.slice(1) : s);

/** Editable items from the meal scan response. */
export function itemsFromScan(scan) {
  return (scan.items ?? []).slice(0, MAX_ITEMS).map((it) => ({
    key: newKey(),
    name: capitalize(it.detectedName ?? it.searchTerm ?? ''),
    searchTerm: it.searchTerm ?? null,
    grams: String(it.estimatedGrams ?? 100),
    usdaFdcId: it.usdaFdcId ?? null,
    usdaDescription: it.usdaDescription ?? null,
    edited: false, // true once the user renames it: then the AI's USDA pick no longer applies
  }));
}

/** An empty row the user fills in ("+ Add food"). */
export function blankItem() {
  return { key: newKey(), name: '', searchTerm: null, grams: '100', usdaFdcId: null, usdaDescription: null, edited: true };
}

/**
 * Request items for POST /api/nutrition/calculate.
 * Unchanged foods send the AI's search term plus its USDA pick and `pickedFor` (= that search term),
 * so the backend uses exactly the entry the AI chose. Renamed foods send only the new name:
 * the backend then searches USDA again instead of reusing a pick that belonged to another food.
 */
export function toCalculateItems(items) {
  return items.map((it) => {
    const grams = Number(String(it.grams).replace(',', '.'));
    if (!it.edited && it.searchTerm) {
      return {
        name: it.searchTerm,
        grams,
        ...(it.usdaFdcId ? { usdaFdcId: it.usdaFdcId, pickedFor: it.searchTerm } : {}),
      };
    }
    return { name: it.name.trim(), grams };
  });
}

/** First thing that stops a calculation, as a sentence; null if everything is fine. */
export function firstProblem(items) {
  if (items.length === 0) return 'Add at least one food.';
  if (items.length > MAX_ITEMS) return `A meal can have at most ${MAX_ITEMS} foods.`;
  for (const it of items) {
    const name = it.name.trim();
    if (!name) return 'Every food needs a name.';
    if (name.length > MAX_NAME) return `"${name.slice(0, 20)}…" is too long (max ${MAX_NAME} characters).`;
    const grams = Number(String(it.grams).replace(',', '.'));
    if (!Number.isFinite(grams) || grams <= 0 || grams > MAX_GRAMS) {
      return `Grams for ${name} must be 1 to ${MAX_GRAMS}.`;
    }
  }
  return null;
}

export const MAX_DESCRIPTION = 300; // DescribeMealRequest @Size(max = 300)

/**
 * What the user typed, ready for POST /api/scan/text: line breaks and other control characters
 * become spaces (the backend rejects them), repeated spaces collapse, max 300 characters.
 */
export function cleanDescription(text) {
  return String(text ?? '')
    .replace(/[\u0000-\u001f\u007f]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, MAX_DESCRIPTION);
}

/**
 * Log entries for the foods USDA found. `calc.items` come back in the same order as the request.
 * `source`: 'MEAL_PHOTO' (aiModel = vision model) or 'TEXT' (aiModel = text model).
 * Returns [{ key, entry }] so the screen can drop the rows that were saved.
 */
export function toLogEntries(items, calc, { mealType, aiModel, source = 'MEAL_PHOTO' }) {
  return items
    .map((it, i) => ({ it, c: calc.items[i] }))
    .filter(({ c }) => c && c.found && c.per100)
    .map(({ it, c }) => ({
      key: it.key,
      entry: {
        name: it.name.trim(),
        brand: null,
        barcode: null,
        source,
        aiModel,
        usdaFdcId: c.usdaFdcId,
        mealType,
        amount: c.grams,
        unit: 'g',
        per100: c.per100,
      },
    }));
}
