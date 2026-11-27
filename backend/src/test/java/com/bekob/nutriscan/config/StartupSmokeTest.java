package com.bekob.nutriscan.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;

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
            .withUserConfiguration(HttpClientConfig.class, SecurityConfig.class, TimeConfig.class);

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
            assertThat(context.getBean(FilterRegistrationBean.class).getUrlPatterns()).containsExactly("/api/*");
        });
    }

    @Test
    void missingAppKeyStopsTheStart() {
        runner.withPropertyValues("APP_KEY=short").run(context -> assertThat(context).hasFailed());
    }
}
