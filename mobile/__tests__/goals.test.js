import { goalProblem, parseGoal, stepGoal } from '../lib/goals';

describe('stepGoal', () => {
  it('moves by 50 kcal and 250 ml', () => {
    expect(stepGoal(2200, 1, 'kcal')).toBe(2250);
    expect(stepGoal(2200, -1, 'kcal')).toBe(2150);
    expect(stepGoal(2500, 1, 'water')).toBe(2750);
  });

  it('snaps an uneven value to the next round step', () => {
    expect(stepGoal(2237, 1, 'kcal')).toBe(2250);
    expect(stepGoal(2237, -1, 'kcal')).toBe(2200);
  });

  it('stays within the limits', () => {
    expect(stepGoal(800, -1, 'kcal')).toBe(800);
    expect(stepGoal(6000, 1, 'kcal')).toBe(6000);
    expect(stepGoal(300, 1, 'water')).toBe(500);
  });

  it('starts an empty field at the lower limit', () => {
    expect(stepGoal(null, 1, 'kcal')).toBe(800);
  });
});

describe('goalProblem', () => {
  it('accepts the limits and rejects outside them', () => {
    expect(goalProblem(800, 'kcal')).toBeNull();
    expect(goalProblem(6000, 'kcal')).toBeNull();
    expect(goalProblem(799, 'kcal')).toBe('Enter a goal between 800 and 6,000 kcal');
    expect(goalProblem(null, 'water')).toBe('Enter a goal between 500 and 6,000 ml');
  });
});

describe('parseGoal', () => {
  it('keeps only digits', () => {
    expect(parseGoal('2,250')).toBe(2250);
    expect(parseGoal('')).toBeNull();
  });
});
