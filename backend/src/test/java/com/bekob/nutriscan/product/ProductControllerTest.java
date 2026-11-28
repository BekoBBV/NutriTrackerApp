package com.bekob.nutriscan.product;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.nutrition.Per100;

@WebMvcTest(ProductController.class)
class ProductControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProductService productService;

    @Test
    void returnsTheProductWithItsSuggestion() throws Exception {
        when(productService.lookup("90162602")).thenReturn(new ProductDto("90162602", "Red Bull Energy Drink", "Red Bull",
                "ml", new Per100(463.0, 0.0, 11.0, 0.0, 11.0), 194.0, 46.4,
                List.of(new ProductDto.Serving("1 serving (250 ml)", 250)), List.of("probably a typo"), "Open Food Facts"));

        mockMvc.perform(get("/api/products/90162602"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.per100.kcal").value(463.0))
                .andExpect(jsonPath("$.suggestedKcal").value(46.4))
                .andExpect(jsonPath("$.servings[0].amount").value(250))
                .andExpect(jsonPath("$.source").value("Open Food Facts"));
    }

    @Test
    void unknownProductIs404WithAReadableMessage() throws Exception {
        when(productService.lookup("4000000000000"))
                .thenThrow(new NotFoundException("This product isn't in Open Food Facts. Photograph the label instead."));

        mockMvc.perform(get("/api/products/4000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("This product isn't in Open Food Facts. Photograph the label instead."));
    }
}
