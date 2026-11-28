// Design tokens (design v2.2 "B1", approved by Berk 2026-11-28). Screens never hardcode colors or sizes.
//
// The rule behind the colors — each surface type has one job:
//   status color (lime / yellow / orange) = how today is going: only the big kcal card and the week bars
//   greyish-black cards + COLORED TEXT     = facts; the text color names the topic (see "topic colors")
//   white "paper"                          = only the scanned nutrition label (it imitates the printed one)
// Lime outside the status card marks kcal and the main action (+ button, Add button).

export const colors = {
  bg: '#000000', // true black: matches the reference and is cheapest on OLED iPhone screens
  card: '#1A1A1C', // greyish black (v2.2: replaces the white fact cards)
  surface: '#2A2A2D', // chips, inputs, steppers, tiles inside a card
  // Topic colors (v2.2): only for text, icons and small marks, never as card backgrounds.
  water: '#7CC8FF',
  body: '#D2C4FF',
  hairline: 'rgba(255,255,255,0.08)',
  text: '#FFFFFF',
  muted: '#8C8C8C',
  ink: '#000000', // text on paper and on status colors
  paper: '#FFFFFF',
  paperMuted: '#5C5C5C', // secondary text on paper (contrast > 4.5:1)
  lime: '#B8F15C',
  orange: '#F7A23B',
  danger: '#FF7A6B',
  // Macro colors (v2.2): one per macro, readable on the dark cards (contrast > 7:1 on card).
  protein: '#FF8FA3',
  carbs: '#FFC857',
  fat: '#6EE7C8',
  // Details on white paper cards and chrome (PLAN: no color codes in screens).
  paperPlaceholder: '#9A9A9A', // placeholder text on paper
  paperLine: '#BDBDBD', // underline = "tap to correct this value"
  paperEmpty: '#E4E4E4', // empty water dot, empty macro bar
  dangerOnPaper: '#B3261E', // error text on paper (contrast > 4.5:1)
  goalLine: '#5A5A5A', // dashed goal line in the week chart
  backdrop: 'rgba(0,0,0,0.6)', // behind the info box
};

/** Gradient stops for the kcal card, by day status (see lib/format.js dayStatus). */
export const statusGradients = {
  empty: ['#3A3A3A', '#262626', '#1A1A1A'],
  within: ['#E8FF7A', '#B8F15C', '#9BE8B8'],
  near: ['#FFF2A0', '#F5D547', '#F2BE4B'],
  over: ['#FFD3A1', '#F7A23B', '#F2785C'],
};

/** Text color that is readable on each status card. */
export const statusInk = {
  empty: colors.text,
  within: colors.ink,
  near: colors.ink,
  over: colors.ink,
};

/** Week bars: within goal, over goal, today (day not finished), no entries. */
export const barColors = {
  within: colors.lime,
  over: colors.orange,
  today: colors.paper,
  empty: '#2A2A2A',
};

// 8-pt rhythm with a 4-pt half step for tight spots.
export const space = { xs: 4, s: 8, m: 12, l: 16, xl: 24, xxl: 32 };

// Radius by size: big surfaces round, small controls less so; pills only for chips and buttons.
export const radius = { hero: 34, card: 26, label: 18, input: 12, pill: 999 };

// iPhone system font (SF Pro). Heavy weights are reserved for numbers: they are the app's voice.
export const type = {
  hero: { fontSize: 88, fontWeight: '900', letterSpacing: -2, fontVariant: ['tabular-nums'] },
  display: { fontSize: 72, fontWeight: '900', letterSpacing: -2, fontVariant: ['tabular-nums'] },
  title: { fontSize: 34, fontWeight: '900', letterSpacing: -1 },
  figure: { fontSize: 26, fontWeight: '900', letterSpacing: -1, fontVariant: ['tabular-nums'] },
  body: { fontSize: 15, fontWeight: '400' },
  bodyStrong: { fontSize: 15, fontWeight: '600' },
  small: { fontSize: 13, fontWeight: '400' },
  smallStrong: { fontSize: 13, fontWeight: '600' },
  caption: { fontSize: 11, fontWeight: '600' },
  time: { fontSize: 11, fontFamily: 'Menlo', fontVariant: ['tabular-nums'] },
};

/** Apple's minimum touch target. */
export const TOUCH = 44;
