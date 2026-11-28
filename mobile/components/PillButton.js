import { ActivityIndicator, Pressable, StyleSheet, Text } from 'react-native';
import { colors, radius, space, TOUCH } from '../theme';

const VARIANTS = {
  primary: { bg: colors.lime, fg: colors.ink }, // the screen's main action, used once per screen
  secondary: { bg: colors.surface, fg: colors.text },
  paper: { bg: colors.paper, fg: colors.ink },
};

/** Rounded button. Press feedback is a small dim + shrink, nothing bouncy. */
export default function PillButton({ label, onPress, variant = 'primary', busy = false, disabled = false, style }) {
  const v = VARIANTS[variant];
  const inactive = disabled || busy;
  return (
    <Pressable
      onPress={onPress}
      disabled={inactive}
      accessibilityRole="button"
      accessibilityState={{ disabled: inactive, busy }}
      style={({ pressed }) => [
        styles.button,
        { backgroundColor: v.bg, opacity: disabled ? 0.4 : pressed ? 0.85 : 1 },
        pressed && { transform: [{ scale: 0.98 }] },
        style,
      ]}
    >
      {busy ? <ActivityIndicator color={v.fg} /> : <Text style={[styles.label, { color: v.fg }]}>{label}</Text>}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: {
    minHeight: TOUCH + 8,
    borderRadius: radius.pill,
    paddingHorizontal: space.xl,
    alignItems: 'center',
    justifyContent: 'center',
  },
  label: { fontSize: 16, fontWeight: '800' },
});
