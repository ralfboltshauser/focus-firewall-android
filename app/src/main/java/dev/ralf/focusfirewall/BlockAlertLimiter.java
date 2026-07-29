package dev.ralf.focusfirewall;

import java.util.EnumMap;
import java.util.Map;

final class BlockAlertLimiter {
    static final long COOLDOWN_MILLIS = 20_000L;

    private final Map<BlockRules.BlockedService, Long> lastAlertTimes =
            new EnumMap<>(BlockRules.BlockedService.class);

    synchronized boolean shouldAlert(BlockRules.BlockedService service, long nowMillis) {
        if (service == null) {
            return false;
        }
        Long lastAlert = lastAlertTimes.get(service);
        if (lastAlert != null && nowMillis >= lastAlert
                && nowMillis - lastAlert < COOLDOWN_MILLIS) {
            return false;
        }
        lastAlertTimes.put(service, nowMillis);
        return true;
    }
}
