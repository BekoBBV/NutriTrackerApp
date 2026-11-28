package com.bekob.nutriscan.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.common.ServerBusyException;
import com.bekob.nutriscan.config.LimitsProperties;

import org.springframework.util.unit.DataSize;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ProductServiceTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final OpenFoodFactsClient client = mock(OpenFoodFactsClient.class);
    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-11-28T12:00:30Z"), ZoneOffset.UTC);
    /** Budget of 2 lookups a minute for the whole server, to test the limit quickly. */
    private static LimitsProperties limits(int productLookups) {
        return new LimitsProperties(10, 20, 60, 120, productLookups, 2, DataSize.ofKilobytes(64));
    }

    private final ProductService service = new ProductService(client, limits(10), FIXED);

    private JsonNode redBull() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/openfoodfacts/product-90162602-red-bull.json")) {
            return jsonMapper.readTree(in).path("product");
        }
    }

    @Test
    void realRedBullEntryIsMappedAndItsKcalTypoIsCaught() throws Exception {
        // Live data, 2026-11-28: 463 kcal listed, but 194 kJ and 11 g sugar.
        ProductDto dto = ProductService.toDto("90162602", redBull());

        assertThat(dto.name()).isEqualTo("Red Bull Energy Drink");
        assertThat(dto.brand()).isEqualTo("Red Bull");
        assertThat(dto.per100Unit()).isEqualTo("ml");
        assertThat(dto.per100().kcal()).isEqualTo(463.0);    // what Open Food Facts says: shown, not hidden
        assertThat(dto.energyKj()).isEqualTo(194.0);
        assertThat(dto.suggestedKcal()).isEqualTo(46.4);     // 194 / 4.184, confirmed by the macros (44)
        assertThat(dto.per100().sugarG()).isEqualTo(11.0);
        assertThat(dto.warnings()).singleElement().asString().contains("probably a typo");
        assertThat(dto.servings()).extracting(ProductDto.Serving::label)
                .containsExactly("1 serving (250 ml)", "100 ml"); // serving = whole can: one chip
        assertThat(dto.source()).isEqualTo("Open Food Facts");
    }

    @Test
    void barcodeIsCheckedBeforeCallingOpenFoodFacts() {
        for (String bad : new String[] {"123", "12345678901234567", "9016260a", "../../admin"}) {
            assertThatThrownBy(() -> service.lookup(bad)).isInstanceOf(BadInputException.class);
        }
        verify(client, never()).findProduct(any());
    }

    @Test
    void unknownProductIs404WithThePhotoHint() {
        when(client.findProduct("4000000000000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.lookup("4000000000000"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Photograph the label");
    }

    @Test
    void theWholeServerSharesOneOpenFoodFactsBudget() {
        // Code review: a per-client limit alone let several clients together exceed Open Food Facts' limit.
        ProductService twoPerMinute = new ProductService(client, limits(2), FIXED);
        when(client.findProduct("4000000000000")).thenReturn(Optional.empty());

        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> twoPerMinute.lookup("4000000000000")).isInstanceOf(NotFoundException.class);
        }
        assertThatThrownBy(() -> twoPerMinute.lookup("4000000000000"))
                .isInstanceOf(ServerBusyException.class)
                .hasMessageContaining("Try again in a minute")
                // 12:00:30 -> the budget is fresh again in 30 s, sent as Retry-After.
                .extracting(e -> ((ServerBusyException) e).getRetryAfterSeconds()).isEqualTo(30);
        verify(client, org.mockito.Mockito.times(2)).findProduct("4000000000000");
    }

    @Test
    void invalidBarcodesDontUseTheBudget() {
        ProductService onePerMinute = new ProductService(client, limits(1), FIXED);
        when(client.findProduct("4000000000000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> onePerMinute.lookup("abc")).isInstanceOf(BadInputException.class);
        assertThatThrownBy(() -> onePerMinute.lookup("4000000000000")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void negativeValuesFromTheCommunityDatabaseAreIgnored() {
        JsonNode p = jsonMapper.readTree("""
                {"product_name": "Odd entry", "product_quantity": -5,
                 "nutriments": {"energy-kcal_100g": 120, "proteins_100g": -3, "carbohydrates_100g": "-1", "fat_100g": 2}}""");

        ProductDto dto = ProductService.toDto("12345678", p);

        assertThat(dto.per100().proteinG()).isNull();
        assertThat(dto.per100().carbsG()).isNull();
        assertThat(dto.per100().fatG()).isEqualTo(2.0);
        assertThat(dto.servings()).extracting(ProductDto.Serving::label).containsExactly("100 g");
    }

    @Test
    void sparseProductStillWorks() {
        JsonNode p = jsonMapper.readTree("""
                {"product_name": "Oats\\u0007 bag", "product_quantity": "500", "product_quantity_unit": "g",
                 "nutriments": {"energy-kj_100g": 1550, "proteins_100g": 13, "carbohydrates_100g": 59, "fat_100g": 7}}""");

        ProductDto dto = ProductService.toDto("12345678", p);

        assertThat(dto.name()).isEqualTo("Oats  bag");        // control character removed
        assertThat(dto.per100().kcal()).isEqualTo(370.5);     // only kJ: converted in Java
        assertThat(dto.warnings()).singleElement().asString().contains("only kJ");
        assertThat(dto.servings()).extracting(ProductDto.Serving::label).containsExactly("Whole pack (500 g)", "100 g");
    }
}
