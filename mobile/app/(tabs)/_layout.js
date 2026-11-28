import { Tabs } from 'expo-router/js-tabs';
import TabBar from '../../components/TabBar';
import { colors } from '../../theme';

// Bottom tabs with our own bar (components/TabBar.js), which also holds the "+" button.
export default function TabsLayout() {
  return (
    <Tabs
      tabBar={(props) => <TabBar {...props} />}
      screenOptions={{ headerShown: false, sceneStyle: { backgroundColor: colors.bg } }}
    >
      <Tabs.Screen name="index" options={{ title: 'Today' }} />
      <Tabs.Screen name="week" options={{ title: 'Week' }} />
      <Tabs.Screen name="settings" options={{ title: 'Settings' }} />
    </Tabs>
  );
}
