package com.relay.crypto;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import com.relay.utils.Constants;

import java.security.KeyPair;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * Manages the Android Keystore master key, local ML-KEM key pair,
 * and active AES-256 session keys per peer.
 */
public class KeyManager {

    private final Map<String, byte[]> peerSessionKeys = new ConcurrentHashMap<>();
    private KeyPair localKemKeyPair;

    public KeyManager(Context context) {
        ensureAndroidKeystoreMasterKey();
    }

    /**
     * Constructor for pure JVM unit tests where AndroidKeyStore is unavailable.
     */
    public KeyManager() {
    }

    private void ensureAndroidKeystoreMasterKey() {
        try {
            KeyStore keyStore = KeyStore.getInstance(Constants.KEYSTORE_PROVIDER);
            keyStore.load(null);
            if (!keyStore.containsAlias(Constants.MASTER_KEY_ALIAS)) {
                KeyGenerator keyGenerator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_AES,
                        Constants.KEYSTORE_PROVIDER
                );
                KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                        Constants.MASTER_KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
                )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(Constants.AES_KEY_SIZE_BITS)
                        .build();
                keyGenerator.init(spec);
                keyGenerator.generateKey();
            }
        } catch (Exception ignored) {
            // In unit test environments without AndroidKeyStore, fallback gracefully.
        }
    }

    public SecretKey getMasterKey() {
        try {
            KeyStore keyStore = KeyStore.getInstance(Constants.KEYSTORE_PROVIDER);
            keyStore.load(null);
            return (SecretKey) keyStore.getKey(Constants.MASTER_KEY_ALIAS, null);
        } catch (Exception e) {
            return null;
        }
    }

    public void setLocalKemKeyPair(KeyPair keyPair) {
        this.localKemKeyPair = keyPair;
    }

    public KeyPair getLocalKemKeyPair() {
        return localKemKeyPair;
    }

    public void storeSessionKey(String peerId, byte[] rawSharedSecret) throws Exception {
        // Derive a fixed 256-bit AES key using SHA-256 over the ML-KEM shared secret
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] aesKey = digest.digest(rawSharedSecret);
        peerSessionKeys.put(peerId, aesKey);
    }

    public byte[] getSessionKey(String peerId) {
        return peerSessionKeys.get(peerId);
    }

    public boolean hasSessionKey(String peerId) {
        return peerSessionKeys.containsKey(peerId);
    }

    public void removeSessionKey(String peerId) {
        peerSessionKeys.remove(peerId);
    }
}
