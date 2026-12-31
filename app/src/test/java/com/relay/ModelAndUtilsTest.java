package com.relay;

import com.relay.models.Chat;
import com.relay.models.Message;
import com.relay.models.Packet;
import com.relay.models.Peer;
import com.relay.models.User;
import com.relay.utils.JsonUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ModelAndUtilsTest {

    @Test
    public void testPacketTtlDecrementAndJsonRoundTrip() {
        Packet packet = new Packet("alice", "bob", Packet.Type.DATA, 2, "ciphertext");
        assertNotNull(packet.getPacketId());
        assertTrue(packet.decrementTtl());
        assertEquals(1, packet.getTtl());
        assertEquals(1, packet.getHopCount());

        assertTrue(packet.decrementTtl());
        assertEquals(0, packet.getTtl());
        assertFalse(packet.decrementTtl());

        String json = JsonUtils.toJson(packet);
        Packet restored = JsonUtils.fromJson(json, Packet.class);
        assertEquals(packet.getPacketId(), restored.getPacketId());
        assertEquals(Packet.Type.DATA, restored.getType());
        assertEquals("ciphertext", restored.getPayload());
    }

    @Test
    public void testEntityModels() {
        User user = new User("u1", "Alice", "edPub", "kemPub");
        assertFalse(user.isVerified());
        user.setVerified(true);
        assertTrue(user.isVerified());

        Chat chat = new Chat("chat_u1", "u1", "Alice");
        assertEquals(0, chat.getUnreadCount());

        Message msg = new Message("m1", "chat_u1", "me", "u1", "Hello", 10L, Message.STATUS_PENDING, true);
        assertEquals(0, msg.getRetryCount());

        Peer peer = new Peer("u1", "Pixel", "AA:BB", Peer.TransportType.BLUETOOTH);
        assertFalse(peer.isConnected());
    }
}
