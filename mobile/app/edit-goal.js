import { useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import * as Haptics from 'expo-haptics';
import { Feather } from '@expo/vector-icons';
import * as api from '../api';
import PillButton from '../components/PillButton';
import { colors, radius, space, TOUCH, type } from '../theme';
import { GOAL_KINDS, goalProblem, parseGoal, stepGoal } from '../lib/goals';

/**
 * "Edit" sheet for the kcal or water goal (design B1 step 2): − / + in round steps, typing still
 * works. Settings passes both current goals, because PUT /api/profile always takes the kcal goal;
 * the server decides from the number whether it is the user's own goal (ProfileService.updateGoals).
 */
export default function EditGoalSheet() {
  const params = useLocalSearchParams();
  const kind = params.kind === 'water' ? 'water' : 'kcal';
  const limits = GOAL_KINDS[kind];
  const accent = kind === 'water' ? colors.water : colors.lime;
  const currentKcal = parseGoal(params.kcal);
  const currentWater = parseGoal(params.water);
  const start = kind === 'water' ? currentWater : currentKcal;

  const [text, setText] = useState(start != null ? String(start) : '');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  const value = parseGoal(text);
  const problem = goalProblem(value, kind);

  const step = (direction) => {
    setText(String(stepGoal(value, direction, kind)));
    setError(null);
    Haptics.selectionAsync();
  };

  const save = async () => {
    setSaving(true);
    setError(null);
    try {
      await api.updateProfile(kind === 'kcal' ? value : currentKcal, kind === 'water' ? value : currentWater);
      router.back(); // Settings reloads the profile when it is shown again
    } catch (e) {
      setError(e.message);
      setSaving(false);
    }
  };

  return (
    <View style={styles.sheet}>
      <Text style={[type.title, { color: colors.text, fontSize: 28 }]}>{limits.title}</Text>

      <View style={styles.stepper}>
        <StepButton icon="minus" label={`${limits.step} ${limits.unit} less`} onPress={() => step(-1)} />
        <View style={styles.valueBox}>
          <TextInput
            value={text}
            onChangeText={(t) => {
              setText(t.replace(/[^0-9]/g, ''));
              setError(null);
            }}
            keyboardType="number-pad"
            maxLength={4}
            style={[type.display, styles.input, { color: accent }]}
            accessibilityLabel={`${limits.title} in ${limits.unit}`}
          />
          <Text style={[type.bodyStrong, { color: colors.text }]}>{limits.unit} a day</Text>
        </View>
        <StepButton icon="plus" label={`${limits.step} ${limits.unit} more`} onPress={() => step(1)} />
      </View>

      <Text style={[type.small, styles.hint, { color: problem ? colors.danger : colors.muted }]}>
        {problem ?? `− and + change it by ${limits.step} ${limits.unit}. You can also type a number.`}
      </Text>
      {error ? <Text style={[type.small, styles.hint, { color: colors.danger }]}>{error}</Text> : null}

      <View style={styles.buttons}>
        <PillButton label="Cancel" variant="secondary" onPress={() => router.back()} style={styles.button} />
        <PillButton
          label="Save"
          onPress={save}
          busy={saving}
          disabled={!!problem || value === start}
          style={styles.button}
        />
      </View>
    </View>
  );
}

function StepButton({ icon, label, onPress }) {
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityLabel={label}
      style={({ pressed }) => [styles.stepButton, pressed && { opacity: 0.7 }]}
    >
      <Feather name={icon} size={24} color={colors.text} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  sheet: { padding: space.xl, paddingBottom: space.xxl + space.l, gap: space.l, backgroundColor: colors.card },
  stepper: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: space.s },
  valueBox: { flex: 1, alignItems: 'center' },
  input: { textAlign: 'center', padding: 0, minWidth: 160 },
  stepButton: {
    width: TOUCH + 12,
    height: TOUCH + 12,
    borderRadius: radius.pill,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  hint: { textAlign: 'center' },
  buttons: { flexDirection: 'row', gap: space.s },
  button: { flex: 1 },
});
