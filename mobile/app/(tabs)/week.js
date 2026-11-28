import { useCallback, useState } from 'react';
import { Pressable, RefreshControl, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useFocusEffect } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as api from '../../api';
import { ErrorBox, Loading } from '../../components/ScreenState';
import { barColors, colors, radius, space, type } from '../../theme';
import { formatGrams, formatKcal } from '../../lib/format';
import { weekChart } from '../../lib/week';

const CHART_HEIGHT = 180;
const BAR_WIDTH = 30;

export default function WeekScreen() {
  const insets = useSafeAreaInsets();
  const [week, setWeek] = useState(null);
  const [error, setError] = useState(null);
  const [refreshing, setRefreshing] = useState(false);
  const [selected, setSelected] = useState(null); // date of the tapped bar

  const load = useCallback(async () => {
    setError(null);
    try {
      setWeek(await api.getWeek());
    } catch (e) {
      setError(e);
    } finally {
      setRefreshing(false);
    }
  }, []);

  // Reload whenever the tab is shown (PLAN), e.g. right after adding food.
  useFocusEffect(
    useCallback(() => {
      load();
    }, [load]),
  );

  const chart = week ? weekChart(week) : null;
  const picked = chart?.bars.find((b) => b.date === selected) ?? chart?.bars[chart.bars.length - 1];

  return (
    <ScrollView
      style={styles.screen}
      contentContainerStyle={[styles.content, { paddingTop: insets.top + space.xl }]}
      refreshControl={
        <RefreshControl
          refreshing={refreshing}
          onRefresh={() => {
            setRefreshing(true);
            load();
          }}
          tintColor={colors.text}
        />
      }
    >
      <Text style={[type.title, { color: colors.text }]}>Last 7 days</Text>

      {!week && !error ? <Loading label="Loading your week" /> : null}
      {!week && error ? <ErrorBox error={error} onRetry={load} /> : null}

      {chart ? (
        <>
          <View style={styles.headline}>
            <Text style={[type.small, { color: colors.muted }]}>Average per logged day</Text>
            <Text style={[type.display, { color: colors.text }]} numberOfLines={1} adjustsFontSizeToFit>
              {chart.averageKcal != null ? formatKcal(chart.averageKcal) : '–'}
            </Text>
            <Text style={[type.small, { color: colors.muted }]}>
              {chart.averageKcal != null
                ? `kcal, goal ${formatKcal(week.goalKcal)}`
                : 'No food logged in the last 7 days. Tap + to start.'}
            </Text>
          </View>

          {/* Bars built from plain Views (PLAN: no chart library). */}
          <View style={styles.chart}>
            {/* Goal line from small dashes: iOS does not draw a dashed border on one side only. */}
            <View style={[styles.goalLine, { bottom: chart.goalRatio * CHART_HEIGHT }]} pointerEvents="none">
              {Array.from({ length: 40 }, (_, i) => (
                <View key={i} style={styles.dash} />
              ))}
            </View>
            {chart.bars.map((b) => (
              <Pressable
                key={b.date}
                onPress={() => setSelected(b.date)}
                accessibilityRole="button"
                accessibilityLabel={`${b.name}, ${b.kind === 'empty' ? 'nothing logged' : `${formatKcal(b.kcal)} kcal`}${b.kind === 'over' ? ', over goal' : ''}`}
                style={styles.barSlot}
              >
                <View
                  style={[
                    styles.bar,
                    {
                      height: b.kind === 'empty' ? 8 : Math.max(BAR_WIDTH, b.ratio * CHART_HEIGHT),
                      backgroundColor: barColors[b.kind],
                      borderRadius: b.kind === 'empty' ? 4 : BAR_WIDTH / 2,
                      opacity: picked && picked.date !== b.date ? 0.55 : 1,
                    },
                  ]}
                />
              </Pressable>
            ))}
          </View>
          <View style={styles.letters}>
            {chart.bars.map((b) => (
              <Text
                key={b.date}
                style={[styles.letter, { color: b.date === picked?.date ? colors.text : colors.muted }]}
              >
                {b.letter}
              </Text>
            ))}
          </View>

          {picked ? (
            <Text style={[type.smallStrong, { color: colors.text }]}>
              {picked.name}:{' '}
              {picked.kind === 'empty'
                ? 'nothing logged'
                : `${formatKcal(picked.kcal)} kcal, ${formatGrams(picked.proteinG)} protein`}
            </Text>
          ) : null}

          <View style={styles.legend}>
            <Legend color={barColors.within} label="within goal" />
            <Legend color={barColors.over} label="over" />
            <Legend color={barColors.today} label="today" />
          </View>

          <View style={styles.tiles}>
            <Tile
              value={week.averageProteinG != null ? formatGrams(week.averageProteinG) : '–'}
              label="avg protein"
              color={colors.protein}
            />
            <Tile
              value={String(chart.daysOver)}
              label={chart.daysOver === 1 ? 'day over goal' : 'days over goal'}
              color={chart.daysOver > 0 ? barColors.over : barColors.within}
            />
          </View>
          {error ? <Text style={[type.small, { color: colors.orange }]}>Couldn’t refresh: {error.message}</Text> : null}
        </>
      ) : null}
    </ScrollView>
  );
}

function Legend({ color, label }) {
  return (
    <View style={styles.legendItem}>
      <View style={[styles.legendDot, { backgroundColor: color }]} />
      <Text style={[type.caption, { color: colors.muted }]}>{label}</Text>
    </View>
  );
}

/** Dark stat tile; the number takes its topic color (same colors as the bars and Today's macros). */
function Tile({ value, label, color }) {
  return (
    <View style={styles.tile}>
      <Text style={[type.figure, { color, fontSize: 28 }]}>{value}</Text>
      <Text style={[type.caption, { color: colors.muted }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.xl - 4, paddingBottom: space.xxl, gap: space.m },
  headline: { marginTop: space.m },
  chart: {
    height: CHART_HEIGHT,
    marginTop: space.l,
    flexDirection: 'row',
    alignItems: 'flex-end',
    justifyContent: 'space-between',
  },
  goalLine: { position: 'absolute', left: 0, right: 0, flexDirection: 'row', gap: 4, overflow: 'hidden' },
  dash: { width: 6, height: 1.5, backgroundColor: colors.goalLine },
  barSlot: { width: BAR_WIDTH + 12, height: CHART_HEIGHT, justifyContent: 'flex-end', alignItems: 'center' },
  bar: { width: BAR_WIDTH },
  letters: { flexDirection: 'row', justifyContent: 'space-between' },
  letter: { width: BAR_WIDTH + 12, textAlign: 'center', fontSize: 11, fontWeight: '700' },
  legend: { flexDirection: 'row', gap: space.l },
  legendItem: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  legendDot: { width: 8, height: 8, borderRadius: 4 },
  tiles: { flexDirection: 'row', gap: space.m - 2, marginTop: space.s },
  tile: { flex: 1, backgroundColor: colors.card, borderRadius: radius.card, padding: space.m + 2, alignItems: 'center' },
});
