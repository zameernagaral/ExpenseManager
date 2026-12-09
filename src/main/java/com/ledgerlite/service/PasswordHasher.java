package com.ledgerlite.service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Base64;
import java.util.Locale;

/**
 * Cryptographic utilities: PBKDF2WithHmacSHA256 password hashing (per-user salt),
 * constant-time verification, opaque SecureRandom session tokens, and NFKC username normalization.
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public final class PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 120_000;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int SALT_BYTES = 16;
    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    public record SaltedHash(String hashBase64, String saltBase64) {
    }

    public static SaltedHash hashPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("Password cannot be empty.");
        }
        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        byte[] derived = pbkdf2(rawPassword.toCharArray(), salt);
        return new SaltedHash(
                Base64.getEncoder().encodeToString(derived),
                Base64.getEncoder().encodeToString(salt)
        );
    }

    public static boolean verifyPassword(String rawPassword, String storedHashBase64, String storedSaltBase64) {
        if (rawPassword == null || storedHashBase64 == null || storedSaltBase64 == null) {
            return false;
        }
        try {
            byte[] salt = Base64.getDecoder().decode(storedSaltBase64);
            byte[] expected = Base64.getDecoder().decode(storedHashBase64);
            byte[] actual = pbkdf2(rawPassword.toCharArray(), salt);
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Normalizes usernames using Unicode NFKC + lowercase to prevent homoglyph spoofing.
     */
    public static String normalizeUsername(String rawUsername) {
        if (rawUsername == null) {
            return "";
        }
        String normalized = Normalizer.normalize(rawUsername.trim(), Normalizer.Form.NFKC);
        return normalized.toLowerCase(Locale.ROOT);
    }

    private static byte[] pbkdf2(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 unavailable on this JVM", e);
        } finally {
            spec.clearPassword();
        }
    }
}
