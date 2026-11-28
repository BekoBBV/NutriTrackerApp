// Pure logic for the Week screen (unit-tested).

const LETTERS = ['S', 'M', 'T', 'W', 'T', 'F', 'S'];
const NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

/** "2026-11-28" -> local Date at midnight (not UTC, which could shift the weekday). */
function localDate(isoDate) {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(y, m - 1, d);
}

/**
 * Turns GET /api/log/week into what the chart draws.
 * - kind: 'empty' (nothing logged), 'today' (day not finished: white), 'over' (orange), 'within' (lime)
 * - ratio: bar height as a share of the chart; the scale leaves room above the goal line
 */
export function weekChart(week) {
  const logged = week.days.filter((d) => d.entries > 0);
  const biggest = Math.max(0, ...week.days.map((d) => d.kcal));
  const scaleMax = Math.max(week.goalKcal * 1.15, biggest);

  const bars = week.days.map((d) => {
    const date = localDate(d.date);
    const kind = d.entries === 0 ? 'empty' : d.date === week.to ? 'today' : d.overGoal ? 'over' : 'within';
    return {
      date: d.date,
      letter: LETTERS[date.getDay()],
      name: NAMES[date.getDay()],
      kcal: d.kcal,
      proteinG: d.proteinG,
      kind,
      ratio: d.entries === 0 ? 0 : d.kcal / scaleMax,
    };
  });

  return {
    bars,
    goalRatio: week.goalKcal / scaleMax,
    averageKcal: logged.length ? logged.reduce((s, d) => s + d.kcal, 0) / logged.length : null,
    daysOver: week.days.filter((d) => d.overGoal).length,
    loggedDays: week.loggedDays,
  };
}
