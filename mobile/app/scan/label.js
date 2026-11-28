import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Image,
  KeyboardAvoidingView,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';
import { Feather } from '@expo/vector-icons';
import * as api from '../../api';
import Chip from '../../components/Chip';
import InfoButton from '../../components/InfoButton';
import PillButton from '../../components/PillButton';
import { ErrorBox, Loading } from '../../components/ScreenState';
import { colors, radius, space, TOUCH, type } from '../../theme';
import {
  formatKcal,
  mealForTime,
  mealLabel,
  MEALS,
  parseDecimal,
  scale,
  servingAmount,
} from '../../lib/format';

// Same limits as the backend's Per100 / LogEntryRequest, checked here for instant feedback.
const MAX_KCAL_PER_100 = 950;
const MAX_GRAMS_PER_100 = 100;
const MAX_AMOUNT = 5000;
const AMOUNT_STEP = 10;

/** Fields the user can correct, in label order. `indent` = "of which" lines. */
const ROWS = [
  { key: 'fatG', label: 'Fat' },
  { key: 'carbsG', label: 'Carbohydrate' },
  { key: 'sugarsG', label: 'of which sugars', indent: true },
  { key: 'proteinG', label: 'Protein' },
];

const toText = (n) => (n == null ? '' : String(Math.round(n * 100) / 100));

export default function LabelResultScreen() {
  const insets = useSafeAreaInsets();
  const { uri } = useLocalSearchParams();
  const [phase, setPhase] = useState('uploading'); // uploading -> reading -> ready | error
  const [progress, setProgress] = useState(0);
  const [error, setError] = useState(null);
  const [scan, setScan] = useState(null);
  const [form, setForm] = useState(null); // text values while editing
  const [mealType, setMealType] = useState(mealForTime(new Date()));
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const startedFor = useRef(null);

  const runScan = useCallback(async () => {
    setPhase('uploading');
    setProgress(0);
    setError(null);
    try {
      const result = await api.scanLabel({ uri, mimeType: 'image/jpeg' }, (p) => {
        setProgress(p);
        if (p >= 1) setPhase('reading'); // upload done; the AI is reading now
      });
      setScan(result);
      const unit = result.per100Unit === 'ml' ? 'ml' : 'g';
      setForm({
        name: result.productName ?? '',
        unit,
        kcal: toText(result.energyKcal),
        fatG: toText(result.fatG),
        carbsG: toText(result.carbsG),
        sugarsG: toText(result.sugarsG),
        proteinG: toText(result.proteinG),
        amount: String(servingAmount(result.servingSize, unit) ?? 100),
      });
      setPhase('ready');
    } catch (e) {
      setError(e);
      setPhase('error');
    }
  }, [uri]);

  useEffect(() => {
    // Strict-mode double effects must not upload (and spend AI quota) twice.
    if (startedFor.current === uri) return;
    startedFor.current = uri;
    runScan();
  }, [uri, runScan]);

  if (phase !== 'ready') {
    return (
      <View style={[styles.screen, { paddingTop: insets.top + space.s }]}>
        <TopBar onCancel={() => router.back()} />
        <View style={styles.waiting}>
          {uri ? <Image source={{ uri }} style={styles.photo} accessibilityIgnoresInvertColors /> : null}
          {phase === 'error' ? (
            <>
              <ErrorBox error={error} onRetry={runScan} />
              <PillButton label="Take another photo" variant="secondary" onPress={() => router.replace('/add')} />
            </>
          ) : (
            <Loading
              label={
                phase === 'reading'
                  ? 'Reading the label. This takes a few seconds.'
                  : progress > 0
                    ? `Uploading photo ${Math.round(progress * 100)}%`
                    : 'Sending the photo'
              }
            />
          )}
        </View>
      </View>
    );
  }

  // ---- Values from the editable form ----
  const set = (key) => (text) => {
    setForm((f) => ({ ...f, [key]: text }));
    setSaveError(null);
  };
  const kcal = parseDecimal(form.kcal);
  const amount = parseDecimal(form.amount);
  const grams = Object.fromEntries(ROWS.map((r) => [r.key, parseDecimal(form[r.key])]));

  const problems = [];
  if (!form.name.trim()) problems.push('Enter a name for this food.');
  if (kcal == null) problems.push('Enter the energy in kcal per 100 ' + form.unit + '.');
  else if (kcal < 0 || kcal > MAX_KCAL_PER_100) problems.push(`Energy must be 0 to ${MAX_KCAL_PER_100} kcal per 100 ${form.unit}.`);
  if (ROWS.some((r) => grams[r.key] != null && (grams[r.key] < 0 || grams[r.key] > MAX_GRAMS_PER_100))) {
    problems.push(`Nutrients must be 0 to ${MAX_GRAMS_PER_100} g per 100 ${form.unit}.`);
  }
  if (grams.sugarsG != null && grams.carbsG != null && grams.sugarsG > grams.carbsG) {
    problems.push('Sugars cannot be more than carbohydrate.');
  }
  if (amount == null || amount <= 0 || amount > MAX_AMOUNT) problems.push(`Amount must be 1 to ${MAX_AMOUNT} ${form.unit}.`);

  const totalKcal = problems.length === 0 ? scale(kcal, amount) : null;

  const stepAmount = (delta) => {
    const next = Math.min(MAX_AMOUNT, Math.max(AMOUNT_STEP, Math.round(((amount ?? 0) + delta) / AMOUNT_STEP) * AMOUNT_STEP));
    set('amount')(String(next));
    Haptics.selectionAsync();
  };

  const add = async () => {
    setSaving(true);
    setSaveError(null);
    try {
      await api.logEntry({
        name: form.name.trim(),
        brand: null,
        barcode: null,
        source: 'LABEL',
        aiModel: scan.model,
        usdaFdcId: null,
        mealType,
        amount,
        unit: form.unit,
        per100: {
          kcal,
          proteinG: grams.proteinG,
          carbsG: grams.carbsG,
          fatG: grams.fatG,
          sugarG: grams.sugarsG,
        },
      });
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      router.dismissTo({ pathname: '/', params: { added: formatKcal(totalKcal), meal: mealType } });
    } catch (e) {
      setSaveError(e.message);
      setSaving(false);
    }
  };

  return (
    <KeyboardAvoidingView behavior="padding" style={styles.screen}>
      <ScrollView
        contentContainerStyle={[styles.content, { paddingTop: insets.top + space.s }]}
        keyboardShouldPersistTaps="handled"
      >
        <TopBar
          onCancel={() => router.back()}
          info={
            <InfoButton
              title="Read by AI"
              lines={[
                `Model: ${scan.model}`,
                'Cloudflare Workers AI read the printed values from your photo. Check them before adding.',
              ]}
            />
          }
        />

        {/* The scanned label, drawn like a printed nutrition label. Every value can be corrected. */}
        <View style={styles.label}>
          <TextInput
            value={form.name}
            onChangeText={set('name')}
            placeholder="Product name"
            placeholderTextColor="#9A9A9A"
            style={[type.figure, styles.name]}
            maxLength={200}
            accessibilityLabel="Product name"
          />
          <View style={styles.headRule}>
            <Text style={[type.caption, { color: colors.ink }]}>Nutrition per 100 </Text>
            <Pressable
              onPress={() => set('unit')(form.unit === 'g' ? 'ml' : 'g')}
              accessibilityRole="button"
              accessibilityLabel={`Unit ${form.unit}, tap to switch`}
              hitSlop={8}
            >
              <Text style={[type.caption, styles.unitToggle]}>{form.unit}</Text>
            </Pressable>
            <Text style={[type.caption, { color: colors.ink }]}>, read from your photo</Text>
          </View>

          <View style={styles.energyRow}>
            <Text style={styles.energyLabel}>Energy</Text>
            <View style={styles.valueBox}>
              <TextInput
                value={form.kcal}
                onChangeText={set('kcal')}
                keyboardType="decimal-pad"
                style={[type.figure, styles.valueInput]}
                accessibilityLabel="Energy in kcal per 100"
              />
              <Text style={[type.caption, { color: colors.ink }]}>kcal</Text>
            </View>
          </View>

          {ROWS.map((r, i) => (
            <View key={r.key} style={[styles.labelRow, i === ROWS.length - 1 && styles.lastRow]}>
              <Text style={[r.indent ? type.small : type.smallStrong, { color: colors.ink, paddingLeft: r.indent ? 12 : 0 }]}>
                {r.label}
              </Text>
              <View style={styles.valueBox}>
                <TextInput
                  value={form[r.key]}
                  onChangeText={set(r.key)}
                  keyboardType="decimal-pad"
                  placeholder="–"
                  placeholderTextColor="#9A9A9A"
                  style={[type.smallStrong, styles.smallInput]}
                  accessibilityLabel={`${r.label} in grams per 100`}
                />
                <Text style={[type.small, { color: colors.ink }]}>g</Text>
              </View>
            </View>
          ))}
        </View>

        {scan.warnings?.map((w) => (
          <Text key={w} style={[type.small, styles.warning]}>
            ● {w}
          </Text>
        ))}

        <View style={styles.amountRow}>
          <Text style={[type.small, { color: colors.muted }]}>You had</Text>
          <View style={styles.stepper}>
            <StepButton icon="minus" onPress={() => stepAmount(-AMOUNT_STEP)} label="Less" />
            <TextInput
              value={form.amount}
              onChangeText={set('amount')}
              keyboardType="decimal-pad"
              style={[type.figure, styles.amountInput]}
              accessibilityLabel={`Amount in ${form.unit}`}
            />
            <Text style={[type.bodyStrong, { color: colors.text }]}>{form.unit}</Text>
            <StepButton icon="plus" onPress={() => stepAmount(AMOUNT_STEP)} label="More" />
          </View>
        </View>

        <View style={styles.chips}>
          {MEALS.map((m) => (
            <Chip key={m} label={mealLabel(m)} selected={m === mealType} onPress={() => setMealType(m)} />
          ))}
        </View>

        {problems.length ? (
          <Text style={[type.small, styles.problem]}>{problems[0]}</Text>
        ) : null}
        {saveError ? <Text style={[type.small, styles.problem]}>{saveError}</Text> : null}
      </ScrollView>

      <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
        <PillButton
          label={
            totalKcal != null
              ? `Add ${formatKcal(totalKcal)} kcal to ${mealLabel(mealType).toLowerCase()}`
              : 'Add'
          }
          onPress={add}
          busy={saving}
          disabled={problems.length > 0}
        />
      </View>
    </KeyboardAvoidingView>
  );
}

function TopBar({ onCancel, info }) {
  return (
    <View style={styles.topBar}>
      <Pressable onPress={onCancel} accessibilityRole="button" hitSlop={8} style={styles.cancel}>
        <Feather name="chevron-left" size={20} color={colors.muted} />
        <Text style={[type.body, { color: colors.muted }]}>Cancel</Text>
      </Pressable>
      {info}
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
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.l, paddingBottom: space.xl, gap: space.m },
  topBar: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', minHeight: TOUCH },
  cancel: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: TOUCH },
  waiting: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: space.l, padding: space.xl },
  photo: { width: 160, height: 200, borderRadius: radius.label, opacity: 0.9 },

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
  valueInput: { color: colors.ink, padding: 0, minWidth: 60, textAlign: 'right', borderBottomWidth: 2, borderBottomColor: '#BDBDBD' },
  smallInput: { color: colors.ink, padding: 0, minWidth: 44, textAlign: 'right', borderBottomWidth: 2, borderBottomColor: '#BDBDBD' },

  warning: { color: colors.orange },
  amountRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: space.s },
  stepper: { flexDirection: 'row', alignItems: 'center', gap: space.s },
  step: {
    width: TOUCH,
    height: TOUCH,
    borderRadius: TOUCH / 2,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  amountInput: { color: colors.text, minWidth: 64, textAlign: 'right', padding: 0 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.s },
  problem: { color: colors.danger },
  footer: { paddingHorizontal: space.l, paddingTop: space.s, backgroundColor: colors.bg },
});
