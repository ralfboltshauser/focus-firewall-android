package dev.ralf.focusfirewall;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class BlockRules {
    private static final List<String> BLOCKED_DOMAIN_SUFFIXES = Arrays.asList(
            "youtube.com",
            "youtu.be",
            "youtube-nocookie.com",
            "googlevideo.com",
            "ytimg.com",
            "youtubei.googleapis.com",
            "instagram.com",
            "cdninstagram.com",
            "ig.me"
    );

    private BlockRules() {
    }

    public static boolean isBlockedHost(String host) {
        if (host == null || host.trim().isEmpty()) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        if (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        for (String suffix : BLOCKED_DOMAIN_SUFFIXES) {
            if (normalized.equals(suffix) || normalized.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }
}
