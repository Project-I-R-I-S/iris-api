package com.iris.sleep;

import com.iris.common.exception.ResourceNotFoundException;
import com.iris.common.util.DayRange;
import com.iris.sleep.dto.SleepEntryRequest;
import com.iris.sleep.dto.SleepEntryResponse;
import com.iris.sleep.model.SleepEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class SleepService {

    static final Duration MAX_SESSION = Duration.ofHours(24);
    /** Small allowance for clock skew between the phone and the server. */
    private static final Duration FUTURE_TOLERANCE = Duration.ofMinutes(5);

    private final SleepRepository sleepRepository;

    public SleepService(SleepRepository sleepRepository) {
        this.sleepRepository = sleepRepository;
    }

    @Transactional
    public SleepEntryResponse create(UUID userId, SleepEntryRequest req) {
        validate(req);
        SleepEntry entry = SleepEntry.builder()
                .userId(userId)
                .sleptAt(req.sleptAt())
                .wokeAt(req.wokeAt())
                .quality(toShort(req.quality()))
                .notes(req.notes())
                .build();
        return SleepEntryResponse.from(sleepRepository.save(entry));
    }

    @Transactional
    public SleepEntryResponse update(UUID userId, UUID entryId, SleepEntryRequest req) {
        validate(req);
        SleepEntry entry = loadOwned(userId, entryId);
        entry.setSleptAt(req.sleptAt());
        entry.setWokeAt(req.wokeAt());
        entry.setQuality(toShort(req.quality()));
        entry.setNotes(req.notes());
        return SleepEntryResponse.from(entry);
    }

    @Transactional
    public void delete(UUID userId, UUID entryId) {
        sleepRepository.delete(loadOwned(userId, entryId));
    }

    @Transactional(readOnly = true)
    public List<SleepEntryResponse> listInRange(UUID userId, LocalDate from, LocalDate to, ZoneId zone) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("'to' must not be before 'from'");
        }
        Instant fromInstant = DayRange.of(from, zone).from();
        Instant toInstant = DayRange.of(to, zone).to();
        return sleepRepository.findForUserInRange(userId, fromInstant, toInstant)
                .stream().map(SleepEntryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public SleepEntryResponse latest(UUID userId) {
        return sleepRepository.findFirstByUserIdOrderByWokeAtDesc(userId)
                .map(SleepEntryResponse::from)
                .orElse(null);
    }

    private void validate(SleepEntryRequest req) {
        if (!req.wokeAt().isAfter(req.sleptAt())) {
            throw new IllegalArgumentException("Wake-up time must be after bedtime");
        }
        if (Duration.between(req.sleptAt(), req.wokeAt()).compareTo(MAX_SESSION) > 0) {
            throw new IllegalArgumentException("A sleep session can't be longer than 24 hours");
        }
        if (req.wokeAt().isAfter(Instant.now().plus(FUTURE_TOLERANCE))) {
            throw new IllegalArgumentException("Wake-up time can't be in the future");
        }
    }

    private static Short toShort(Integer quality) {
        return quality == null ? null : quality.shortValue();
    }

    private SleepEntry loadOwned(UUID userId, UUID entryId) {
        return sleepRepository.findByIdAndUserId(entryId, userId)
                .orElseThrow(() -> ResourceNotFoundException.forId("Sleep entry", entryId));
    }
}
