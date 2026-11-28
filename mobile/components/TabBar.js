import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useRouter } from 'expo-router';
import { Feather } from '@expo/vector-icons';
import { colors, space, TOUCH } from '../theme';

const ICONS = { index: 'sun', week: 'bar-chart-2', settings: 'sliders' };

/**
 * Own tab bar (Tabs' `tabBar` prop): three tabs plus the round lime + that opens the add sheet.
 * The + is not a tab: it opens a sheet over the current screen and comes back to it.
 */
// Props as defined by expo-router's BottomTabBarProps (SDK 58): there is no `navigation` object here,
// switching tabs goes through `emitter` + `navigateToTab` (bug found in Berk's phone test 2026-11-28).
export default function TabBar({ state, descriptors, emitter, navigateToTab, insets }) {
  const router = useRouter();

  return (
    <View style={[styles.bar, { paddingBottom: Math.max(insets.bottom, space.m) }]}>
      {state.routes.map((route, index) => {
        const focused = state.index === index;
        const { options } = descriptors[route.key];
        const label = options.title ?? route.name;
        const color = focused ? colors.text : colors.muted;

        const onPress = () => {
          // Same events the default tab bar sends, so screens can still listen for tabPress.
          const event = emitter.emit({ type: 'tabPress', target: route.key, canPreventDefault: true });
          if (!focused && !event.defaultPrevented) navigateToTab(route.key);
        };

        return (
          <Pressable
            key={route.key}
            onPress={onPress}
            accessibilityRole="tab"
            accessibilityState={{ selected: focused }}
            accessibilityLabel={label}
            style={styles.tab}
          >
            <Feather name={ICONS[route.name] ?? 'circle'} size={21} color={color} />
            <Text style={[styles.label, { color }]}>{label}</Text>
          </Pressable>
        );
      })}

      <Pressable
        onPress={() => router.push('/add')}
        accessibilityRole="button"
        accessibilityLabel="Add food"
        style={({ pressed }) => [styles.plus, pressed && { transform: [{ scale: 0.96 }] }]}
      >
        <Feather name="plus" size={28} color={colors.ink} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: colors.bg,
    paddingTop: space.s,
    paddingHorizontal: space.l,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: colors.hairline,
  },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: TOUCH, gap: 2 },
  label: { fontSize: 11, fontWeight: '600' },
  plus: {
    width: 56,
    height: 56,
    borderRadius: 28,
    backgroundColor: colors.lime,
    alignItems: 'center',
    justifyContent: 'center',
    marginLeft: space.m,
  },
});
