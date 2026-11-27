package com.bekob.nutriscan.log;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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

import com.bekob.nutriscan.common.NotFoundException;

/** Web layer only: validation, status codes and JSON shape. The service is a mock. */
@WebMvcTest(FoodLogController.class)
class FoodLogControllerTest {

    private static final String VALID = """
            {"name": "Banana juice", "source": "LABEL", "mealType": "BREAKFAST", "amount": 250, "unit": "ml",
             "aiModel": "@cf/google/gemma-4-26b-a4b-it",
             "per100": {"kcal": 17.6, "proteinG": 0.56, "carbsG": 10, "fatG": 0, "sugarG": 4.3}}""";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    FoodLogService service;

    @Test
    void logReturns201WithTheSavedEntry() throws Exception {
        when(service.log(any())).thenReturn(new FoodEntryDto(7, "Banana juice", null, null, Source.LABEL, true,
                "@cf/google/gemma-4-26b-a4b-it", null, MealType.BREAKFAST, 250, "ml", 44.0, 1.4, 25.0, 0.0, 10.8,
                Instant.parse("2026-11-27T06:00:00Z")));

        mockMvc.perform(post("/api/log").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.kcal").value(44.0))
                .andExpect(jsonPath("$.verified").value(true));
    }

    @Test
    void invalidEntriesAreRejectedBeforeTheService() throws Exception {
        String bad = """
                {"name": "", "source": "LABEL", "amount": 0, "unit": "kg", "per100": {"kcal": 2000}}""";

        mockMvc.perform(post("/api/log").contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_INPUT"))
                .andExpect(jsonPath("$.message").value(containsString("amount")))
                .andExpect(jsonPath("$.message").value(containsString("unit: must be \"g\" or \"ml\"")))
                .andExpect(jsonPath("$.message").value(containsString("per100.kcal")))
                .andExpect(jsonPath("$.message").value(containsString("name")));
        verify(service, never()).log(any());
    }

    @Test
    void unknownSourceIsBadInput() throws Exception {
        mockMvc.perform(post("/api/log").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.replace("\"LABEL\"", "\"PIZZA\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_INPUT"));
    }

    @Test
    void dayWithoutDateIsToday() throws Exception {
        when(service.today()).thenReturn(new DayLogDto(LocalDate.of(2026, 11, 27), 2000,
                new MacroTotals(0, 0, 0, 0), 2000, null, List.of()));

        mockMvc.perform(get("/api/log"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-11-27"))
                .andExpect(jsonPath("$.goalKcal").value(2000));
    }

    @Test
    void malformedDateIs400WithAHint() throws Exception {
        mockMvc.perform(get("/api/log").param("date", "27.11.2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("YYYY-MM-DD")));
    }

    @Test
    void deleteIs204OrNotFound() throws Exception {
        mockMvc.perform(delete("/api/log/1")).andExpect(status().isNoContent());

        doThrow(new NotFoundException("Log entry 99 not found.")).when(service).delete(99L);
        mockMvc.perform(delete("/api/log/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }
}
