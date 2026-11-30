package com.iris.common.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimezonesTest {

    @Test
    void requireValid_acceptsIanaIds() {
        assertThat(Timezones.requireValid("Europe/London")).isEqualTo("Europe/London");
        assertThat(Timezones.requireValid(" UTC ")).isEqualTo("UTC");
    }

    @Test
    void requireValid_rejectsUnknownZones() {
        assertThatThrownBy(() -> Timezones.requireValid("Mars/Olympus"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Mars/Olympus");
    }

    @Test
    void orDefault_fallsBackForMissingOrInvalid() {
        assertThat(Timezones.orDefault(null)).isEqualTo(Timezones.DEFAULT);
        assertThat(Timezones.orDefault("")).isEqualTo(Timezones.DEFAULT);
        assertThat(Timezones.orDefault("nope")).isEqualTo(Timezones.DEFAULT);
        assertThat(Timezones.orDefault("America/New_York")).isEqualTo("America/New_York");
    }
}
