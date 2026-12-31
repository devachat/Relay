package com.relay;

import com.relay.crypto.AESEncryption;
import com.relay.crypto.CryptoManager;
import com.relay.crypto.IdentityManager;
import com.relay.crypto.MLKEMKeyExchange;

import org.junit.Test;

import java.security.KeyPair;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class CryptoTest {

    @Test
    public void testAesGcmEncryptDecrypt() throws Exception {
        AESEncryption aes = new AESEncryption();
        byte[] key = new byte[32];
        for (int i = 0; i < 32; i++) {
            key[i] = (byte) i;
        }

        String plaintext = "Hello, offline Relay mesh!";
        String ciphertext1 = aes.encrypt(plaintext, key);
        String ciphertext2 = aes.encrypt(plaintext, key);

        assertNotEquals("Random IV should produce different ciphertexts", ciphertext1, ciphertext2);
        assertEquals(plaintext, aes.decrypt(ciphertext1, key));
        assertEquals(plaintext, aes.decrypt(ciphertext2, key));
    }

    @Test
    public void testMlkemKeyExchange() throws Exception {
        MLKEMKeyExchange kem = new MLKEMKeyExchange();
        KeyPair alicePair = kem.generateKeyPair();

        MLKEMKeyExchange.EncapsulationResult result = kem.encapsulate(alicePair.getPublic());
        byte[] decapsulated = kem.decapsulate(alicePair.getPrivate(), result.getEncapsulation());

        assertArrayEquals(result.getSharedSecret(), decapsulated);
    }

    @Test
    public void testEd25519SignVerifyAndFingerprint() throws Exception {
        IdentityManager alice = new IdentityManager("relay_alice", "Alice");
        String payload = "authenticated-handshake";
        String sig = alice.sign(payload);

        assertTrue(alice.verify(payload, sig, alice.getPublicKeyBase64()));
        assertFalse(alice.verify("tampered", sig, alice.getPublicKeyBase64()));

        String fp = alice.getIdentityFingerprint(alice.getPublicKeyBase64());
        assertTrue(fp.contains(":"));
    }

    @Test
    public void testCryptoManagerSessionEncryptDecrypt() throws Exception {
        CryptoManager alice = new CryptoManager(new IdentityManager("alice", "Alice"));
        CryptoManager bob = new CryptoManager(new IdentityManager("bob", "Bob"));

        String encapsulation = alice.initiateKeyExchange("bob", bob.getLocalKemPublicKeyBase64());
        bob.completeKeyExchange("alice", encapsulation);

        String secretMessage = "Post-quantum E2EE works!";
        String encrypted = alice.encryptForPeer("bob", secretMessage);
        String decrypted = bob.decryptFromPeer("alice", encrypted);

        assertEquals(secretMessage, decrypted);
    }
}
