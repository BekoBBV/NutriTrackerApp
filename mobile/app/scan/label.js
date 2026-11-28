import { useCallback, useEffect, useRef, useState } from 'react';
import { Image, KeyboardAvoidingView, ScrollView, StyleSheet, Text, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';
import * as api from '../../api';
import AmountPicker from '../../components/AmountPicker';
import InfoButton from '../../components/InfoButton';
import MealChips from '../../components/MealChips';
import NutritionLabelCard from '../../components/NutritionLabelCard';
import PillButton from '../../components/PillButton';
import { ErrorBox, Loading } from '../../components/ScreenState';
import TopBar from '../../components/TopBar';
import { colors, radius, space, type } from '../../theme';
import { formatKcal, mealForTime, mealLabel, parseDecimal, scale, servingAmount } from '../../lib/format';
import { entryProblems, formToPer100, per100ToForm } from '../../lib/per100';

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
        ...per100ToForm({
          kcal: result.energyKcal,
          fatG: result.fatG,
          carbsG: result.carbsG,
          sugarG: result.sugarsG,
          proteinG: result.proteinG,
        }),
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
        <View style={{ paddingHorizontal: space.l }}>
          <TopBar onCancel={() => router.back()} />
        </View>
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

  const set = (key, text) => {
    setForm((f) => ({ ...f, [key]: text }));
    setSaveError(null);
  };
  const problems = entryProblems(form, form.unit);
  const per100 = formToPer100(form);
  const amount = parseDecimal(form.amount);
  const totalKcal = problems.length === 0 ? scale(per100.kcal, amount) : null;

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
        per100,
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
          right={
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
        <NutritionLabelCard
          form={form}
          onChange={set}
          unit={form.unit}
          onToggleUnit={() => set('unit', form.unit === 'g' ? 'ml' : 'g')}
          caption="read from your photo"
        />

        {scan.warnings?.map((w) => (
          <Text key={w} style={[type.small, { color: colors.orange }]}>
            ● {w}
          </Text>
        ))}

        <AmountPicker value={form.amount} onChange={(t) => set('amount', t)} unit={form.unit} />
        <MealChips value={mealType} onChange={setMealType} />

        {problems.length ? <Text style={[type.small, { color: colors.danger }]}>{problems[0]}</Text> : null}
        {saveError ? <Text style={[type.small, { color: colors.danger }]}>{saveError}</Text> : null}
      </ScrollView>

      <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
        <PillButton
          label={totalKcal != null ? `Add ${formatKcal(totalKcal)} kcal to ${mealLabel(mealType).toLowerCase()}` : 'Add'}
          onPress={add}
          busy={saving}
          disabled={problems.length > 0}
        />
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.l, paddingBottom: space.xl, gap: space.m },
  waiting: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: space.l, padding: space.xl },
  photo: { width: 160, height: 200, borderRadius: radius.label, opacity: 0.9 },
  footer: { paddingHorizontal: space.l, paddingTop: space.s, backgroundColor: colors.bg },
});
