import { useRef, useState } from 'react';
import { KeyboardAvoidingView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useIsFocused } from 'expo-router';
import { CameraView, useCameraPermissions } from 'expo-camera';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Haptics from 'expo-haptics';
import PillButton from '../../components/PillButton';
import TopBar from '../../components/TopBar';
import { colors, radius, space, type } from '../../theme';
import { isBarcode } from '../../lib/product';

// Food packages use EAN/UPC codes; leaving out QR & co. avoids reading the wrong code by accident.
const BARCODE_TYPES = ['ean13', 'ean8', 'upc_a', 'upc_e'];

/** Live camera that reads a product barcode, plus a field to type it in (bad light, damaged code). */
export default function BarcodeScreen() {
  const insets = useSafeAreaInsets();
  const focused = useIsFocused(); // Expo: only one camera preview at a time, unmount when not shown
  const [permission, requestPermission] = useCameraPermissions();
  const [typed, setTyped] = useState('');
  const handled = useRef(false); // the scanner reports the same code many times per second

  const open = (barcode) => {
    if (handled.current) return;
    handled.current = true;
    Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    router.replace({ pathname: '/product', params: { barcode } });
  };

  const onScanned = ({ data }) => {
    const digits = String(data ?? '').replace(/\D/g, '');
    if (isBarcode(digits)) open(digits);
  };

  return (
    <KeyboardAvoidingView behavior="padding" style={[styles.screen, { paddingTop: insets.top + space.s }]}>
      <View style={{ paddingHorizontal: space.l }}>
        <TopBar onCancel={() => router.back()} />
        <Text style={[type.title, { color: colors.text }]}>Scan a barcode</Text>
        <Text style={[type.small, { color: colors.muted }]}>
          Hold the barcode inside the frame. Values come from Open Food Facts.
        </Text>
      </View>

      <View style={styles.cameraBox}>
        {!permission ? null : permission.granted ? (
          focused ? (
            <CameraView
              style={StyleSheet.absoluteFill}
              facing="back"
              barcodeScannerSettings={{ barcodeTypes: BARCODE_TYPES }}
              onBarcodeScanned={onScanned}
            />
          ) : null
        ) : (
          <View style={styles.permission}>
            <Text style={[type.body, { color: colors.text, textAlign: 'center' }]}>
              {permission.canAskAgain
                ? 'NutriScan needs the camera to read barcodes.'
                : 'Camera access is off. Allow it in the iPhone Settings app, or type the barcode below.'}
            </Text>
            {permission.canAskAgain ? <PillButton label="Allow camera" onPress={requestPermission} /> : null}
          </View>
        )}
        <View pointerEvents="none" style={styles.frame} />
      </View>

      <View style={[styles.typeRow, { paddingBottom: Math.max(insets.bottom, space.l) }]}>
        <TextInput
          value={typed}
          onChangeText={(t) => setTyped(t.replace(/\D/g, '').slice(0, 14))}
          placeholder="Or type the numbers"
          placeholderTextColor={colors.muted}
          keyboardType="number-pad"
          style={styles.input}
          accessibilityLabel="Barcode number"
        />
        <PillButton label="Look up" variant="paper" disabled={!isBarcode(typed)} onPress={() => open(typed)} />
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  cameraBox: {
    flex: 1,
    margin: space.l,
    borderRadius: radius.card,
    overflow: 'hidden',
    backgroundColor: colors.card,
    alignItems: 'center',
    justifyContent: 'center',
  },
  // A wide frame: barcodes are wide, and it shows where to aim.
  frame: { width: '78%', height: 140, borderRadius: radius.label, borderWidth: 3, borderColor: colors.lime },
  permission: { ...StyleSheet.absoluteFillObject, alignItems: 'center', justifyContent: 'center', gap: space.l, padding: space.xl },
  typeRow: { flexDirection: 'row', gap: space.s, paddingHorizontal: space.l, alignItems: 'center' },
  input: {
    flex: 1,
    minHeight: 52,
    borderRadius: radius.pill,
    backgroundColor: colors.surface,
    color: colors.text,
    paddingHorizontal: space.l,
    fontSize: 17,
    fontWeight: '600',
  },
});
