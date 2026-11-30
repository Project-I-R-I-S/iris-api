# sleep

Manual sleep logging (HealthKit / Health Connect sync later). Table
`sleep_entries` is in `V1__init_schema.sql`.

Endpoints under `/api/v1/sleep/entries`:

- `POST` / `PUT /{id}` / `DELETE /{id}`: body `{ sleptAt, wokeAt, quality (1-5, optional), notes }`
- `GET ?from=YYYY-MM-DD&to=YYYY-MM-DD&timezone=...`: sessions whose **wake-up**
  time falls in the range. A night belongs to the day you wake up.
- `GET /latest`: most recent session, or 204 when none.

Rules enforced in `SleepService`: wake after bed, at most 24 h per session,
wake time not in the future (5 min clock-skew allowance). Responses include
the derived `durationMinutes`.

**Reminder integration**: the bedtime reminder is scheduled from
`user.dayEndTime` and lives in the `notification` feature, not here.
