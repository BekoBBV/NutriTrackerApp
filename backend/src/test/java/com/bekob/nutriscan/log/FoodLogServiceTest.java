package com.bekob.nutriscan.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.bekob.nutriscan.common.BadInputException;
import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.nutrition.Per100;
import com.bekob.nutriscan.profile.ProfileService;

/**
 * Repository and profile are mocks; the clock is FIXED, so "today" and the midnight
 * edge cases are exact. Sofia is UTC+2 in winter: Sofia midnight = 22:00 UTC the day before.
 */
class FoodLogServiceTest {

    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");
    /** 27 Nov 2026, 12:00 in Sofia (10:00 UTC). */
    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private final FoodEntryRepository repository = mock(FoodEntryRepository.class);
    private final ProfileService profile = mock(ProfileService.class);
    private final FoodLogService service = new FoodLogService(repository, profile, Clock.fixed(NOW, SOFIA));

    @BeforeEach
    void setUp() {
        when(profile.dailyKcalGoal()).thenReturn(2000);
        // save() returns the entity with an id, like the database would.
        when(repository.save(any())).thenAnswer(inv -> {
            FoodEntry e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "id", 1L);
            return e;
        });
    }

    private static FoodEntry entry(long id, Source source, MealType meal, double kcal, Double protein, String loggedAt) {
        FoodEntry e = new FoodEntry("food " + id, null, null, source, null, null, meal, 100, "g",
                kcal, protein, 1.0, 1.0, null, Instant.parse(loggedAt));
        ReflectionTestUtils.setField(e, "id", id);
        return e;
    }

    private static LogEntryRequest bananaJuice(MealType meal) {
        return new LogEntryRequest("Banana juice", " ", null, Source.LABEL, "@cf/google/gemma-4-26b-a4b-it", null,
                meal, 250.0, "ml", new Per100(17.6, 0.56, 10.0, 0.0, 4.3));
    }

    @Test
    void logScalesPer100ValuesOnTheServer() {
        FoodEntryDto saved = service.log(bananaJuice(MealType.BREAKFAST));

        assertThat(saved.id()).isEqualTo(1L);
        assertThat(saved.kcal()).isEqualTo(44.0);      // 17.6 * 2.5
        assertThat(saved.proteinG()).isEqualTo(1.4);   // 0.56 * 2.5
        assertThat(saved.carbsG()).isEqualTo(25.0);
        assertThat(saved.sugarG()).isEqualTo(10.8);    // 10.75 -> 10.8
        assertThat(saved.brand()).as("blank -> null").isNull();
        assertThat(saved.mealType()).isEqualTo(MealType.BREAKFAST);
        assertThat(saved.verified()).isTrue();
        assertThat(saved.loggedAt()).isEqualTo(NOW);
    }

    @Test
    void missingMealTypeIsChosenFromTheUsersLocalTime() {
        // 10:00 UTC is 12:00 in Sofia -> lunch (in UTC it would wrongly be breakfast).
        assertThat(service.log(bananaJuice(null)).mealType()).isEqualTo(MealType.LUNCH);
    }

    @Test
    void dayQueriesFromSofiaMidnightToSofiaMidnight() {
        when(repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(any(), any()))
                .thenReturn(List.of());

        service.day(LocalDate.of(2026, 11, 27));

        verify(repository).findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(
                Instant.parse("2026-11-26T22:00:00Z"), Instant.parse("2026-11-27T22:00:00Z"));
    }

    @Test
    void dayGroupsByMealWithTotalsRemainingAndVerifiedShare() {
        when(repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(any(), any()))
                .thenReturn(List.of(
                        entry(1, Source.LABEL, MealType.BREAKFAST, 44.0, 1.4, "2026-11-27T06:00:00Z"),
                        entry(2, Source.MEAL_PHOTO, MealType.LUNCH, 258.0, 5.3, "2026-11-27T10:00:00Z")));

        DayLogDto day = service.day(LocalDate.of(2026, 11, 27));

        assertThat(day.meals()).extracting(DayLogDto.Meal::mealType)
                .containsExactly(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER, MealType.SNACK);
        assertThat(day.meals().get(0).entries()).singleElement().extracting(FoodEntryDto::id).isEqualTo(1L);
        assertThat(day.meals().get(2).entries()).as("empty meals are included").isEmpty();
        assertThat(day.totals().kcal()).isEqualTo(302.0);
        assertThat(day.totals().proteinG()).isEqualTo(6.7);
        assertThat(day.remainingKcal()).isEqualTo(1698.0);
        assertThat(day.goalKcal()).isEqualTo(2000);
        // Only the label's 44 of 302 kcal has a real amount: 14.57 % -> 15.
        assertThat(day.verifiedKcalPercent()).isEqualTo(15);
    }

    @Test
    void emptyDayHasNoVerifiedPercentInsteadOfAMisleadingZero() {
        when(repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(any(), any()))
                .thenReturn(List.of());

        DayLogDto day = service.day(LocalDate.of(2026, 11, 27));

        assertThat(day.verifiedKcalPercent()).isNull();
        assertThat(day.meals()).hasSize(4).allMatch(m -> m.entries().isEmpty());
        assertThat(day.remainingKcal()).isEqualTo(2000.0);
    }

    @Test
    void weekHasSevenRowsGroupedBySofiaDateAndAveragesProteinOverLoggedDays() {
        when(repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(
                Instant.parse("2026-11-20T22:00:00Z"), Instant.parse("2026-11-27T22:00:00Z")))
                .thenReturn(List.of(
                        // 25 Nov 23:30 Sofia (21:30 UTC) -> still 25 Nov
                        entry(1, Source.LABEL, MealType.SNACK, 2100.0, 30.0, "2026-11-25T21:30:00Z"),
                        // 27 Nov 00:30 Sofia (26 Nov 22:30 UTC!) -> 27 Nov, not 26
                        entry(2, Source.MANUAL, MealType.SNACK, 500.0, 50.0, "2026-11-26T22:30:00Z")));

        WeekDto week = service.week();

        assertThat(week.from()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(week.to()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(week.days()).hasSize(7);
        assertThat(week.days()).extracting(WeekDto.Day::kcal).containsExactly(0.0, 0.0, 0.0, 0.0, 2100.0, 0.0, 500.0);
        assertThat(week.days().get(4).overGoal()).isTrue();    // 2100 > 2000
        assertThat(week.days().get(6).overGoal()).isFalse();
        assertThat(week.loggedDays()).isEqualTo(2);
        assertThat(week.averageProteinG()).as("(30 + 50) / 2 logged days, not / 7").isEqualTo(40.0);
    }

    @Test
    void emptyWeekHasNoAverage() {
        when(repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(any(), any()))
                .thenReturn(List.of());

        WeekDto week = service.week();

        assertThat(week.averageProteinG()).isNull();
        assertThat(week.loggedDays()).isZero();
    }

    @Test
    void absurdDatesAreBadInputNotA500() {
        // Code review finding: +999999999-12-31 overflowed the date math.
        assertThatThrownBy(() -> service.day(LocalDate.MAX)).isInstanceOf(BadInputException.class);
        assertThatThrownBy(() -> service.day(LocalDate.of(1999, 12, 31))).hasMessageContaining("2000-01-01");
    }

    @Test
    void deletingAnUnknownEntryIsNotFound() {
        when(repository.existsById(99L)).thenReturn(false);
        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(NotFoundException.class);

        when(repository.existsById(1L)).thenReturn(true);
        service.delete(1L);
        verify(repository).deleteById(1L);
    }
}
