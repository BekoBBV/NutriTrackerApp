import { useCallback, useState } from 'react';
import { KeyboardAvoidingView, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Constants from 'expo-constants';
import * as api from '../../api';
import PillButton from '../../components/PillButton';
import { ErrorBox, Loading } from '../../components/ScreenState';
import { colors, radius, space, type } from '../../theme';
import { formatKcal } from '../../lib/format';
import { ACTIVITIES, GOALS } from '../../lib/onboarding';

// Same limits as the backend's ProfileDto (800-6000), checked here so the message is instant.
const GOAL_MIN = 800;
const GOAL_MAX = 6000;
// Water goal: same limits as the database CHECK in V3.
const WATER_MIN = 500;
const WATER_MAX = 6000;

export default function SettingsScreen() {
  const insets = useSafeAreaInsets();
  const [goalText, setGoalText] = useState('');
  const [savedGoal, setSavedGoal] = useState(null);
  const [waterText, setWaterText] = useState('');
  const [savedWater, setSavedWater] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [saving, setSaving] = useState(false);
  const [saveMessage, setSaveMessage] = useState(null);
  const [server, setServer] = useState({ state: 'idle' });
  const [profile, setProfile] = useState(null); // body data + calculation (Phase 7c)

  const applyProfile = (p) => {
    setProfile(p);
    setSavedGoal(p.dailyKcalGoal);
    setGoalText(String(p.dailyKcalGoal));
    setSavedWater(p.dailyWaterGoalMl);
    setWaterText(String(p.dailyWaterGoalMl));
  };

  const loadProfile = useCallback(async () => {
    setLoadError(null);
    try {
      applyProfile(await api.getProfile());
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

  useFocusEffect(
    useCallback(() => {
      loadProfile();
      checkServer();
    }, [loadProfile, checkServer]),
  );

  const goal = Number.parseInt(goalText, 10);
  const goalValid = Number.isInteger(goal) && goal >= GOAL_MIN && goal <= GOAL_MAX;
  const water = Number.parseInt(waterText, 10);
  const waterValid = Number.isInteger(water) && water >= WATER_MIN && water <= WATER_MAX;
  const changed = goalValid && waterValid && (goal !== savedGoal || water !== savedWater);

  const save = async () => {
    setSaving(true);
    setSaveMessage(null);
    try {
      applyProfile(await api.updateProfile(goal, water));
      setSaveMessage({ ok: true, text: 'Goals saved' });
    } catch (e) {
      setSaveMessage({ ok: false, text: e.message });
    } finally {
      setSaving(false);
    }
  };

  const applyCalculatedGoal = async () => {
    setSaving(true);
    setSaveMessage(null);
    try {
      applyProfile(await api.useCalculatedGoal());
      setSaveMessage({ ok: true, text: 'Using the calculated goal' });
    } catch (e) {
      setSaveMessage({ ok: false, text: e.message });
    } finally {
      setSaving(false);
    }
  };

  const calc = profile?.calculation;
  const body = profile?.body;

  return (
    <KeyboardAvoidingView behavior="padding" style={styles.screen}>
      <ScrollView
        contentContainerStyle={[styles.content, { paddingTop: insets.top + space.xl }]}
        keyboardShouldPersistTaps="handled"
      >
        <Text style={[type.title, { color: colors.text }]}>Settings</Text>

        <View style={styles.paper}>
          <Text style={[type.smallStrong, { color: colors.ink }]}>Daily goal</Text>
          {loadError ? (
            <ErrorBox error={loadError} onRetry={loadProfile} />
          ) : savedGoal == null ? (
            <Loading color={colors.ink} />
          ) : (
            <>
              <View style={styles.goalRow}>
                <TextInput
                  value={goalText}
                  onChangeText={(t) => {
                    setGoalText(t.replace(/[^0-9]/g, ''));
                    setSaveMessage(null);
                  }}
                  keyboardType="number-pad"
                  maxLength={4}
                  style={[type.display, styles.goalInput]}
                  accessibilityLabel="Daily kcal goal"
                />
                <Text style={[type.bodyStrong, { color: colors.ink }]}>kcal</Text>
              </View>
              <Text style={[type.small, { color: goalValid ? colors.paperMuted : colors.dangerOnPaper }]}>
                {!goalValid
                  ? 'Enter a goal between 800 and 6,000 kcal'
                  : calc
                    ? profile.goalOverridden
                      ? `Your own goal · calculated: ${formatKcal(calc.suggestedKcal)} kcal`
                      : 'Calculated from your body data'
                    : 'Between 800 and 6,000 kcal a day'}
              </Text>
              {calc && profile.goalOverridden ? (
                <PillButton label="Use calculated goal" variant="secondary" onPress={applyCalculatedGoal} busy={saving} style={styles.save} />
              ) : null}
              <Text style={[type.smallStrong, { color: colors.ink, marginTop: space.m }]}>Water goal</Text>
              <View style={styles.goalRow}>
                <TextInput
                  value={waterText}
                  onChangeText={(t) => {
                    setWaterText(t.replace(/[^0-9]/g, ''));
                    setSaveMessage(null);
                  }}
                  keyboardType="number-pad"
                  maxLength={4}
                  style={[type.figure, styles.waterInput]}
                  accessibilityLabel="Daily water goal in millilitres"
                />
                <Text style={[type.bodyStrong, { color: colors.ink }]}>ml</Text>
              </View>
              <Text style={[type.small, { color: waterValid ? colors.paperMuted : colors.dangerOnPaper }]}>
                {waterValid ? 'Between 500 and 6,000 ml a day' : 'Enter a water goal between 500 and 6,000 ml'}
              </Text>
              <PillButton label="Save goals" onPress={save} busy={saving} disabled={!changed} style={styles.save} />
              {saveMessage ? (
                <Text style={[type.smallStrong, { color: saveMessage.ok ? colors.ink : colors.dangerOnPaper }]}>
                  {saveMessage.text}
                </Text>
              ) : null}
            </>
          )}
        </View>

        {profile ? (
          <View style={styles.card}>
            <Text style={[type.smallStrong, { color: colors.text }]}>Your body</Text>
            {body ? (
              <>
                <Text style={[type.small, { color: colors.muted }]}>
                  {body.sex === 'MALE' ? 'Male' : 'Female'} · {body.age} years · {body.heightCm} cm · {body.weightKg} kg
                </Text>
                <Text style={[type.small, { color: colors.muted }]}>
                  {ACTIVITIES.find((a) => a.value === body.activityLevel)?.label} ·{' '}
                  {GOALS.find((g) => g.value === body.goalType)?.label}
                </Text>
                {calc.steps.map((line) => (
                  <Text key={line} style={[type.caption, { color: colors.muted }]}>
                    {line}
                  </Text>
                ))}
              </>
            ) : (
              <Text style={[type.small, { color: colors.muted }]}>
                Enter age, height, weight and activity to get a calculated goal.
              </Text>
            )}
            <PillButton
              label={body ? 'Update body data' : 'Calculate my goal'}
              variant="secondary"
              onPress={() => router.push('/onboarding?edit=1')}
            />
          </View>
        ) : null}

        <View style={styles.card}>
          <Text style={[type.smallStrong, { color: colors.text }]}>Server</Text>
          <Text style={[type.small, { color: colors.muted }]}>
            {server.state === 'checking' && 'Checking. If the server was asleep, this takes up to a minute.'}
            {server.state === 'online' && `Online, answered in ${server.seconds.toFixed(1)} s`}
            {server.state === 'error' && server.error.message}
            {server.state === 'idle' && ' '}
          </Text>
          <PillButton
            label="Check again"
            variant="secondary"
            onPress={checkServer}
            busy={server.state === 'checking'}
          />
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
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.m, paddingBottom: space.xxl, gap: space.m },
  paper: { backgroundColor: colors.paper, borderRadius: radius.card, padding: space.l + 4, gap: space.s },
  goalRow: { flexDirection: 'row', alignItems: 'baseline', gap: space.s },
  goalInput: { color: colors.ink, minWidth: 160, padding: 0 },
  waterInput: { color: colors.ink, minWidth: 90, padding: 0 },
  save: { marginTop: space.s },
  card: { backgroundColor: colors.card, borderRadius: radius.card, padding: space.l + 4, gap: space.s },
});
