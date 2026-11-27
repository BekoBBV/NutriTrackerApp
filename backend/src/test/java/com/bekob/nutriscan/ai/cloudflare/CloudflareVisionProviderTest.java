package com.bekob.nutriscan.ai.cloudflare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.ExternalApiException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads answers in the exact shape Cloudflare returns, using a saved real response. */
class CloudflareVisionProviderTest {

    private static final String MODEL = "@cf/google/gemma-4-26b-a4b-it";
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void readsContentAndFinishReasonFromRealGemmaResponse() throws Exception {
        // Captured with scripts/test-vision.ps1 -SaveTo on the Bulgarian banana-juice label.
        JsonNode result;
        try (InputStream in = getClass().getResourceAsStream("/cloudflare/gemma-label-banana-juice.json")) {
            result = jsonMapper.readTree(in);
        }

        VisionResult vision = CloudflareVisionProvider.toVisionResult(result, MODEL);

        assertThat(vision.model()).isEqualTo(MODEL);
        assertThat(vision.finishReason()).isEqualTo("stop");
        assertThat(vision.truncated()).isFalse();
        assertThat(vision.text()).contains("\"energyKj\": 74").contains("\"proteinG\": 0.56");
    }

    @Test
    void cutOffAnswerIsMarkedTruncated() {
        JsonNode result = jsonMapper.readTree("""
                {"choices":[{"message":{"content":""},"finish_reason":"length"}]}""");

        assertThat(CloudflareVisionProvider.toVisionResult(result, MODEL).truncated()).isTrue();
    }

    @Test
    void missingChoicesIsAnExternalApiError() {
        JsonNode result = jsonMapper.readTree("{\"response\":\"unexpected shape\"}");

        assertThatThrownBy(() -> CloudflareVisionProvider.toVisionResult(result, MODEL))
                .isInstanceOf(ExternalApiException.class);
    }
}
