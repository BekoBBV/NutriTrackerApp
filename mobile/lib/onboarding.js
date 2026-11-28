// Pure logic for onboarding / "Your body" (Phase 7c), unit-tested.
// Limits = the backend's ProfileDto.Body and the CHECKs in migration V4.

export const LIMITS = {
  age: [18, 100],
  heightCm: [120, 230],
  weightKg: [35, 300],
};

export const SEXES = [
  { value: 'MALE', label: 'Male' },
  { value: 'FEMALE', label: 'Female' },
];

// Same factors and words as GoalCalculator.ActivityLevel on the server.
// `short` fits a small tile in Settings → Your body.
export const ACTIVITIES = [
  { value: 'SEDENTARY', label: 'Mostly sitting', short: 'Sitting', note: 'Little or no exercise · × 1.2' },
  { value: 'LIGHT', label: 'Lightly active', short: 'Light', note: 'Exercise 1-3 days a week · × 1.375' },
  { value: 'MODERATE', label: 'Moderately active', short: 'Moderate', note: 'Exercise 3-5 days a week · × 1.55' },
  { value: 'ACTIVE', label: 'Very active', short: 'Active', note: 'Hard exercise 6-7 days a week · × 1.725' },
  { value: 'VERY_ACTIVE', label: 'Extremely active', short: 'Very active', note: 'Very hard exercise or a physical job · × 1.9' },
];

export const GOALS = [
  { value: 'LOSE', label: 'Lose weight', short: 'Lose', note: '− 500 kcal a day, about 0.5 kg a week' },
  { value: 'MAINTAIN', label: 'Keep my weight', short: 'Keep', note: 'Eat what you use' },
  { value: 'GAIN', label: 'Gain weight', short: 'Gain', note: '+ 300 kcal a day, slowly' },
];

/** Body data -> the six tiles in Settings: [value, label]. */
export function bodyTiles(body) {
  return [
    [body.sex === 'MALE' ? 'Male' : 'Female', 'Sex'],
    [String(body.age), 'Age'],
    [`${body.heightCm} cm`, 'Height'],
    [`${Math.round(body.weightKg * 10) / 10} kg`, 'Weight'],
    [ACTIVITIES.find((a) => a.value === body.activityLevel)?.short ?? '–', 'Activity'],
    [GOALS.find((g) => g.value === body.goalType)?.short ?? '–', 'Goal'],
  ];
}

const num = (text) => {
  const n = Number(String(text ?? '').trim().replace(',', '.'));
  return String(text ?? '').trim() === '' || !Number.isFinite(n) ? null : n;
};

/** Profile body (from the backend) -> text fields; empty form without body data. */
export function bodyToForm(body) {
  if (!body) return { sex: null, age: '', heightCm: '', weightKg: '', activityLevel: null, goalType: null };
  return {
    sex: body.sex,
    age: String(body.age),
    heightCm: String(body.heightCm),
    weightKg: String(body.weightKg),
    activityLevel: body.activityLevel,
    goalType: body.goalType,
  };
}

/** Problem with the "About you" step as a sentence, or null. */
export function aboutYouProblem(form) {
  if (!form.sex) return 'Choose male or female (the formula differs).';
  const age = num(form.age);
  if (age == null || !Number.isInteger(age) || age < LIMITS.age[0] || age > LIMITS.age[1]) {
    return `Age must be ${LIMITS.age[0]} to ${LIMITS.age[1]} (the formula is made for adults).`;
  }
  const height = num(form.heightCm);
  if (height == null || !Number.isInteger(height) || height < LIMITS.heightCm[0] || height > LIMITS.heightCm[1]) {
    return `Height must be ${LIMITS.heightCm[0]} to ${LIMITS.heightCm[1]} cm, in whole numbers.`;
  }
  const weight = num(form.weightKg);
  if (weight == null || weight < LIMITS.weightKg[0] || weight > LIMITS.weightKg[1]) {
    return `Weight must be ${LIMITS.weightKg[0]} to ${LIMITS.weightKg[1]} kg.`;
  }
  return null;
}

/** Text fields -> PUT /api/profile/body. Only call when the form is complete. */
export function formToBody(form) {
  return {
    sex: form.sex,
    age: num(form.age),
    heightCm: num(form.heightCm),
    weightKg: Math.round(num(form.weightKg) * 10) / 10,
    activityLevel: form.activityLevel,
    goalType: form.goalType,
  };
}
