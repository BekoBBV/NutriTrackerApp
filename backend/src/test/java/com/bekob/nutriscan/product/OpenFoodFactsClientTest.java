package com.bekob.nutriscan.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bekob.nutriscan.common.ExternalApiException;

/** HTTP level, with Open Food Facts' real answers saved on 2026-11-28 (no network in tests). */
class OpenFoodFactsClientTest {

    private static final String URL =
            "https://off.test/api/v3/product/90162602.json?fields=" + OpenFoodFactsClient.FIELDS;

    private final RestClient.Builder builder = RestClient.builder()
            .baseUrl("https://off.test")
            .defaultHeader("User-Agent", "NutriScan/1.0 (student project)");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OpenFoodFactsClient client = new OpenFoodFactsClient(builder.build());

    private static String fixture(String name) throws IOException {
        return new ClassPathResource("openfoodfacts/" + name).getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void returnsTheProductAndIdentifiesItself() throws IOException {
        server.expect(requestTo(URL))
                .andExpect(header("User-Agent", "NutriScan/1.0 (student project)"))
                .andRespond(withSuccess(fixture("product-90162602-red-bull.json"), MediaType.APPLICATION_JSON));

        assertThat(client.findProduct("90162602")).get()
                .satisfies(p -> assertThat(p.path("product_name").asString()).isEqualTo("Red Bull Energy Drink"));
        server.verify();
    }

    @Test
    void unknownProductIsEmptyNotAnError() throws IOException {
        // v3 answers 404 + {"status": "failure", "result": {"id": "product_not_found"}}.
        server.expect(requestTo(URL))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .body(fixture("product-not-found.json")));

        assertThat(client.findProduct("90162602")).isEmpty();
    }

    @Test
    void busyOpenFoodFactsIsATryAgainMessage() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.findProduct("90162602"))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("busy");
    }
}
