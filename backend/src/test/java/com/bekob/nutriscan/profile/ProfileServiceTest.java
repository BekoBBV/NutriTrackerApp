package com.bekob.nutriscan.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.profile.GoalCalculator.ActivityLevel;
import com.bekob.nutriscan.profile.GoalCalculator.GoalType;
import com.bekob.nutriscan.profile.GoalCalculator.Sex;

/** The override rules, on a real entity (as Flyway V1-V4 leave it: goal 2000, water 2000, no body). */
class ProfileServiceTest {

    private static final ProfileDto.Body BERK_LIKE =
            new ProfileDto.Body(Sex.MALE, 25, 180, 75.0, ActivityLevel.MODERATE, GoalType.LOSE); // -> 2220 kcal, 2500 ml

    private final UserProfileRepository repository = mock(UserProfileRepository.class);
    private final ProfileService service = new ProfileService(repository);
    private UserProfile row;

    @BeforeEach
    void freshRow() {
        row = new UserProfile(2000);
        when(repository.findById(UserProfile.THE_ID)).thenReturn(Optional.of(row));
    }

    @Test
    void firstOnboardingSetsTheCalculatedGoalAndWater() {
        ProfileDto dto = service.saveBody(BERK_LIKE);

        assertThat(dto.onboardingDone()).isTrue();
        assertThat(dto.dailyKcalGoal()).isEqualTo(2220);
        assertThat(dto.dailyWaterGoalMl()).isEqualTo(2500);
        assertThat(dto.goalOverridden()).isFalse();
        assertThat(dto.calculation().steps()).hasSize(4);
    }

    @Test
    void aWaterGoalChosenBeforeOnboardingIsKept() {
        // Code review: Settings could set the water goal (7b) before onboarding existed (7c).
        service.updateGoals(new ProfileDto.Goals(2000, 3000));

        ProfileDto dto = service.saveBody(BERK_LIKE);

        assertThat(dto.dailyWaterGoalMl()).isEqualTo(3000);
        assertThat(dto.calculation().suggestedWaterMl()).isEqualTo(2500); // still shown in the explanation
    }

    @Test
    void anOwnGoalSurvivesNewBodyData() {
        service.saveBody(BERK_LIKE);
        service.updateGoals(new ProfileDto.Goals(2400, 3000)); // typed by the user

        ProfileDto dto = service.saveBody(new ProfileDto.Body(Sex.MALE, 25, 180, 80.0, ActivityLevel.MODERATE, GoalType.LOSE));

        assertThat(dto.goalOverridden()).isTrue();
        assertThat(dto.dailyKcalGoal()).isEqualTo(2400);   // kept
        assertThat(dto.dailyWaterGoalMl()).isEqualTo(3000); // water is only suggested once
        assertThat(dto.calculation().suggestedKcal()).isEqualTo(2300); // shown, not applied
    }

    @Test
    void typingTheSuggestionOrUsingItClearsTheOverride() {
        service.saveBody(BERK_LIKE);
        assertThat(service.updateGoals(new ProfileDto.Goals(2220, null)).goalOverridden()).isFalse();

        service.updateGoals(new ProfileDto.Goals(1900, null));
        ProfileDto back = service.useCalculatedGoal();

        assertThat(back.goalOverridden()).isFalse();
        assertThat(back.dailyKcalGoal()).isEqualTo(2220);
    }

    @Test
    void skippingKeepsTheGoalAndNeedsNoBodyData() {
        ProfileDto dto = service.skipOnboarding();

        assertThat(dto.onboardingDone()).isTrue();
        assertThat(dto.dailyKcalGoal()).isEqualTo(2000);
        assertThat(dto.body()).isNull();
        assertThat(dto.calculation()).isNull();
        assertThatThrownBy(service::useCalculatedGoal).isInstanceOf(BadInputException.class);
    }
}
