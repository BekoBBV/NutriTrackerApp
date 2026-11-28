import { StyleSheet, Text, View } from 'react-native';
import Svg, { Defs, RadialGradient, Rect, Stop } from 'react-native-svg';
import { radius, space, statusGradients, statusInk, type } from '../theme';
import { formatKcal, timelineTicks } from '../lib/format';
import CountUp from './CountUp';

/**
 * The big kcal card at the top of Today: the app's one loud element.
 * Its color is the day's status (empty / within / near / over), the ticks at the bottom are the
 * day's timeline (one tick per logged food, at the time it was logged, taller = more kcal).
 * `big` is a kcal number (animated with CountUp) or a placeholder string like "–".
 */
export default function StatusCard({ status, topInset, header, headerRight, big, line, entries = [] }) {
  const stops = statusGradients[status] ?? statusGradients.empty;
  const ink = statusInk[status] ?? statusInk.empty;
  const ticks = timelineTicks(entries);

  return (
    <View style={[styles.card, { paddingTop: topInset + space.l }]}>
      {/* Radial gradient drawn with SVG: React Native has no CSS gradients. */}
      <Svg style={StyleSheet.absoluteFill} preserveAspectRatio="none">
        <Defs>
          <RadialGradient id="status" cx="50%" cy="58%" rx="75%" ry="70%">
            <Stop offset="0" stopColor={stops[0]} />
            <Stop offset="0.45" stopColor={stops[1]} />
            <Stop offset="1" stopColor={stops[2]} />
          </RadialGradient>
        </Defs>
        <Rect width="100%" height="100%" fill="url(#status)" />
      </Svg>

      <View style={styles.headerRow}>
        <Text style={[type.smallStrong, { color: ink }]}>{header}</Text>
        {headerRight ? <Text style={[type.smallStrong, { color: ink }]}>{headerRight}</Text> : null}
      </View>

      {typeof big === 'number' ? (
        <CountUp
          value={big}
          format={formatKcal}
          style={[type.hero, styles.big, { color: ink }]}
          numberOfLines={1}
          adjustsFontSizeToFit // a 5-digit day shrinks instead of being cut off
          accessibilityRole="header"
        />
      ) : (
        <Text style={[type.hero, styles.big, { color: ink }]} numberOfLines={1} accessibilityRole="header">
          {big}
        </Text>
      )}
      <Text style={[type.bodyStrong, styles.line, { color: ink }]}>{line}</Text>

      <View style={styles.ticks} accessible accessibilityLabel={`${entries.length} foods logged today`}>
        {ticks.map((t, i) => (
          <View
            key={i}
            style={[styles.tick, { height: t.height, backgroundColor: ink, opacity: t.logged ? 0.85 : 0.22 }]}
          />
        ))}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    borderBottomLeftRadius: radius.hero,
    borderBottomRightRadius: radius.hero,
    overflow: 'hidden',
    paddingHorizontal: space.xl,
    paddingBottom: space.l,
  },
  headerRow: { flexDirection: 'row', justifyContent: 'space-between' },
  big: { textAlign: 'center', marginTop: space.l },
  line: { textAlign: 'center', marginTop: space.xs },
  ticks: { flexDirection: 'row', alignItems: 'flex-end', height: 30, gap: 2, marginTop: space.xl },
  tick: { flex: 1, borderRadius: 1 },
});
