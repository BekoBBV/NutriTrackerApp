import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { colors } from '../theme';

// Root navigator: the tab screens, the "+" sheet and the scan result screens stacked on top.
export default function RootLayout() {
  return (
    <>
      <StatusBar style="light" />
      <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.bg } }}>
        <Stack.Screen name="(tabs)" />
        {/* iOS sheet that slides up over the current tab and can be swiped away. */}
        <Stack.Screen
          name="add"
          options={{
            presentation: 'formSheet',
            sheetAllowedDetents: 'fitToContents',
            sheetGrabberVisible: true,
            sheetCornerRadius: 26,
            contentStyle: { backgroundColor: colors.card },
          }}
        />
        {/* Settings → Edit: the same kind of sheet, for the kcal or water goal. */}
        <Stack.Screen
          name="edit-goal"
          options={{
            presentation: 'formSheet',
            sheetAllowedDetents: 'fitToContents',
            sheetGrabberVisible: true,
            sheetCornerRadius: 26,
            contentStyle: { backgroundColor: colors.card },
          }}
        />
        {/* Scan results: no swipe-back, so a half-edited label isn't lost by accident. */}
        <Stack.Screen name="scan/label" options={{ gestureEnabled: false }} />
        <Stack.Screen name="scan/meal" options={{ gestureEnabled: false }} />
        <Stack.Screen name="describe" />
        <Stack.Screen name="scan/barcode" />
        <Stack.Screen name="product" options={{ gestureEnabled: false }} />
        <Stack.Screen name="search" />
        {/* Onboarding covers the whole screen and can't be swiped away: Skip is the way out. */}
        <Stack.Screen name="onboarding" options={{ presentation: 'fullScreenModal', gestureEnabled: false }} />
      </Stack>
    </>
  );
}
