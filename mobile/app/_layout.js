import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';

// Root layout: expo-router renders every file in app/ inside this navigator.
// Phase 0 has a single screen; real tabs arrive in Phase 5.
export default function RootLayout() {
  return (
    <>
      <StatusBar style="light" />
      <Stack screenOptions={{ headerShown: false }} />
    </>
  );
}
