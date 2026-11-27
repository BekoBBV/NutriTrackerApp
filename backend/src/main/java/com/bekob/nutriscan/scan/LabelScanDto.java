package com.bekob.nutriscan.scan;

import java.util.List;

/**
 * Response of {@code POST /api/scan/label}: the label's values per 100 g / 100 ml.
 *
 * <p>Numbers are what the label prints (read by the AI); the only computed value is
 * {@code energyKcal} when the label shows kJ only (converted in Java, see warnings).
 *
 * @param model      the Cloudflare model that read the label, shown in the app as "Read by ..."
 * @param per100Unit "g" or "ml"
 * @param warnings   things the user should double-check before logging
 */
public record LabelScanDto(
        String model,
        String productName,
        String per100Unit,
        Double energyKcal,
        Double energyKj,
        Double fatG,
        Double saturatedFatG,
        Double carbsG,
        Double sugarsG,
        Double proteinG,
        Double saltG,
        Double fiberG,
        String servingSize,
        List<String> warnings) {
}
