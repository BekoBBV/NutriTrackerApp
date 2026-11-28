package com.bekob.nutriscan.water;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.bekob.nutriscan.common.NotFoundException;
import com.bekob.nutriscan.profile.ProfileService;

class WaterServiceTest {

    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");
    /** 00:30 in Sofia on 28 Nov = 22:30 UTC on 27 Nov: "today" must be the 28th. */
    private static final Instant NOW = Instant.parse("2026-11-27T22:30:00Z");

    private final WaterEntryRepository repository = mock(WaterEntryRepository.class);
    private final ProfileService profile = mock(ProfileService.class);
    private final WaterService service = new WaterService(repository, profile, Clock.fixed(NOW, SOFIA));

    /** An entry as the database returns it: with an id (JPA sets it on save). */
    private static WaterEntry saved(long id, int ml) {
        WaterEntry e = new WaterEntry(ml, NOW);
        ReflectionTestUtils.setField(e, "id", id);
        return e;
    }

    @Test
    void todayUsesTheUsersTimeZoneAndSumsTheEntries() {
        when(profile.dailyWaterGoalMl()).thenReturn(2000);
        when(repository.findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(any(), any()))
                .thenReturn(List.of(saved(1, 250), saved(2, 500)));

        WaterDto.Day day = service.today();

        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        verify(repository).findByLoggedAtGreaterThanEqualAndLoggedAtLessThanOrderByLoggedAtAsc(from.capture(), to.capture());
        assertThat(day.date()).isEqualTo(LocalDate.of(2026, 11, 28));
        assertThat(from.getValue()).isEqualTo(Instant.parse("2026-11-27T22:00:00Z")); // midnight in Sofia (UTC+2)
        assertThat(to.getValue()).isEqualTo(Instant.parse("2026-11-28T22:00:00Z"));
        assertThat(day.totalMl()).isEqualTo(750);
        assertThat(day.goalMl()).isEqualTo(2000);
        assertThat(day.entries()).hasSize(2);
    }

    @Test
    void addStoresTheDrinkAtServerTime() {
        when(repository.save(any())).thenAnswer(inv -> {
            WaterEntry e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "id", 1L);
            return e;
        });

        service.add(250);

        ArgumentCaptor<WaterEntry> saved = ArgumentCaptor.forClass(WaterEntry.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAmountMl()).isEqualTo(250);
        assertThat(saved.getValue().getLoggedAt()).isEqualTo(NOW);
    }

    @Test
    void deletingAnUnknownEntryIs404() {
        when(repository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.delete(99)).isInstanceOf(NotFoundException.class);
        verify(repository, never()).deleteById(any());
    }
}
