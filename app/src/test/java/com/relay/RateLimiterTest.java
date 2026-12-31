package com.relay;

import com.relay.network.RateLimiter;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RateLimiterTest {

    @Test
    public void testMaxConnectedPeersCapacityLimit() {
        AtomicLong now = new AtomicLong(1000L);
        RateLimiter limiter = new RateLimiter(2, 10, 1000L, 3, 5000L, now::get);

        assertTrue(limiter.canAcceptPeer("peer_1", 0));
        assertTrue(limiter.canAcceptPeer("peer_2", 1));
        assertFalse("Should reject when at max peer capacity", limiter.canAcceptPeer("peer_3", 2));
    }

    @Test
    public void testSlidingWindowTempBlockAndAutoBan() {
        AtomicLong now = new AtomicLong(1000L);
        RateLimiter limiter = new RateLimiter(10, 3, 1000L, 2, 5000L, now::get);

        // 3 packets allowed in 1000ms window
        assertTrue(limiter.allowPacket("spammer"));
        assertTrue(limiter.allowPacket("spammer"));
        assertTrue(limiter.allowPacket("spammer"));

        // 4th packet triggers violation #1 -> temporary block for 5000ms
        assertFalse(limiter.allowPacket("spammer"));
        assertTrue(limiter.isBlockedOrBanned("spammer"));
        assertFalse(limiter.isBanned("spammer"));
        assertEquals(1, limiter.getViolationCount("spammer"));

        // After temp block expires, peer can send again
        now.addAndGet(5001L);
        assertFalse(limiter.isBlockedOrBanned("spammer"));
        assertTrue(limiter.allowPacket("spammer"));
        assertTrue(limiter.allowPacket("spammer"));
        assertTrue(limiter.allowPacket("spammer"));

        // 4th packet triggers violation #2 -> permanent ban
        assertFalse(limiter.allowPacket("spammer"));
        assertTrue(limiter.isBanned("spammer"));
        assertTrue(limiter.isBlockedOrBanned("spammer"));
        assertFalse("Banned peer must be rejected on connect", limiter.canAcceptPeer("spammer", 0));

        // Even after a long time, permanent ban remains until unbanned
        now.addAndGet(1_000_000L);
        assertTrue(limiter.isBanned("spammer"));
        assertFalse(limiter.allowPacket("spammer"));

        limiter.unbanPeer("spammer");
        assertFalse(limiter.isBanned("spammer"));
        assertTrue(limiter.allowPacket("spammer"));
    }

    @Test
    public void testManualBanAndUnban() {
        RateLimiter limiter = new RateLimiter();
        assertTrue(limiter.canAcceptPeer("peer_x", 0));

        limiter.banPeer("peer_x");
        assertTrue(limiter.isBanned("peer_x"));
        assertFalse(limiter.canAcceptPeer("peer_x", 0));

        limiter.unbanPeer("peer_x");
        assertFalse(limiter.isBanned("peer_x"));
        assertTrue(limiter.canAcceptPeer("peer_x", 0));
    }
}
