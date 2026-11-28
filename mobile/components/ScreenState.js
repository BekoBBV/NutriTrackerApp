import { useEffect, useState } from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import { colors, space, type } from '../theme';
import PillButton from './PillButton';

// After this long, a plain spinner looks broken. On Render's free plan the usual reason is a
// sleeping server (cold start measured at 58 s), so say so.
const WAKE_HINT_AFTER_MS = 4000;

/** Spinner that explains itself when the wait gets long. */
export function Loading({ label = 'Loading', color = colors.text }) {
  const [slow, setSlow] = useState(false);
  useEffect(() => {
    const t = setTimeout(() => setSlow(true), WAKE_HINT_AFTER_MS);
    return () => clearTimeout(t);
  }, []);

  return (
    <View style={styles.box} accessibilityLiveRegion="polite">
      <ActivityIndicator color={color} />
      <Text style={[type.small, styles.text, { color }]}>
        {slow ? 'Waking up the server. This can take up to a minute.' : label}
      </Text>
    </View>
  );
}

/** Error message with an optional Retry. `error` is an ApiError (lib/errors.js) or any Error. */
export function ErrorBox({ error, onRetry, retryLabel = 'Try again' }) {
  const canRetry = onRetry && error?.retryable !== false;
  return (
    <View style={styles.box} accessibilityRole="alert">
      <Text style={[type.body, styles.text, { color: colors.text }]}>
        {error?.message ?? 'Something went wrong.'}
      </Text>
      {canRetry ? <PillButton label={retryLabel} onPress={onRetry} variant="secondary" /> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { alignItems: 'center', justifyContent: 'center', gap: space.m, padding: space.xl },
  text: { textAlign: 'center' },
});
