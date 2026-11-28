import { useCallback, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Feather } from '@expo/vector-icons';
import Constants from 'expo-constants';
import * as api from '../../api';
import PillButton from '../../components/PillButton';
import { ErrorBox, Loading } from '../../components/ScreenState';
import { colors, radius, space, type } from '../../theme';
import { formatKcal } from '../../lib/format';
import { bodyTiles } from '../../lib/onboarding';

// Design B1 step 2: goals are shown, not typed into; "Edit" opens a sheet (app/edit-goal.js).
// Topic colors in the text: lime = kcal, blue = water, lavender = body.
export default function SettingsScreen() {
  const insets = useSafeAreaInsets();
  const [profile, setProfile] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const [showSteps, setShowSteps] = useState(false);
  const [server, setServer] = useState({ state: 'idle' });

  const loadProfile = useCallback(async () => {
    setLoadError(null);
    try {
      setProfile(await api.getProfile());
    } catch (e) {
      setLoadError(e);
    }
  }, []);

  const checkServer = useCallback(async () => {
    setServer({ state: 'checking' });
    const started = Date.now();
    try {
      await api.health();
      setServer({ state: 'online', seconds: (Date.now() - started) / 1000 });
    } catch (e) {
      setServer({ state: 'error', error: e });
    }
  }, []);

  // Also runs when an Edit sheet closes, so a saved goal shows up right away.
  useFocusEffect(
    useCallback(() => {
      loadProfile();
      checkServer();
    }, [loadProfile, checkServer]),
  );

  const editGoal = (kind) =>
    router.push({
      pathname: '/edit-goal',
      params: { kind, kcal: String(profile.dailyKcalGoal), water: String(profile.dailyWaterGoalMl) },
    });

  const applyCalculatedGoal = async () => {
    setSaving(true);
    setSaveError(null);
    try {
      setProfile(await api.useCalculatedGoal());
    } catch (e) {
      setSaveError(e.message);
    } finally {
      setSaving(false);
    }
  };

  const calc = profile?.calculation;
  const body = profile?.body;

  return (
    <ScrollView style={styles.screen} contentContainerStyle={[styles.content, { paddingTop: insets.top + space.xl }]}>
      <Text style={[type.title, { color: colors.text }]}>Settings</Text>

      {loadError && !profile ? (
        <View style={styles.card}>
          <ErrorBox error={loadError} onRetry={loadProfile} />
        </View>
      ) : !profile ? (
        <View style={styles.card}>
          <Loading color={colors.text} />
        </View>
      ) : (
        <>
          <View style={styles.card}>
            <CardHead title="Daily goal" color={colors.lime} onEdit={() => editGoal('kcal')} editLabel="Edit daily goal" />
            <View style={styles.valueRow}>
              <Text style={[type.display, { color: colors.lime }]} numberOfLines={1} adjustsFontSizeToFit>
                {formatKcal(profile.dailyKcalGoal)}
              </Text>
              <Text style={[type.bodyStrong, { color: colors.text }]}>kcal</Text>
            </View>
            <Text style={[type.small, { color: colors.muted }]}>
              {calc
                ? profile.goalOverridden
                  ? `Your own goal. Calculated: ${formatKcal(calc.suggestedKcal)} kcal`
                  : 'Calculated from your body data'
                : 'Your own goal. Add your body data below to get a calculated one.'}
            </Text>
            {calc && profile.goalOverridden ? (
              <PillButton label="Use calculated goal" variant="secondary" onPress={applyCalculatedGoal} busy={saving} style={styles.gap} />
            ) : null}
            {saveError ? <Text style={[type.small, { color: colors.danger }]}>{saveError}</Text> : null}
          </View>

          <View style={styles.card}>
            <CardHead title="Water goal" icon="droplet" color={colors.water} onEdit={() => editGoal('water')} editLabel="Edit water goal" />
            <View style={styles.valueRow}>
              <Text style={[type.figure, { color: colors.water, fontSize: 34 }]}>{formatKcal(profile.dailyWaterGoalMl)}</Text>
              <Text style={[type.bodyStrong, { color: colors.text }]}>ml</Text>
            </View>
          </View>

          <View style={styles.card}>
            <CardHead
              title="Your body"
              icon="user"
              color={colors.body}
              onEdit={() => router.push('/onboarding?edit=1')}
              editLabel={body ? 'Edit body data' : 'Add body data'}
              editText={body ? 'Edit' : 'Add'}
            />
            {body ? (
              <>
                <View style={styles.tiles}>
                  {bodyTiles(body).map(([value, label]) => (
                    <View key={label} style={styles.tile} accessible accessibilityLabel={`${label}: ${value}`}>
                      <Text style={[type.bodyStrong, { color: colors.body, fontWeight: '800' }]} numberOfLines={1} adjustsFontSizeToFit>
                        {value}
                      </Text>
                      <Text style={[type.caption, { color: colors.muted }]}>{label}</Text>
                    </View>
                  ))}
                </View>
                <View style={styles.calcRow}>
                  <CalcValue label="Resting" kcal={calc.bmr} />
                  <Feather name="chevron-right" size={14} color={colors.muted} />
                  <CalcValue label="Daily use" kcal={calc.tdee} />
                  <Feather name="chevron-right" size={14} color={colors.muted} />
                  <CalcValue label="Suggested" kcal={calc.suggestedKcal} strong />
                </View>
                <Pressable
                  onPress={() => setShowSteps(!showSteps)}
                  accessibilityRole="button"
                  hitSlop={8}
                  style={styles.stepsToggle}
                >
                  <Text style={[type.smallStrong, { color: colors.muted }]}>
                    {showSteps ? 'Hide the calculation' : 'Show the calculation'}
                  </Text>
                  <Feather name={showSteps ? 'chevron-up' : 'chevron-down'} size={16} color={colors.muted} />
                </Pressable>
                {showSteps
                  ? calc.steps.map((line) => (
                      <Text key={line} style={[type.caption, { color: colors.muted }]}>
                        {line}
                      </Text>
                    ))
                  : null}
              </>
            ) : (
              <Text style={[type.small, { color: colors.muted }]}>
                Add age, height, weight and activity to get a calculated goal.
              </Text>
            )}
          </View>
        </>
      )}

      <View style={styles.card}>
        <Text style={[type.smallStrong, { color: colors.text }]}>Server</Text>
        <Text style={[type.small, { color: colors.muted }]}>
          {server.state === 'checking' && 'Checking. If the server was asleep, this takes up to a minute.'}
          {server.state === 'online' && `Online, answered in ${server.seconds.toFixed(1)} s`}
          {server.state === 'error' && server.error.message}
          {server.state === 'idle' && ' '}
        </Text>
        <PillButton label="Check again" variant="secondary" onPress={checkServer} busy={server.state === 'checking'} />
      </View>

      <View style={styles.card}>
        <Text style={[type.smallStrong, { color: colors.text }]}>About</Text>
        <Text style={[type.small, { color: colors.muted }]}>
          Calories always come from a printed label or USDA FoodData Central. The AI only reads labels and
          recognises food and grams; you confirm everything before it is saved.
        </Text>
        <Text style={[type.time, { color: colors.muted }]}>
          {(api.serverUrl ?? 'no server set').replace(/^https?:\/\//, '')} · app {Constants.expoConfig?.version}
        </Text>
      </View>
    </ScrollView>
  );
}

/** Card title (with its topic icon) and a small "Edit" pill in the topic color. */
function CardHead({ title, icon, color, onEdit, editLabel, editText = 'Edit' }) {
  return (
    <View style={styles.head}>
      <View style={styles.headTitle}>
        {icon ? <Feather name={icon} size={15} color={color} /> : null}
        <Text style={[type.smallStrong, { color: colors.text }]}>{title}</Text>
      </View>
      <Pressable
        onPress={onEdit}
        accessibilityRole="button"
        accessibilityLabel={editLabel}
        hitSlop={10}
        style={({ pressed }) => [styles.edit, pressed && { opacity: 0.7 }]}
      >
        <Feather name="edit-2" size={13} color={color} />
        <Text style={[type.smallStrong, { color }]}>{editText}</Text>
      </Pressable>
    </View>
  );
}

function CalcValue({ label, kcal, strong }) {
  return (
    <View style={styles.calcValue}>
      <Text style={[type.smallStrong, { color: strong ? colors.body : colors.text }]}>{formatKcal(kcal)}</Text>
      <Text style={[type.caption, { color: colors.muted }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.m, paddingBottom: space.xxl, gap: space.m },
  card: { backgroundColor: colors.card, borderRadius: radius.card, padding: space.l + 4, gap: space.s },
  head: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  headTitle: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  edit: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    backgroundColor: colors.surface,
    borderRadius: radius.pill,
    paddingHorizontal: space.m,
    paddingVertical: 7,
  },
  valueRow: { flexDirection: 'row', alignItems: 'baseline', gap: space.s },
  gap: { marginTop: space.s },
  tiles: { flexDirection: 'row', flexWrap: 'wrap', gap: space.s, marginTop: space.xs },
  tile: {
    flexBasis: '30%',
    flexGrow: 1,
    backgroundColor: colors.surface,
    borderRadius: radius.input,
    paddingVertical: space.s + 2,
    paddingHorizontal: space.m,
    gap: 2,
  },
  calcRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: space.s },
  calcValue: { alignItems: 'center' },
  stepsToggle: { flexDirection: 'row', alignItems: 'center', gap: 4, alignSelf: 'flex-start', minHeight: 32 },
});
