import { useState } from 'react';
import { FlatList, KeyboardAvoidingView, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router } from 'expo-router';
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
import { colors, radius, space, TOUCH, type } from '../theme';
import { formatKcal, mealForTime, mealLabel, parseDecimal, scale } from '../lib/format';
import { MAX_AMOUNT, per100ToForm } from '../lib/per100';
import { manualEntry } from '../lib/product';

/**
 * Manual entry (Phase 7): search USDA by name, pick a food, enter grams. No AI involved.
 * Searches when the user presses Search (not on every letter), to go easy on the USDA quota.
 */
export default function SearchScreen() {
  const insets = useSafeAreaInsets();
  const [query, setQuery] = useState('');
  const [results, setResults] = useState(null);
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState(null);
  const [picked, setPicked] = useState(null);
  const [amount, setAmount] = useState('100');
  const [mealType, setMealType] = useState(mealForTime(new Date()));
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);

  const search = async () => {
    const q = query.trim();
    if (q.length < 2) return;
    setSearching(true);
    setError(null);
    setPicked(null);
    try {
      setResults(await api.searchFoods(q));
    } catch (e) {
      setError(e);
    } finally {
      setSearching(false);
    }
  };

  const grams = parseDecimal(amount);
  const amountOk = grams != null && grams > 0 && grams <= MAX_AMOUNT;
  const totalKcal = picked && amountOk ? scale(picked.per100.kcal, grams) : null;

  const add = async () => {
    setSaving(true);
    setSaveError(null);
    try {
      await api.logEntry(manualEntry(picked, { mealType, amount: grams }));
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
      router.dismissTo({ pathname: '/', params: { added: formatKcal(totalKcal), meal: mealType } });
    } catch (e) {
      setSaveError(e.message);
      setSaving(false);
    }
  };

  // Step 2: a food is picked -> the label card (read-only: USDA values), amount, meal, Add.
  if (picked) {
    return (
      <KeyboardAvoidingView behavior="padding" style={[styles.screen, { paddingTop: insets.top + space.s }]}>
        <ScrollView contentContainerStyle={styles.pickedContent} keyboardShouldPersistTaps="handled">
          <TopBar onCancel={() => setPicked(null)} label="Results" />
          <NutritionLabelCard
            form={{ name: picked.description, ...per100ToForm(picked.per100) }}
            unit="g"
            caption="USDA FoodData Central"
            subtitle={picked.dataType}
          />
          <AmountPicker value={amount} onChange={setAmount} unit="g" />
          <MealChips value={mealType} onChange={setMealType} />
          {!amountOk ? <Text style={[type.small, { color: colors.danger }]}>Amount must be 1 to {MAX_AMOUNT} g.</Text> : null}
          {saveError ? <Text style={[type.small, { color: colors.danger }]}>{saveError}</Text> : null}
        </ScrollView>
        <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
          <PillButton
            label={totalKcal != null ? `Add ${formatKcal(totalKcal)} kcal to ${mealLabel(mealType).toLowerCase()}` : 'Add'}
            onPress={add}
            busy={saving}
            disabled={!amountOk}
          />
        </View>
      </KeyboardAvoidingView>
    );
  }

  // Step 1: search.
  return (
    <View style={[styles.screen, { paddingTop: insets.top + space.s }]}>
      <View style={styles.header}>
        <TopBar onCancel={() => router.back()} />
        <Text style={[type.title, { color: colors.text }]}>Search food</Text>
        <View style={styles.searchRow}>
          <Feather name="search" size={18} color={colors.muted} />
          <TextInput
            value={query}
            onChangeText={setQuery}
            onSubmitEditing={search}
            placeholder="oatmeal, banana, chicken breast"
            placeholderTextColor={colors.muted}
            returnKeyType="search"
            autoFocus
            autoCorrect={false}
            maxLength={100}
            style={styles.searchInput}
            accessibilityLabel="Food name"
          />
        </View>
        <Text style={[type.caption, { color: colors.muted }]}>Values per 100 g from USDA FoodData Central</Text>
      </View>

      {searching ? <Loading label="Searching USDA" /> : null}
      {error ? <ErrorBox error={error} onRetry={search} /> : null}
      {results && !searching && !error ? (
        <FlatList
          data={results}
          keyExtractor={(f) => String(f.fdcId)}
          keyboardShouldPersistTaps="handled"
          contentContainerStyle={{ paddingHorizontal: space.l, paddingBottom: insets.bottom + space.l }}
          ListEmptyComponent={
            <Text style={[type.small, { color: colors.muted, paddingVertical: space.l }]}>
              Nothing found. Try a simpler word, e.g. “rice” instead of “jasmine rice bowl”.
            </Text>
          }
          renderItem={({ item, index }) => (
            <Pressable
              onPress={() => {
                setPicked(item);
                setAmount('100');
              }}
              accessibilityRole="button"
              style={({ pressed }) => [styles.result, index > 0 && styles.resultBorder, pressed && { opacity: 0.6 }]}
            >
              <View style={{ flex: 1 }}>
                <Text style={[type.body, { color: colors.text }]} numberOfLines={2}>
                  {item.description}
                </Text>
                <Text style={[type.caption, { color: colors.muted }]}>{item.dataType}</Text>
              </View>
              <Text style={[type.bodyStrong, { color: colors.text }]}>{formatKcal(item.per100.kcal)}</Text>
              <Text style={[type.caption, { color: colors.muted }]}>kcal</Text>
            </Pressable>
          )}
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  header: { paddingHorizontal: space.l, gap: space.m, paddingBottom: space.m },
  searchRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.s,
    backgroundColor: colors.surface,
    borderRadius: radius.pill,
    paddingHorizontal: space.l,
    minHeight: TOUCH + 8,
  },
  searchInput: { flex: 1, color: colors.text, fontSize: 17, fontWeight: '600' },
  result: { flexDirection: 'row', alignItems: 'center', gap: space.s, minHeight: TOUCH + 12, paddingVertical: space.s },
  resultBorder: { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: colors.hairline },
  pickedContent: { paddingHorizontal: space.l, paddingBottom: space.xl, gap: space.m },
  footer: { paddingHorizontal: space.l, paddingTop: space.s },
});
