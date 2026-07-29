package dev.ralf.focusfirewall;

import android.content.Context;
import android.content.SharedPreferences;

final class FocusStateStore {
    private static final String PREFERENCES = "focus_state";
    private static final String KEY_STARTS_AT = "starts_at";
    private static final String KEY_LOCKS_UNTIL = "locks_until";
    private static final String KEY_BYPASS_UNTIL = "temporary_bypass_until";
    private static final String KEY_LEGACY_UNLOCK_AT = "unlock_at";

    private final SharedPreferences preferences;

    FocusStateStore(Context context) {
        preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        if (preferences.contains(KEY_LEGACY_UNLOCK_AT)) {
            preferences.edit().remove(KEY_LEGACY_UNLOCK_AT).apply();
        }
    }

    FocusSchedule session() {
        long startsAt = preferences.getLong(KEY_STARTS_AT, 0L);
        long locksUntil = preferences.getLong(KEY_LOCKS_UNTIL, 0L);
        if (startsAt <= 0 || locksUntil <= startsAt) {
            return null;
        }
        return new FocusSchedule(startsAt, locksUntil);
    }

    void saveSession(FocusSchedule schedule) {
        preferences.edit()
                .putLong(KEY_STARTS_AT, schedule.startsAtMillis)
                .putLong(KEY_LOCKS_UNTIL, schedule.locksUntilMillis)
                .remove(KEY_BYPASS_UNTIL)
                .apply();
    }

    void clearSession() {
        preferences.edit()
                .remove(KEY_STARTS_AT)
                .remove(KEY_LOCKS_UNTIL)
                .apply();
    }

    long beginTemporaryBypass(long nowMillis) {
        long bypassUntil = UnlockHold.temporaryUnlockUntil(nowMillis);
        preferences.edit().putLong(KEY_BYPASS_UNTIL, bypassUntil).apply();
        return bypassUntil;
    }

    long bypassUntilMillis() {
        return preferences.getLong(KEY_BYPASS_UNTIL, 0L);
    }

    void expireTemporaryBypass(long nowMillis) {
        preferences.edit().putLong(KEY_BYPASS_UNTIL, nowMillis).apply();
    }

    void clearTemporaryBypass() {
        preferences.edit().remove(KEY_BYPASS_UNTIL).apply();
    }

    void clearAll() {
        preferences.edit().clear().apply();
    }
}
