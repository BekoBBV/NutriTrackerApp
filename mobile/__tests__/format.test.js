import {
  dayStatus,
  formatGrams,
  formatKcal,
  mealForTime,
  parseDecimal,
  remainingText,
  scale,
  servingAmount,
  timelineTicks,
} from '../lib/format';

describe('formatKcal', () => {
  it('rounds and groups thousands', () => {
    expect(formatKcal(1240.4)).toBe('1,240');
    expect(formatKcal(12345.6)).toBe('12,346');
    expect(formatKcal(44)).toBe('44');
    expect(formatKcal(0)).toBe('0');
  });
  it('shows a dash for missing values', () => {
    expect(formatKcal(null)).toBe('–');
    expect(formatKcal(Number.NaN)).toBe('–');
  });
});

describe('formatGrams', () => {
  it('keeps one decimal only below 10 g', () => {
    expect(formatGrams(4.26)).toBe('4.3 g');
    expect(formatGrams(82.4)).toBe('82 g');
    expect(formatGrams(250, 'ml')).toBe('250 ml');
  });
});

describe('dayStatus (kcal card color)', () => {
  it('is empty before anything is logged', () => {
    expect(dayStatus(0, 2000)).toBe('empty');
  });
  it('turns near at 90 % and over above the goal', () => {
    expect(dayStatus(1799, 2000)).toBe('within');
    expect(dayStatus(1800, 2000)).toBe('near');
    expect(dayStatus(2000, 2000)).toBe('near');
    expect(dayStatus(2001, 2000)).toBe('over');
  });
});

describe('remainingText', () => {
  it('invites the first scan on an empty day', () => {
    expect(remainingText(0, 2000)).toBe('Tap + to scan a label or a meal');
  });
  it('says what is left or how far over', () => {
    expect(remainingText(1240, 2000)).toBe('760 kcal left of 2,000');
    expect(remainingText(2240, 2000)).toBe('240 kcal over your 2,000 goal');
  });
});

describe('mealForTime (same windows as the backend MealType.forTime)', () => {
  const at = (h, m = 0) => new Date(2026, 10, 28, h, m);
  it('maps the clock to a meal', () => {
    expect(mealForTime(at(4, 59))).toBe('SNACK');
    expect(mealForTime(at(5))).toBe('BREAKFAST');
    expect(mealForTime(at(11))).toBe('LUNCH');
    expect(mealForTime(at(16))).toBe('DINNER');
    expect(mealForTime(at(22))).toBe('SNACK');
  });
});

describe('parseDecimal', () => {
  it('accepts the comma from a Bulgarian keyboard', () => {
    expect(parseDecimal('0,56')).toBe(0.56);
    expect(parseDecimal(' 12 ')).toBe(12);
  });
  it('returns null for empty or junk', () => {
    expect(parseDecimal('')).toBeNull();
    expect(parseDecimal('abc')).toBeNull();
    expect(parseDecimal(null)).toBeNull();
  });
});

describe('scale', () => {
  it('scales per-100 values to the amount eaten', () => {
    expect(scale(17.6, 250)).toBeCloseTo(44);
    expect(scale(null, 250)).toBeNull();
  });
});

describe('servingAmount', () => {
  it('reads the serving in the label unit', () => {
    expect(servingAmount('250 ml', 'ml')).toBe(250);
    expect(servingAmount('1 cup (240 ml)', 'ml')).toBe(240);
    expect(servingAmount('30g', 'g')).toBe(30);
  });
  it('ignores servings in another unit', () => {
    expect(servingAmount('250 ml', 'g')).toBeNull();
    expect(servingAmount(null, 'g')).toBeNull();
  });
});

describe('timelineTicks', () => {
  it('puts each entry in the slot of its local time', () => {
    const lunch = new Date(2026, 10, 28, 12, 40).toISOString();
    const ticks = timelineTicks([{ loggedAt: lunch, kcal: 600 }], 24);
    expect(ticks[12].logged).toBe(true);
    expect(ticks.filter((t) => t.logged)).toHaveLength(1);
  });
  it('keeps small snacks visible next to big meals', () => {
    const t = (h) => new Date(2026, 10, 28, h).toISOString();
    const ticks = timelineTicks([{ loggedAt: t(8), kcal: 20 }, { loggedAt: t(13), kcal: 900 }], 24);
    expect(ticks[8].height).toBeGreaterThanOrEqual(12);
    expect(ticks[13].height).toBe(30);
  });
});
