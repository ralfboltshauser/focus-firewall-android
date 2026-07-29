package dev.ralf.focusfirewall;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BlockAlertLimiterTest {
    @Test
    public void suppressesRepeatedAlertsForTheSameServiceDuringCooldown() {
        BlockAlertLimiter limiter = new BlockAlertLimiter();

        assertTrue(limiter.shouldAlert(BlockRules.BlockedService.YOUTUBE, 1_000L));
        assertFalse(limiter.shouldAlert(BlockRules.BlockedService.YOUTUBE, 2_000L));
        assertTrue(limiter.shouldAlert(BlockRules.BlockedService.YOUTUBE,
                1_000L + BlockAlertLimiter.COOLDOWN_MILLIS));
    }

    @Test
    public void allowsDifferentServicesAndRecoversFromClockChanges() {
        BlockAlertLimiter limiter = new BlockAlertLimiter();

        assertTrue(limiter.shouldAlert(BlockRules.BlockedService.YOUTUBE, 10_000L));
        assertTrue(limiter.shouldAlert(BlockRules.BlockedService.INSTAGRAM, 10_001L));
        assertTrue(limiter.shouldAlert(BlockRules.BlockedService.YOUTUBE, 9_000L));
        assertFalse(limiter.shouldAlert(null, 20_000L));
    }
}
