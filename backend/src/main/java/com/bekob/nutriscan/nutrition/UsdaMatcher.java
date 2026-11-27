package com.bekob.nutriscan.nutrition;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * FALLBACK picker: chooses a USDA food for a search term with a simple, free, predictable rule.
 *
 * <p>Normally the text model picks during the meal scan (it sees the dish and all candidates).
 * This rule is used when that isn't possible: the user typed or edited a name, or the text model
 * was unavailable. Live tests showed its limits: for "rice white cooked" it takes USDA's first
 * full match, "glutinous" rice, which is why the AI pick exists.
 *
 * <p>USDA's own ranking isn't enough: "spinach creamed" ranks "Babyfood, vegetables, spinach,
 * creamed" high, and "roasted zucchini" returns "Bread, zucchini" first. So:
 * <ol>
 *   <li>ignore foods without a kcal value (useless for us),</li>
 *   <li>take the first (USDA-ranked) food whose description contains EVERY word of the term,</li>
 *   <li>otherwise fall back to USDA's top result.</li>
 * </ol>
 * The chosen description is returned to the app, so the user always sees what was used.
 */
public final class UsdaMatcher {

    private UsdaMatcher() {
    }

    public static Optional<UsdaFood> pickBest(String searchTerm, List<UsdaFood> candidates) {
        List<UsdaFood> usable = candidates.stream().filter(f -> f.kcal() != null).toList();
        if (usable.isEmpty()) {
            return Optional.empty();
        }
        Set<String> wanted = words(searchTerm);
        return usable.stream()
                .filter(f -> words(f.description()).containsAll(wanted))
                .findFirst()
                .or(() -> Optional.of(usable.getFirst()));
    }

    /**
     * Lower-case words with a crude singular form ("eggs" -> "egg"), so that the term
     * "eggs boiled" matches "Egg, whole, cooked, hard-boiled".
     */
    static Set<String> words(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> !w.isBlank())
                .map(w -> w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w)
                .collect(Collectors.toSet());
    }
}
