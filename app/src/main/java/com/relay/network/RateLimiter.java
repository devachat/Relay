package com.relay.network;

import android.content.Context;
import android.content.SharedPreferences;

import com.relay.utils.Constants;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enforces peer capacity limits, sliding-window packet rate limiting,
 * temporary blocking, and permanent banning of abusive or excess peers.
 */
public class RateLimiter {

    public interface Clock {
        long nowMs();
    }

    private final int maxConnectedPeers;
    private final int maxPacketsPerWindow;
    private final long windowMs;
    private final int maxViolationsBeforeBan;
    private final long tempBlockDurationMs;
    private final Clock clock;
    private final SharedPreferences prefs;

    private final Map<String, Deque<Long>> packetTimestamps = new ConcurrentHashMap<>();
    private final Map<String, Integer> violationCounts = new ConcurrentHashMap<>();
    private final Map<String, Long> blockedUntil = new ConcurrentHashMap<>();
    private final Set<String> bannedPeers = ConcurrentHashMap.newKeySet();

    public RateLimiter() {
        this(
                null,
                Constants.MAX_CONNECTED_PEERS,
                Constants.MAX_PACKETS_PER_WINDOW,
                Constants.RATE_LIMIT_WINDOW_MS,
                Constants.MAX_RATE_LIMIT_VIOLATIONS,
                Constants.TEMP_BLOCK_DURATION_MS,
                System::currentTimeMillis
        );
    }

    public RateLimiter(Context context) {
        this(
                context,
                Constants.MAX_CONNECTED_PEERS,
                Constants.MAX_PACKETS_PER_WINDOW,
                Constants.RATE_LIMIT_WINDOW_MS,
                Constants.MAX_RATE_LIMIT_VIOLATIONS,
                Constants.TEMP_BLOCK_DURATION_MS,
                System::currentTimeMillis
        );
    }

    public RateLimiter(int maxConnectedPeers,
                       int maxPacketsPerWindow,
                       long windowMs,
                       int maxViolationsBeforeBan,
                       long tempBlockDurationMs,
                       Clock clock) {
        this(null, maxConnectedPeers, maxPacketsPerWindow, windowMs, maxViolationsBeforeBan, tempBlockDurationMs, clock);
    }

    private RateLimiter(Context context,
                        int maxConnectedPeers,
                        int maxPacketsPerWindow,
                        long windowMs,
                        int maxViolationsBeforeBan,
                        long tempBlockDurationMs,
                        Clock clock) {
        this.maxConnectedPeers = maxConnectedPeers;
        this.maxPacketsPerWindow = maxPacketsPerWindow;
        this.windowMs = windowMs;
        this.maxViolationsBeforeBan = maxViolationsBeforeBan;
        this.tempBlockDurationMs = tempBlockDurationMs;
        this.clock = clock;

        if (context != null) {
            this.prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE);
            Set<String> savedBans = prefs.getStringSet("banned_peers", Collections.emptySet());
            this.bannedPeers.addAll(savedBans);
        } else {
            this.prefs = null;
        }
    }

    /**
     * Checks whether a new peer connection can be accepted given current connected peer count
     * and block/ban status.
     */
    public synchronized boolean canAcceptPeer(String peerId, int currentConnectedCount) {
        if (peerId == null || isBlockedOrBanned(peerId)) {
            return false;
        }
        return currentConnectedCount < maxConnectedPeers;
    }

    /**
     * Records an incoming packet from peerId and returns true if within rate limits.
     * Exceeding the sliding window triggers a temporary block, and repeated violations
     * escalate to a permanent ban.
     */
    public synchronized boolean allowPacket(String peerId) {
        if (peerId == null || isBlockedOrBanned(peerId)) {
            return false;
        }

        long now = clock.nowMs();
        Deque<Long> timestamps = packetTimestamps.computeIfAbsent(peerId, k -> new ArrayDeque<>());

        while (!timestamps.isEmpty() && (now - timestamps.peekFirst()) >= windowMs) {
            timestamps.pollFirst();
        }

        if (timestamps.size() >= maxPacketsPerWindow) {
            recordViolation(peerId, now);
            return false;
        }

        timestamps.addLast(now);
        return true;
    }

    private void recordViolation(String peerId, long now) {
        int violations = violationCounts.getOrDefault(peerId, 0) + 1;
        violationCounts.put(peerId, violations);
        if (violations >= maxViolationsBeforeBan) {
            banPeer(peerId);
        } else {
            blockedUntil.put(peerId, now + tempBlockDurationMs);
        }
    }

    public synchronized boolean isBlockedOrBanned(String peerId) {
        if (peerId == null) {
            return true;
        }
        if (bannedPeers.contains(peerId)) {
            return true;
        }
        Long until = blockedUntil.get(peerId);
        if (until == null) {
            return false;
        }
        if (clock.nowMs() < until) {
            return true;
        }
        blockedUntil.remove(peerId);
        return false;
    }

    public boolean isBanned(String peerId) {
        return peerId != null && bannedPeers.contains(peerId);
    }

    public synchronized void banPeer(String peerId) {
        if (peerId == null) {
            return;
        }
        bannedPeers.add(peerId);
        blockedUntil.remove(peerId);
        persistBans();
    }

    public synchronized void unbanPeer(String peerId) {
        if (peerId == null) {
            return;
        }
        bannedPeers.remove(peerId);
        blockedUntil.remove(peerId);
        violationCounts.remove(peerId);
        packetTimestamps.remove(peerId);
        persistBans();
    }

    public Set<String> getBannedPeers() {
        return new HashSet<>(bannedPeers);
    }

    public int getViolationCount(String peerId) {
        return violationCounts.getOrDefault(peerId, 0);
    }

    private void persistBans() {
        if (prefs != null) {
            prefs.edit().putStringSet("banned_peers", new HashSet<>(bannedPeers)).apply();
        }
    }
}
