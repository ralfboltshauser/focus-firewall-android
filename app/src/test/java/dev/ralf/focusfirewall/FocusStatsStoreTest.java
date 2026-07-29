package dev.ralf.focusfirewall;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FocusStatsStoreTest {
    @Test
    public void estimatesFiveMinutesPerHumanScaleDetour() {
        assertEquals(0L, FocusStatsStore.estimatedSavedMillis(0L));
        assertEquals(15L * 60L * 1_000L, FocusStatsStore.estimatedSavedMillis(3L));
    }

    @Test
    public void shieldLevelsRewardProtectedTimeInsteadOfBlockedTraffic() {
        assertEquals(1, FocusStatsStore.shieldLevel(0L));
        assertEquals(1, FocusStatsStore.shieldLevel(
                FocusStatsStore.SHIELD_LEVEL_MILLIS - 1L));
        assertEquals(2, FocusStatsStore.shieldLevel(
                FocusStatsStore.SHIELD_LEVEL_MILLIS));
        assertEquals(4, FocusStatsStore.shieldLevel(
                3L * FocusStatsStore.SHIELD_LEVEL_MILLIS));
    }

    @Test
    public void estimateSaturatesInsteadOfOverflowing() {
        assertEquals(Long.MAX_VALUE, FocusStatsStore.estimatedSavedMillis(Long.MAX_VALUE));
    }
}
