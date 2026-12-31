package com.relay.crypto;

import com.relay.utils.Constants;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Provides AES-256-GCM authenticated encryption and decryption.
 * Prepends the 12-byte random IV to the ciphertext before Base64 encoding.
 */
public class AESEncryption {

    private final SecureRandom secureRandom = new SecureRandom();

    public String encrypt(String plaintext, byte[] keyBytes) throws Exception {
        byte[] iv = new byte[Constants.GCM_IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);

        SecretKey secretKey = new SecretKeySpec(keyBytes, "AES");
        Cipher cipher = Cipher.getInstance(Constants.AES_TRANSFORMATION);
        GCMParameterSpec spec = new GCMParameterSpec(Constants.GCM_TAG_LENGTH_BITS, iv);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec);

        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
        buffer.put(iv);
        buffer.put(ciphertext);
        return Base64.getEncoder().encodeToString(buffer.array());
    }

    public String decrypt(String base64Payload, byte[] keyBytes) throws Exception {
        byte[] decoded = Base64.getDecoder().decode(base64Payload);
        if (decoded.length <= Constants.GCM_IV_LENGTH_BYTES) {
            throw new IllegalArgumentException("Invalid encrypted payload length");
        }

        ByteBuffer buffer = ByteBuffer.wrap(decoded);
        byte[] iv = new byte[Constants.GCM_IV_LENGTH_BYTES];
        buffer.get(iv);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);

        SecretKey secretKey = new SecretKeySpec(keyBytes, "AES");
        Cipher cipher = Cipher.getInstance(Constants.AES_TRANSFORMATION);
        GCMParameterSpec spec = new GCMParameterSpec(Constants.GCM_TAG_LENGTH_BITS, iv);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);

        byte[] plaintextBytes = cipher.doFinal(ciphertext);
        return new String(plaintextBytes, StandardCharsets.UTF_8);
    }
}
