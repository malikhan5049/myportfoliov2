package com.okta.developer.mfg.service.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Pure helpers for anonymous identity tokens: URL-safe random token generation, SHA-256 hashing for storage (the raw
 * token never reaches the database), and the {@code anon:} user-key prefix.
 */
public final class IdentityKeys {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private IdentityKeys() {}

    public static String generateToken(int bytes) {
        if (bytes < 16) {
            throw new IllegalArgumentException("anonymous key bytes must be at least 16");
        }
        byte[] raw = new byte[bytes];
        RANDOM.nextBytes(raw);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    public static String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    public static String anonUserKey(String token) {
        return "anon:" + token;
    }
}