package dev.ralf.focusfirewall;

final class UnlockHold {
    static final long REQUIRED_HOLD_MILLIS = 60_000L;
    static final long TEMPORARY_UNLOCK_MILLIS = 15L * 60L * 1_000L;

    private long startedAtElapsedMillis = -1L;

    void press(long elapsedRealtimeMillis) {
        startedAtElapsedMillis = elapsedRealtimeMillis;
    }

    void release() {
        startedAtElapsedMillis = -1L;
    }

    boolean isHolding() {
        return startedAtElapsedMillis >= 0L;
    }

    long heldMillis(long elapsedRealtimeMillis) {
        if (!isHolding()) {
            return 0L;
        }
        return Math.max(0L, Math.min(REQUIRED_HOLD_MILLIS,
                elapsedRealtimeMillis - startedAtElapsedMillis));
    }

    boolean isComplete(long elapsedRealtimeMillis) {
        return isHolding() && heldMillis(elapsedRealtimeMillis) >= REQUIRED_HOLD_MILLIS;
    }

    float progress(long elapsedRealtimeMillis) {
        return heldMillis(elapsedRealtimeMillis) / (float) REQUIRED_HOLD_MILLIS;
    }

    static long temporaryUnlockUntil(long nowMillis) {
        return nowMillis + TEMPORARY_UNLOCK_MILLIS;
    }
}
