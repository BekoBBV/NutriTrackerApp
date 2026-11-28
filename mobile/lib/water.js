// Pure logic for the water card (unit-tested).

export const ML_PER_DOT = 250; // one dot = one glass (design: water dot grid, each dot = 250 ml)
const MAX_DOTS = 24; // a 6 l goal would be 24 dots: still fits on one card

/**
 * Dots for the grid: one per 250 ml of the goal; filled ones for what was drunk.
 * Drinking more than the goal adds no dots, the number says it instead.
 */
export function waterDots(totalMl, goalMl) {
  const count = Math.min(MAX_DOTS, Math.max(1, Math.round(goalMl / ML_PER_DOT)));
  const filled = Math.min(count, Math.floor(Math.max(0, totalMl) / ML_PER_DOT));
  return Array.from({ length: count }, (_, i) => i < filled);
}

/** "750 of 2,000 ml" / "2,250 ml, goal reached" */
export function waterLine(totalMl, goalMl) {
  const fmt = (n) => String(Math.round(n)).replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  return totalMl >= goalMl ? `${fmt(totalMl)} ml, goal reached` : `${fmt(totalMl)} of ${fmt(goalMl)} ml`;
}
