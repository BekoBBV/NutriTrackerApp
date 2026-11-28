import { weekChart } from '../lib/week';

const day = (date, kcal, entries = 1, overGoal = false, proteinG = 50) => ({ date, kcal, proteinG, entries, overGoal });

const week = {
  from: '2026-11-22',
  to: '2026-11-28',
  goalKcal: 2000,
  days: [
    day('2026-11-22', 1800),
    day('2026-11-23', 1900),
    day('2026-11-24', 2600, 3, true),
    day('2026-11-25', 1700),
    day('2026-11-26', 0, 0),
    day('2026-11-27', 2300, 2, true),
    day('2026-11-28', 1240),
  ],
  averageProteinG: 74,
  loggedDays: 6,
};

describe('weekChart', () => {
  const chart = weekChart(week);

  it('colors each day by its status, today in white', () => {
    expect(chart.bars.map((b) => b.kind)).toEqual(['within', 'within', 'over', 'within', 'empty', 'over', 'today']);
  });

  it('uses local weekdays (2026-11-28 is a Saturday)', () => {
    expect(chart.bars.map((b) => b.letter).join('')).toBe('SMTWTFS');
    expect(chart.bars[6].name).toBe('Saturday');
  });

  it('averages only the days with food', () => {
    expect(chart.averageKcal).toBeCloseTo((1800 + 1900 + 2600 + 1700 + 2300 + 1240) / 6);
    expect(chart.daysOver).toBe(2);
  });

  it('scales to the biggest day so no bar overflows', () => {
    expect(Math.max(...chart.bars.map((b) => b.ratio))).toBeCloseTo(1);
    expect(chart.goalRatio).toBeCloseTo(2000 / 2600);
  });

  it('leaves room above the goal line on a light week', () => {
    const light = weekChart({ ...week, days: week.days.map((d) => ({ ...d, kcal: 500, overGoal: false })) });
    expect(light.goalRatio).toBeCloseTo(1 / 1.15);
  });

  it('has no average for an empty week', () => {
    const empty = weekChart({ ...week, loggedDays: 0, days: week.days.map((d) => ({ ...d, kcal: 0, entries: 0 })) });
    expect(empty.averageKcal).toBeNull();
  });
});
