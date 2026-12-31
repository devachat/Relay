package com.relay.crypto;

import android.content.Context;

import java.security.KeyPair;
import java.security.PublicKey;
import java.util.Base64;

/**
 * Unified cryptography facade coordinating IdentityManager, MLKEMKeyExchange,
 * KeyManager, and AESEncryption.
 */
public class CryptoManager {

    private final AESEncryption aesEncryption;
    private final MLKEMKeyExchange mlkemKeyExchange;
    private final KeyManager keyManager;
    private final IdentityManager identityManager;

    public CryptoManager(Context context) throws Exception {
        this.aesEncryption = new AESEncryption();
        this.mlkemKeyExchange = new MLKEMKeyExchange();
        this.keyManager = new KeyManager(context);
        this.identityManager = new IdentityManager(context);
        initLocalKemKeyPair();
    }

    /**
     * Constructor for JVM unit tests.
     */
    public CryptoManager(IdentityManager identityManager) throws Exception {
        this.aesEncryption = new AESEncryption();
        this.mlkemKeyExchange = new MLKEMKeyExchange();
        this.keyManager = new KeyManager();
        this.identityManager = identityManager;
        initLocalKemKeyPair();
    }

    private void initLocalKemKeyPair() throws Exception {
        KeyPair kemPair = mlkemKeyExchange.generateKeyPair();
        keyManager.setLocalKemKeyPair(kemPair);
    }

    public String getLocalKemPublicKeyBase64() {
        return mlkemKeyExchange.encodeKey(keyManager.getLocalKemKeyPair().getPublic().getEncoded());
    }

    public IdentityManager getIdentityManager() {
        return identityManager;
    }

    public KeyManager getKeyManager() {
        return keyManager;
    }

    /**
     * Initiator side: encapsulates a shared secret for peer's ML-KEM public key,
     * stores the derived AES-256 session key, and returns the Base64 encapsulation.
     */
    public String initiateKeyExchange(String peerId, String peerKemPublicKeyBase64) throws Exception {
        PublicKey peerPub = mlkemKeyExchange.decodePublicKey(peerKemPublicKeyBase64);
        MLKEMKeyExchange.EncapsulationResult result = mlkemKeyExchange.encapsulate(peerPub);
        keyManager.storeSessionKey(peerId, result.getSharedSecret());
        return result.getEncapsulationBase64();
    }

    /**
     * Responder side: decapsulates the received ML-KEM ciphertext using our local private key
     * and stores the derived AES-256 session key for the peer.
     */
    public void completeKeyExchange(String peerId, String base64Encapsulation) throws Exception {
        byte[] enc = Base64.getDecoder().decode(base64Encapsulation);
        byte[] sharedSecret = mlkemKeyExchange.decapsulate(
                keyManager.getLocalKemKeyPair().getPrivate(),
                enc
        );
        keyManager.storeSessionKey(peerId, sharedSecret);
    }

    public boolean hasSessionWith(String peerId) {
        return keyManager.hasSessionKey(peerId);
    }

    public String encryptForPeer(String peerId, String plaintext) throws Exception {
        byte[] key = keyManager.getSessionKey(peerId);
        if (key == null) {
            throw new IllegalStateException("No established session key for peer: " + peerId);
        }
        return aesEncryption.encrypt(plaintext, key);
    }

    public String decryptFromPeer(String peerId, String base64Ciphertext) throws Exception {
        byte[] key = keyManager.getSessionKey(peerId);
        if (key == null) {
            throw new IllegalStateException("No established session key for peer: " + peerId);
        }
        return aesEncryption.decrypt(base64Ciphertext, key);
    }
}
