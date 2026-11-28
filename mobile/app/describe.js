import { useState } from 'react';
import { KeyboardAvoidingView, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Feather } from '@expo/vector-icons';
import PillButton from '../components/PillButton';
import { colors, radius, space, TOUCH, type } from '../theme';
import { cleanDescription, MAX_DESCRIPTION } from '../lib/meal';

/**
 * "Describe it" (Phase 6, replaces voice): the user types what they ate; the meal screen then
 * shows the foods the text model found, to check and calculate like a meal photo.
 */
export default function DescribeScreen() {
  const insets = useSafeAreaInsets();
  const { text: previous } = useLocalSearchParams(); // set when coming back to edit
  const [text, setText] = useState(typeof previous === 'string' ? previous : '');
  const cleaned = cleanDescription(text);

  const findFoods = () => {
    router.replace({ pathname: '/scan/meal', params: { text: cleaned } });
  };

  return (
    <KeyboardAvoidingView behavior="padding" style={[styles.screen, { paddingTop: insets.top + space.s }]}>
      <View style={styles.topBar}>
        <Pressable onPress={() => router.back()} accessibilityRole="button" hitSlop={8} style={styles.cancel}>
          <Feather name="chevron-left" size={20} color={colors.muted} />
          <Text style={[type.body, { color: colors.muted }]}>Cancel</Text>
        </Pressable>
      </View>

      <View style={styles.body}>
        <Text style={[type.title, { color: colors.text }]}>Describe it</Text>
        <Text style={[type.small, { color: colors.muted }]}>
          Type what you ate. The AI turns it into foods and grams, and you check them before anything is saved.
        </Text>

        <View style={styles.paper}>
          <TextInput
            value={text}
            onChangeText={setText}
            placeholder="two eggs, a slice of toast and a banana"
            placeholderTextColor="#9A9A9A"
            multiline
            autoFocus
            maxLength={MAX_DESCRIPTION}
            style={styles.input}
            accessibilityLabel="What you ate"
          />
          <Text style={[type.caption, styles.counter]}>
            {text.length}/{MAX_DESCRIPTION}
          </Text>
        </View>
      </View>

      <View style={[styles.footer, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
        <PillButton label="Find foods" onPress={findFoods} disabled={cleaned.length === 0} />
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  topBar: { paddingHorizontal: space.l, minHeight: TOUCH, justifyContent: 'center' },
  cancel: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: TOUCH },
  body: { flex: 1, paddingHorizontal: space.l, gap: space.m },
  paper: { backgroundColor: colors.paper, borderRadius: radius.card, padding: space.l + 2, marginTop: space.s },
  input: { minHeight: 140, fontSize: 22, fontWeight: '700', color: colors.ink, textAlignVertical: 'top', padding: 0 },
  counter: { color: colors.paperMuted, alignSelf: 'flex-end' },
  footer: { paddingHorizontal: space.l, paddingTop: space.s },
});
