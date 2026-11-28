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
import { formatGrams, formatKcal, mealForTime, mealLabel, MEALS } from '../../lib/format';
import { blankItem, firstProblem, itemsFromScan, MAX_ITEMS, toCalculateItems, toLogEntries } from '../../lib/meal';

export default function MealResultScreen() {
  const insets = useSafeAreaInsets();
  // Either a photo (uri) or a typed description (text, Phase 6): both end in the same list.
  const { uri, text } = useLocalSearchParams();
  const fromText = typeof text === 'string' && text.length > 0;
  const [phase, setPhase] = useState('uploading'); // uploading -> reading -> ready | error
  const [progress, setProgress] = useState(0);
  const [error, setError] = useState(null);
  const [scan, setScan] = useState(null);
  const [items, setItems] = useState([]);
  const [calc, setCalc] = useState(null); // USDA result for the CURRENT items; null after any edit
  const [busy, setBusy] = useState(null); // 'calculating' | 'adding'
  const [message, setMessage] = useState(null);
  const [mealType, setMealType] = useState(mealForTime(new Date()));
  const startedFor = useRef(null);

  const runScan = useCallback(async () => {
    setPhase('uploading');
    setProgress(0);
    setError(null);
    try {
      const result = fromText
        ? await api.describeMeal(text)
        : await api.scanMeal({ uri, mimeType: 'image/jpeg' }, (p) => {
            setProgress(p);
            if (p >= 1) setPhase('reading');
          });
      setScan(result);
      setItems(itemsFromScan(result));
      setPhase('ready');
    } catch (e) {
      setError(e);
      setPhase('error');
    }
  }, [uri, text, fromText]);

  useEffect(() => {
    const input = fromText ? `text:${text}` : uri;
    if (startedFor.current === input) return; // never spend AI quota twice for one photo or text
    startedFor.current = input;
    runScan();
  }, [uri, text, fromText, runScan]);

  if (phase !== 'ready') {
    return (
      <View style={[styles.screen, { paddingTop: insets.top + space.s }]}>
        <TopBar onCancel={() => router.back()} />
        <View style={styles.waiting}>
          {fromText ? <Text style={[type.bodyStrong, styles.quote]}>“{text}”</Text> : null}
          {!fromText && uri ? <Image source={{ uri }} style={styles.photo} accessibilityIgnoresInvertColors /> : null}
          {phase === 'error' ? (
            <>
              <ErrorBox error={error} onRetry={runScan} />
              {fromText ? (
                <PillButton
                  label="Edit description"
                  variant="secondary"
                  onPress={() => router.replace({ pathname: '/describe', params: { text } })}
                />
              ) : (
                <PillButton label="Take another photo" variant="secondary" onPress={() => router.replace('/add')} />
              )}
            </>
          ) : (
            <Loading
              label={
                fromText
                  ? 'Finding the foods in your description and matching them to USDA. About 5 seconds.'
                  : phase === 'reading'
                  ? 'Recognising the foods and matching them to USDA. About 10 seconds.'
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

  // Any edit makes the old USDA numbers outdated, so they are dropped and Calculate is needed again.
  const update = (key, patch) => {
    setItems((list) => list.map((it) => (it.key === key ? { ...it, ...patch } : it)));
    setCalc(null);
    setMessage(null);
  };
  const remove = (key) => {
    setItems((list) => list.filter((it) => it.key !== key));
    setCalc(null);
  };
  const addRow = () => {
    setItems((list) => [...list, blankItem()]);
    setCalc(null);
  };

  const problem = firstProblem(items);

  const calculate = async () => {
    setBusy('calculating');
    setMessage(null);
    try {
      setCalc(await api.calculate(toCalculateItems(items)));
      Haptics.selectionAsync();
    } catch (e) {
      setMessage({ error: true, text: e.message });
    } finally {
      setBusy(null);
    }
  };

  const foundItems = calc ? calc.items.filter((c) => c.found) : [];
  const total = foundItems.reduce((s, c) => s + (c.kcal ?? 0), 0);

  /** Saves one entry per found food, one after another. A failure keeps only the unsaved rows. */
  const add = async () => {
    setBusy('adding');
    setMessage(null);
    const entries = toLogEntries(items, calc, {
      mealType,
      source: fromText ? 'TEXT' : 'MEAL_PHOTO',
      aiModel: fromText ? scan.models.text : scan.models.vision,
    });
    const saved = [];
    for (const { key, entry } of entries) {
      try {
        await api.logEntry(entry);
        saved.push(key);
      } catch (e) {
        // Remove what was saved so pressing Add again can't save it twice.
        setItems((list) => list.filter((it) => !saved.includes(it.key)));
        setCalc(null);
        setMessage({
          error: true,
          text: `${saved.length} of ${entries.length} foods added. ${e.message} Calculate again to add the rest.`,
        });
        setBusy(null);
        return;
      }
    }
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    router.dismissTo({ pathname: '/', params: { added: formatKcal(total), meal: mealType } });
  };

  const notFound = calc ? items.filter((_, i) => calc.items[i] && !calc.items[i].found) : [];
  const ready = calc && foundItems.length > 0;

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
              title={fromText ? 'How your description was read' : 'How this meal was read'}
              lines={[
                fromText
                  ? `Foods and grams understood by ${scan.models.text}`
                  : `Foods and grams recognised by ${scan.models.vision}`,
                `USDA entries picked by ${scan.models.text}`,
                'Nutrition values from USDA FoodData Central, calculated on the server. The AI never sets calories.',
              ]}
            />
          }
        />
        <Text style={[type.title, { color: colors.text }]}>Your meal</Text>
        {fromText ? <Text style={[type.body, { color: colors.muted }]}>“{text}”</Text> : null}
        <Text style={[type.small, { color: colors.orange }]}>● Grams are an AI estimate. Check them before adding.</Text>

        <View style={styles.list}>
          {items.length === 0 ? (
            <Text style={[type.small, { color: colors.muted, padding: space.l }]}>
              No food recognised. Add the foods yourself.
            </Text>
          ) : null}
          {items.map((it, i) => {
            const c = calc?.items[i];
            const subtitle = c
              ? c.found
                ? `USDA · ${c.usdaDescription}`
                : 'Not found in USDA. Try a simpler name.'
              : it.edited
                ? 'Calculate to find it in USDA'
                : it.usdaDescription
                  ? `USDA · ${it.usdaDescription}`
                  : 'Calculate to find it in USDA';
            return (
              <View key={it.key} style={[styles.item, i > 0 && styles.itemBorder]}>
                <View style={{ flex: 1 }}>
                  <TextInput
                    value={it.name}
                    onChangeText={(t) => update(it.key, { name: t, edited: true })}
                    placeholder="Food name"
                    placeholderTextColor={colors.muted}
                    style={[type.bodyStrong, styles.nameInput]}
                    maxLength={100}
                    accessibilityLabel={`Food ${i + 1} name`}
                  />
                  <Text
                    style={[type.small, { color: c && !c.found ? colors.orange : colors.muted }]}
                    numberOfLines={1}
                  >
                    {subtitle}
                  </Text>
                </View>
                <View style={styles.gramsBox}>
                  <TextInput
                    value={it.grams}
                    onChangeText={(t) => update(it.key, { grams: t })}
                    keyboardType="decimal-pad"
                    style={[type.bodyStrong, styles.gramsInput]}
                    accessibilityLabel={`${it.name || 'Food'} grams`}
                  />
                  <Text style={[type.small, { color: colors.muted }]}>g</Text>
                </View>
                {c?.found ? (
                  <Text style={[type.bodyStrong, styles.itemKcal]}>{formatKcal(c.kcal)}</Text>
                ) : null}
                <Pressable
                  onPress={() => remove(it.key)}
                  accessibilityRole="button"
                  accessibilityLabel={`Remove ${it.name || 'food'}`}
                  hitSlop={6}
                  style={styles.remove}
                >
                  <Feather name="x" size={18} color={colors.muted} />
                </Pressable>
              </View>
            );
          })}
          {items.length < MAX_ITEMS ? (
            <Pressable onPress={addRow} accessibilityRole="button" style={[styles.addRow, items.length > 0 && styles.itemBorder]}>
              <Feather name="plus" size={16} color={colors.text} />
              <Text style={[type.bodyStrong, { color: colors.text }]}>Add food</Text>
            </Pressable>
          ) : null}
        </View>

        {ready ? (
          <View style={styles.totals} accessible accessibilityLabel={`Total ${formatKcal(total)} kcal`}>
            <View>
              <Text style={[type.caption, { color: colors.ink }]}>Total</Text>
              <Text style={[type.display, { color: colors.ink, fontSize: 52 }]}>{formatKcal(total)}</Text>
              <Text style={[type.caption, { color: colors.ink }]}>kcal from USDA</Text>
            </View>
            <View style={styles.totalMacros}>
              <Macro label="Protein" grams={sumOf(foundItems, 'proteinG')} />
              <Macro label="Carbs" grams={sumOf(foundItems, 'carbsG')} />
              <Macro label="Fat" grams={sumOf(foundItems, 'fatG')} />
            </View>
          </View>
        ) : null}

        {notFound.length ? (
          <Text style={[type.small, { color: colors.orange }]}>
            ● {notFound.map((it) => it.name).join(', ')} {notFound.length === 1 ? 'was' : 'were'} not found and
            won't be added. Rename or remove {notFound.length === 1 ? 'it' : 'them'}.
          </Text>
        ) : null}

        <View style={styles.chips}>
          {MEALS.map((m) => (
            <Chip key={m} label={mealLabel(m)} selected={m === mealType} onPress={() => setMealType(m)} />
          ))}
        </View>

        {problem && items.length ? <Text style={[type.small, { color: colors.danger }]}>{problem}</Text> : null}
        {message ? (
          <Text style={[type.small, { color: message.error ? colors.danger : colors.muted }]}>{message.text}</Text>
        ) : null}
      </ScrollView>

      <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
        {ready ? (
          <PillButton
            label={`Add ${formatKcal(total)} kcal to ${mealLabel(mealType).toLowerCase()}`}
            onPress={add}
            busy={busy === 'adding'}
          />
        ) : (
          <PillButton
            label="Calculate with USDA"
            onPress={calculate}
            busy={busy === 'calculating'}
            disabled={!!problem}
          />
        )}
      </View>
    </KeyboardAvoidingView>
  );
}

const sumOf = (list, key) => list.reduce((s, c) => s + (c[key] ?? 0), 0);

function Macro({ label, grams }) {
  return (
    <View style={{ alignItems: 'flex-end' }}>
      <Text style={[type.caption, { color: colors.paperMuted }]}>{label}</Text>
      <Text style={[type.bodyStrong, { color: colors.ink, fontWeight: '900' }]}>{formatGrams(grams)}</Text>
    </View>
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

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  content: { paddingHorizontal: space.l, paddingBottom: space.xl, gap: space.m },
  topBar: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', minHeight: TOUCH },
  cancel: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: TOUCH },
  waiting: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: space.l, padding: space.xl },
  photo: { width: 200, height: 200, borderRadius: radius.label, opacity: 0.9 },
  quote: { color: colors.text, textAlign: 'center', fontSize: 20 },

  list: { backgroundColor: colors.card, borderRadius: radius.card, paddingHorizontal: space.l },
  item: { flexDirection: 'row', alignItems: 'center', gap: space.s, paddingVertical: space.m },
  itemBorder: { borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: colors.hairline },
  nameInput: { color: colors.text, padding: 0 },
  gramsBox: {
    flexDirection: 'row',
    alignItems: 'baseline',
    gap: 2,
    backgroundColor: colors.surface,
    borderRadius: radius.input,
    paddingHorizontal: space.s + 2,
    minHeight: 36,
    alignSelf: 'center',
    paddingTop: 8,
  },
  gramsInput: { color: colors.text, padding: 0, minWidth: 34, textAlign: 'right' },
  itemKcal: { color: colors.text, minWidth: 36, textAlign: 'right' },
  remove: { width: 32, height: TOUCH, alignItems: 'center', justifyContent: 'center' },
  addRow: { flexDirection: 'row', alignItems: 'center', gap: space.s, minHeight: TOUCH + 4 },

  totals: {
    backgroundColor: colors.paper,
    borderRadius: radius.card,
    padding: space.l + 4,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-end',
  },
  totalMacros: { gap: space.s },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.s },
  footer: { paddingHorizontal: space.l, paddingTop: space.s, backgroundColor: colors.bg },
});
