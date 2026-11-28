import { useEffect, useState } from 'react';
import { KeyboardAvoidingView, ScrollView, StyleSheet, Text, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';
import { Feather } from '@expo/vector-icons';
import * as api from '../api';
import AmountPicker from '../components/AmountPicker';
import MealChips from '../components/MealChips';
import NutritionLabelCard from '../components/NutritionLabelCard';
import PillButton from '../components/PillButton';
import { ErrorBox, Loading } from '../components/ScreenState';
import TopBar from '../components/TopBar';
import { colors, radius, space, type } from '../theme';
import { formatKcal, mealForTime, mealLabel, parseDecimal, scale } from '../lib/format';
import { pickPhoto } from '../lib/image';
import { entryProblems, formToPer100, per100ToForm } from '../lib/per100';
import { defaultAmount, productEntry } from '../lib/product';

/** A scanned product (Open Food Facts): check the values, choose the amount, add. */
export default function ProductScreen() {
  const insets = useSafeAreaInsets();
  const { barcode } = useLocalSearchParams();
  const [product, setProduct] = useState(null);
  const [error, setError] = useState(null);
  const [form, setForm] = useState(null);
  const [mealType, setMealType] = useState(mealForTime(new Date()));
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);

  // `attempt` is bumped by "Try again"; the effect re-runs and fetches again.
  const [attempt, setAttempt] = useState(0);

  // Fetch pattern from the React docs: state is only set in the promise callbacks, never directly in
  // the effect, and `ignore` drops a late answer if the screen closed or the barcode changed.
  useEffect(() => {
    let ignore = false;
    api.getProduct(barcode)
      .then((p) => {
        if (ignore) return;
        setProduct(p);
        setForm({ name: p.name, ...per100ToForm(p.per100), amount: defaultAmount(p) });
      })
      .catch((e) => {
        if (!ignore) setError(e);
      });
    return () => {
      ignore = true;
    };
  }, [barcode, attempt]);

  const retry = () => {
    setError(null);
    setProduct(null);
    setAttempt((n) => n + 1);
  };

  const photographLabel = async () => {
    try {
      const photo = await pickPhoto('camera');
      if (photo) router.replace({ pathname: '/scan/label', params: { uri: photo.uri } });
    } catch (e) {
      setError(e);
    }
  };

  if (!product) {
    const notFound = error?.status === 404;
    return (
      <View style={[styles.screen, { paddingTop: insets.top + space.s }]}>
        <View style={{ paddingHorizontal: space.l }}>
          <TopBar onCancel={() => router.back()} />
        </View>
        <View style={styles.waiting}>
          <Text style={[type.time, { color: colors.muted }]}>{barcode}</Text>
          {!error ? <Loading label="Looking up the product" /> : null}
          {error && notFound ? (
            <>
              <Feather name="search" size={32} color={colors.muted} />
              <Text style={[type.body, styles.center]}>{error.message}</Text>
              <PillButton label="Photograph the label" onPress={photographLabel} />
              <PillButton label="Scan again" variant="secondary" onPress={() => router.replace('/scan/barcode')} />
            </>
          ) : null}
          {error && !notFound ? <ErrorBox error={error} onRetry={retry} /> : null}
        </View>
      </View>
    );
  }

  const set = (key, text) => {
    setForm((f) => ({ ...f, [key]: text }));
    setSaveError(null);
  };
  const unit = product.per100Unit;
  const problems = entryProblems(form, unit);
  const amount = parseDecimal(form.amount);
  const totalKcal = problems.length === 0 ? scale(formToPer100(form).kcal, amount) : null;
  const suggestionOpen = product.suggestedKcal != null && parseDecimal(form.kcal) !== product.suggestedKcal;

  const add = async () => {
    setSaving(true);
    setSaveError(null);
    try {
      await api.logEntry(productEntry(product, form, { mealType, amount }));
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
        <TopBar onCancel={() => router.back()} />

        <NutritionLabelCard
          form={form}
          onChange={set}
          unit={unit}
          caption="from Open Food Facts"
          subtitle={[product.brand, product.barcode].filter(Boolean).join(' · ')}
        />

        {/* The plausibility check from the backend (e.g. Red Bull listed with 463 instead of 46 kcal). */}
        {product.suggestedKcal == null ? (
          product.warnings.map((w) => (
            <Text key={w} style={[type.small, { color: colors.orange }]}>
              ● {w}
            </Text>
          ))
        ) : suggestionOpen ? (
          <View style={styles.suggestion}>
            <Text style={[type.small, { color: colors.ink }]}>{product.warnings[0]}</Text>
            <PillButton
              label={`Use ${product.suggestedKcal} kcal`}
              variant="paper"
              onPress={() => set('kcal', String(product.suggestedKcal))}
              style={styles.suggestionButton}
            />
          </View>
        ) : (
          <Text style={[type.small, { color: colors.muted }]}>
            ● Using {product.suggestedKcal} kcal per 100 {unit}, calculated from the kJ value.
          </Text>
        )}
        <Text style={[type.caption, { color: colors.muted }]}>
          Open Food Facts is a community database. Compare with the package if something looks off.
        </Text>

        <AmountPicker
          value={form.amount}
          onChange={(t) => set('amount', t)}
          unit={unit}
          presets={product.servings}
        />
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
  center: { color: colors.text, textAlign: 'center' },
  suggestion: { backgroundColor: colors.orange, borderRadius: radius.label, padding: space.l, gap: space.m },
  suggestionButton: { alignSelf: 'flex-start' },
  footer: { paddingHorizontal: space.l, paddingTop: space.s, backgroundColor: colors.bg },
});
