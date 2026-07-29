package dev.ralf.focusfirewall;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

final class FocusSchedule {
    static final long FIFTEEN_MINUTES_MILLIS = 15L * 60L * 1000L;
    static final long ONE_HOUR_MILLIS = 60L * 60L * 1000L;

    final long startsAtMillis;
    final long locksUntilMillis;

    FocusSchedule(long startsAtMillis, long locksUntilMillis) {
        if (startsAtMillis <= 0 || locksUntilMillis <= startsAtMillis) {
            throw new IllegalArgumentException("A focus schedule must end after it starts");
        }
        this.startsAtMillis = startsAtMillis;
        this.locksUntilMillis = locksUntilMillis;
    }

    static FocusSchedule forOneHour(long nowMillis, boolean delayed) {
        long startsAt = nowMillis + (delayed ? FIFTEEN_MINUTES_MILLIS : 0L);
        return new FocusSchedule(startsAt, startsAt + ONE_HOUR_MILLIS);
    }

    static FocusSchedule untilMidnight(long nowMillis, boolean delayed, ZoneId zoneId) {
        long startsAt = nowMillis + (delayed ? FIFTEEN_MINUTES_MILLIS : 0L);
        ZonedDateTime start = Instant.ofEpochMilli(startsAt).atZone(zoneId);
        long midnightAfterStart = start.toLocalDate().plusDays(1)
                .atStartOfDay(zoneId).toInstant().toEpochMilli();
        return new FocusSchedule(startsAt, midnightAfterStart);
    }

    boolean isScheduled(long nowMillis) {
        return nowMillis < startsAtMillis;
    }

    boolean isLocked(long nowMillis) {
        return nowMillis >= startsAtMillis && nowMillis < locksUntilMillis;
    }

    boolean isExpired(long nowMillis) {
        return nowMillis >= locksUntilMillis;
    }
}
