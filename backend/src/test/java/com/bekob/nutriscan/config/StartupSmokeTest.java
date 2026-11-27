package com.bekob.nutriscan.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import com.bekob.nutriscan.ai.cloudflare.CloudflareClient;
import com.bekob.nutriscan.ai.cloudflare.CloudflareTextParser;
import com.bekob.nutriscan.ai.cloudflare.CloudflareVisionProvider;
import com.bekob.nutriscan.nutrition.UsdaClient;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Loads the REAL application.properties and builds our configuration (properties, HTTP clients,
 * app-key filter, clock) plus the connection pool, with dummy secrets and without touching any
 * database or network: Hikari only connects when a connection is first used.
 *
 * <p>Why: in Phase 4 a wrong value ({@code idle-timeout=60s}) passed all unit tests and only
 * crashed when the jar was started (code review finding). This test fails on such mistakes.
 */
class StartupSmokeTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            // Dummy values: the test must not depend on anyone's .env.
            .withPropertyValues(
                    "DB_URL=jdbc:postgresql://localhost:1/never-used",
                    "DB_USER=test",
                    "DB_PASSWORD=test",
                    "CF_ACCOUNT_ID=test-account",
                    "CF_API_TOKEN=test-token",
                    "USDA_API_KEY=test-usda-key",
                    "APP_KEY=test-app-key-0123456789")
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    JacksonAutoConfiguration.class,
                    HttpClientAutoConfiguration.class,
                    ImperativeHttpClientAutoConfiguration.class,
                    RestClientAutoConfiguration.class,
                    DataSourceAutoConfiguration.class))
            .withUserConfiguration(HttpClientConfig.class, SecurityConfig.class, TimeConfig.class,
                    // The external-API classes too: a wrong constructor here (two constructors without
                    // @Autowired) passed every unit test and only failed at java -jar (2026-11-27).
                    CloudflareClient.class, CloudflareVisionProvider.class, CloudflareTextParser.class,
                    UsdaClient.class);

    @Test
    void configurationAndConnectionPoolStartFromTheRealProperties() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();

            HikariDataSource pool = (HikariDataSource) context.getBean(DataSource.class);
            assertThat(pool.getMaximumPoolSize()).isEqualTo(3);
            assertThat(pool.getMinimumIdle()).isZero();
            assertThat(pool.getIdleTimeout()).isEqualTo(60_000);
            assertThat(pool.getMaxLifetime()).isEqualTo(240_000);

            assertThat(context.getBean(CloudflareProperties.class).models().vision())
                    .isEqualTo("@cf/google/gemma-4-26b-a4b-it");
            assertThat(context.getBean(UsdaProperties.class).dataTypes())
                    .containsExactly("Survey (FNDDS)", "Foundation", "SR Legacy");
            assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneId.of("Europe/Sofia"));
            // The three protective filters, all on /api/*, in order: body size -> rate limit -> app key.
            List<String> filtersInOrder = context.getBeansOfType(FilterRegistrationBean.class).values().stream()
                    .sorted(Comparator.comparingInt(FilterRegistrationBean::getOrder))
                    .map(f -> f.getFilter().getClass().getSimpleName() + " " + f.getUrlPatterns())
                    .toList();
            assertThat(filtersInOrder).containsExactly(
                    "BodySizeLimitFilter [/api/*]", "RateLimitFilter [/api/*]", "AppKeyFilter [/api/*]");

            assertThat(context).hasSingleBean(CloudflareVisionProvider.class).hasSingleBean(CloudflareTextParser.class)
                    .hasSingleBean(UsdaClient.class);

            LimitsProperties limits = context.getBean(LimitsProperties.class);
            assertThat(limits.scansPerMinute()).isEqualTo(10);
            assertThat(limits.maxConcurrentScans()).isEqualTo(2);
            assertThat(limits.maxJsonBody().toKilobytes()).isEqualTo(64);
        });
    }

    @Test
    void missingAppKeyStopsTheStart() {
        runner.withPropertyValues("APP_KEY=short").run(context -> assertThat(context).hasFailed());
    }
}
