package dev.ralf.focusfirewall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UnlockHoldTest {
    @Test
    public void requiresOneContinuousFullMinute() {
        UnlockHold hold = new UnlockHold();
        hold.press(10_000L);

        assertEquals(0f, hold.progress(10_000L), 0.0001f);
        assertFalse(hold.isComplete(69_999L));
        assertEquals(59_999L, hold.heldMillis(69_999L));
        assertTrue(hold.isComplete(70_000L));
        assertEquals(1f, hold.progress(70_000L), 0.0001f);
    }

    @Test
    public void releasingResetsAllProgress() {
        UnlockHold hold = new UnlockHold();
        hold.press(1_000L);
        assertEquals(0.5f, hold.progress(31_000L), 0.0001f);

        hold.release();

        assertFalse(hold.isHolding());
        assertFalse(hold.isComplete(90_000L));
        assertEquals(0f, hold.progress(90_000L), 0.0001f);
        hold.press(90_000L);
        assertFalse(hold.isComplete(149_999L));
    }

    @Test
    public void temporaryUnlockIsCappedAtFifteenMinutes() {
        assertEquals(1_900_000L, UnlockHold.temporaryUnlockUntil(1_000_000L));
    }
}
