import { blankItem, cleanDescription, firstProblem, itemsFromScan, toCalculateItems, toLogEntries } from '../lib/meal';

const scan = {
  models: { vision: '@cf/google/gemma-4-26b-a4b-it', text: '@cf/mistralai/mistral-small-3.1-24b-instruct' },
  items: [
    { detectedName: 'white rice', searchTerm: 'rice white cooked', estimatedGrams: 200, usdaFdcId: 2708408, usdaDescription: 'Rice, white, cooked', matchedBy: 'ai' },
    { detectedName: 'zucchini', searchTerm: 'squash zucchini cooked', estimatedGrams: 80, usdaFdcId: null, usdaDescription: null, matchedBy: null },
  ],
};

describe('itemsFromScan', () => {
  it('shows the friendly name and keeps the AI pick', () => {
    const [rice] = itemsFromScan(scan);
    expect(rice.name).toBe('White rice');
    expect(rice.grams).toBe('200');
    expect(rice.usdaFdcId).toBe(2708408);
    expect(rice.edited).toBe(false);
  });
});

describe('toCalculateItems', () => {
  it("sends the AI's pick with pickedFor while the food is unchanged", () => {
    const [rice, zucchini] = toCalculateItems(itemsFromScan(scan));
    expect(rice).toEqual({ name: 'rice white cooked', grams: 200, usdaFdcId: 2708408, pickedFor: 'rice white cooked' });
    // No pick: the backend searches by the search term.
    expect(zucchini).toEqual({ name: 'squash zucchini cooked', grams: 80 });
  });

  it('drops the old pick once the user renames the food', () => {
    const [rice] = itemsFromScan(scan);
    const renamed = { ...rice, name: 'Brown rice ', edited: true, grams: '150,5' };
    expect(toCalculateItems([renamed])).toEqual([{ name: 'Brown rice', grams: 150.5 }]);
  });
});

describe('firstProblem', () => {
  it('accepts a normal meal', () => {
    expect(firstProblem(itemsFromScan(scan))).toBeNull();
  });
  it('names the problem', () => {
    expect(firstProblem([])).toBe('Add at least one food.');
    expect(firstProblem([blankItem()])).toBe('Every food needs a name.');
    expect(firstProblem([{ ...blankItem(), name: 'Rice', grams: '0' }])).toBe('Grams for Rice must be 1 to 5000.');
    expect(firstProblem([{ ...blankItem(), name: 'Rice', grams: 'lots' }])).toContain('must be 1 to 5000');
  });
});

describe('toLogEntries', () => {
  it('builds one MEAL_PHOTO entry per found food and skips the rest', () => {
    const items = itemsFromScan(scan);
    const per100 = { kcal: 129, proteinG: 2.7, carbsG: 28, fatG: 0.3, sugarG: null };
    const calc = { items: [{ found: true, grams: 200, usdaFdcId: 2708408, per100 }, { found: false, grams: 80 }] };

    const entries = toLogEntries(items, calc, { mealType: 'LUNCH', aiModel: scan.models.vision });

    expect(entries).toHaveLength(1);
    expect(entries[0].key).toBe(items[0].key);
    expect(entries[0].entry).toEqual({
      name: 'White rice',
      brand: null,
      barcode: null,
      source: 'MEAL_PHOTO',
      aiModel: '@cf/google/gemma-4-26b-a4b-it',
      usdaFdcId: 2708408,
      mealType: 'LUNCH',
      amount: 200,
      unit: 'g',
      per100,
    });
  });
});

describe('typed description (Phase 6)', () => {
  it('logs TEXT entries with the text model', () => {
    const items = itemsFromScan({ items: [{ detectedName: 'egg', searchTerm: 'egg boiled', estimatedGrams: 100, usdaFdcId: 1 }] });
    const calc = { items: [{ found: true, grams: 100, usdaFdcId: 1, per100: { kcal: 155 } }] };

    const [{ entry }] = toLogEntries(items, calc, { mealType: 'BREAKFAST', aiModel: scan.models.text, source: 'TEXT' });

    expect(entry.source).toBe('TEXT');
    expect(entry.aiModel).toBe('@cf/mistralai/mistral-small-3.1-24b-instruct');
    expect(entry.name).toBe('Egg');
  });

  it('turns line breaks into spaces and cuts at 300 characters', () => {
    expect(cleanDescription('two eggs\nand   a banana\t ')).toBe('two eggs and a banana');
    expect(cleanDescription('x'.repeat(400))).toHaveLength(300);
    expect(cleanDescription(null)).toBe('');
  });
});
