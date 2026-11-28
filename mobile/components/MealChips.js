import { StyleSheet, View } from 'react-native';
import Chip from './Chip';
import { space } from '../theme';
import { mealLabel, MEALS } from '../lib/format';

/** Breakfast / Lunch / Dinner / Snack, one selected. */
export default function MealChips({ value, onChange }) {
  return (
    <View style={styles.chips}>
      {MEALS.map((m) => (
        <Chip key={m} label={mealLabel(m)} selected={m === value} onPress={() => onChange(m)} />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.s },
});
