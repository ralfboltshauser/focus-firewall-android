package dev.ralf.focusfirewall;

final class FocusStatsSnapshot {
    final long totalBlockedRequests;
    final long totalDetours;
    final long youtubeDetours;
    final long instagramDetours;
    final long totalProtectedMillis;
    final long todayBlockedRequests;
    final long todayDetours;
    final long[] weekEpochDays;
    final long[] weekProtectedMillis;
    final int shieldStreakDays;
    final int shieldLevel;
    final float shieldLevelProgress;

    FocusStatsSnapshot(long totalBlockedRequests, long totalDetours,
                       long youtubeDetours, long instagramDetours,
                       long totalProtectedMillis, long todayBlockedRequests,
                       long todayDetours, long[] weekEpochDays,
                       long[] weekProtectedMillis, int shieldStreakDays,
                       int shieldLevel, float shieldLevelProgress) {
        this.totalBlockedRequests = totalBlockedRequests;
        this.totalDetours = totalDetours;
        this.youtubeDetours = youtubeDetours;
        this.instagramDetours = instagramDetours;
        this.totalProtectedMillis = totalProtectedMillis;
        this.todayBlockedRequests = todayBlockedRequests;
        this.todayDetours = todayDetours;
        this.weekEpochDays = weekEpochDays;
        this.weekProtectedMillis = weekProtectedMillis;
        this.shieldStreakDays = shieldStreakDays;
        this.shieldLevel = shieldLevel;
        this.shieldLevelProgress = shieldLevelProgress;
    }

    long estimatedSavedMillis() {
        return FocusStatsStore.estimatedSavedMillis(totalDetours);
    }
}
