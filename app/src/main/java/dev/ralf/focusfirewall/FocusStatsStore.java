package dev.ralf.focusfirewall;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;

final class FocusStatsStore {
    static final long ESTIMATED_MILLIS_PER_DETOUR = 5L * 60L * 1_000L;
    static final long STREAK_DAY_MILLIS = 30L * 60L * 1_000L;
    static final long SHIELD_LEVEL_MILLIS = 24L * 60L * 60L * 1_000L;

    private static final String PREFERENCES = "focus_stats";
    private static final String KEY_TOTAL_REQUESTS = "total_requests";
    private static final String KEY_TOTAL_DETOURS = "total_detours";
    private static final String KEY_YOUTUBE_DETOURS = "youtube_detours";
    private static final String KEY_INSTAGRAM_DETOURS = "instagram_detours";
    private static final String KEY_TOTAL_PROTECTED = "total_protected_millis";
    private static final String KEY_PROTECTION_STARTED = "protection_started_at";
    private static final String DAY_REQUESTS = "day_requests_";
    private static final String DAY_DETOURS = "day_detours_";
    private static final String DAY_PROTECTED = "day_protected_";

    private final SharedPreferences preferences;
    private final ZoneId zoneId;

    FocusStatsStore(Context context) {
        this(context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE),
                ZoneId.systemDefault());
    }

    FocusStatsStore(SharedPreferences preferences, ZoneId zoneId) {
        this.preferences = preferences;
        this.zoneId = zoneId;
    }

    synchronized void recordBlockedRequest(BlockRules.BlockedService service,
                                           boolean newDetour, long nowMillis) {
        long epochDay = epochDay(nowMillis);
        SharedPreferences.Editor editor = preferences.edit()
                .putLong(KEY_TOTAL_REQUESTS, preferences.getLong(KEY_TOTAL_REQUESTS, 0L) + 1L)
                .putLong(dayKey(DAY_REQUESTS, epochDay),
                        preferences.getLong(dayKey(DAY_REQUESTS, epochDay), 0L) + 1L);
        if (newDetour) {
            editor.putLong(KEY_TOTAL_DETOURS,
                            preferences.getLong(KEY_TOTAL_DETOURS, 0L) + 1L)
                    .putLong(dayKey(DAY_DETOURS, epochDay),
                            preferences.getLong(dayKey(DAY_DETOURS, epochDay), 0L) + 1L);
            if (service == BlockRules.BlockedService.YOUTUBE) {
                editor.putLong(KEY_YOUTUBE_DETOURS,
                        preferences.getLong(KEY_YOUTUBE_DETOURS, 0L) + 1L);
            } else if (service == BlockRules.BlockedService.INSTAGRAM) {
                editor.putLong(KEY_INSTAGRAM_DETOURS,
                        preferences.getLong(KEY_INSTAGRAM_DETOURS, 0L) + 1L);
            }
        }
        editor.apply();
    }

    synchronized void startProtection(long nowMillis) {
        if (preferences.getLong(KEY_PROTECTION_STARTED, 0L) <= 0L) {
            preferences.edit().putLong(KEY_PROTECTION_STARTED, nowMillis).apply();
        }
    }

    synchronized void stopProtection(long nowMillis) {
        long startedAt = preferences.getLong(KEY_PROTECTION_STARTED, 0L);
        if (startedAt <= 0L) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        addProtectedInterval(editor, startedAt, nowMillis);
        editor.remove(KEY_PROTECTION_STARTED).apply();
    }

    synchronized FocusStatsSnapshot snapshot(long nowMillis) {
        long today = epochDay(nowMillis);
        long activeSince = preferences.getLong(KEY_PROTECTION_STARTED, 0L);
        Map<Long, Long> activeByDay = activeSince > 0L
                ? protectedByDay(activeSince, nowMillis) : new HashMap<>();

        long[] weekDays = new long[7];
        long[] weekProtected = new long[7];
        for (int index = 0; index < 7; index++) {
            long day = today - (6L - index);
            weekDays[index] = day;
            weekProtected[index] = protectedForDay(day, activeByDay);
        }

        long totalProtected = preferences.getLong(KEY_TOTAL_PROTECTED, 0L)
                + Math.max(0L, nowMillis - Math.max(0L, activeSince));
        if (activeSince <= 0L) {
            totalProtected = preferences.getLong(KEY_TOTAL_PROTECTED, 0L);
        }

        int streak = shieldStreak(today, activeByDay);
        int level = shieldLevel(totalProtected);
        float levelProgress = (totalProtected % SHIELD_LEVEL_MILLIS)
                / (float) SHIELD_LEVEL_MILLIS;
        return new FocusStatsSnapshot(
                preferences.getLong(KEY_TOTAL_REQUESTS, 0L),
                preferences.getLong(KEY_TOTAL_DETOURS, 0L),
                preferences.getLong(KEY_YOUTUBE_DETOURS, 0L),
                preferences.getLong(KEY_INSTAGRAM_DETOURS, 0L),
                totalProtected,
                preferences.getLong(dayKey(DAY_REQUESTS, today), 0L),
                preferences.getLong(dayKey(DAY_DETOURS, today), 0L),
                weekDays,
                weekProtected,
                streak,
                level,
                levelProgress);
    }

    static long estimatedSavedMillis(long detours) {
        if (detours <= 0L) {
            return 0L;
        }
        if (detours > Long.MAX_VALUE / ESTIMATED_MILLIS_PER_DETOUR) {
            return Long.MAX_VALUE;
        }
        return detours * ESTIMATED_MILLIS_PER_DETOUR;
    }

    static int shieldLevel(long protectedMillis) {
        long level = 1L + Math.max(0L, protectedMillis) / SHIELD_LEVEL_MILLIS;
        return (int) Math.min(Integer.MAX_VALUE, level);
    }

    private int shieldStreak(long today, Map<Long, Long> activeByDay) {
        long cursor = today;
        if (protectedForDay(cursor, activeByDay) < STREAK_DAY_MILLIS) {
            cursor--;
        }
        int streak = 0;
        while (streak < 10_000
                && protectedForDay(cursor, activeByDay) >= STREAK_DAY_MILLIS) {
            streak++;
            cursor--;
        }
        return streak;
    }

    private long protectedForDay(long epochDay, Map<Long, Long> activeByDay) {
        return preferences.getLong(dayKey(DAY_PROTECTED, epochDay), 0L)
                + activeByDay.getOrDefault(epochDay, 0L);
    }

    private void addProtectedInterval(SharedPreferences.Editor editor,
                                      long startedAt, long endedAt) {
        if (endedAt <= startedAt) {
            return;
        }
        editor.putLong(KEY_TOTAL_PROTECTED,
                preferences.getLong(KEY_TOTAL_PROTECTED, 0L) + endedAt - startedAt);
        for (Map.Entry<Long, Long> entry : protectedByDay(startedAt, endedAt).entrySet()) {
            String key = dayKey(DAY_PROTECTED, entry.getKey());
            editor.putLong(key, preferences.getLong(key, 0L) + entry.getValue());
        }
    }

    private Map<Long, Long> protectedByDay(long startedAt, long endedAt) {
        Map<Long, Long> result = new HashMap<>();
        if (endedAt <= startedAt) {
            return result;
        }
        long cursor = startedAt;
        while (cursor < endedAt) {
            ZonedDateTime zoned = Instant.ofEpochMilli(cursor).atZone(zoneId);
            LocalDate date = zoned.toLocalDate();
            long nextDay = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli();
            long segmentEnd = Math.min(endedAt, nextDay);
            result.merge(date.toEpochDay(), segmentEnd - cursor, Long::sum);
            cursor = segmentEnd;
        }
        return result;
    }

    private long epochDay(long millis) {
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate().toEpochDay();
    }

    private static String dayKey(String prefix, long epochDay) {
        return prefix + epochDay;
    }
}
