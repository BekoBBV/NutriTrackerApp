import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { colors, radius, space, TOUCH, type } from '../theme';
import { NUTRIENT_ROWS } from '../lib/per100';

/**
 * The white card drawn like a printed nutrition label (design v2.1). Used for a scanned label,
 * a barcode product and a USDA search result, so every source looks the same.
 *
 * @param form      text values: name, kcal, fatG, carbsG, sugarG, proteinG
 * @param onChange  (key, text) => void; leave out for a read-only card
 * @param unit      "g" | "ml"; `onToggleUnit` makes it tappable
 * @param caption   the line under the name, e.g. "read from your photo"
 */
export default function NutritionLabelCard({ form, onChange, unit, onToggleUnit, caption, subtitle }) {
  const editable = typeof onChange === 'function';
  const set = (key) => (text) => onChange(key, text);

  return (
    <View style={styles.label}>
      <TextInput
        value={form.name}
        onChangeText={editable ? set('name') : undefined}
        editable={editable}
        placeholder="Product name"
        placeholderTextColor={colors.paperPlaceholder}
        style={[type.figure, styles.name]}
        maxLength={200}
        multiline={!editable}
        accessibilityLabel="Product name"
      />
      {subtitle ? <Text style={[type.small, { color: colors.paperMuted }]}>{subtitle}</Text> : null}
      <View style={styles.headRule}>
        <Text style={[type.caption, { color: colors.ink }]}>Nutrition per 100 </Text>
        {onToggleUnit ? (
          <Pressable onPress={onToggleUnit} accessibilityRole="button" accessibilityLabel={`Unit ${unit}, tap to switch`} hitSlop={8}>
            <Text style={[type.caption, styles.unitToggle]}>{unit}</Text>
          </Pressable>
        ) : (
          <Text style={[type.caption, { color: colors.ink }]}>{unit}</Text>
        )}
        {caption ? <Text style={[type.caption, { color: colors.ink }]}>, {caption}</Text> : null}
      </View>

      <View style={styles.energyRow}>
        <Text style={styles.energyLabel}>Energy</Text>
        <View style={styles.valueBox}>
          <TextInput
            value={form.kcal}
            onChangeText={editable ? set('kcal') : undefined}
            editable={editable}
            keyboardType="decimal-pad"
            placeholder="–"
            placeholderTextColor={colors.paperPlaceholder}
            style={[type.figure, styles.valueInput, !editable && styles.readOnly]}
            accessibilityLabel={`Energy in kcal per 100 ${unit}`}
          />
          <Text style={[type.caption, { color: colors.ink }]}>kcal</Text>
        </View>
      </View>

      {NUTRIENT_ROWS.map((r, i) => (
        <View key={r.key} style={[styles.labelRow, i === NUTRIENT_ROWS.length - 1 && styles.lastRow]}>
          <Text style={[r.indent ? type.small : type.smallStrong, { color: colors.ink, paddingLeft: r.indent ? 12 : 0 }]}>
            {r.label}
          </Text>
          <View style={styles.valueBox}>
            <TextInput
              value={form[r.key]}
              onChangeText={editable ? set(r.key) : undefined}
              editable={editable}
              keyboardType="decimal-pad"
              placeholder="–"
              placeholderTextColor={colors.paperPlaceholder}
              style={[type.smallStrong, styles.smallInput, !editable && styles.readOnly]}
              accessibilityLabel={`${r.label} in grams per 100 ${unit}`}
            />
            <Text style={[type.small, { color: colors.ink }]}>g</Text>
          </View>
        </View>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  label: { backgroundColor: colors.paper, borderRadius: radius.label, paddingHorizontal: space.l, paddingVertical: space.m + 2 },
  name: { color: colors.ink, padding: 0, fontSize: 24 },
  headRule: { flexDirection: 'row', flexWrap: 'wrap', borderBottomWidth: 8, borderBottomColor: colors.ink, paddingBottom: 4, marginTop: 2 },
  unitToggle: { color: colors.ink, textDecorationLine: 'underline' },
  energyRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    borderBottomWidth: 4,
    borderBottomColor: colors.ink,
    paddingVertical: space.xs,
  },
  energyLabel: { fontSize: 16, fontWeight: '800', color: colors.ink },
  labelRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    borderBottomWidth: 1,
    borderBottomColor: colors.ink,
    minHeight: TOUCH,
  },
  lastRow: { borderBottomWidth: 8 },
  valueBox: { flexDirection: 'row', alignItems: 'baseline', gap: 4 },
  // Light underline = "you can tap and correct this".
  valueInput: { color: colors.ink, padding: 0, minWidth: 60, textAlign: 'right', borderBottomWidth: 2, borderBottomColor: colors.paperLine },
  smallInput: { color: colors.ink, padding: 0, minWidth: 44, textAlign: 'right', borderBottomWidth: 2, borderBottomColor: colors.paperLine },
  readOnly: { borderBottomWidth: 0 },
});
