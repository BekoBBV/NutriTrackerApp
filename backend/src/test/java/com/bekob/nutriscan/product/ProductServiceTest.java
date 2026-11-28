package com.bekob.nutriscan.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.NotFoundException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ProductServiceTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final OpenFoodFactsClient client = mock(OpenFoodFactsClient.class);
    private final ProductService service = new ProductService(client);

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
