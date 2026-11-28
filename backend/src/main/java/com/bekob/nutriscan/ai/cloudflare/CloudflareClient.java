package com.bekob.nutriscan.ai.cloudflare;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.bekob.nutriscan.common.AiQuotaExceededException;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.common.LogSafe;
import com.bekob.nutriscan.config.CloudflareProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * THE place where the backend calls Cloudflare Workers AI over HTTP.
 *
 * <p>One generic method runs any model by its ID:
 * {@code POST {baseUrl}/accounts/{accountId}/ai/run/{model}} with the Bearer token
 * (the token is added once in {@code HttpClientConfig}). The vision provider and the text parser
 * both go through here, so error handling and usage logging live in one spot.
 */
@Component
public class CloudflareClient {

    private static final Logger log = LoggerFactory.getLogger(CloudflareClient.class);

    /** Cloudflare error code: daily free allocation (10,000 neurons) used up. */
    static final int ERROR_DAILY_LIMIT = 3036;
    /** Cloudflare error code: model temporarily out of capacity. */
    static final int ERROR_OUT_OF_CAPACITY = 3040;
    /** Cloudflare error code: invalid input data (documented on the errors page). */
    static final int ERROR_INVALID_DATA = 5004;
    /**
     * Cloudflare error code: "Invalid data for image - corrupt image data". Not on the docs
     * page; observed live on 2026-11-27 when uploading a damaged JPEG.
     */
    static final int ERROR_INVALID_IMAGE = 8006;
    /** Cloudflare error code: request too large. */
    static final int ERROR_REQUEST_TOO_LARGE = 3006;

    private final RestClient restClient;
    private final CloudflareProperties props;
    private final JsonMapper jsonMapper;

    public CloudflareClient(RestClient cloudflareRestClient, CloudflareProperties props, JsonMapper jsonMapper) {
        this.restClient = cloudflareRestClient;
        this.props = props;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Runs a model and returns the {@code result} part of Cloudflare's response
     * ({@code { "success": true, "result": {...}, "errors": [] }}).
     *
     * @param model       model ID from config, e.g. "@cf/google/gemma-4-26b-a4b-it"
     * @param requestBody model-specific input; serialized to JSON
     */
    public JsonNode run(String model, Object requestBody) {
        // Built by concatenation on purpose: the model ID contains "/" which must stay
        // a real path separator (a {model} URI variable would encode it as %2F).
        String path = "/accounts/" + props.accountId() + "/ai/run/" + model;
        long start = System.nanoTime();

        JsonNode body;
        try {
            body = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            // Cloudflare answered with 4xx/5xx: read its error code to decide what to tell the user.
            throw translateError(model, e.getStatusCode().value(), e.getResponseBodyAsString());
        } catch (ResourceAccessException e) {
            // Timeout, DNS failure, no internet...
            throw new ExternalApiException("Cloudflare Workers AI could not be reached.", e);
        } catch (RestClientException e) {
            // Anything else, e.g. a 200 answer that isn't JSON (an HTML page from a proxy).
            throw new ExternalApiException("Cloudflare Workers AI returned an unreadable response.", e);
        }

        long ms = (System.nanoTime() - start) / 1_000_000;
        if (body == null || !body.path("success").asBoolean(false)) {
            throw new ExternalApiException("Cloudflare Workers AI returned an unsuccessful response.");
        }
        JsonNode result = body.path("result");

        // Log every call: which model, how long, how many neurons (free quota = 10,000/day).
        log.info("Cloudflare model={} took={}ms neurons={}", model, ms,
                result.path("usage").path("neurons").asDouble(Double.NaN));
        return result;
    }

    /** Maps Cloudflare's error JSON ({@code errors[0].code}) to our own exceptions. */
    RuntimeException translateError(String model, int httpStatus, String responseBody) {
        int code = -1;
        String message = "";
        try {
            JsonNode first = jsonMapper.readTree(responseBody).path("errors").path(0);
            code = first.path("code").asInt(-1);
            message = first.path("message").asString("");
        } catch (JacksonException ignored) {
            // Body wasn't JSON (e.g. an HTML error page): fall through with code -1.
        }
        log.warn("Cloudflare error model={} http={} code={} message={}", model, httpStatus, code, LogSafe.clean(message));

        if (code == ERROR_DAILY_LIMIT) {
            return new AiQuotaExceededException(
                    "The free daily AI limit is used up. It resets at 00:00 UTC (02:00 in Bulgaria in winter).");
        }
        if (code == ERROR_OUT_OF_CAPACITY) {
            return new ExternalApiException("The AI model is busy right now. Please try again in a moment.");
        }
        // These two are about OUR input (the photo), not a Cloudflare outage -> 400, not 502.
        if (code == ERROR_INVALID_DATA || code == ERROR_INVALID_IMAGE) {
            return new BadInputException("The image could not be processed (it may be damaged). Please try another photo.");
        }
        if (code == ERROR_REQUEST_TOO_LARGE) {
            return new BadInputException("The image is too large for the AI model. Please use a smaller photo.");
        }
        return new ExternalApiException("Cloudflare Workers AI error (HTTP " + httpStatus + ", code " + code + ").");
    }
}
