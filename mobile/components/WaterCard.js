import { useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';
import * as Haptics from 'expo-haptics';
import { Feather } from '@expo/vector-icons';
import { colors, radius, space, TOUCH, type } from '../theme';
import { waterDots, waterLine } from '../lib/water';

/**
 * White "facts" card with the day's water: a dot per 250 ml of the goal, +250 / +500 and Undo.
 * @param water   GET /api/water: { totalMl, goalMl, entries }
 * @param onAdd   (ml) => Promise
 * @param onUndo  () => Promise (deletes the last entry)
 */
export default function WaterCard({ water, onAdd, onUndo }) {
  const [busy, setBusy] = useState(null);
  const dots = waterDots(water.totalMl, water.goalMl);

  const run = async (key, action) => {
    setBusy(key);
    try {
      await action();
      Haptics.selectionAsync();
    } finally {
      setBusy(null);
    }
  };

  return (
    <View style={styles.card} accessible={false}>
      <View style={styles.head}>
        <View>
          <Text style={[type.caption, { color: colors.ink }]}>Water</Text>
          <Text style={[type.bodyStrong, { color: colors.ink }]} accessibilityLiveRegion="polite">
            {waterLine(water.totalMl, water.goalMl)}
          </Text>
        </View>
        {water.entries.length ? (
          <Pressable
            onPress={() => run('undo', onUndo)}
            disabled={!!busy}
            accessibilityRole="button"
            accessibilityLabel="Undo the last drink"
            hitSlop={8}
            style={styles.undo}
          >
            {busy === 'undo' ? <ActivityIndicator color={colors.ink} /> : <Feather name="rotate-ccw" size={16} color={colors.paperMuted} />}
            <Text style={[type.caption, { color: colors.paperMuted }]}>Undo</Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.dots} accessible accessibilityLabel={`${dots.filter(Boolean).length} of ${dots.length} glasses`}>
        {dots.map((full, i) => (
          <View key={i} style={[styles.dot, { backgroundColor: full ? colors.ink : colors.paperEmpty }]} />
        ))}
      </View>

      <View style={styles.buttons}>
        {[250, 500].map((ml) => (
          <Pressable
            key={ml}
            onPress={() => run(ml, () => onAdd(ml))}
            disabled={!!busy}
            accessibilityRole="button"
            accessibilityLabel={`Add ${ml} millilitres of water`}
            style={({ pressed }) => [styles.add, pressed && { opacity: 0.8 }]}
          >
            {busy === ml ? <ActivityIndicator color={colors.text} /> : <Text style={[type.smallStrong, { color: colors.text }]}>+{ml} ml</Text>}
          </Pressable>
        ))}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { backgroundColor: colors.paper, borderRadius: radius.card, marginHorizontal: space.m, marginTop: space.m, padding: space.l + 2, gap: space.m },
  head: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'flex-start' },
  undo: { flexDirection: 'row', alignItems: 'center', gap: 4, minHeight: 32 },
  dots: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  dot: { width: 22, height: 22, borderRadius: 11 },
  buttons: { flexDirection: 'row', gap: space.s },
  add: { flex: 1, minHeight: TOUCH, borderRadius: radius.pill, backgroundColor: colors.ink, alignItems: 'center', justifyContent: 'center' },
});
