package campus_lostlink.service;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Service responsible for generating cryptographically secure random per-report
 * private owner keys and hashing/verifying them with SHA-256.
 *
 * Raw keys are never stored in MySQL; only their SHA-256 hash is persisted in owner_token_hash.
 */
@Service
public class OwnerTokenService {

    private static final int TOKEN_BYTE_LENGTH = 32; // 256 bits of entropy
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Generates a cryptographically strong random private owner key (256-bit entropy).
     */
    public String generateOwnerKey() {
        byte[] randomBytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    /**
     * Hashes a raw owner key using SHA-256 and returns a 64-character lowercase hex digest.
     */
    public String hashOwnerKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("Owner key cannot be blank.");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawKey.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * Performs a constant-time comparison between the SHA-256 hash of a client-provided
     * raw owner key and the stored SHA-256 hash from MySQL.
     */
    public boolean verifyOwnerKey(String candidateRawKey, String storedHash) {
        if (candidateRawKey == null || candidateRawKey.isBlank()) {
            return false;
        }
        if (storedHash == null || storedHash.isBlank()) {
            return false;
        }
        String candidateHash = hashOwnerKey(candidateRawKey);
        return MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                storedHash.trim().getBytes(StandardCharsets.UTF_8)
        );
    }
}
