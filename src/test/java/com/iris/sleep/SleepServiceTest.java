package com.iris.sleep;

import com.iris.common.exception.ResourceNotFoundException;
import com.iris.sleep.dto.SleepEntryRequest;
import com.iris.sleep.dto.SleepEntryResponse;
import com.iris.sleep.model.SleepEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SleepServiceTest {

    @Mock
    private SleepRepository sleepRepository;

    @InjectMocks
    private SleepService sleepService;

    private final UUID userId = UUID.randomUUID();
    private final Instant wake = Instant.now().minus(Duration.ofHours(1));
    private final Instant bed = wake.minus(Duration.ofMinutes(450));

    @Test
    void create_persistsAndReportsDurationInMinutes() {
        when(sleepRepository.save(any(SleepEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        SleepEntryResponse res = sleepService.create(userId, new SleepEntryRequest(bed, wake, 4, "ok"));

        assertThat(res.durationMinutes()).isEqualTo(450);
        assertThat(res.quality()).isEqualTo(4);
        verify(sleepRepository).save(argThat(e -> e.getUserId().equals(userId)));
    }

    @Test
    void create_rejectsWakeBeforeBed() {
        assertThatThrownBy(() -> sleepService.create(userId, new SleepEntryRequest(wake, bed, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(sleepRepository);
    }

    @Test
    void create_rejectsSessionsLongerThan24Hours() {
        Instant longBed = wake.minus(Duration.ofHours(25));
        assertThatThrownBy(() -> sleepService.create(userId, new SleepEntryRequest(longBed, wake, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("24 hours");
    }

    @Test
    void create_rejectsWakeTimeInTheFuture() {
        Instant futureWake = Instant.now().plus(Duration.ofHours(2));
        assertThatThrownBy(() -> sleepService.create(userId,
                new SleepEntryRequest(futureWake.minus(Duration.ofHours(8)), futureWake, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void update_throwsNotFoundForAnotherUsersEntry() {
        UUID id = UUID.randomUUID();
        when(sleepRepository.findByIdAndUserId(id, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sleepService.update(userId, id, new SleepEntryRequest(bed, wake, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listInRange_queriesHalfOpenRangeCoveringWholeDays() {
        when(sleepRepository.findForUserInRange(any(), any(), any())).thenReturn(List.of());

        sleepService.listInRange(userId, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 7), ZoneOffset.UTC);

        verify(sleepRepository).findForUserInRange(userId,
                Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-11-08T00:00:00Z"));
    }

    @Test
    void listInRange_rejectsInvertedRange() {
        assertThatThrownBy(() -> sleepService.listInRange(userId,
                LocalDate.of(2026, 11, 7), LocalDate.of(2026, 11, 1), ZoneOffset.UTC))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void latest_returnsNullWhenNothingLogged() {
        when(sleepRepository.findFirstByUserIdOrderByWokeAtDesc(userId)).thenReturn(Optional.empty());
        assertThat(sleepService.latest(userId)).isNull();
    }
}
