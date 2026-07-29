package dev.ralf.focusfirewall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BlockRulesTest {
    @Test
    public void blocksExactAndNestedDomainsWithoutSubstringFalsePositives() {
        assertTrue(BlockRules.isBlockedHost("youtube.com"));
        assertTrue(BlockRules.isBlockedHost("m.YouTube.com."));
        assertTrue(BlockRules.isBlockedHost("instagram.com"));
        assertTrue(BlockRules.isBlockedHost("scontent.cdninstagram.com"));
        assertFalse(BlockRules.isBlockedHost("notyoutube.com"));
        assertFalse(BlockRules.isBlockedHost("tiktok.com"));
        assertFalse(BlockRules.isBlockedHost("fast.com"));
        assertFalse(BlockRules.isBlockedHost("netflix.com"));
        assertFalse(BlockRules.isBlockedHost("example.com"));
    }

    @Test
    public void identifiesTheServiceBehindEachBlockedDomainFamily() {
        assertEquals(BlockRules.BlockedService.YOUTUBE,
                BlockRules.blockedServiceForHost("r2.googlevideo.com"));
        assertEquals(BlockRules.BlockedService.INSTAGRAM,
                BlockRules.blockedServiceForHost("scontent.cdninstagram.com."));
        assertNull(BlockRules.blockedServiceForHost("notyoutube.com"));
        assertEquals("YouTube", BlockRules.BlockedService.fromKey("youtube").displayName());
        assertNull(BlockRules.BlockedService.fromKey("unknown"));
    }
}
