// Pure logic for the Edit goal sheet (design B1 step 2), unit-tested.
// Limits = the backend's ProfileDto.Goals (800-6000 kcal) and the CHECK in V3 (500-6000 ml).
import { formatKcal } from './format';

export const GOAL_KINDS = {
  kcal: { title: 'Daily goal', unit: 'kcal', min: 800, max: 6000, step: 50 },
  water: { title: 'Water goal', unit: 'ml', min: 500, max: 6000, step: 250 },
};

// Same thousands format as everywhere else ("6,000"), independent of the phone's language.
const fmt = formatKcal;

/** Typed text -> whole number, or null if it isn't one. */
export function parseGoal(text) {
  const digits = String(text ?? '').replace(/[^0-9]/g, '');
  return digits === '' ? null : Number.parseInt(digits, 10);
}

/** Problem with a goal as a sentence, or null when it can be saved. */
export function goalProblem(value, kind) {
  const { min, max, unit } = GOAL_KINDS[kind];
  if (value == null || value < min || value > max) return `Enter a goal between ${fmt(min)} and ${fmt(max)} ${unit}`;
  return null;
}

/**
 * The value after one tap on − or +: to the next round step (2,237 + → 2,250, − → 2,200),
 * then kept within the limits. An empty field starts from the lower limit.
 */
export function stepGoal(value, direction, kind) {
  const { min, max, step } = GOAL_KINDS[kind];
  if (value == null) return min;
  const next = direction > 0 ? Math.floor(value / step) * step + step : Math.ceil(value / step) * step - step;
  return Math.min(max, Math.max(min, next));
}
