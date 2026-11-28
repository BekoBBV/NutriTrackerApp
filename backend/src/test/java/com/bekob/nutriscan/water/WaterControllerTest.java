package com.bekob.nutriscan.water;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(WaterController.class)
class WaterControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    WaterService waterService;

    @Test
    void addsReadsAndDeletes() throws Exception {
        Instant at = Instant.parse("2026-11-28T10:00:00Z");
        when(waterService.add(250)).thenReturn(new WaterDto.Entry(7, 250, at));
        when(waterService.today()).thenReturn(new WaterDto.Day(LocalDate.of(2026, 11, 28), 250, 2000,
                List.of(new WaterDto.Entry(7, 250, at))));

        mockMvc.perform(post("/api/water").contentType(MediaType.APPLICATION_JSON).content("{\"amountMl\": 250}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7));
        mockMvc.perform(get("/api/water"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMl").value(250))
                .andExpect(jsonPath("$.goalMl").value(2000));
        mockMvc.perform(delete("/api/water/7")).andExpect(status().isNoContent());
        verify(waterService).delete(7);
    }

    @Test
    void amountsOutsideTheDatabaseLimitsAreRejected() throws Exception {
        for (String body : List.of("{\"amountMl\": 0}", "{\"amountMl\": 2001}", "{}", "{\"amountMl\": \"lots\"}")) {
            mockMvc.perform(post("/api/water").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_INPUT"));
        }
        verify(waterService, never()).add(anyInt());
    }
}
