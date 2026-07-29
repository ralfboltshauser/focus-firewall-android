package dev.ralf.focusfirewall;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class BlockRules {
    private static final List<String> YOUTUBE_DOMAIN_SUFFIXES = Arrays.asList(
            "youtube.com",
            "youtu.be",
            "youtube-nocookie.com",
            "googlevideo.com",
            "ytimg.com",
            "youtubei.googleapis.com"
    );
    private static final List<String> INSTAGRAM_DOMAIN_SUFFIXES = Arrays.asList(
            "instagram.com",
            "cdninstagram.com",
            "ig.me"
    );

    private BlockRules() {
    }

    public static boolean isBlockedHost(String host) {
        return blockedServiceForHost(host) != null;
    }

    public static BlockedService blockedServiceForHost(String host) {
        if (host == null || host.trim().isEmpty()) {
            return null;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        if (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (matchesAnySuffix(normalized, YOUTUBE_DOMAIN_SUFFIXES)) {
            return BlockedService.YOUTUBE;
        }
        if (matchesAnySuffix(normalized, INSTAGRAM_DOMAIN_SUFFIXES)) {
            return BlockedService.INSTAGRAM;
        }
        return null;
    }

    private static boolean matchesAnySuffix(String host, List<String> suffixes) {
        for (String suffix : suffixes) {
            if (host.equals(suffix) || host.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }

    public enum BlockedService {
        YOUTUBE("youtube", "YouTube"),
        INSTAGRAM("instagram", "Instagram");

        private final String key;
        private final String displayName;

        BlockedService(String key, String displayName) {
            this.key = key;
            this.displayName = displayName;
        }

        public String key() {
            return key;
        }

        public String displayName() {
            return displayName;
        }

        public static BlockedService fromKey(String key) {
            for (BlockedService service : values()) {
                if (service.key.equals(key)) {
                    return service;
                }
            }
            return null;
        }
    }
}
