package com.bekob.nutriscan.profile;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProfileController.class)
class ProfileControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProfileService service;

    @Test
    void getsAndUpdatesTheGoal() throws Exception {
        when(service.get()).thenReturn(new ProfileDto(2000, 2000));
        when(service.update(any())).thenReturn(new ProfileDto(2200, 2500));

        mockMvc.perform(get("/api/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyKcalGoal").value(2000));
        mockMvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"dailyKcalGoal\": 2200}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyKcalGoal").value(2200));
    }

    @Test
    void goalOutsideTheDatabaseLimitsIsRejected() throws Exception {
        mockMvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"dailyKcalGoal\": 500}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("dailyKcalGoal")));
        mockMvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        // Water goal (Phase 7b): 500-6000 ml like the database CHECK.
        mockMvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyKcalGoal\": 2000, \"dailyWaterGoalMl\": 100}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("dailyWaterGoalMl")));
        verify(service, never()).update(any());
    }
}
