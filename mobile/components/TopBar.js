import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Feather } from '@expo/vector-icons';
import { colors, TOUCH, type } from '../theme';

/** "‹ Cancel" on the left, an optional element (e.g. the ⓘ) on the right. Used by every result screen. */
export default function TopBar({ onCancel, label = 'Cancel', right }) {
  return (
    <View style={styles.topBar}>
      <Pressable onPress={onCancel} accessibilityRole="button" hitSlop={8} style={styles.cancel}>
        <Feather name="chevron-left" size={20} color={colors.muted} />
        <Text style={[type.body, { color: colors.muted }]}>{label}</Text>
      </Pressable>
      {right}
    </View>
  );
}

const styles = StyleSheet.create({
  topBar: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', minHeight: TOUCH },
  cancel: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: TOUCH },
});
