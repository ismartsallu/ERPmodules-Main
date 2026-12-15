package com.erp.api.shared;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Field-level encryption for supplier bank numbers: AES-256-GCM ("v1:" + base64(nonce|ciphertext|tag)),
 * plus HMAC-SHA256 blind index for duplicate checks without decrypting.
 */
@Component
public class FieldProtector {
    private static final String PREFIX = "v1:";
    private static final int NONCE_SIZE = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RNG = new SecureRandom();

    private static byte[] aesKey;
    private static byte[] indexKey;

    @Value("${erp.security.field-encryption-key:}")
    private String configuredKey;

    private final Environment env;

    public FieldProtector(Environment env) {
        this.env = env;
    }

    @PostConstruct
    public void init() {
        byte[] key;
        if (configuredKey == null || configuredKey.isBlank()) {
            boolean devOrTest = Arrays.stream(env.getActiveProfiles())
                    .anyMatch(p -> p.equalsIgnoreCase("dev") || p.equalsIgnoreCase("test"));
            if (!devOrTest && env.getActiveProfiles().length > 0) {
                throw new IllegalStateException("erp.security.field-encryption-key is required outside dev/test.");
            }
            key = sha256("erp-dev-only-field-encryption-key".getBytes(StandardCharsets.UTF_8));
        } else {
            key = Base64.getDecoder().decode(configuredKey);
            if (key.length != 32) {
                throw new IllegalStateException("erp.security.field-encryption-key must decode to exactly 32 bytes.");
            }
        }
        aesKey = key;
        indexKey = hmacSha256(key, "supplier-iban-blind-index-v1".getBytes(StandardCharsets.UTF_8));
    }

    public static String protect(String plain) {
        if (plain == null) return null;
        if (aesKey == null) throw new IllegalStateException("FieldProtector is not configured.");
        try {
            byte[] nonce = new byte[NONCE_SIZE];
            RNG.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[nonce.length + encrypted.length];
            System.arraycopy(nonce, 0, combined, 0, nonce.length);
            System.arraycopy(encrypted, 0, combined, nonce.length, encrypted.length);
            return PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    public static String unprotect(String stored) {
        if (stored == null) return null;
        if (!stored.startsWith(PREFIX)) return stored;
        if (aesKey == null) throw new IllegalStateException("FieldProtector is not configured.");
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            byte[] nonce = Arrays.copyOfRange(all, 0, NONCE_SIZE);
            byte[] cipherPlusTag = Arrays.copyOfRange(all, NONCE_SIZE, all.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            byte[] plain = cipher.doFinal(cipherPlusTag);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Decryption failed", e);
        }
    }

    public static String blindIndex(String normalised) {
        if (normalised == null) return null;
        if (indexKey == null) throw new IllegalStateException("FieldProtector is not configured.");
        return HexFormat.of().withUpperCase().formatHex(hmacSha256(indexKey, normalised.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] hmacSha256(byte[] key, byte[] msg) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(msg);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
