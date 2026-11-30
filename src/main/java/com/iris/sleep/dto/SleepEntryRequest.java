package com.iris.sleep.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record SleepEntryRequest(
        @NotNull Instant sleptAt,
        @NotNull Instant wokeAt,
        @Min(1) @Max(5) Integer quality,
        @Size(max = 500) String notes
) { }
