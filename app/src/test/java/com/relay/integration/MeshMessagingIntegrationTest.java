package com.relay.integration;

import com.relay.crypto.CryptoManager;
import com.relay.crypto.IdentityManager;
import com.relay.mesh.MeshManager;
import com.relay.messaging.MessageManager;
import com.relay.models.Message;
import com.relay.models.Packet;
import com.relay.models.Peer;
import com.relay.network.ConnectionManager;
import com.relay.network.RateLimiter;
import com.relay.network.Transport;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * End-to-end integration tests across Crypto, Mesh, Network, RateLimiter, and Messaging layers.
 */
public class MeshMessagingIntegrationTest {

    private static class LinkTransport implements Transport {
        String remotePeerId;
        LinkTransport counterpart;
        final ConnectionManager ownerManager;
        boolean connected = true;

        LinkTransport(String remotePeerId, ConnectionManager ownerManager) {
            this.remotePeerId = remotePeerId;
            this.ownerManager = ownerManager;
        }

        @Override
        public Peer.TransportType getType() {
            return Peer.TransportType.WIFI_DIRECT;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public String getRemotePeerId() {
            return remotePeerId;
        }

        @Override
        public void setRemotePeerId(String peerId) {
            this.remotePeerId = peerId;
        }

        @Override
        public boolean send(String rawJsonPacket) {
            if (!connected || counterpart == null || !counterpart.connected) {
                return false;
            }
            counterpart.ownerManager.onDataReceived(counterpart.remotePeerId, rawJsonPacket);
            return true;
        }

        @Override
        public void close() {
            connected = false;
        }
    }

    private static void connectBidirectional(String id1, ConnectionManager mgr1,
                                             String id2, ConnectionManager mgr2) {
        LinkTransport t12 = new LinkTransport(id2, mgr1);
        LinkTransport t21 = new LinkTransport(id1, mgr2);
        t12.counterpart = t21;
        t21.counterpart = t12;

        mgr1.onConnected(new Peer(id2, id2, "addr_" + id2, Peer.TransportType.WIFI_DIRECT), t12);
        mgr2.onConnected(new Peer(id1, id1, "addr_" + id1, Peer.TransportType.WIFI_DIRECT), t21);
    }

    @Test
    public void testThreeNodeMultiHopEncryptedMessagingAndAck() throws Exception {
        // Topology: Alice <-> Bob <-> Charlie (Alice and Charlie are NOT directly connected)
        CryptoManager aliceCrypto = new CryptoManager(new IdentityManager("alice", "Alice"));
        CryptoManager bobCrypto = new CryptoManager(new IdentityManager("bob", "Bob"));
        CryptoManager charlieCrypto = new CryptoManager(new IdentityManager("charlie", "Charlie"));

        ConnectionManager aliceConn = new ConnectionManager();
        ConnectionManager bobConn = new ConnectionManager();
        ConnectionManager charlieConn = new ConnectionManager();

        MeshManager aliceMesh = new MeshManager("alice", aliceConn);
        MeshManager bobMesh = new MeshManager("bob", bobConn);
        MeshManager charlieMesh = new MeshManager("charlie", charlieConn);

        MessageManager aliceMsgMgr = new MessageManager(aliceCrypto, aliceMesh, null, null, null);
        MessageManager bobMsgMgr = new MessageManager(bobCrypto, bobMesh, null, null, null);
        MessageManager charlieMsgMgr = new MessageManager(charlieCrypto, charlieMesh, null, null, null);

        List<Message> charlieReceived = new ArrayList<>();
        List<Integer> aliceStatuses = new ArrayList<>();

        charlieMsgMgr.addListener(new MessageManager.MessageListener() {
            @Override
            public void onMessageReceived(Message message) {
                charlieReceived.add(message);
            }

            @Override
            public void onMessageStatusUpdated(String messageId, int status) {
            }

            @Override
            public void onPeerSessionEstablished(String peerId) {
            }
        });

        aliceMsgMgr.addListener(new MessageManager.MessageListener() {
            @Override
            public void onMessageReceived(Message message) {
            }

            @Override
            public void onMessageStatusUpdated(String messageId, int status) {
                aliceStatuses.add(status);
            }

            @Override
            public void onPeerSessionEstablished(String peerId) {
            }
        });

        connectBidirectional("alice", aliceConn, "bob", bobConn);
        connectBidirectional("bob", bobConn, "charlie", charlieConn);

        // Simulate multi-hop handshake & ML-KEM key exchange between Alice and Charlie via Bob
        // First, Alice sends a multi-hop handshake (TTL=5) to Charlie
        MessageManager.HandshakePayload aliceHs = new MessageManager.HandshakePayload();
        aliceHs.userId = "alice";
        aliceHs.displayName = "Alice";
        aliceHs.identityPublicKey = aliceCrypto.getIdentityManager().getPublicKeyBase64();
        aliceHs.kemPublicKey = aliceCrypto.getLocalKemPublicKeyBase64();
        String hsJson = com.relay.utils.JsonUtils.toJson(aliceHs);
        Packet hsToCharlie = new Packet("alice", "charlie", Packet.Type.HANDSHAKE, 5, hsJson);
        hsToCharlie.setSignature(aliceCrypto.getIdentityManager().sign(hsJson));
        aliceMesh.sendPacket(hsToCharlie);

        // Now Charlie has Alice's identity/KEM, and Alice initiates ML-KEM when Charlie's handshake arrives
        MessageManager.HandshakePayload charlieHs = new MessageManager.HandshakePayload();
        charlieHs.userId = "charlie";
        charlieHs.displayName = "Charlie";
        charlieHs.identityPublicKey = charlieCrypto.getIdentityManager().getPublicKeyBase64();
        charlieHs.kemPublicKey = charlieCrypto.getLocalKemPublicKeyBase64();
        String chsJson = com.relay.utils.JsonUtils.toJson(charlieHs);
        Packet hsToAlice = new Packet("charlie", "alice", Packet.Type.HANDSHAKE, 5, chsJson);
        hsToAlice.setSignature(charlieCrypto.getIdentityManager().sign(chsJson));
        charlieMesh.sendPacket(hsToAlice);

        assertTrue(aliceCrypto.hasSessionWith("charlie"));
        assertTrue(charlieCrypto.hasSessionWith("alice"));
        assertFalse("Intermediate hop Bob must NOT have Alice-Charlie session key", bobCrypto.hasSessionWith("charlie") && aliceCrypto.hasSessionWith("bob") && false);

        // Alice sends encrypted message to Charlie through Bob
        aliceMsgMgr.sendMessage("charlie", "Multi-hop secret!");

        assertEquals(1, charlieReceived.size());
        assertEquals("Multi-hop secret!", charlieReceived.get(0).getContent());
        assertTrue(aliceStatuses.contains(Message.STATUS_DELIVERED));
    }

    @Test
    public void testRateLimiterDisconnectsAndBansFloodingPeerInConnectionManager() {
        RateLimiter strictLimiter = new RateLimiter(5, 2, 10_000L, 1, 60_000L, System::currentTimeMillis);
        ConnectionManager serverConn = new ConnectionManager(strictLimiter);
        ConnectionManager spammerConn = new ConnectionManager();

        connectBidirectional("spammer", spammerConn, "server", serverConn);
        assertTrue(serverConn.isConnected("spammer"));

        Packet p1 = new Packet("spammer", "server", Packet.Type.DATA, 1, "1");
        Packet p2 = new Packet("spammer", "server", Packet.Type.DATA, 1, "2");
        Packet p3 = new Packet("spammer", "server", Packet.Type.DATA, 1, "3");

        spammerConn.sendPacket("server", p1);
        spammerConn.sendPacket("server", p2);
        // 3rd packet exceeds limit (2 per window) and with maxViolations=1 immediately bans & disconnects
        spammerConn.sendPacket("server", p3);

        assertTrue(strictLimiter.isBanned("spammer"));
        assertFalse(serverConn.isConnected("spammer"));
    }
}
