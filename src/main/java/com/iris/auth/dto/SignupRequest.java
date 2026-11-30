package com.iris.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code timezone} is the device's IANA zone; optional for older clients. */
public record SignupRequest(
        @Email @NotBlank String email,
        @NotBlank @Size(min = 8, max = 100) String password,
        @Size(max = 120) String displayName,
        @Size(max = 64) String timezone
) {
    public SignupRequest(String email, String password, String displayName) {
        this(email, password, displayName, null);
    }
}
