import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';

// TEMPORARY screen: proves the phone can reach the Spring Boot backend (GET /api/health).
// Phase 5 replaces this with the real Today screen, and the fetch moves into api.js.

// Inlined at bundle time from mobile/.env. Must be a LAN IP or a public URL,
// never "localhost": on the phone, localhost is the phone itself.
const API_URL = process.env.EXPO_PUBLIC_API_URL;

export default function HelloScreen() {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [data, setData] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    // Abort after 10 s so a firewall block shows an error instead of spinning forever.
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 10000);
    try {
      const res = await fetch(`${API_URL}/api/health`, { signal: controller.signal });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      setData(await res.json());
    } catch (e) {
      setError(e.name === 'AbortError' ? 'Timed out: is the PC on and port 8080 allowed?' : e.message);
    } finally {
      clearTimeout(timer);
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <View style={styles.screen}>
      <Text style={styles.title}>NUTRISCAN</Text>
      <Text style={styles.muted}>Backend: {API_URL ?? '(EXPO_PUBLIC_API_URL not set)'}</Text>

      <View style={styles.card}>
        {loading && <ActivityIndicator color="#B8F15C" />}
        {!loading && error && <Text style={styles.error}>{error}</Text>}
        {!loading && data && (
          <>
            <Text style={styles.big}>Backend status: {data.status}</Text>
            <Text style={styles.muted}>{data.serverTime}</Text>
          </>
        )}
      </View>

      <Pressable style={styles.pill} onPress={load}>
        <Text style={styles.pillText}>Retry</Text>
      </Pressable>
    </View>
  );
}

// Colors are hardcoded here only because this screen is throwaway;
// from Phase 5 everything comes from theme.js.
const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: '#0B0B0B', padding: 24, paddingTop: 80, gap: 16 },
  title: { color: '#FFFFFF', fontSize: 32, fontWeight: '800', letterSpacing: 1 },
  card: { backgroundColor: '#1C1C1C', borderRadius: 24, padding: 24, gap: 8, minHeight: 100, justifyContent: 'center' },
  big: { color: '#B8F15C', fontSize: 20, fontWeight: '700' },
  muted: { color: '#8C8C8C' },
  error: { color: '#F7A23B' },
  pill: { backgroundColor: '#2A2A2A', borderRadius: 999, paddingVertical: 12, alignItems: 'center' },
  pillText: { color: '#FFFFFF', fontWeight: '600' },
});
