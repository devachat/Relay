package com.relay.crypto;

import org.bouncycastle.jcajce.SecretKeyWithEncapsulation;
import org.bouncycastle.jcajce.spec.KEMExtractSpec;
import org.bouncycastle.jcajce.spec.KEMGenerateSpec;
import org.bouncycastle.jcajce.spec.MLKEMParameterSpec;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.KeyGenerator;

/**
 * Post-quantum key establishment using ML-KEM (ML-KEM-768) via Bouncy Castle.
 * Provides key pair generation, encapsulation (initiator), and decapsulation (responder).
 */
public class MLKEMKeyExchange {

    static {
        Provider existing = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME);
        if (!(existing instanceof BouncyCastleProvider)) {
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME);
            Security.insertProviderAt(new BouncyCastleProvider(), 1);
        }
    }

    public static class EncapsulationResult {
        private final byte[] sharedSecret;
        private final byte[] encapsulation;

        public EncapsulationResult(byte[] sharedSecret, byte[] encapsulation) {
            this.sharedSecret = sharedSecret;
            this.encapsulation = encapsulation;
        }

        public byte[] getSharedSecret() {
            return sharedSecret;
        }

        public byte[] getEncapsulation() {
            return encapsulation;
        }

        public String getEncapsulationBase64() {
            return Base64.getEncoder().encodeToString(encapsulation);
        }
    }

    public KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("ML-KEM", BouncyCastleProvider.PROVIDER_NAME);
        kpg.initialize(MLKEMParameterSpec.ml_kem_768, new SecureRandom());
        return kpg.generateKeyPair();
    }

    public EncapsulationResult encapsulate(PublicKey peerKemPublicKey) throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance("ML-KEM", BouncyCastleProvider.PROVIDER_NAME);
        keyGen.init(new KEMGenerateSpec(peerKemPublicKey, "AES"), new SecureRandom());
        SecretKeyWithEncapsulation secretKeyWithEnc = (SecretKeyWithEncapsulation) keyGen.generateKey();
        return new EncapsulationResult(secretKeyWithEnc.getEncoded(), secretKeyWithEnc.getEncapsulation());
    }

    public byte[] decapsulate(PrivateKey localKemPrivateKey, byte[] encapsulation) throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance("ML-KEM", BouncyCastleProvider.PROVIDER_NAME);
        keyGen.init(new KEMExtractSpec(localKemPrivateKey, encapsulation, "AES"), new SecureRandom());
        SecretKeyWithEncapsulation secretKeyWithEnc = (SecretKeyWithEncapsulation) keyGen.generateKey();
        return secretKeyWithEnc.getEncoded();
    }

    public PublicKey decodePublicKey(String base64PublicKey) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(base64PublicKey);
        KeyFactory kf = KeyFactory.getInstance("ML-KEM", BouncyCastleProvider.PROVIDER_NAME);
        return kf.generatePublic(new X509EncodedKeySpec(bytes));
    }

    public PrivateKey decodePrivateKey(String base64PrivateKey) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(base64PrivateKey);
        KeyFactory kf = KeyFactory.getInstance("ML-KEM", BouncyCastleProvider.PROVIDER_NAME);
        return kf.generatePrivate(new PKCS8EncodedKeySpec(bytes));
    }

    public String encodeKey(byte[] keyBytes) {
        return Base64.getEncoder().encodeToString(keyBytes);
    }
}
