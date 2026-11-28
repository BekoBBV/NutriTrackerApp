package com.bekob.nutriscan.product;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.bekob.nutriscan.common.ExternalApiException;

import tools.jackson.databind.JsonNode;

/**
 * THE place where the backend calls Open Food Facts (barcode -> packaged product). No key; the
 * User-Agent is set in {@code HttpClientConfig}. Uses API v3, the version the docs recommend
 * (checked 2026-11-28): an unknown product is a clean HTTP 404 there (v2 answers 200 + status 0).
 */
@Component
public class OpenFoodFactsClient {

    private static final Logger log = LoggerFactory.getLogger(OpenFoodFactsClient.class);

    /** Only what we use: keeps the answer small (a full product has hundreds of fields). */
    static final String FIELDS = String.join(",",
            "code", "product_name", "product_name_en", "generic_name", "brands", "quantity",
            "product_quantity", "product_quantity_unit", "serving_size", "serving_quantity",
            "serving_quantity_unit", "nutriments");

    private final RestClient restClient;

    public OpenFoodFactsClient(RestClient openFoodFactsRestClient) {
        this.restClient = openFoodFactsRestClient;
    }

    /** The "product" object for a barcode, or empty if Open Food Facts doesn't know it. */
    public Optional<JsonNode> findProduct(String barcode) {
        long start = System.nanoTime();
        JsonNode response;
        try {
            response = restClient.get()
                    // FIELDS is a constant in the template (not a variable), so its commas stay
                    // commas instead of %2C, as in the docs. The barcode is checked digits-only.
                    .uri("/api/v3/product/{barcode}.json?fields=" + FIELDS, barcode)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 404) {
                log.info("Open Food Facts barcode={} not found", barcode);
                return Optional.empty();
            }
            log.warn("Open Food Facts error http={} for barcode={}", status, barcode);
            throw new ExternalApiException(status == 429 || status == 503
                    ? "Open Food Facts is busy right now. Try again in a minute."
                    : "Open Food Facts error (HTTP " + status + ").");
        } catch (RestClientException e) {
            throw new ExternalApiException("Open Food Facts could not be reached.", e);
        }

        JsonNode product = response == null ? null : response.path("product");
        boolean found = product != null && product.isObject() && !product.isEmpty();
        log.info("Open Food Facts barcode={} found={} took={}ms", barcode, found, (System.nanoTime() - start) / 1_000_000);
        return found ? Optional.of(product) : Optional.empty();
    }
}
