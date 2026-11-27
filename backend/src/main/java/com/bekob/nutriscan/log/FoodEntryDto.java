package com.bekob.nutriscan.log;

import java.time.Instant;

/**
 * One logged food as the app sees it. Values are for the amount eaten.
 *
 * @param verified true if the amount is real (label, barcode, manual), false if AI-estimated
 */
public record FoodEntryDto(
        long id,
        String name,
        String brand,
        String barcode,
        Source source,
        boolean verified,
        String aiModel,
        Long usdaFdcId,
        MealType mealType,
        double amount,
        String unit,
        double kcal,
        Double proteinG,
        Double carbsG,
        Double fatG,
        Double sugarG,
        Instant loggedAt) {

    static FoodEntryDto from(FoodEntry e) {
        return new FoodEntryDto(e.getId(), e.getName(), e.getBrand(), e.getBarcode(), e.getSource(),
                e.getSource().verified(), e.getAiModel(), e.getUsdaFdcId(), e.getMealType(), e.getAmount(),
                e.getUnit(), e.getKcal(), e.getProteinG(), e.getCarbsG(), e.getFatG(), e.getSugarG(),
                e.getLoggedAt());
    }
}
