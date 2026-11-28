import { useState } from 'react';
import { Modal, Pressable, StyleSheet, Text, View } from 'react-native';
import { Feather } from '@expo/vector-icons';
import { colors, radius, space, TOUCH, type } from '../theme';

/**
 * The small ⓘ on result screens (Berk's choice: model info hidden until tapped).
 * `lines` come from the backend response, so it always names the model that really answered.
 * At the defense: tap it to show which Cloudflare models were used.
 */
export default function InfoButton({ title, lines, color = colors.muted }) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <Pressable
        onPress={() => setOpen(true)}
        accessibilityRole="button"
        accessibilityLabel="Which AI models were used"
        style={styles.button}
      >
        <Feather name="info" size={20} color={color} />
      </Pressable>
      <Modal visible={open} transparent animationType="fade" onRequestClose={() => setOpen(false)}>
        <Pressable style={styles.backdrop} onPress={() => setOpen(false)} accessibilityLabel="Close">
          <View style={styles.sheet}>
            <Text style={[type.bodyStrong, { color: colors.ink }]}>{title}</Text>
            {lines.map((line) => (
              <Text key={line} style={[type.small, { color: colors.paperMuted }]}>
                {line}
              </Text>
            ))}
          </View>
        </Pressable>
      </Modal>
    </>
  );
}

const styles = StyleSheet.create({
  button: { width: TOUCH, height: TOUCH, alignItems: 'center', justifyContent: 'center' },
  backdrop: { flex: 1, backgroundColor: 'rgba(0,0,0,0.6)', justifyContent: 'center', padding: space.xl },
  sheet: { backgroundColor: colors.paper, borderRadius: radius.label, padding: space.l + 4, gap: space.s },
});
