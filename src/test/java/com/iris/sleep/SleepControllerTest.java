package com.iris.sleep;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iris.common.security.AuthenticatedUser;
import com.iris.common.security.JwtAuthenticationFilter;
import com.iris.sleep.dto.SleepEntryRequest;
import com.iris.sleep.dto.SleepEntryResponse;
import com.iris.user.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = SleepController.class)
@AutoConfigureMockMvc(addFilters = false)
class SleepControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SleepService sleepService;
    @MockBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockBean
    private UserService userService;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void authenticate() {
        var principal = new AuthenticatedUser(userId, "user@example.com");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void create_returns201WithDuration() throws Exception {
        Instant wake = Instant.now().minus(Duration.ofHours(1));
        Instant bed = wake.minus(Duration.ofHours(8));
        var req = new SleepEntryRequest(bed, wake, 5, null);
        when(sleepService.create(eq(userId), any())).thenReturn(
                new SleepEntryResponse(UUID.randomUUID(), bed, wake, 480, 5, null, Instant.now()));

        mockMvc.perform(post("/api/v1/sleep/entries")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationMinutes").value(480));
    }

    @Test
    void create_returns400ForQualityOutOfRange() throws Exception {
        Instant wake = Instant.now();
        var req = new SleepEntryRequest(wake.minus(Duration.ofHours(8)), wake, 9, null);

        mockMvc.perform(post("/api/v1/sleep/entries")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("quality"));
    }

    @Test
    void create_returns400WhenServiceRejectsTimes() throws Exception {
        Instant wake = Instant.now();
        var req = new SleepEntryRequest(wake, wake.minus(Duration.ofHours(1)), null, null);
        when(sleepService.create(eq(userId), any()))
                .thenThrow(new IllegalArgumentException("Wake-up time must be after bedtime"));

        mockMvc.perform(post("/api/v1/sleep/entries")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Wake-up time must be after bedtime"));
    }

    @Test
    void latest_returns204WhenNothingLogged() throws Exception {
        when(sleepService.latest(userId)).thenReturn(null);

        mockMvc.perform(get("/api/v1/sleep/entries/latest"))
                .andExpect(status().isNoContent());
    }
}
