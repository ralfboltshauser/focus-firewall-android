package dev.ralf.focusfirewall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

public class FocusScheduleTest {
    private static final ZoneId ZURICH = ZoneId.of("Europe/Zurich");

    @Test
    public void buildsImmediateAndDelayedOneHourSessions() {
        long now = 1_000_000L;

        FocusSchedule immediate = FocusSchedule.forOneHour(now, false);
        assertEquals(now, immediate.startsAtMillis);
        assertEquals(now + FocusSchedule.ONE_HOUR_MILLIS, immediate.locksUntilMillis);

        FocusSchedule delayed = FocusSchedule.forOneHour(now, true);
        assertEquals(now + FocusSchedule.FIFTEEN_MINUTES_MILLIS, delayed.startsAtMillis);
        assertEquals(delayed.startsAtMillis + FocusSchedule.ONE_HOUR_MILLIS,
                delayed.locksUntilMillis);
    }

    @Test
    public void midnightIsCalculatedAfterTheActualStartTime() {
        long lateEvening = ZonedDateTime.of(2026, 7, 17, 23, 50, 0, 0, ZURICH)
                .toInstant().toEpochMilli();
        FocusSchedule delayed = FocusSchedule.untilMidnight(lateEvening, true, ZURICH);

        assertEquals(ZonedDateTime.of(2026, 7, 18, 0, 5, 0, 0, ZURICH)
                        .toInstant().toEpochMilli(),
                delayed.startsAtMillis);
        assertEquals(ZonedDateTime.of(2026, 7, 19, 0, 0, 0, 0, ZURICH)
                        .toInstant().toEpochMilli(),
                delayed.locksUntilMillis);
    }

    @Test
    public void exposesScheduledLockedAndExpiredBoundaries() {
        FocusSchedule schedule = new FocusSchedule(2_000L, 5_000L);

        assertTrue(schedule.isScheduled(1_999L));
        assertFalse(schedule.isLocked(1_999L));
        assertTrue(schedule.isLocked(2_000L));
        assertTrue(schedule.isLocked(4_999L));
        assertTrue(schedule.isExpired(5_000L));
    }
}
