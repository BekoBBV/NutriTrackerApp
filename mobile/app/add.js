import { useState } from 'react';
import { ActivityIndicator, Alert, Pressable, StyleSheet, Text, View } from 'react-native';
import { router } from 'expo-router';
import { Feather } from '@expo/vector-icons';
import { PhotoPermissionError, pickPhoto } from '../lib/image';
import { colors, radius, space, TOUCH, type } from '../theme';

// The "+" sheet: two photo inputs (AI), then three rows: describe (AI), barcode and search (no AI).
// Voice was replaced by "Describe it" (Berk's decision, Phase 6).
const INPUTS = [
  {
    key: 'label',
    title: 'Nutrition label',
    note: 'The AI reads the printed values',
    icon: 'file-text',
    route: '/scan/label',
  },
  {
    key: 'meal',
    title: 'Meal',
    note: 'The AI recognises foods and grams, USDA gives the values',
    icon: 'aperture',
    route: '/scan/meal',
  },
];

export default function AddSheet() {
  const [busy, setBusy] = useState(null); // which button is preparing a photo

  const start = async (input, source) => {
    setBusy(`${input.key}-${source}`);
    try {
      const photo = await pickPhoto(source);
      if (!photo) return; // cancelled: stay on the sheet
      // Replace the sheet with the result screen, which uploads and shows progress.
      router.replace({ pathname: input.route, params: { uri: photo.uri } });
    } catch (e) {
      Alert.alert(
        e instanceof PhotoPermissionError ? 'Permission needed' : 'Photo not ready',
        e instanceof PhotoPermissionError ? e.message : 'The photo could not be prepared. Try another one.',
      );
    } finally {
      setBusy(null);
    }
  };

  return (
    <View style={styles.sheet}>
      <Text style={[type.title, { color: colors.text, fontSize: 28 }]}>Add food</Text>
      {INPUTS.map((input) => (
        <View key={input.key} style={styles.option}>
          <View style={styles.optionHead}>
            <Feather name={input.icon} size={20} color={colors.ink} />
            <View style={{ flex: 1 }}>
              <Text style={[type.bodyStrong, { color: colors.ink }]}>{input.title}</Text>
              <Text style={[type.small, { color: colors.paperMuted }]}>{input.note}</Text>
            </View>
          </View>
          <View style={styles.buttons}>
            <SourceButton
              icon="camera"
              label="Take photo"
              busy={busy === `${input.key}-camera`}
              onPress={() => start(input, 'camera')}
            />
            <SourceButton
              icon="image"
              label="From photos"
              busy={busy === `${input.key}-library`}
              onPress={() => start(input, 'library')}
            />
          </View>
        </View>
      ))}
      <RowOption icon="edit-3" title="Describe it" note="Type what you ate, the AI finds the foods" route="/describe" />
      <RowOption icon="maximize" title="Scan barcode" note="Packaged food, values from Open Food Facts" route="/scan/barcode" />
      <RowOption icon="search" title="Search food" note="Find it in USDA and enter the grams" route="/search" />
    </View>
  );
}

/** A one-tap input: a white row that replaces the sheet with its screen. */
function RowOption({ icon, title, note, route }) {
  return (
    <Pressable
      onPress={() => router.replace(route)}
      accessibilityRole="button"
      style={({ pressed }) => [styles.option, styles.row, pressed && { opacity: 0.85 }]}
    >
      <Feather name={icon} size={20} color={colors.ink} />
      <View style={{ flex: 1 }}>
        <Text style={[type.bodyStrong, { color: colors.ink }]}>{title}</Text>
        <Text style={[type.small, { color: colors.paperMuted }]}>{note}</Text>
      </View>
      <Feather name="chevron-right" size={20} color={colors.ink} />
    </Pressable>
  );
}

function SourceButton({ icon, label, busy, onPress }) {
  return (
    <Pressable
      onPress={onPress}
      disabled={busy}
      accessibilityRole="button"
      style={({ pressed }) => [styles.source, pressed && { opacity: 0.8 }]}
    >
      {busy ? <ActivityIndicator color={colors.text} /> : <Feather name={icon} size={18} color={colors.text} />}
      <Text style={[type.smallStrong, { color: colors.text }]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  sheet: { padding: space.xl, paddingBottom: space.xxl + space.l, gap: space.m, backgroundColor: colors.card },
  option: { backgroundColor: colors.paper, borderRadius: radius.card, padding: space.l, gap: space.m },
  optionHead: { flexDirection: 'row', alignItems: 'center', gap: space.m },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.m, minHeight: TOUCH + 12, paddingVertical: space.m },
  buttons: { flexDirection: 'row', gap: space.s },
  source: {
    flex: 1,
    flexDirection: 'row',
    gap: space.s,
    minHeight: TOUCH + 4,
    borderRadius: radius.pill,
    backgroundColor: colors.ink,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
