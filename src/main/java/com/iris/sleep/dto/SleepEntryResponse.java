package com.iris.sleep.dto;

import com.iris.sleep.model.SleepEntry;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record SleepEntryResponse(
        UUID id,
        Instant sleptAt,
        Instant wokeAt,
        long durationMinutes,
        Integer quality,
        String notes,
        Instant createdAt
) {
    public static SleepEntryResponse from(SleepEntry e) {
        return new SleepEntryResponse(
                e.getId(), e.getSleptAt(), e.getWokeAt(),
                Duration.between(e.getSleptAt(), e.getWokeAt()).toMinutes(),
                e.getQuality() == null ? null : e.getQuality().intValue(),
                e.getNotes(), e.getCreatedAt());
    }
}
