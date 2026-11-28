package com.bekob.nutriscan.config;

import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * HTTP clients for external APIs, each with its own key and its own time limit.
 *
 * <p>Time limits matter because one meal scan makes several calls in a row (vision, text model,
 * one USDA search per food, text model again). With one generous limit for everything, a hanging
 * service could keep the phone waiting for minutes (code review finding). Measured live:
 * Cloudflare answers in 1-10 s, USDA in 0.3-2.5 s.
 */
@Configuration
@EnableConfigurationProperties({CloudflareProperties.class, UsdaProperties.class, OpenFoodFactsProperties.class})
public class HttpClientConfig {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /** AI models need some time to answer; 3x the slowest call seen so far. */
    static final Duration CLOUDFLARE_READ_TIMEOUT = Duration.ofSeconds(30);
    /** A database search: if USDA hasn't answered in 8 s, it's down; fail fast and use the fallback. */
    static final Duration USDA_READ_TIMEOUT = Duration.ofSeconds(8);
    /** One product lookup; the phone is waiting in front of a scanned can. */
    static final Duration OPEN_FOOD_FACTS_READ_TIMEOUT = Duration.ofSeconds(8);

    @Bean
    RestClient cloudflareRestClient(RestClient.Builder builder, CloudflareProperties props) {
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiToken())
                .requestFactory(requestFactory(CLOUDFLARE_READ_TIMEOUT))
                .build();
    }

    /**
     * The USDA key goes in the X-Api-Key header (api.data.gov accepts it there), not in the
     * documented ?api_key= query parameter: URLs end up in error messages and logs, headers don't.
     */
    @Bean
    RestClient usdaRestClient(RestClient.Builder builder, UsdaProperties props) {
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader("X-Api-Key", props.apiKey())
                .requestFactory(requestFactory(USDA_READ_TIMEOUT))
                .build();
    }

    /** No key; Open Food Facts asks for an identifying User-Agent instead (see OpenFoodFactsProperties). */
    @Bean
    RestClient openFoodFactsRestClient(RestClient.Builder builder, OpenFoodFactsProperties props) {
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, props.userAgent())
                .requestFactory(requestFactory(OPEN_FOOD_FACTS_READ_TIMEOUT))
                .build();
    }

    private static ClientHttpRequestFactory requestFactory(Duration readTimeout) {
        return ClientHttpRequestFactoryBuilder.detect().build(
                HttpClientSettings.defaults().withConnectTimeout(CONNECT_TIMEOUT).withReadTimeout(readTimeout));
    }
}
