package com.bekob.nutriscan.scan;

import java.util.List;

/**
 * What the vision model recognized on a plate. Internal only.
 *
 * @param food  false = the photo shows no food
 * @param items foods with the model's weight ESTIMATE (null = no estimate). Never calories.
 */
record MealReading(boolean food, List<Item> items) {

    record Item(String name, Integer estimatedGrams) {
    }
}
