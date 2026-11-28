import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import * as Haptics from 'expo-haptics';
import { Feather } from '@expo/vector-icons';
import Chip from './Chip';
import { colors, space, TOUCH, type } from '../theme';
import { parseDecimal } from '../lib/format';
import { MAX_AMOUNT } from '../lib/per100';

const STEP = 10;

/**
 * "You had  [-] 250 ml [+]" with optional preset chips ("1 serving (250 ml)", "100 ml").
 * @param value    amount as text (so the user can type freely)
 * @param presets  [{ label, amount }]
 */
export default function AmountPicker({ value, onChange, unit, presets = [] }) {
  const amount = parseDecimal(value);
  const step = (delta) => {
    const next = Math.min(MAX_AMOUNT, Math.max(STEP, Math.round(((amount ?? 0) + delta) / STEP) * STEP));
    onChange(String(next));
    Haptics.selectionAsync();
  };

  return (
    <View style={{ gap: space.m }}>
      <View style={styles.row}>
        <Text style={[type.small, { color: colors.muted }]}>You had</Text>
        <View style={styles.stepper}>
          <StepButton icon="minus" onPress={() => step(-STEP)} label="Less" />
          <TextInput
            value={value}
            onChangeText={onChange}
            keyboardType="decimal-pad"
            style={[type.figure, styles.input]}
            accessibilityLabel={`Amount in ${unit}`}
          />
          <Text style={[type.bodyStrong, { color: colors.text }]}>{unit}</Text>
          <StepButton icon="plus" onPress={() => step(STEP)} label="More" />
        </View>
      </View>
      {presets.length ? (
        <View style={styles.presets}>
          {presets.map((p) => (
            <Chip key={p.label} label={p.label} selected={amount === p.amount} onPress={() => onChange(String(p.amount))} />
          ))}
        </View>
      ) : null}
    </View>
  );
}

function StepButton({ icon, onPress, label }) {
  return (
    <Pressable onPress={onPress} accessibilityRole="button" accessibilityLabel={label} style={styles.step}>
      <Feather name={icon} size={18} color={colors.text} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  stepper: { flexDirection: 'row', alignItems: 'center', gap: space.s },
  step: {
    width: TOUCH,
    height: TOUCH,
    borderRadius: TOUCH / 2,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  input: { color: colors.text, minWidth: 64, textAlign: 'right', padding: 0 },
  presets: { flexDirection: 'row', flexWrap: 'wrap', gap: space.s },
});
