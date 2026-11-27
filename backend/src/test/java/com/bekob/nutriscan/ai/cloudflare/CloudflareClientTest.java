package com.bekob.nutriscan.ai.cloudflare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.bekob.nutriscan.common.AiQuotaExceededException;
import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.ExternalApiException;
import com.bekob.nutriscan.config.CloudflareProperties;

import tools.jackson.databind.json.JsonMapper;

/** Cloudflare error JSON -> our exceptions (codes from developers.cloudflare.com/workers-ai/platform/errors). */
class CloudflareClientTest {

    private final CloudflareClient client = new CloudflareClient(
            RestClient.create(),
            new CloudflareProperties("http://unused", "account", "token",
                    new CloudflareProperties.Models("vision", "text", "whisper")),
            JsonMapper.builder().build());

    @Test
    void dailyLimitBecomesQuotaException() {
        String body = """
                {"success":false,"errors":[{"code":3036,"message":"You have used up your daily free allocation of 10,000 neurons."}]}""";

        RuntimeException e = client.translateError("m", 429, body);

        assertThat(e).isInstanceOf(AiQuotaExceededException.class);
        assertThat(e.getMessage()).contains("00:00 UTC");
    }

    @Test
    void outOfCapacityBecomesTryAgainMessage() {
        String body = """
                {"success":false,"errors":[{"code":3040,"message":"Capacity temporarily exceeded"}]}""";

        RuntimeException e = client.translateError("m", 429, body);

        assertThat(e).isInstanceOf(ExternalApiException.class);
        assertThat(e.getMessage()).contains("try again");
    }

    @Test
    void badImageErrorsBecomeBadInputNot502() {
        assertThat(client.translateError("m", 400,
                "{\"errors\":[{\"code\":5004,\"message\":\"Invalid data type for base64 input\"}]}"))
                .isInstanceOf(BadInputException.class)
                .hasMessageContaining("could not be processed");
        // The code Cloudflare really sent for a damaged JPEG in our live test:
        assertThat(client.translateError("m", 400, "{\"errors\":[{\"code\":8006,"
                + "\"message\":\"AiError: AiError: Invalid data for image - reason corrupt image data\"}]}"))
                .isInstanceOf(BadInputException.class);
        assertThat(client.translateError("m", 413, "{\"errors\":[{\"code\":3006,\"message\":\"Request is too large\"}]}"))
                .isInstanceOf(BadInputException.class)
                .hasMessageContaining("too large");
    }

    @Test
    void propertiesStripQuotesAndSpacesFromSecrets() {
        // .env is read with .properties rules, so CF_API_TOKEN="abc " would keep the quotes.
        CloudflareProperties p = new CloudflareProperties("http://x", " \"acc123\" ", "'tok456' ",
                new CloudflareProperties.Models("v", "t", "w"));

        assertThat(p.accountId()).isEqualTo("acc123");
        assertThat(p.apiToken()).isEqualTo("tok456");
    }

    @Test
    void otherErrorsAndNonJsonBodiesBecomeExternalApiException() {
        assertThat(client.translateError("m", 400, "{\"errors\":[{\"code\":5007,\"message\":\"No such model\"}]}"))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("5007");
        assertThat(client.translateError("m", 502, "<html>Bad gateway</html>"))
                .isInstanceOf(ExternalApiException.class);
    }
}
