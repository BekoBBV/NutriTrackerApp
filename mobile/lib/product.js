// Pure logic for the barcode product screen and the manual search (unit-tested).
import { formToPer100 } from './per100';

/** EAN-8, UPC-A (12), EAN-13 or GTIN-14: digits only, as the backend checks. */
export function isBarcode(text) {
  return /^\d{8,14}$/.test(String(text ?? ''));
}

/** Default amount: the product's own serving ("1 serving (250 ml)") if it has one, else 100. */
export function defaultAmount(product) {
  return String(product.servings?.[0]?.amount ?? 100);
}

/** POST /api/log body for a barcode product. Verified source: label values + an amount the user set. */
export function productEntry(product, form, { mealType, amount }) {
  return {
    name: form.name.trim(),
    brand: product.brand ?? null,
    barcode: product.barcode,
    source: 'BARCODE',
    aiModel: null,
    usdaFdcId: null,
    mealType,
    amount,
    unit: product.per100Unit,
    per100: formToPer100(form),
  };
}

/** POST /api/log body for a food picked in the manual USDA search. */
export function manualEntry(food, { mealType, amount }) {
  return {
    name: food.description.slice(0, 200), // LogEntryRequest @Size(max = 200)
    brand: null,
    barcode: null,
    source: 'MANUAL',
    aiModel: null,
    usdaFdcId: food.fdcId,
    mealType,
    amount,
    unit: 'g',
    per100: food.per100,
  };
}
