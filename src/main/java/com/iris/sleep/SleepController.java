package com.iris.sleep;

import com.iris.common.security.AuthenticatedUser;
import com.iris.sleep.dto.SleepEntryRequest;
import com.iris.sleep.dto.SleepEntryResponse;
import com.iris.user.UserService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sleep/entries")
public class SleepController {

    private final SleepService sleepService;
    private final UserService userService;

    public SleepController(SleepService sleepService, UserService userService) {
        this.sleepService = sleepService;
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<SleepEntryResponse> create(@RequestBody @Valid SleepEntryRequest req) {
        var created = sleepService.create(AuthenticatedUser.currentUserId(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public List<SleepEntryResponse> listInRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String timezone
    ) {
        UUID userId = AuthenticatedUser.currentUserId();
        ZoneId zone = timezone != null ? ZoneId.of(timezone)
                : ZoneId.of(userService.getById(userId).timezone());
        return sleepService.listInRange(userId, from, to, zone);
    }

    @GetMapping("/latest")
    public ResponseEntity<SleepEntryResponse> latest() {
        SleepEntryResponse result = sleepService.latest(AuthenticatedUser.currentUserId());
        return result != null ? ResponseEntity.ok(result) : ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    public SleepEntryResponse update(@PathVariable UUID id, @RequestBody @Valid SleepEntryRequest req) {
        return sleepService.update(AuthenticatedUser.currentUserId(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        sleepService.delete(AuthenticatedUser.currentUserId(), id);
    }
}
