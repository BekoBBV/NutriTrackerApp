package com.bekob.nutriscan.nutrition;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.config.UsdaProperties;

import tools.jackson.databind.JsonNode;

/**
 * THE place where the backend calls USDA FoodData Central (the verified source of
 * nutrition values for meal photos). Key is sent as a header by {@code HttpClientConfig}.
 */
@Component
public class UsdaClient {

    private static final Logger log = LoggerFactory.getLogger(UsdaClient.class);

    // USDA nutrient IDs (checked against a live response on 2026-11-27).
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
        Map<String, Object> body = Map.of(
                "query", query,
                "dataType", props.dataTypes(),
                "pageSize", props.pageSize());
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
            int status = e.getStatusCode().value();
            log.warn("USDA error http={} query='{}'", status, query);
            if (status == 429) {
                throw new ExternalApiException("USDA FoodData Central rate limit reached. Please try again in an hour.");
            }
            if (status == 401 || status == 403) {
                throw new ExternalApiException("USDA FoodData Central rejected the API key.");
            }
            throw new ExternalApiException("USDA FoodData Central error (HTTP " + status + ").");
        } catch (RestClientException e) {
            // Timeout, no internet, or an answer that isn't JSON.
            throw new ExternalApiException("USDA FoodData Central could not be reached.", e);
        }

        List<UsdaFood> foods = parseSearch(response);
        log.info("USDA search query='{}' results={} took={}ms", query, foods.size(),
                (System.nanoTime() - start) / 1_000_000);
        return foods;
    }

    /** Package-private and static so a unit test can feed it a saved real response. */
    static List<UsdaFood> parseSearch(JsonNode response) {
        List<UsdaFood> foods = new ArrayList<>();
        if (response == null) {
            return foods;
        }
        for (JsonNode food : response.path("foods")) {
            JsonNode nutrients = food.path("foodNutrients");
            Double kcal = firstPresent(
                    nutrient(nutrients, ENERGY_KCAL),
                    nutrient(nutrients, ENERGY_ATWATER_GENERAL),
                    nutrient(nutrients, ENERGY_ATWATER_SPECIFIC));
            foods.add(new UsdaFood(
                    food.path("fdcId").asLong(),
                    food.path("description").asString(""),
                    food.path("dataType").asString(""),
                    kcal,
                    nutrient(nutrients, PROTEIN),
                    nutrient(nutrients, CARBS),
                    nutrient(nutrients, FAT),
                    nutrient(nutrients, SUGARS)));
        }
        return foods;
    }

    /** Value of one nutrient (per 100 g), or null if this food doesn't list it. */
    private static Double nutrient(JsonNode nutrients, int nutrientId) {
        for (JsonNode n : nutrients) {
            if (n.path("nutrientId").asInt() == nutrientId && n.path("value").isNumber()) {
                return n.path("value").asDouble();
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
