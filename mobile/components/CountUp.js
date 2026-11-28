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
  const from = useRef(value);
  const frame = useRef(null);

  useEffect(() => {
    let cancelled = false;
    const start = from.current;
    if (start === value) return undefined;

    AccessibilityInfo.isReduceMotionEnabled().then((reduce) => {
      if (cancelled) return;
      if (reduce || start == null) {
        from.current = value;
        setShown(value);
        return;
      }
      const began = Date.now();
      const tick = () => {
        const t = Math.min(1, (Date.now() - began) / DURATION_MS);
        setShown(start + (value - start) * easeOut(t));
        if (t < 1) frame.current = requestAnimationFrame(tick);
        else from.current = value;
      };
      frame.current = requestAnimationFrame(tick);
    });

    return () => {
      cancelled = true;
      if (frame.current) cancelAnimationFrame(frame.current);
      from.current = value; // a new value mid-animation continues from the target, not from 0
    };
  }, [value]);

  return (
    <Text style={style} accessibilityLabel={format(value)} {...textProps}>
      {format(shown)}
    </Text>
  );
}
