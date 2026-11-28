import { entryProblems, formToPer100, per100ToForm } from '../lib/per100';
import { defaultAmount, isBarcode, manualEntry, productEntry } from '../lib/product';

// Shaped like GET /api/products/90162602 (Red Bull, real Open Food Facts data with the kcal typo).
const redBull = {
  barcode: '90162602',
  name: 'Red Bull Energy Drink',
  brand: 'Red Bull',
  per100Unit: 'ml',
  per100: { kcal: 463, proteinG: 0, carbsG: 11, fatG: 0, sugarG: 11 },
  energyKj: 194,
  suggestedKcal: 46.4,
  servings: [{ label: '1 serving (250 ml)', amount: 250 }, { label: '100 ml', amount: 100 }],
  warnings: ['… probably a typo …'],
  source: 'Open Food Facts',
};

describe('isBarcode', () => {
  it('accepts 8 to 14 digits only', () => {
    expect(isBarcode('90162602')).toBe(true);
    expect(isBarcode('4006381333931')).toBe(true);
    expect(isBarcode('1234567')).toBe(false);
    expect(isBarcode('123456789012345')).toBe(false);
    expect(isBarcode('9016260a')).toBe(false);
    expect(isBarcode(null)).toBe(false);
  });
});

describe('barcode product', () => {
  it('starts with the product serving', () => {
    expect(defaultAmount(redBull)).toBe('250');
    expect(defaultAmount({ ...redBull, servings: [] })).toBe('100');
  });

  it('logs a BARCODE entry with what the user confirmed (e.g. the corrected kcal)', () => {
    const form = { name: 'Red Bull Energy Drink ', ...per100ToForm(redBull.per100), kcal: '46.4' };

    expect(productEntry(redBull, form, { mealType: 'SNACK', amount: 250 })).toEqual({
      name: 'Red Bull Energy Drink',
      brand: 'Red Bull',
      barcode: '90162602',
      source: 'BARCODE',
      aiModel: null,
      usdaFdcId: null,
      mealType: 'SNACK',
      amount: 250,
      unit: 'ml',
      per100: { kcal: 46.4, proteinG: 0, carbsG: 11, fatG: 0, sugarG: 11 },
    });
  });

  it('blocks the typo value at the backend limit only when it is impossible', () => {
    // 463 kcal per 100 ml is wrong but possible (< 950), so only the suggestion protects the user.
    const form = { name: 'Red Bull', ...per100ToForm(redBull.per100), amount: '250' };
    expect(entryProblems(form, 'ml')).toEqual([]);
    expect(entryProblems({ ...form, kcal: '4630' }, 'ml')[0]).toContain('0 to 950');
  });
});

describe('per100 form', () => {
  it('keeps unknown values unknown instead of 0', () => {
    expect(formToPer100(per100ToForm({ kcal: 50, proteinG: null, carbsG: 4.26, fatG: 0, sugarG: undefined }))).toEqual({
      kcal: 50,
      proteinG: null,
      carbsG: 4.26,
      fatG: 0,
      sugarG: null,
    });
  });

  it('names the first problem', () => {
    const ok = { name: 'Juice', kcal: '17,6', fatG: '0', carbsG: '4', sugarG: '4', proteinG: '0,5', amount: '250' };
    expect(entryProblems(ok, 'ml')).toEqual([]);
    expect(entryProblems({ ...ok, name: ' ' }, 'ml')[0]).toBe('Enter a name for this food.');
    expect(entryProblems({ ...ok, sugarG: '5' }, 'ml')[0]).toBe('Sugars cannot be more than carbohydrate.');
    expect(entryProblems({ ...ok, amount: '0' }, 'ml')[0]).toBe('Amount must be 1 to 5000 ml.');
  });
});

describe('manual USDA entry', () => {
  it('cuts a very long USDA description to the 200-character name limit', () => {
    const food = { fdcId: 1, description: 'x'.repeat(250), dataType: 'Survey (FNDDS)', per100: { kcal: 100 } };
    expect(manualEntry(food, { mealType: 'LUNCH', amount: 100 }).name).toHaveLength(200);
  });

  it('logs a MANUAL entry with the USDA id and values', () => {
    const food = { fdcId: 173904, description: 'Cereals, oats, dry', dataType: 'SR Legacy', per100: { kcal: 379 } };
    expect(manualEntry(food, { mealType: 'BREAKFAST', amount: 40 })).toMatchObject({
      name: 'Cereals, oats, dry',
      source: 'MANUAL',
      usdaFdcId: 173904,
      amount: 40,
      unit: 'g',
      per100: { kcal: 379 },
    });
  });
});
