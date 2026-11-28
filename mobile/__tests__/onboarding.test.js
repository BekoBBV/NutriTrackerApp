import { aboutYouProblem, ACTIVITIES, bodyToForm, formToBody } from '../lib/onboarding';

const complete = { sex: 'MALE', age: '25', heightCm: '180', weightKg: '75,5', activityLevel: 'MODERATE', goalType: 'LOSE' };

describe('onboarding form', () => {
  it('accepts a complete adult and sends numbers', () => {
    expect(aboutYouProblem(complete)).toBeNull();
    expect(formToBody(complete)).toEqual({
      sex: 'MALE', age: 25, heightCm: 180, weightKg: 75.5, activityLevel: 'MODERATE', goalType: 'LOSE',
    });
  });

  it('uses the same limits as the backend (V4 CHECKs)', () => {
    expect(aboutYouProblem({ ...complete, sex: null })).toContain('male or female');
    expect(aboutYouProblem({ ...complete, age: '17' })).toContain('18 to 100');
    expect(aboutYouProblem({ ...complete, age: '25.5' })).toContain('18 to 100');
    expect(aboutYouProblem({ ...complete, heightCm: '1.80' })).toContain('120 to 230');
    expect(aboutYouProblem({ ...complete, weightKg: '20' })).toContain('35 to 300');
    expect(aboutYouProblem({ ...complete, weightKg: '' })).toContain('35 to 300');
  });

  it('starts empty without body data and prefilled with it', () => {
    expect(bodyToForm(null).sex).toBeNull();
    expect(bodyToForm(formToBody(complete))).toEqual({ ...complete, weightKg: '75.5' });
  });

  it('lists the same five activity factors as GoalCalculator', () => {
    expect(ACTIVITIES.map((a) => a.value)).toEqual(['SEDENTARY', 'LIGHT', 'MODERATE', 'ACTIVE', 'VERY_ACTIVE']);
  });
});
