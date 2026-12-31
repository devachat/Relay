package com.relay.mesh;

import com.relay.utils.Constants;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded, time-expiring cache of seen packet IDs to prevent duplicate delivery and routing loops.
 */
public class PacketCache {

    private final int maxSize;
    private final long expiryMs;
    private final Map<String, Long> seenPackets;

    public PacketCache() {
        this(Constants.MAX_PACKET_CACHE_SIZE, Constants.PACKET_CACHE_EXPIRY_MS);
    }

    public PacketCache(int maxSize, long expiryMs) {
        this.maxSize = maxSize;
        this.expiryMs = expiryMs;
        this.seenPackets = new LinkedHashMap<String, Long>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                return size() > PacketCache.this.maxSize;
            }
        };
    }

    /**
     * Marks a packetId as seen if not already present (or if expired).
     *
     * @return true if this is a NEW packet, false if it is a duplicate.
     */
    public synchronized boolean markSeenIfNew(String packetId) {
        if (packetId == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        evictExpired(now);
        if (seenPackets.containsKey(packetId)) {
            return false;
        }
        seenPackets.put(packetId, now);
        return true;
    }

    public synchronized boolean hasSeen(String packetId) {
        if (packetId == null) {
            return false;
        }
        evictExpired(System.currentTimeMillis());
        return seenPackets.containsKey(packetId);
    }

    private void evictExpired(long now) {
        Iterator<Map.Entry<String, Long>> it = seenPackets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Long> entry = it.next();
            if (now - entry.getValue() > expiryMs) {
                it.remove();
            }
        }
    }

    public synchronized int size() {
        return seenPackets.size();
    }
}
