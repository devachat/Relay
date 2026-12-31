package com.relay;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.relay.mesh.MeshManager;
import com.relay.models.Peer;
import com.relay.network.ConnectionManager;
import com.relay.network.RateLimiter;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class ConnectionTest {

    @Test
    public void testPeerRegistryAndRateLimiterIntegration() {
        RateLimiter rateLimiter = new RateLimiter();
        ConnectionManager connectionManager = new ConnectionManager(rateLimiter);
        MeshManager meshManager = new MeshManager("local_user", connectionManager);

        Peer peer = new Peer("peer_bt", "Pixel 8", "AA:BB:CC:DD:EE:FF", Peer.TransportType.BLUETOOTH);
        meshManager.onPeerDiscovered(peer);

        assertEquals(1, meshManager.getPeerRegistry().getAllPeers().size());
        assertTrue(rateLimiter.canAcceptPeer("peer_bt", 0));

        rateLimiter.banPeer("peer_bt");
        assertFalse(rateLimiter.canAcceptPeer("peer_bt", 0));
    }
}
