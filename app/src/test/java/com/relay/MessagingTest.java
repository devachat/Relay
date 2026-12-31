package com.relay;

import com.relay.crypto.CryptoManager;
import com.relay.crypto.IdentityManager;
import com.relay.mesh.MeshManager;
import com.relay.messaging.MessageManager;
import com.relay.messaging.MessageQueue;
import com.relay.models.Message;
import com.relay.models.Peer;
import com.relay.network.ConnectionManager;
import com.relay.network.Transport;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MessagingTest {

    private static class LoopbackTransport implements Transport {
        String remotePeerId;
        LoopbackTransport counterpart;
        ConnectionManager ownerManager;

        LoopbackTransport(String remotePeerId, ConnectionManager ownerManager) {
            this.remotePeerId = remotePeerId;
            this.ownerManager = ownerManager;
        }

        @Override
        public Peer.TransportType getType() {
            return Peer.TransportType.WIFI_DIRECT;
        }

        @Override
        public boolean isConnected() {
            return true;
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
            if (counterpart != null) {
                counterpart.ownerManager.onDataReceived(counterpart.remotePeerId, rawJsonPacket);
                return true;
            }
            return false;
        }

        @Override
        public void close() {
        }
    }

    @Test
    public void testMessageQueueDeduplication() {
        MessageQueue queue = new MessageQueue();
        Message m1 = new Message("id-1", "chat_b", "a", "b", "hi", 100L, Message.STATUS_PENDING, true);
        queue.enqueue(m1);
        queue.enqueue(m1);
        assertEquals(1, queue.size());

        queue.remove("id-1");
        assertEquals(0, queue.size());
    }

    @Test
    public void testEndToEndEncryptedMessagingAndAck() throws Exception {
        CryptoManager aliceCrypto = new CryptoManager(new IdentityManager("alice", "Alice"));
        CryptoManager bobCrypto = new CryptoManager(new IdentityManager("bob", "Bob"));

        ConnectionManager aliceConn = new ConnectionManager();
        ConnectionManager bobConn = new ConnectionManager();

        MeshManager aliceMesh = new MeshManager("alice", aliceConn);
        MeshManager bobMesh = new MeshManager("bob", bobConn);

        MessageManager aliceMsgMgr = new MessageManager(aliceCrypto, aliceMesh, null, null, null);
        MessageManager bobMsgMgr = new MessageManager(bobCrypto, bobMesh, null, null, null);

        List<Message> bobReceived = new ArrayList<>();
        List<Integer> aliceStatuses = new ArrayList<>();

        bobMsgMgr.addListener(new MessageManager.MessageListener() {
            @Override
            public void onMessageReceived(Message message) {
                bobReceived.add(message);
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

        LoopbackTransport aliceToBob = new LoopbackTransport("bob", aliceConn);
        LoopbackTransport bobToAlice = new LoopbackTransport("alice", bobConn);
        aliceToBob.counterpart = bobToAlice;
        bobToAlice.counterpart = aliceToBob;

        aliceConn.onConnected(new Peer("bob", "Bob", "127.0.0.1", Peer.TransportType.WIFI_DIRECT), aliceToBob);
        bobConn.onConnected(new Peer("alice", "Alice", "127.0.0.2", Peer.TransportType.WIFI_DIRECT), bobToAlice);

        // Both sides have exchanged handshakes & ML-KEM session key
        assertTrue(aliceCrypto.hasSessionWith("bob"));
        assertTrue(bobCrypto.hasSessionWith("alice"));

        aliceMsgMgr.sendMessage("bob", "Hello Bob over Relay!");

        assertEquals(1, bobReceived.size());
        assertEquals("Hello Bob over Relay!", bobReceived.get(0).getContent());
        assertTrue(aliceStatuses.contains(Message.STATUS_DELIVERED));
    }
}
