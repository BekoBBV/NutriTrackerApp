package com.bekob.nutriscan.profile;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.bekob.nutriscan.profile.GoalCalculator.ActivityLevel;
import com.bekob.nutriscan.profile.GoalCalculator.GoalType;
import com.bekob.nutriscan.profile.GoalCalculator.Sex;

@WebMvcTest(ProfileController.class)
class ProfileControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProfileService service;

    private static final String BODY = """
            {"sex": "MALE", "age": 25, "heightCm": 180, "weightKg": 75, "activityLevel": "MODERATE", "goalType": "LOSE"}""";

    @Test
    void getsAndUpdatesTheGoals() throws Exception {
        when(service.get()).thenReturn(new ProfileDto(2000, 2000, false, false, null, null));
        when(service.updateGoals(any())).thenReturn(new ProfileDto(2200, 2500, false, false, null, null));

        mockMvc.perform(get("/api/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyKcalGoal").value(2000))
                .andExpect(jsonPath("$.onboardingDone").value(false));
        mockMvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyKcalGoal\": 2200, \"dailyWaterGoalMl\": 2500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyWaterGoalMl").value(2500));
    }

    @Test
    void goalsOutsideTheDatabaseLimitsAreRejected() throws Exception {
        for (String body : List.of("{\"dailyKcalGoal\": 500}", "{}", "{\"dailyKcalGoal\": 2000, \"dailyWaterGoalMl\": 100}")) {
            mockMvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(service, never()).updateGoals(any());
    }

    @Test
    void savesBodyDataAndReturnsTheExplainedCalculation() throws Exception {
        GoalCalculator.Result calc = GoalCalculator.calculate(Sex.MALE, 25, 180, 75, ActivityLevel.MODERATE, GoalType.LOSE);
        when(service.saveBody(any())).thenReturn(new ProfileDto(2220, 2500, true, false,
                new ProfileDto.Body(Sex.MALE, 25, 180, 75.0, ActivityLevel.MODERATE, GoalType.LOSE), calc));

        mockMvc.perform(put("/api/profile/body").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyKcalGoal").value(2220))
                .andExpect(jsonPath("$.calculation.bmr").value(1755))
                .andExpect(jsonPath("$.calculation.steps[0]").value(containsString("Resting energy (BMR)")));
    }

    @Test
    void bodyDataOutsideTheFormulasRangeIsRejected() throws Exception {
        for (String body : List.of(
                BODY.replace("\"age\": 25", "\"age\": 12"),
                BODY.replace("\"heightCm\": 180", "\"heightCm\": 300"),
                BODY.replace("\"weightKg\": 75", "\"weightKg\": 20"),
                BODY.replace("\"MODERATE\"", "\"COUCH\""),
                BODY.replace("\"sex\": \"MALE\", ", ""))) {
            mockMvc.perform(put("/api/profile/body").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_INPUT"));
        }
        verify(service, never()).saveBody(any());
    }

    @Test
    void skipAndUseCalculatedGoal() throws Exception {
        when(service.skipOnboarding()).thenReturn(new ProfileDto(2000, 2000, true, false, null, null));
        mockMvc.perform(post("/api/profile/onboarding/skip"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingDone").value(true));
        mockMvc.perform(post("/api/profile/goal/calculated")).andExpect(status().isOk());
        verify(service).useCalculatedGoal();
    }
}
