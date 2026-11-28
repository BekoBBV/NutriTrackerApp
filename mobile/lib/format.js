// Pure helpers (no React, no network) so they can be unit-tested with Jest.

/** 1240.4 -> "1,240". Grouping done by hand: Intl support differs between JS engines. */
export function formatKcal(value) {
  if (value == null || Number.isNaN(value)) return '–';
  const rounded = Math.round(value);
  const sign = rounded < 0 ? '-' : '';
  return sign + String(Math.abs(rounded)).replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

/** Grams for display: one decimal below 10 g ("4.3 g"), whole numbers above ("82 g"). */
export function formatGrams(value, unit = 'g') {
  if (value == null || Number.isNaN(value)) return '–';
  const shown = Math.abs(value) < 10 ? Math.round(value * 10) / 10 : Math.round(value);
  return `${shown} ${unit}`;
}

/**
 * How today is going, which decides the kcal card's color.
 * "near" starts at 90 % of the goal: a warning before the line, not after it.
 */
export function dayStatus(kcal, goal) {
  if (!kcal || kcal <= 0) return 'empty';
  if (kcal > goal) return 'over';
  if (kcal >= goal * 0.9) return 'near';
  return 'within';
}

/** The sentence under the big number. */
export function remainingText(kcal, goal) {
  if (!kcal || kcal <= 0) return 'Tap + to scan a label or a meal';
  const left = goal - kcal;
  if (left < 0) return `${formatKcal(-left)} kcal over your ${formatKcal(goal)} goal`;
  return `${formatKcal(left)} kcal left of ${formatKcal(goal)}`;
}

/** Same time windows as the backend's MealType.forTime, so the preselected chip matches its default. */
export function mealForTime(date) {
  const minutes = date.getHours() * 60 + date.getMinutes();
  if (minutes < 5 * 60) return 'SNACK';
  if (minutes < 11 * 60) return 'BREAKFAST';
  if (minutes < 16 * 60) return 'LUNCH';
  if (minutes < 22 * 60) return 'DINNER';
  return 'SNACK';
}

export const MEALS = ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK'];

export function mealLabel(mealType) {
  return mealType ? mealType.charAt(0) + mealType.slice(1).toLowerCase() : '';
}

/** "12:40" in the phone's local time. */
export function formatTime(isoInstant) {
  const d = new Date(isoInstant);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

/**
 * Accepts what people type on an iPhone keyboard: "0,56", "0.56", " 12 ".
 * Returns a number, or null for empty / not a number.
 */
export function parseDecimal(text) {
  if (text == null) return null;
  const cleaned = String(text).trim().replace(',', '.');
  if (cleaned === '') return null;
  const n = Number(cleaned);
  return Number.isFinite(n) ? n : null;
}

/** Value per 100 g/ml scaled to the amount eaten. Display only: the backend does the stored math. */
export function scale(per100Value, amount) {
  if (per100Value == null || amount == null) return null;
  return (per100Value * amount) / 100;
}

/**
 * Serving size text from the label ("250 ml", "30g", "1 cup (240 ml)") -> amount in the label's unit,
 * or null if it is not in that unit. Used as the default "You had" amount.
 */
export function servingAmount(servingSize, unit) {
  if (!servingSize || !unit) return null;
  const match = String(servingSize).replace(',', '.').match(new RegExp(`(\\d+(?:\\.\\d+)?)\\s*${unit}\\b`, 'i'));
  if (!match) return null;
  const n = Number(match[1]);
  return n > 0 && n <= 5000 ? n : null;
}

/**
 * Ticks for the day timeline on the kcal card: the day is split into `slots` equal parts and
 * every entry adds its kcal to the slot of the time it was logged. Returns one height per slot.
 */
export function timelineTicks(entries, slots = 72, minHeight = 5, maxHeight = 30) {
  const sums = new Array(slots).fill(0);
  for (const e of entries) {
    const d = new Date(e.loggedAt);
    const fraction = (d.getHours() * 60 + d.getMinutes()) / (24 * 60);
    sums[Math.min(slots - 1, Math.floor(fraction * slots))] += e.kcal;
  }
  const biggest = Math.max(...sums);
  return sums.map((s) => ({
    logged: s > 0,
    // At least 12 px for any logged slot so a small snack is still visible next to a big meal.
    height: s > 0 ? Math.max(12, Math.round((s / biggest) * maxHeight)) : minHeight,
  }));
}
