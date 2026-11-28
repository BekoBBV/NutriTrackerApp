import { fireEvent, render, screen } from '@testing-library/react-native';
import TabBar from '../components/TabBar';

// Regression test: the tab bar once used a `navigation` prop that expo-router (SDK 58) does not pass,
// so Week and Settings did not open on the phone. These are the props expo-router really passes
// (BottomTabView.js: state, descriptors, emitter, navigateToTab, insets).

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));
// Icons don't matter here, and their font loader needs native modules Jest doesn't have.
jest.mock('@expo/vector-icons', () => ({ Feather: () => null }));

function props({ index = 0, preventDefault = false } = {}) {
  const routes = ['index', 'week', 'settings'].map((name) => ({ key: `${name}-key`, name }));
  const titles = { index: 'Today', week: 'Week', settings: 'Settings' };
  return {
    state: { index, routes },
    descriptors: Object.fromEntries(routes.map((r) => [r.key, { options: { title: titles[r.name] } }])),
    emitter: { emit: jest.fn(() => ({ defaultPrevented: preventDefault })) },
    navigateToTab: jest.fn(),
    insets: { top: 0, right: 0, bottom: 34, left: 0 },
  };
}

describe('TabBar', () => {
  beforeEach(() => mockPush.mockClear());

  it('opens another tab through navigateToTab', async () => {
    const p = props();
    await render(<TabBar {...p} />);

    await fireEvent.press(screen.getByLabelText('Week'));

    expect(p.emitter.emit).toHaveBeenCalledWith({ type: 'tabPress', target: 'week-key', canPreventDefault: true });
    expect(p.navigateToTab).toHaveBeenCalledWith('week-key');
  });

  it('does not navigate to the tab that is already open', async () => {
    const p = props({ index: 2 });
    await render(<TabBar {...p} />);

    await fireEvent.press(screen.getByLabelText('Settings'));

    expect(p.navigateToTab).not.toHaveBeenCalled();
  });

  it('respects a screen that prevents the tab press', async () => {
    const p = props({ preventDefault: true });
    await render(<TabBar {...p} />);

    await fireEvent.press(screen.getByLabelText('Settings'));

    expect(p.navigateToTab).not.toHaveBeenCalled();
  });

  it('opens the add sheet from the + button', async () => {
    await render(<TabBar {...props()} />);

    await fireEvent.press(screen.getByLabelText('Add food'));

    expect(mockPush).toHaveBeenCalledWith('/add');
  });
});
