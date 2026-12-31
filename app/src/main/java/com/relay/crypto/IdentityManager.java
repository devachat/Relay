package com.relay.crypto;

import android.content.Context;
import android.content.SharedPreferences;

import com.relay.utils.Constants;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.Security;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;

/**
 * Manages the local device's long-term Ed25519 identity key pair,
 * packet/handshake signing, and QR-based identity fingerprint verification.
 */
public class IdentityManager {

    static {
        Provider existing = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME);
        if (!(existing instanceof BouncyCastleProvider)) {
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME);
            Security.insertProviderAt(new BouncyCastleProvider(), 1);
        }
    }

    private String localUserId;
    private String displayName;
    private String phoneNumber;
    private boolean loggedIn;
    private final KeyPair identityKeyPair;
    private final SharedPreferences prefs;

    public IdentityManager(Context context) throws Exception {
        this.prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE);
        String savedId = prefs.getString(Constants.PREF_USER_ID, null);
        String savedPriv = prefs.getString(Constants.PREF_IDENTITY_PRIVATE_KEY, null);
        String savedPub = prefs.getString(Constants.PREF_IDENTITY_PUBLIC_KEY, null);
        this.displayName = prefs.getString(Constants.PREF_DISPLAY_NAME, "Relay User");
        this.phoneNumber = prefs.getString(Constants.PREF_PHONE_NUMBER, "");
        this.loggedIn = prefs.getBoolean(Constants.PREF_IS_LOGGED_IN, false);

        if (savedId != null && savedPriv != null && savedPub != null) {
            this.localUserId = savedId;
            KeyFactory kf = KeyFactory.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME);
            PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(savedPriv)));
            PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(savedPub)));
            this.identityKeyPair = new KeyPair(pub, priv);
        } else {
            this.localUserId = "relay_" + UUID.randomUUID().toString().substring(0, 8);
            this.identityKeyPair = generateEd25519KeyPair();
            prefs.edit()
                    .putString(Constants.PREF_USER_ID, localUserId)
                    .putString(Constants.PREF_DISPLAY_NAME, displayName)
                    .putString(Constants.PREF_IDENTITY_PRIVATE_KEY,
                            Base64.getEncoder().encodeToString(identityKeyPair.getPrivate().getEncoded()))
                    .putString(Constants.PREF_IDENTITY_PUBLIC_KEY,
                            Base64.getEncoder().encodeToString(identityKeyPair.getPublic().getEncoded()))
                    .apply();
        }
    }

    /**
     * Constructor for unit tests without Android Context.
     */
    public IdentityManager(String localUserId, String displayName) throws Exception {
        this.prefs = null;
        this.localUserId = localUserId;
        this.displayName = displayName;
        this.phoneNumber = localUserId;
        this.loggedIn = true;
        this.identityKeyPair = generateEd25519KeyPair();
    }

    private KeyPair generateEd25519KeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME);
        return kpg.generateKeyPair();
    }

    public String getLocalUserId() {
        return localUserId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public boolean isLoggedIn() {
        return loggedIn;
    }

    public void login(String name) {
        this.displayName = name != null && !name.trim().isEmpty() ? name.trim() : "Relay User";
        this.loggedIn = true;
        if (prefs != null) {
            prefs.edit()
                    .putString(Constants.PREF_DISPLAY_NAME, this.displayName)
                    .putBoolean(Constants.PREF_IS_LOGGED_IN, true)
                    .apply();
        }
    }

    public void loginWithContact(String name, String phone) {
        String normalizedPhone = phone != null ? phone.replaceAll("[^+0-9]", "") : "";
        if (normalizedPhone.isEmpty()) {
            normalizedPhone = this.localUserId;
        }
        this.displayName = name != null && !name.trim().isEmpty() ? name.trim() : "Relay User";
        this.phoneNumber = phone != null ? phone.trim() : normalizedPhone;
        this.localUserId = normalizedPhone;
        this.loggedIn = true;
        if (prefs != null) {
            prefs.edit()
                    .putString(Constants.PREF_USER_ID, this.localUserId)
                    .putString(Constants.PREF_DISPLAY_NAME, this.displayName)
                    .putString(Constants.PREF_PHONE_NUMBER, this.phoneNumber)
                    .putBoolean(Constants.PREF_IS_LOGGED_IN, true)
                    .apply();
        }
    }

    public void logout() {
        this.loggedIn = false;
        if (prefs != null) {
            prefs.edit().putBoolean(Constants.PREF_IS_LOGGED_IN, false).apply();
        }
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
        if (prefs != null) {
            prefs.edit().putString(Constants.PREF_DISPLAY_NAME, displayName).apply();
        }
    }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(identityKeyPair.getPublic().getEncoded());
    }

    public String sign(String data) throws Exception {
        Signature signature = Signature.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME);
        signature.initSign(identityKeyPair.getPrivate());
        signature.update(data.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    public boolean verify(String data, String base64Signature, String base64PublicKey) throws Exception {
        byte[] pubBytes = Base64.getDecoder().decode(base64PublicKey);
        KeyFactory kf = KeyFactory.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME);
        PublicKey publicKey = kf.generatePublic(new X509EncodedKeySpec(pubBytes));

        Signature signature = Signature.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME);
        signature.initVerify(publicKey);
        signature.update(data.getBytes(StandardCharsets.UTF_8));
        return signature.verify(Base64.getDecoder().decode(base64Signature));
    }

    /**
     * Generates a human-readable SHA-256 fingerprint for QR verification.
     */
    public String getIdentityFingerprint(String base64PublicKey) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(Base64.getDecoder().decode(base64PublicKey));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            if (i > 0 && i % 2 == 0) {
                sb.append(":");
            }
            sb.append(String.format("%02X", hash[i]));
        }
        return sb.toString();
    }

    /**
     * Builds the QR code payload string containing userId, displayName, and Ed25519 public key.
     */
    public String buildQrPayload() {
        return "relay://verify?id=" + localUserId
                + "&name=" + displayName
                + "&pub=" + getPublicKeyBase64();
    }
}
