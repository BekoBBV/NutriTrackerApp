package com.bekob.nutriscan.nutrition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.bekob.nutriscan.ai.TextParser;
import com.bekob.nutriscan.common.ExternalApiException;

/**
 * Food names -> the USDA entry each one should use. Shared by the meal scan (photo and text) and,
 * since the Phase 8 code review, by Calculate for foods the user renamed or added by hand.
 *
 * <ol>
 *   <li>text model: each name -> a USDA-style search term ("banana" -> "banana raw");</li>
 *   <li>USDA: the real top results for every term (only entries with a kcal value);</li>
 *   <li>text model: picks the best of those real entries per food (it can only choose, never invent);</li>
 *   <li>fallback: the free {@link UsdaMatcher} rule when the text model is unavailable.</li>
 * </ol>
 * Why Calculate needs this too: the rule alone picked "Bananas, dehydrated, or banana powder"
 * (346 kcal) for "banana" and "egg white" for "egg" (checked live); with steps 1-3 all 8 test
 * foods got the plain entry. A used-up daily quota ({@code AiQuotaExceededException}) is not
 * caught here: each caller decides (the scan reports it, Calculate falls back to the rule).
 */
@Component
public class UsdaFoodMatcher {

    private static final Logger log = LoggerFactory.getLogger(UsdaFoodMatcher.class);

    public static final String MATCHED_BY_AI = "ai";
    public static final String MATCHED_BY_RULE = "rule";

    private final TextParser textParser;
    private final UsdaClient usdaClient;

    public UsdaFoodMatcher(TextParser textParser, UsdaClient usdaClient) {
        this.textParser = textParser;
        this.usdaClient = usdaClient;
    }

    /**
     * @param searchTerm    the term used for the USDA search
     * @param food          the chosen USDA entry, or null if none fits
     * @param matchedBy     "ai" or "rule", null without a match
     * @param hadCandidates USDA returned at least one entry with kcal for the term
     */
    public record Match(String searchTerm, UsdaFood food, String matchedBy, boolean hadCandidates) {
    }

    /** @param textModel the text model that produced the search terms, or null if it was unavailable */
    public record Result(List<Match> matches, String textModel) {
    }

    /**
     * @param names               one per food, in order; the result has the same order
     * @param warnings            sentences for the user are added here
     * @param toleratesUsdaOutage true: an unreachable USDA gives "no matches" plus a warning (the scan
     *                            keeps the foods it already paid for); false: the error is thrown (502)
     */
    public Result match(List<String> names, List<String> warnings, boolean toleratesUsdaOutage) {
        // Step 1, text model: names -> USDA search terms.
        List<String> searchTerms = names;
        String textModel = null;
        try {
            TextParser.SearchTermsResult terms = textParser.toUsdaSearchTerms(names);
            searchTerms = terms.searchTerms();
            textModel = terms.model();
        } catch (ExternalApiException e) {
            log.warn("Text model unavailable, using the names as search terms: {}", e.getMessage());
            warnings.add("Food names could not be optimized for the USDA search; you may need to edit them.");
        }

        // Step 2, USDA: real candidate entries for every food (only ones with a kcal value).
        List<List<UsdaFood>> candidates = new ArrayList<>();
        try {
            for (String term : searchTerms) {
                candidates.add(usdaClient.search(term).stream().filter(f -> f.kcal() != null).toList());
            }
        } catch (ExternalApiException e) {
            if (!toleratesUsdaOutage) {
                throw e;
            }
            log.warn("USDA unavailable while matching foods: {}", e.getMessage());
            warnings.add("USDA could not be reached, so no foods were matched yet. Calculating will try again.");
            candidates = names.stream().map(n -> List.<UsdaFood>of()).toList();
        }

        // Steps 3 + 4: the text model picks among the real entries (or the fallback rule).
        List<Match> matches = pick(names, searchTerms, candidates, textModel != null, warnings);
        return new Result(List.copyOf(matches), textModel);
    }

    private List<Match> pick(List<String> names, List<String> searchTerms, List<List<UsdaFood>> candidates,
                             boolean textModelWorks, List<String> warnings) {
        // Ask the text model only about foods that have candidates; remember which item each question is.
        List<Integer> asked = new ArrayList<>();
        List<TextParser.PickQuestion> questions = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            if (!candidates.get(i).isEmpty()) {
                asked.add(i);
                questions.add(new TextParser.PickQuestion(names.get(i),
                        candidates.get(i).stream().map(UsdaFood::description).toList()));
            }
        }

        List<Match> matches = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            matches.add(new Match(searchTerms.get(i), null, null, !candidates.get(i).isEmpty()));
        }
        if (questions.isEmpty()) {
            return matches;
        }

        if (textModelWorks) {
            try {
                List<Integer> picks = textParser.pickBestOptions(questions).picks();
                for (int q = 0; q < asked.size(); q++) {
                    int item = asked.get(q);
                    // Don't trust the TextParser to return exactly one valid pick per question
                    // (a different implementation might not): missing or out of range = no pick.
                    int pick = q < picks.size() && picks.get(q) != null ? picks.get(q) : -1;
                    // -1 = the model found no option that is the same food: leave it unmatched.
                    if (pick >= 0 && pick < candidates.get(item).size()) {
                        matches.set(item, new Match(searchTerms.get(item), candidates.get(item).get(pick), MATCHED_BY_AI, true));
                    }
                }
                return matches;
            } catch (ExternalApiException e) {
                log.warn("Text model could not pick USDA matches, using the rule: {}", e.getMessage());
                warnings.add("USDA matches were chosen by a simple rule; please check them.");
            }
        }

        // Fallback: the simple, free rule.
        for (int item : asked) {
            Optional<UsdaFood> best = UsdaMatcher.pickBest(searchTerms.get(item), candidates.get(item));
            matches.set(item, new Match(searchTerms.get(item), best.orElse(null), best.isPresent() ? MATCHED_BY_RULE : null, true));
        }
        return matches;
    }
}
