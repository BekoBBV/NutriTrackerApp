package com.bekob.nutriscan.scan;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.bekob.nutriscan.ai.VisionProvider;
import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.nutrition.NutritionMath;

/**
 * Label photo -> per-100 nutrition values.
 *
 * <p>Flow: ask the vision model to READ the label as strict JSON -> parse it defensively
 * (retry once if unusable) -> reject photos without a label -> fill in kcal from kJ if
 * needed (in Java) -> add warnings the user should double-check.
 */
@Service
public class LabelScanService {

    private static final Logger log = LoggerFactory.getLogger(LabelScanService.class);

    /** First try + exactly one retry. Never loop: every call costs free-quota neurons. */
    static final int MAX_ATTEMPTS = 2;

    /**
     * kJ and kcal printed on the same label should agree (kJ / 4.184). Labels round,
     * so only differences above this many kcal are reported.
     */
    static final double KJ_KCAL_TOLERANCE = 2.0;

    /**
     * Printed kcal vs. the 4/4/9 estimate from the macros. Fiber, polyols or rounding cause
     * small differences, so we only warn when off by more than 15 kcal AND more than 25 %.
     */
    static final double MACRO_CHECK_MIN_KCAL = 15.0;
    static final double MACRO_CHECK_MIN_RATIO = 0.25;

    /**
     * The model's only job is to READ. It must not calculate or guess; missing = null.
     * English prompt (the app is English), with Bulgarian hints because labels here are Cyrillic.
     */
    static final String PROMPT = """
            You are reading a photo of a food nutrition label. The label may be in Bulgarian (Cyrillic) or another language.
            If the photo does not show a nutrition table, answer exactly: {"isNutritionLabel": false}
            Otherwise extract ONLY the values printed in the "per 100 g" or "per 100 ml" column. Do not use the per-portion column.
            Do NOT calculate, convert or estimate anything. If a value is not printed, use null.
            Bulgarian hints: Енергийна стойност = energy, Мазнини = fat, наситени мастни киселини = saturated fat,
            Въглехидрати = carbohydrates, от които захари = of which sugars, Белтъци = protein, Сол = salt, Фибри = fiber,
            порция = portion.
            servingSize: the portion size if it is printed anywhere on the label (e.g. "1 порция = 250 ml" -> "250 ml"), else null.
            productName: the product name if visible, else null.
            Use a dot as decimal separator in your answer (the label may use a comma).
            Answer with ONLY this JSON object, no markdown, no extra text:
            {"isNutritionLabel": true, "productName": string|null, "per100Unit": "g"|"ml", "energyKj": number|null,
             "energyKcal": number|null, "fatG": number|null, "saturatedFatG": number|null, "carbsG": number|null,
             "sugarsG": number|null, "proteinG": number|null, "saltG": number|null, "fiberG": number|null,
             "servingSize": string|null}
            """;

    private final VisionProvider visionProvider;
    private final LabelReadingParser parser;

    public LabelScanService(VisionProvider visionProvider, LabelReadingParser parser) {
        this.visionProvider = visionProvider;
        this.parser = parser;
    }

    public LabelScanDto scanLabel(byte[] image, String mimeType) {
        LabelReadingWithModel read = readLabel(image, mimeType);
        LabelReading r = read.reading();

        if (!r.nutritionLabel()) {
            throw new BadInputException("No nutrition label found in the photo. Try a sharper, closer photo of the table.");
        }
        if (!r.hasAnyValue()) {
            // Not retried: the same unreadable photo would give the same empty answer.
            throw new BadInputException("Couldn't read any values from the label. Try a sharper, closer photo of the table.");
        }

        List<String> warnings = new ArrayList<>();
        Double kcal = resolveKcal(r, warnings);
        checkAgainstMacros(kcal, r, warnings);

        String unit = normalizeUnit(r.per100Unit());
        if (unit == null) {
            unit = "g";
            warnings.add("Couldn't tell if values are per 100 g or per 100 ml; assumed per 100 g.");
        }
        if (r.servingSize() == null) {
            warnings.add("No serving size found on the label.");
        }

        return new LabelScanDto(read.model(), r.productName(), unit, kcal, r.energyKj(),
                r.fatG(), r.saturatedFatG(), r.carbsG(), r.sugarsG(), r.proteinG(),
                r.saltG(), r.fiberG(), r.servingSize(), List.copyOf(warnings));
    }

    /**
     * Calls the model, retrying exactly once if the answer is not parseable JSON
     * (a second try can phrase it differently).
     */
    private LabelReadingWithModel readLabel(byte[] image, String mimeType) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            VisionResult result = visionProvider.analyze(image, mimeType, PROMPT);
            if (result.truncated()) {
                // Ran out of tokens. The identical request at temperature 0 would be cut off
                // again, so retrying would only burn quota: fail right away.
                log.warn("Label answer from {} was cut off (finish_reason=length)", result.model());
                throw new ExternalApiException("The AI's answer was cut off. Please try again with a closer photo of just the table.");
            }
            Optional<LabelReading> reading = parser.parse(result.text());
            if (reading.isPresent()) {
                return new LabelReadingWithModel(reading.get(), result.model());
            }
            log.warn("Unusable label answer from {} (attempt {}/{}, finish_reason={})",
                    result.model(), attempt, MAX_ATTEMPTS, result.finishReason());
        }
        throw new ExternalApiException("The AI couldn't read the label (invalid answer twice). Please try another photo.");
    }

    /**
     * Picks the kcal value: printed kcal wins; if only kJ is printed, convert in Java.
     * The AI is told never to convert, so a converted value can't sneak in from the model.
     */
    private static Double resolveKcal(LabelReading r, List<String> warnings) {
        Double kcal = r.energyKcal();
        Double kj = r.energyKj();

        if (kcal == null && kj != null) {
            kcal = NutritionMath.kjToKcal(kj);
            warnings.add("Only kJ printed; converted to kcal in code (" + kj + " kJ ÷ 4.184 = " + kcal + " kcal).");
        } else if (kcal == null) {
            warnings.add("No energy value found; please enter kcal manually.");
        } else if (kj != null && Math.abs(NutritionMath.kjToKcal(kj) - kcal) > KJ_KCAL_TOLERANCE) {
            warnings.add("kJ and kcal on the label don't match (" + kj + " kJ ≈ " + NutritionMath.kjToKcal(kj)
                    + " kcal, label says " + kcal + "). Using the printed kcal.");
        }
        return kcal;
    }

    /** Warns (never corrects) when printed kcal is far from what the macros suggest. */
    private static void checkAgainstMacros(Double kcal, LabelReading r, List<String> warnings) {
        if (kcal == null || r.carbsG() == null || r.proteinG() == null || r.fatG() == null) {
            return;
        }
        double estimate = NutritionMath.estimateKcalFromMacros(r.carbsG(), r.proteinG(), r.fatG());
        double diff = Math.abs(estimate - kcal);
        if (diff > MACRO_CHECK_MIN_KCAL && diff > MACRO_CHECK_MIN_RATIO * Math.max(kcal, estimate)) {
            warnings.add("Label values look inconsistent: it prints " + kcal + " kcal, but its macros suggest about "
                    + estimate + " kcal. Using the printed value; please check the label.");
        }
    }

    /** Unit words we accept, after digits, spaces and "per"/"на" are removed. */
    private static final Set<String> ML_WORDS = Set.of("ml", "мл", "milliliter", "milliliters", "millilitre", "millilitres");
    private static final Set<String> G_WORDS = Set.of("g", "gr", "gram", "grams", "г", "гр", "грам", "грама");

    /**
     * Maps what the model wrote to "g" or "ml". Models don't always follow the format exactly,
     * so "100 ml", "per 100 ml", "100g" or "грама" must still work. Unknown -> null.
     */
    static String normalizeUnit(String unit) {
        if (unit == null) {
            return null;
        }
        // Keep letters only (Latin + Cyrillic): "per 100 ml" -> "perml" -> "ml"
        String u = unit.toLowerCase().replaceAll("[^a-zа-я]", "");
        if (u.startsWith("per")) {
            u = u.substring(3);
        } else if (u.startsWith("на")) {
            u = u.substring(2);
        }
        if (ML_WORDS.contains(u)) {
            return "ml";
        }
        if (G_WORDS.contains(u)) {
            return "g";
        }
        return null;
    }

    /** The parsed reading plus the ID of the model that produced it. */
    private record LabelReadingWithModel(LabelReading reading, String model) {
    }
}
