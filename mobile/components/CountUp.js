import { useEffect, useRef, useState } from 'react';
import { AccessibilityInfo, Text } from 'react-native';

const DURATION_MS = 600;
const easeOut = (t) => 1 - Math.pow(1 - t, 3);

/**
 * A number that counts from its old value to its new one (e.g. 1,240 -> 1,284 after Add).
 * The one piece of motion in the app: it shows what changed. Skipped when the iPhone's
 * "Reduce Motion" setting is on.
 */
export default function CountUp({ value, format, style, ...textProps }) {
  const [shown, setShown] = useState(value);
  // The number currently on screen. A new value that arrives mid-animation continues from here,
  // instead of jumping to the old target first (code review, Phase 8).
  const shownRef = useRef(value);
  const frame = useRef(null);

  useEffect(() => {
    let cancelled = false;
    const show = (v) => {
      shownRef.current = v;
      setShown(v);
    };

    AccessibilityInfo.isReduceMotionEnabled().then((reduce) => {
      if (cancelled) return;
      const start = shownRef.current;
      if (reduce || start == null || start === value) {
        show(value);
        return;
      }
      const began = Date.now();
      const tick = () => {
        if (cancelled) return;
        const t = Math.min(1, (Date.now() - began) / DURATION_MS);
        show(start + (value - start) * easeOut(t));
        if (t < 1) frame.current = requestAnimationFrame(tick);
      };
      frame.current = requestAnimationFrame(tick);
    });

    return () => {
      cancelled = true;
      if (frame.current) cancelAnimationFrame(frame.current);
    };
  }, [value]);

  return (
    <Text style={style} accessibilityLabel={format(value)} {...textProps}>
      {format(shown)}
    </Text>
  );
}
