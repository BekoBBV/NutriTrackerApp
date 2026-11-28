import { Pressable, StyleSheet, Text } from 'react-native';
import { colors, radius, space, TOUCH } from '../theme';

/** A choice chip (meal choice, meal filter). Selected = white paper, others dark. */
export default function Chip({ label, selected, onPress }) {
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityState={{ selected }}
      hitSlop={{ top: 6, bottom: 6 }} // visual height 36, touch height 48
      style={({ pressed }) => [
        styles.chip,
        { backgroundColor: selected ? colors.paper : colors.surface, opacity: pressed ? 0.8 : 1 },
      ]}
    >
      <Text style={[styles.text, { color: selected ? colors.ink : colors.text }]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  chip: {
    minHeight: TOUCH - 8,
    paddingHorizontal: space.m + 2,
    borderRadius: radius.pill,
    justifyContent: 'center',
  },
  text: { fontSize: 13, fontWeight: '600' },
});
