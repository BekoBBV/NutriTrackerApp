import { useCallback, useEffect, useMemo, useState } from 'react';
import { Alert, Pressable, RefreshControl, ScrollView, StyleSheet, Text, View } from 'react-native';
import { router, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { setStatusBarStyle } from 'expo-status-bar';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Feather } from '@expo/vector-icons';
import * as api from '../../api';
import StatusCard from '../../components/StatusCard';
import WaterCard from '../../components/WaterCard';
import Chip from '../../components/Chip';
import { ErrorBox, Loading } from '../../components/ScreenState';
import { colors, radius, space, type } from '../../theme';
import {
  dayStatus,
  formatGrams,
  formatKcal,
  formatTime,
  mealForTime,
  mealLabel,
  MEALS,
  remainingText,
} from '../../lib/format';

// Onboarding is offered once per app start, only if the profile says it was never completed or skipped.
let onboardingChecked = false;

const TODAY_HEADER = () =>
  new Date().toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'short' });

export default function TodayScreen() {
  const insets = useSafeAreaInsets();
  const { added, meal: addedMeal } = useLocalSearchParams(); // set by a result screen after "Add"
  const [day, setDay] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [selectedMeal, setSelectedMeal] = useState(null);
  // Which "added" navigation we already reacted to (React's "adjust state while rendering" pattern).
  const addedKey = added ? `${added}|${addedMeal ?? ''}` : null;
  const [seenAddedKey, setSeenAddedKey] = useState(null);
  if (addedKey !== seenAddedKey) {
    setSeenAddedKey(addedKey);
    if (addedKey && addedMeal) setSelectedMeal(addedMeal); // show the meal the food went into
  }
  const banner = added ? `Added ${added} kcal to ${mealLabel(addedMeal).toLowerCase()}` : null;
  const [water, setWater] = useState(null);
  const [waterError, setWaterError] = useState(null);

  // Water loads on its own: a water problem must never hide the food log (and vice versa).
  const loadWater = useCallback(async () => {
    setWaterError(null);
    try {
      setWater(await api.getWater());
    } catch (e) {
      setWaterError(e);
    }
  }, []);

  const load = useCallback(async () => {
    setError(null);
    try {
      setDay(await api.getDay());
    } catch (e) {
      setError(e);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  // On focus (not only on mount): the Today tab stays mounted, so after a failed request the check
  // must be able to run again when the user comes back to Today (code review, Phase 8).
  useFocusEffect(
    useCallback(() => {
      if (onboardingChecked) return;
      onboardingChecked = true;
      api.getProfile()
        .then((p) => {
          if (!p.onboardingDone) router.push('/onboarding');
        })
        .catch(() => {
          onboardingChecked = false; // e.g. server asleep: try again the next time Today is shown
        });
    }, []),
  );

  // Reload every time the tab comes into view (PLAN: Today reloads with useFocusEffect).
  useFocusEffect(
    useCallback(() => {
      load();
      loadWater();
    }, [load, loadWater]),
  );

  const status = day ? dayStatus(day.totals.kcal, day.goalKcal) : 'empty';

  // Dark status-bar text on the bright card, light text everywhere else.
  useFocusEffect(
    useCallback(() => {
      setStatusBarStyle(status === 'empty' ? 'light' : 'dark');
      return () => setStatusBarStyle('light');
    }, [status]),
  );

  // "Added 44 kcal to lunch" disappears after 3 s by clearing the params it is derived from.
  useEffect(() => {
    if (!added) return;
    const t = setTimeout(() => router.setParams({ added: undefined, meal: undefined }), 3000);
    return () => clearTimeout(t);
  }, [added]);

  const meals = useMemo(() => {
    const byType = Object.fromEntries((day?.meals ?? []).map((m) => [m.mealType, m]));
    return MEALS.map((type) => byType[type] ?? { mealType: type, totals: { kcal: 0 }, entries: [] });
  }, [day]);
  const allEntries = useMemo(() => meals.flatMap((m) => m.entries), [meals]);

  // Default chip: the meal of the current time, or the latest meal that has food.
  const current = mealForTime(new Date());
  const shownMeal =
    selectedMeal ??
    (meals.find((m) => m.mealType === current)?.entries.length
      ? current
      : ([...meals].reverse().find((m) => m.entries.length)?.mealType ?? current));
  const shown = meals.find((m) => m.mealType === shownMeal);

  const confirmDelete = (entry) => {
    Alert.alert(entry.name, `${formatGrams(entry.amount, entry.unit)} · ${formatKcal(entry.kcal)} kcal`, [
      { text: 'Cancel', style: 'cancel' },
      {
        text: 'Delete',
        style: 'destructive',
        onPress: async () => {
          try {
            await api.deleteEntry(entry.id);
            load();
          } catch (e) {
            Alert.alert('Not deleted', e.message);
          }
        },
      },
    ]);
  };

  const verified = day?.verifiedKcalPercent;

  return (
    <ScrollView
      style={styles.screen}
      contentContainerStyle={{ paddingBottom: space.xxl }}
      refreshControl={
        <RefreshControl
          refreshing={refreshing}
          onRefresh={() => {
            setRefreshing(true);
            load();
            loadWater();
          }}
          tintColor={colors.text}
        />
      }
    >
      <StatusCard
        status={status}
        topInset={insets.top}
        header={TODAY_HEADER()}
        headerRight={verified != null ? `${verified}% verified` : null}
        big={day ? day.totals.kcal : '–'}
        line={day ? remainingText(day.totals.kcal, day.goalKcal) : loading ? 'Loading today' : ' '}
        entries={allEntries}
      />

      {banner ? (
        <View style={styles.banner} accessibilityLiveRegion="polite">
          <Feather name="check" size={16} color={colors.ink} />
          <Text style={[type.smallStrong, { color: colors.ink }]}>{banner}</Text>
        </View>
      ) : null}

      {!day && loading ? <Loading label="Loading today" /> : null}
      {!day && error ? <ErrorBox error={error} onRetry={load} /> : null}

      {day ? (
        <>
          <Macros totals={day.totals} />

          {water ? (
            <WaterCard
              water={water}
              onAdd={async (ml) => {
                try {
                  await api.addWater(ml);
                } catch (e) {
                  Alert.alert('Water not added', e.message);
                }
                await loadWater();
              }}
              onUndo={async () => {
                const last = water.entries[water.entries.length - 1];
                try {
                  await api.deleteWater(last.id);
                } catch (e) {
                  Alert.alert('Not undone', e.message);
                }
                await loadWater();
              }}
            />
          ) : waterError ? (
            <Text style={[type.small, styles.staleNote]}>Water couldn’t load: {waterError.message}</Text>
          ) : null}

          <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chips}>
            {meals.map((m) => (
              <Chip
                key={m.mealType}
                label={m.entries.length ? `${mealLabel(m.mealType)} ${formatKcal(m.totals.kcal)}` : mealLabel(m.mealType)}
                selected={m.mealType === shownMeal}
                onPress={() => setSelectedMeal(m.mealType)}
              />
            ))}
          </ScrollView>

          <View style={styles.list}>
            {shown?.entries.length ? (
              shown.entries.map((e) => <EntryRow key={e.id} entry={e} onPress={() => confirmDelete(e)} />)
            ) : (
              <Text style={[type.small, styles.empty]}>
                Nothing in {mealLabel(shownMeal).toLowerCase()} yet. Tap + to add food.
              </Text>
            )}
          </View>
          {error ? <Text style={[type.small, styles.staleNote]}>Couldn’t refresh: {error.message}</Text> : null}
        </>
      ) : null}
    </ScrollView>
  );
}

/** Dark "facts" card: grams per macro in its color and one split bar of where today's kcal came from. */
function Macros({ totals }) {
  // kcal share per macro (4 / 4 / 9 kcal per gram): shows the mix without inventing targets.
  const parts = [
    { key: 'Protein', grams: totals.proteinG, kcal: totals.proteinG * 4, color: colors.protein },
    { key: 'Carbs', grams: totals.carbsG, kcal: totals.carbsG * 4, color: colors.carbs },
    { key: 'Fat', grams: totals.fatG, kcal: totals.fatG * 9, color: colors.fat },
  ];
  const sum = parts.reduce((s, p) => s + p.kcal, 0);

  return (
    <View style={styles.macros} accessible accessibilityLabel={parts.map((p) => `${p.key} ${formatGrams(p.grams)}`).join(', ')}>
      <View style={styles.macroRow}>
        {parts.map((p) => (
          <View key={p.key}>
            <View style={styles.macroLabel}>
              <View style={[styles.dot, { backgroundColor: p.color }]} />
              <Text style={[type.caption, { color: colors.muted }]}>{p.key}</Text>
            </View>
            <Text style={[type.figure, { color: p.color }]}>{formatGrams(p.grams)}</Text>
          </View>
        ))}
      </View>
      <View style={styles.split}>
        {sum > 0 ? (
          parts.map((p) => <View key={p.key} style={{ flex: p.kcal / sum, backgroundColor: p.color }} />)
        ) : (
          <View style={{ flex: 1, backgroundColor: colors.surface }} />
        )}
      </View>
    </View>
  );
}

function EntryRow({ entry, onPress }) {
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityHint="Shows details and lets you delete it"
      style={({ pressed }) => [styles.row, pressed && { opacity: 0.6 }]}
    >
      <Text style={[type.body, styles.rowName]} numberOfLines={1}>
        {entry.name}
      </Text>
      {entry.verified ? (
        <Feather name="check-circle" size={15} color={colors.muted} accessibilityLabel="verified" />
      ) : (
        <Text style={[type.caption, { color: colors.orange }]}>● estimate</Text>
      )}
      <Text style={[type.time, { color: colors.muted }]}>{formatTime(entry.loggedAt)}</Text>
      <Text style={[type.bodyStrong, styles.rowKcal]}>{formatKcal(entry.kcal)}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  banner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.s,
    alignSelf: 'center',
    backgroundColor: colors.paper,
    borderRadius: radius.pill,
    paddingVertical: space.s,
    paddingHorizontal: space.l,
    marginTop: space.m,
  },
  macros: {
    backgroundColor: colors.card,
    borderRadius: radius.card,
    marginHorizontal: space.m,
    marginTop: space.m,
    paddingVertical: space.m + 2,
    paddingHorizontal: space.l + 2,
  },
  macroRow: { flexDirection: 'row', justifyContent: 'space-between' },
  macroLabel: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  dot: { width: 8, height: 8, borderRadius: 4 },
  split: { flexDirection: 'row', height: 8, borderRadius: 4, overflow: 'hidden', gap: 2, marginTop: space.s + 2 },
  chips: { gap: space.s, paddingHorizontal: space.m, paddingTop: space.l, paddingBottom: space.s },
  list: { paddingHorizontal: space.l + 2 },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.s, minHeight: 44 },
  rowName: { flex: 1, color: colors.text },
  rowKcal: { color: colors.text, minWidth: 40, textAlign: 'right' },
  empty: { color: colors.muted, paddingVertical: space.m },
  staleNote: { color: colors.orange, paddingHorizontal: space.l + 2, paddingTop: space.s },
});
