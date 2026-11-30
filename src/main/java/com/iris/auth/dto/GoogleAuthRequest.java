package com.iris.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code timezone} is only used when this sign-in creates a new account. */
public record GoogleAuthRequest(
        @NotBlank String idToken,
        @Size(max = 64) String timezone
) {
    public GoogleAuthRequest(String idToken) {
        this(idToken, null);
    }
}
