package com.bekob.nutriscan.ai.cloudflare;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.bekob.nutriscan.common.AiQuotaExceededException;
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
    void otherErrorsAndNonJsonBodiesBecomeExternalApiException() {
        assertThat(client.translateError("m", 400, "{\"errors\":[{\"code\":5007,\"message\":\"No such model\"}]}"))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("5007");
        assertThat(client.translateError("m", 502, "<html>Bad gateway</html>"))
                .isInstanceOf(ExternalApiException.class);
    }
}
