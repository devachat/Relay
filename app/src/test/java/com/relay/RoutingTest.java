package com.relay;

import com.relay.mesh.MessageRouter;
import com.relay.mesh.PacketCache;
import com.relay.models.Packet;
import com.relay.models.Peer;
import com.relay.network.ConnectionManager;
import com.relay.network.Transport;
import com.relay.utils.JsonUtils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RoutingTest {

    private static class FakeTransport implements Transport {
        final List<String> sentPayloads = new ArrayList<>();
        final Peer.TransportType transportType;
        String peerId;
        boolean connected = true;

        FakeTransport(String peerId) {
            this(peerId, Peer.TransportType.WIFI_DIRECT);
        }

        FakeTransport(String peerId, Peer.TransportType transportType) {
            this.peerId = peerId;
            this.transportType = transportType;
        }

        @Override
        public Peer.TransportType getType() {
            return transportType;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public String getRemotePeerId() {
            return peerId;
        }

        @Override
        public void setRemotePeerId(String peerId) {
            this.peerId = peerId;
        }

        @Override
        public boolean send(String rawJsonPacket) {
            sentPayloads.add(rawJsonPacket);
            return true;
        }

        @Override
        public void close() {
            connected = false;
        }
    }

    @Test
    public void testPacketCacheDeduplication() {
        PacketCache cache = new PacketCache(10, 60_000L);
        assertTrue(cache.markSeenIfNew("pkt-1"));
        assertFalse(cache.markSeenIfNew("pkt-1"));
        assertTrue(cache.hasSeen("pkt-1"));
    }

    @Test
    public void testMultiHopForwardingWithoutDecrypting() {
        ConnectionManager connMgr = new ConnectionManager();
        FakeTransport peerCTransport = new FakeTransport("device_C");
        connMgr.onConnected(new Peer("device_C", "C", "00:03", Peer.TransportType.BLUETOOTH), peerCTransport);

        PacketCache cache = new PacketCache();
        MessageRouter routerB = new MessageRouter("device_B", cache, connMgr);

        List<Packet> deliveredLocally = new ArrayList<>();
        routerB.setDeliveryListener((fromPeerId, packet) -> deliveredLocally.add(packet));

        Packet packetForC = new Packet("device_A", "device_C", Packet.Type.DATA, 3, "opaque-ciphertext");
        routerB.handleIncoming("device_A", packetForC);

        assertEquals(0, deliveredLocally.size());
        assertEquals(1, peerCTransport.sentPayloads.size());

        Packet forwarded = JsonUtils.fromJson(peerCTransport.sentPayloads.get(0), Packet.class);
        assertEquals(2, forwarded.getTtl());
        assertEquals(1, forwarded.getHopCount());
        assertEquals("opaque-ciphertext", forwarded.getPayload());

        // Duplicate packet must be dropped
        routerB.handleIncoming("device_A", packetForC);
        assertEquals(1, peerCTransport.sentPayloads.size());
    }

    @Test
    public void testPacketDroppedWhenTtlZero() {
        ConnectionManager connMgr = new ConnectionManager();
        FakeTransport peerCTransport = new FakeTransport("device_C");
        connMgr.onConnected(new Peer("device_C", "C", "00:03", Peer.TransportType.BLUETOOTH), peerCTransport);

        MessageRouter routerB = new MessageRouter("device_B", new PacketCache(), connMgr);
        Packet expiredPacket = new Packet("device_A", "device_C", Packet.Type.DATA, 0, "opaque");
        routerB.handleIncoming("device_A", expiredPacket);

        assertEquals(0, peerCTransport.sentPayloads.size());
    }

    @Test
    public void testConnectionManagerPrefersWifiDirectOverBluetooth() {
        ConnectionManager connMgr = new ConnectionManager();
        FakeTransport btTransport = new FakeTransport("peer_1", Peer.TransportType.BLUETOOTH);
        FakeTransport wifiTransport = new FakeTransport("peer_1", Peer.TransportType.WIFI_DIRECT);

        // Start on Bluetooth fallback
        connMgr.onConnected(new Peer("peer_1", "Peer 1", "00:01", Peer.TransportType.BLUETOOTH), btTransport);
        assertEquals(Peer.TransportType.BLUETOOTH, connMgr.getTransport("peer_1").getType());

        // Upgrade to Wi-Fi Direct when available; old Bluetooth link should close
        connMgr.onConnected(new Peer("peer_1", "Peer 1", "192.168.49.1", Peer.TransportType.WIFI_DIRECT), wifiTransport);
        assertEquals(Peer.TransportType.WIFI_DIRECT, connMgr.getTransport("peer_1").getType());
        assertFalse(btTransport.isConnected());

        // Subsequent Bluetooth link should be ignored while Wi-Fi Direct is active
        FakeTransport btDuplicate = new FakeTransport("peer_1", Peer.TransportType.BLUETOOTH);
        connMgr.onConnected(new Peer("peer_1", "Peer 1", "00:01", Peer.TransportType.BLUETOOTH), btDuplicate);
        assertEquals(Peer.TransportType.WIFI_DIRECT, connMgr.getTransport("peer_1").getType());
        assertFalse(btDuplicate.isConnected());
    }
}
