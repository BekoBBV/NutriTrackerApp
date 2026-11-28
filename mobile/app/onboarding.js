import { useEffect, useState } from 'react';
import { KeyboardAvoidingView, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';
import { Feather } from '@expo/vector-icons';
import * as api from '../api';
import Chip from '../components/Chip';
import PillButton from '../components/PillButton';
import { ErrorBox, Loading } from '../components/ScreenState';
import { colors, radius, space, TOUCH, type } from '../theme';
import { formatKcal } from '../lib/format';
import { aboutYouProblem, ACTIVITIES, bodyToForm, formToBody, GOALS, SEXES } from '../lib/onboarding';

const GOAL_MIN = 800;
const GOAL_MAX = 6000;

/**
 * Calculated goal (Phase 7c). Shown once on first launch (Skip keeps the current goal), and from
 * Settings with ?edit=1. Steps: about you -> activity -> goal -> result with the explained math.
 */
export default function OnboardingScreen() {
  const insets = useSafeAreaInsets();
  const { edit } = useLocalSearchParams();
  const editing = edit === '1';
  const [step, setStep] = useState(0);
  const [form, setForm] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [result, setResult] = useState(null); // profile after saving the body data
  const [goalText, setGoalText] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    api.getProfile()
      .then((p) => setForm(bodyToForm(p.body)))
      .catch((e) => setLoadError(e));
  }, []);

  const set = (key, value) => {
    setForm((f) => ({ ...f, [key]: value }));
    setError(null);
  };
  const close = () => (router.canGoBack() ? router.back() : router.replace('/'));

  const skip = async () => {
    setBusy(true);
    try {
      await api.skipOnboarding();
      close();
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  };

  const calculate = async () => {
    setBusy(true);
    setError(null);
    try {
      const profile = await api.saveBody(formToBody(form));
      setResult(profile);
      setGoalText(String(profile.dailyKcalGoal));
      setStep(3);
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  const finish = async () => {
    const goal = Number.parseInt(goalText, 10);
    setBusy(true);
    try {
      // Only a changed number marks the goal as "set by you" (the backend decides that).
      if (goal !== result.dailyKcalGoal) await api.updateProfile(goal);
      close();
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  };

  if (!form) {
    return (
      <View style={[styles.screen, { paddingTop: insets.top + space.xl }]}>
        {loadError ? <ErrorBox error={loadError} onRetry={() => router.replace(editing ? '/onboarding?edit=1' : '/onboarding')} /> : <Loading />}
        {loadError && !editing ? <PillButton label="Skip for now" variant="secondary" onPress={close} /> : null}
      </View>
    );
  }

  const aboutProblem = aboutYouProblem(form);
  const goal = Number.parseInt(goalText, 10);
  const goalValid = Number.isInteger(goal) && goal >= GOAL_MIN && goal <= GOAL_MAX;

  // ---- What each step shows and what its button does ----
  const steps = [
    {
      title: 'About you',
      lead: 'Your daily goal is calculated from these, with the Mifflin–St Jeor formula.',
      body: (
        <>
          <View style={styles.chips}>
            {SEXES.map((s) => (
              <Chip key={s.value} label={s.label} selected={form.sex === s.value} onPress={() => set('sex', s.value)} />
            ))}
          </View>
          <NumberRow label="Age" unit="years" value={form.age} onChange={(t) => set('age', t)} />
          <NumberRow label="Height" unit="cm" value={form.heightCm} onChange={(t) => set('heightCm', t)} />
          <NumberRow label="Weight" unit="kg" value={form.weightKg} onChange={(t) => set('weightKg', t)} decimal />
        </>
      ),
      problem: aboutProblem,
      next: () => setStep(1),
      nextLabel: 'Next',
    },
    {
      title: 'How active are you?',
      lead: 'Your resting energy is multiplied by this factor.',
      body: ACTIVITIES.map((a) => (
        <Option key={a.value} label={a.label} note={a.note} selected={form.activityLevel === a.value} onPress={() => set('activityLevel', a.value)} />
      )),
      problem: form.activityLevel ? null : 'Choose the one closest to a normal week.',
      next: () => setStep(2),
      nextLabel: 'Next',
    },
    {
      title: 'Your goal',
      lead: 'A moderate change you can keep up.',
      body: GOALS.map((g) => (
        <Option key={g.value} label={g.label} note={g.note} selected={form.goalType === g.value} onPress={() => set('goalType', g.value)} />
      )),
      problem: form.goalType ? null : 'Choose a goal.',
      next: calculate,
      nextLabel: 'Calculate my goal',
    },
    {
      title: 'Your daily goal',
      lead: 'You can change the number. Then it counts as your own goal and new body data won\'t overwrite it.',
      body: result ? (
        <>
          <View style={styles.resultCard}>
            <TextInput
              value={goalText}
              onChangeText={(t) => setGoalText(t.replace(/[^0-9]/g, ''))}
              keyboardType="number-pad"
              maxLength={4}
              style={[type.hero, styles.goalInput]}
              accessibilityLabel="Daily kcal goal"
            />
            <Text style={[type.bodyStrong, { color: colors.ink, textAlign: 'center' }]}>kcal a day</Text>
            {result.goalOverridden ? (
              <Text style={[type.small, { color: colors.ink, textAlign: 'center' }]}>
                Your own goal. Calculated: {formatKcal(result.calculation.suggestedKcal)} kcal
              </Text>
            ) : null}
          </View>
          <View style={styles.paper}>
            <Text style={[type.smallStrong, { color: colors.body }]}>How it’s calculated</Text>
            {result.calculation.steps.map((line) => (
              <Text key={line} style={[type.small, { color: colors.text }]}>
                {line}
              </Text>
            ))}
            <Text style={[type.caption, { color: colors.muted }]}>
              Water goal set to {formatKcal(result.dailyWaterGoalMl)} ml. Both can be changed in Settings.
            </Text>
          </View>
        </>
      ) : null,
      problem: goalValid ? null : `Enter a goal between ${GOAL_MIN} and ${GOAL_MAX} kcal.`,
      next: finish,
      nextLabel: editing ? 'Save' : 'Start',
    },
  ];
  const current = steps[step];

  return (
    <KeyboardAvoidingView behavior="padding" style={[styles.screen, { paddingTop: insets.top + space.s }]}>
      <View style={styles.topBar}>
        {step > 0 && step < 3 ? (
          <Pressable onPress={() => setStep(step - 1)} accessibilityRole="button" hitSlop={8} style={styles.topButton}>
            <Feather name="chevron-left" size={20} color={colors.muted} />
            <Text style={[type.body, { color: colors.muted }]}>Back</Text>
          </Pressable>
        ) : editing && step === 0 ? (
          <Pressable onPress={close} accessibilityRole="button" hitSlop={8} style={styles.topButton}>
            <Feather name="chevron-left" size={20} color={colors.muted} />
            <Text style={[type.body, { color: colors.muted }]}>Cancel</Text>
          </Pressable>
        ) : (
          <View />
        )}
        {/* A real sequence, so a step count helps here. */}
        <Text style={[type.caption, { color: colors.muted }]}>{step < 3 ? `${step + 1} of 3` : ''}</Text>
        {!editing && step < 3 ? (
          <Pressable onPress={skip} disabled={busy} accessibilityRole="button" hitSlop={8} style={styles.topButton}>
            <Text style={[type.body, { color: colors.muted }]}>Skip</Text>
          </Pressable>
        ) : (
          <View style={{ width: 40 }} />
        )}
      </View>

      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <Text style={[type.title, { color: colors.text }]}>{current.title}</Text>
        <Text style={[type.small, { color: colors.muted }]}>{current.lead}</Text>
        {current.body}
        {error ? <Text style={[type.small, { color: colors.danger }]}>{error}</Text> : null}
      </ScrollView>

      <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
        {current.problem && step === 0 && (form.age || form.heightCm || form.weightKg) ? (
          <Text style={[type.small, { color: colors.muted }]}>{current.problem}</Text>
        ) : null}
        <PillButton label={current.nextLabel} onPress={current.next} busy={busy} disabled={!!current.problem} />
      </View>
    </KeyboardAvoidingView>
  );
}

function NumberRow({ label, unit, value, onChange, decimal }) {
  return (
    <View style={styles.numberRow}>
      <Text style={[type.body, { color: colors.text }]}>{label}</Text>
      <View style={styles.numberBox}>
        <TextInput
          value={value}
          onChangeText={onChange}
          keyboardType={decimal ? 'decimal-pad' : 'number-pad'}
          maxLength={5}
          placeholder="–"
          placeholderTextColor={colors.muted}
          style={[type.figure, styles.numberInput]}
          accessibilityLabel={`${label} in ${unit}`}
        />
        <Text style={[type.small, { color: colors.muted, width: 40 }]}>{unit}</Text>
      </View>
    </View>
  );
}

/** A choice row: lavender outline and check when selected (body topic color), dark otherwise. */
function Option({ label, note, selected, onPress }) {
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="radio"
      accessibilityState={{ selected }}
      style={({ pressed }) => [styles.option, { backgroundColor: selected ? colors.surface : colors.card, borderColor: selected ? colors.body : 'transparent' }, pressed && { opacity: 0.85 }]}
    >
      <View style={{ flex: 1 }}>
        <Text style={[type.bodyStrong, { color: colors.text }]}>{label}</Text>
        <Text style={[type.small, { color: colors.muted }]}>{note}</Text>
      </View>
      {selected ? <Feather name="check" size={20} color={colors.body} /> : null}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  topBar: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingHorizontal: space.l, minHeight: TOUCH },
  topButton: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: TOUCH },
  content: { paddingHorizontal: space.l, paddingBottom: space.xl, gap: space.m },
  chips: { flexDirection: 'row', gap: space.s, marginTop: space.s },
  numberRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    backgroundColor: colors.card,
    borderRadius: radius.input,
    paddingHorizontal: space.l,
    minHeight: TOUCH + 12,
  },
  numberBox: { flexDirection: 'row', alignItems: 'baseline', gap: space.s },
  numberInput: { color: colors.text, minWidth: 70, textAlign: 'right', padding: 0 },
  option: { flexDirection: 'row', alignItems: 'center', gap: space.m, borderRadius: radius.label, borderWidth: 2, padding: space.l, minHeight: TOUCH + 16 },
  resultCard: { backgroundColor: colors.lime, borderRadius: radius.hero, paddingVertical: space.xl },
  goalInput: { color: colors.ink, textAlign: 'center', padding: 0 },
  paper: { backgroundColor: colors.card, borderRadius: radius.card, padding: space.l + 2, gap: space.s },
  footer: { paddingHorizontal: space.l, paddingTop: space.s, gap: space.s },
});
