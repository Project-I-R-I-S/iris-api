package com.iris.user.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

/** Partial update: null fields are left unchanged. */
public record UpdateUserRequest(
        @Size(max = 120) String displayName,
        @Past LocalDate dateOfBirth,
        @Pattern(regexp = "male|female|other|prefer_not_to_say") String sex,
        @Positive @DecimalMax("300") Double heightCm,
        LocalTime dayStartTime,
        LocalTime dayEndTime,
        @Size(max = 64) String timezone,
        @Positive @Max(10_000) Integer dailyWaterGoalMl,
        @Positive @Max(10_000) Integer dailyCalorieGoal,
        @Positive @Max(2_000) Integer dailyCaffeineLimitMg,
        @Positive @Max(200) Integer dailyFiberGoalG
) { }
