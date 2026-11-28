// Values per 100 g/ml as the user can edit them (text fields), shared by the label, barcode and
// search screens. Pure logic, unit-tested.
import { parseDecimal } from './format';

// Same limits as the backend's Per100 / LogEntryRequest, checked here for instant feedback.
export const MAX_KCAL_PER_100 = 950;
export const MAX_GRAMS_PER_100 = 100;
export const MAX_AMOUNT = 5000;

/** The nutrient rows of the printed-label card, in label order. `indent` = "of which" lines. */
export const NUTRIENT_ROWS = [
  { key: 'fatG', label: 'Fat' },
  { key: 'carbsG', label: 'Carbohydrate' },
  { key: 'sugarG', label: 'of which sugars', indent: true },
  { key: 'proteinG', label: 'Protein' },
];

const toText = (n) => (n == null ? '' : String(Math.round(n * 100) / 100));

/** Numbers (from the backend) -> text fields for editing. */
export function per100ToForm({ kcal, fatG, carbsG, sugarG, proteinG }) {
  return { kcal: toText(kcal), fatG: toText(fatG), carbsG: toText(carbsG), sugarG: toText(sugarG), proteinG: toText(proteinG) };
}

/** Text fields -> numbers for POST /api/log (null = unknown, never 0). */
export function formToPer100(form) {
  return {
    kcal: parseDecimal(form.kcal),
    proteinG: parseDecimal(form.proteinG),
    carbsG: parseDecimal(form.carbsG),
    fatG: parseDecimal(form.fatG),
    sugarG: parseDecimal(form.sugarG),
  };
}

/**
 * Everything that stops "Add", as sentences, first one is shown.
 * @param form   text fields: name, kcal, fatG, carbsG, sugarG, proteinG, amount
 * @param unit   "g" or "ml"
 */
export function entryProblems(form, unit) {
  const problems = [];
  const v = formToPer100(form);
  const amount = parseDecimal(form.amount);
  if (!String(form.name ?? '').trim()) problems.push('Enter a name for this food.');
  if (v.kcal == null) problems.push(`Enter the energy in kcal per 100 ${unit}.`);
  else if (v.kcal < 0 || v.kcal > MAX_KCAL_PER_100) problems.push(`Energy must be 0 to ${MAX_KCAL_PER_100} kcal per 100 ${unit}.`);
  const grams = [v.fatG, v.carbsG, v.sugarG, v.proteinG];
  if (grams.some((g) => g != null && (g < 0 || g > MAX_GRAMS_PER_100))) {
    problems.push(`Nutrients must be 0 to ${MAX_GRAMS_PER_100} g per 100 ${unit}.`);
  }
  if (v.sugarG != null && v.carbsG != null && v.sugarG > v.carbsG) problems.push('Sugars cannot be more than carbohydrate.');
  if (amount == null || amount <= 0 || amount > MAX_AMOUNT) problems.push(`Amount must be 1 to ${MAX_AMOUNT} ${unit}.`);
  return problems;
}
