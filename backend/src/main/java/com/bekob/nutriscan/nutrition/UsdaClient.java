package com.bekob.nutriscan.nutrition;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.common.LogSafe;
import com.bekob.nutriscan.config.UsdaProperties;

import tools.jackson.databind.JsonNode;

/**
 * THE place where the backend calls USDA FoodData Central (the verified source of
 * nutrition values for meal photos). Key is sent as a header by {@code HttpClientConfig}.
 */
@Component
public class UsdaClient {

    private static final Logger log = LoggerFactory.getLogger(UsdaClient.class);

    // USDA nutrient IDs (checked against live responses on 2026-11-27).
    static final int ENERGY_KCAL = 1008;
    /** Foundation foods have no 1008; they report energy as Atwater general / specific factors. */
    static final int ENERGY_ATWATER_GENERAL = 2047;
    static final int ENERGY_ATWATER_SPECIFIC = 2048;
    static final int PROTEIN = 1003;
    static final int FAT = 1004;
    static final int CARBS = 1005;
    static final int SUGARS = 2000;

    private final RestClient restClient;
    private final UsdaProperties props;

    public UsdaClient(RestClient usdaRestClient, UsdaProperties props) {
        this.restClient = usdaRestClient;
        this.props = props;
    }

    /** Searches generic foods (no brands) and returns the top results, best first by USDA's ranking. */
    public List<UsdaFood> search(String query) {
        return search(query, props.pageSize());
    }

    /** Same, with an explicit number of results (manual search shows more than the scan considers). */
    public List<UsdaFood> search(String query, int pageSize) {
        Map<String, Object> body = Map.of(
                "query", query,
                "dataType", props.dataTypes(),
                "pageSize", pageSize);
        long start = System.nanoTime();
        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/foods/search")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw translateError(e.getStatusCode().value(), "search '" + LogSafe.clean(query) + "'");
        } catch (RestClientException e) {
            // Timeout, no internet, or an answer that isn't JSON.
            throw new ExternalApiException("USDA FoodData Central could not be reached.", e);
        }

        List<UsdaFood> foods = parseSearch(response);
        log.info("USDA search query='{}' results={} took={}ms", LogSafe.clean(query), foods.size(),
                (System.nanoTime() - start) / 1_000_000);
        return foods;
    }

    /**
     * One food by its USDA ID, e.g. the one the AI picked during the meal scan.
     * Empty if USDA doesn't know the ID (404).
     */
    public Optional<UsdaFood> getFood(long fdcId) {
        JsonNode response;
        try {
            response = restClient.get()
                    .uri("/food/{fdcId}", fdcId)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw translateError(e.getStatusCode().value(), "food " + fdcId);
        } catch (RestClientException e) {
            throw new ExternalApiException("USDA FoodData Central could not be reached.", e);
        }
        return response == null ? Optional.empty() : Optional.of(toFood(response));
    }

    private static ExternalApiException translateError(int status, String what) {
        log.warn("USDA error http={} for {}", status, what);
        if (status == 429) {
            return new ExternalApiException("USDA FoodData Central rate limit reached. Please try again in an hour.");
        }
        if (status == 401 || status == 403) {
            return new ExternalApiException("USDA FoodData Central rejected the API key.");
        }
        return new ExternalApiException("USDA FoodData Central error (HTTP " + status + ").");
    }

    /** Search response -> foods. Package-private and static for tests with saved real responses. */
    static List<UsdaFood> parseSearch(JsonNode response) {
        List<UsdaFood> foods = new ArrayList<>();
        if (response == null) {
            return foods;
        }
        for (JsonNode food : response.path("foods")) {
            foods.add(toFood(food));
        }
        return foods;
    }

    /** One food object, from a search result or from /food/{fdcId} (their nutrient lists differ). */
    static UsdaFood toFood(JsonNode food) {
        JsonNode nutrients = food.path("foodNutrients");
        Double kcal = firstPresent(
                nutrient(nutrients, ENERGY_KCAL),
                nutrient(nutrients, ENERGY_ATWATER_GENERAL),
                nutrient(nutrients, ENERGY_ATWATER_SPECIFIC));
        return new UsdaFood(
                food.path("fdcId").asLong(),
                food.path("description").asString(""),
                food.path("dataType").asString(""),
                kcal,
                nutrient(nutrients, PROTEIN),
                nutrient(nutrients, CARBS),
                nutrient(nutrients, FAT),
                nutrient(nutrients, SUGARS));
    }

    /**
     * Value of one nutrient (per 100 g), or null if this food doesn't list it.
     * Search results say {"nutrientId": 1008, "value": 129};
     * /food/{fdcId} says {"nutrient": {"id": 1008}, "amount": 129}. We accept both.
     */
    private static Double nutrient(JsonNode nutrients, int nutrientId) {
        for (JsonNode n : nutrients) {
            boolean searchShape = n.path("nutrientId").asInt() == nutrientId && n.path("value").isNumber();
            if (searchShape) {
                return n.path("value").asDouble();
            }
            boolean detailShape = n.path("nutrient").path("id").asInt() == nutrientId && n.path("amount").isNumber();
            if (detailShape) {
                return n.path("amount").asDouble();
            }
        }
        return null;
    }

    private static Double firstPresent(Double... values) {
        for (Double v : values) {
            if (v != null) {
                return v;
            }
        }
        return null;
    }
}
