package com.bekob.nutriscan.scan;

/**
 * What the vision model READ from the label, exactly as printed (per 100 g / 100 ml).
 * Internal only: {@link LabelScanService} checks it and turns it into a {@link LabelScanDto}.
 * Any field the label doesn't show is {@code null}.
 */
record LabelReading(
        boolean nutritionLabel,
        String productName,
        String per100Unit,
        Double energyKj,
        Double energyKcal,
        Double fatG,
        Double saturatedFatG,
        Double carbsG,
        Double sugarsG,
        Double proteinG,
        Double saltG,
        Double fiberG,
        String servingSize) {
}
