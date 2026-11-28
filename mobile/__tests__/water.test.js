import { waterDots, waterLine } from '../lib/water';

describe('waterDots', () => {
  it('has one dot per 250 ml of the goal and fills what was drunk', () => {
    const dots = waterDots(750, 2000);
    expect(dots).toHaveLength(8);
    expect(dots.filter(Boolean)).toHaveLength(3);
  });

  it('never fills more dots than the goal has and stays on one card', () => {
    expect(waterDots(5000, 2000).filter(Boolean)).toHaveLength(8);
    expect(waterDots(0, 6000)).toHaveLength(24);
    expect(waterDots(0, 100)).toHaveLength(1);
  });

  it('counts only full glasses', () => {
    expect(waterDots(499, 2000).filter(Boolean)).toHaveLength(1);
  });
});

describe('waterLine', () => {
  it('says what is left or that the goal is reached', () => {
    expect(waterLine(750, 2000)).toBe('750 of 2,000 ml');
    expect(waterLine(2250, 2000)).toBe('2,250 ml, goal reached');
  });
});
