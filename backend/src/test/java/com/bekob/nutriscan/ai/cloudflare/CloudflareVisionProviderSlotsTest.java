package com.bekob.nutriscan.ai.cloudflare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import com.bekob.nutriscan.ai.VisionResult;
import com.bekob.nutriscan.common.ServerBusyException;
import com.bekob.nutriscan.config.CloudflareProperties;
import com.bekob.nutriscan.config.LimitsProperties;

import tools.jackson.databind.json.JsonMapper;

/** At most N vision calls at once; the next one gets "busy" instead of eating memory. */
class CloudflareVisionProviderSlotsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void secondScanIsBusyWhileTheOnlySlotIsTaken() throws Exception {
        CountDownLatch inCall = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CloudflareClient client = mock(CloudflareClient.class);
        when(client.run(anyString(), any())).thenAnswer(inv -> {
            inCall.countDown();
            release.await(5, TimeUnit.SECONDS); // keep the slot busy
            return JSON.readTree("{\"choices\":[{\"message\":{\"content\":\"{}\"},\"finish_reason\":\"stop\"}]}");
        });
        CloudflareVisionProvider provider = new CloudflareVisionProvider(client,
                new CloudflareProperties("http://x", "a", "t", new CloudflareProperties.Models("vision", "text", "w")),
                new LimitsProperties(10, 10, 10, 10, 1, DataSize.ofKilobytes(64)),
                50); // wait only 50 ms for a slot in this test

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<VisionResult> first = pool.submit(() -> provider.analyze(new byte[]{1}, "image/jpeg", "p"));
            assertThat(inCall.await(5, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> provider.analyze(new byte[]{1}, "image/jpeg", "p"))
                    .isInstanceOf(ServerBusyException.class);

            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS).finishReason()).isEqualTo("stop");
            // The slot was given back: the next scan works again.
            release.countDown();
            assertThat(provider.analyze(new byte[]{1}, "image/jpeg", "p").finishReason()).isEqualTo("stop");
        } finally {
            pool.shutdownNow();
        }
    }
}
