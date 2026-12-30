package com.example.bank.service;

import com.example.bank.jpa.entity.IdempotencyKeyEntity;
import com.example.bank.jpa.repository.IdempotencyKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Provides MySQL-persisted idempotency for POST /api/transactions/transfer.
 * Store happens inside the caller's transaction so a rollback also rolls back
 * the idempotency record — a retry after failure succeeds fresh.
 */
@Service
public class IdempotencyService {

    private static final long TTL_HOURS = 24;

    private final IdempotencyKeyRepository repo;

    public IdempotencyService(IdempotencyKeyRepository repo) {
        this.repo = repo;
    }

    public Optional<String> find(String key, String endpoint, String requestHash) {
        Optional<IdempotencyKeyEntity> found = repo.findById(key);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        IdempotencyKeyEntity e = found.get();
        if (!e.getExpiresAt().isAfter(LocalDateTime.now())) {
            return Optional.empty();
        }
        if (!e.getEndpoint().equals(endpoint) || !e.getRequestHash().equals(requestHash)) {
            throw new IllegalArgumentException(
                    "This Idempotency-Key was already used with different request details.");
        }
        return Optional.of(e.getResponseJson());
    }

    /** Runs in the caller's tx (MANDATORY propagates the outer transaction). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void store(String key, String endpoint, String requestHash, String responseJson) {
        IdempotencyKeyEntity e = new IdempotencyKeyEntity();
        e.setKeyValue(key);
        e.setEndpoint(endpoint);
        e.setRequestHash(requestHash);
        e.setResponseJson(responseJson);
        e.setCreatedAt(LocalDateTime.now());
        e.setExpiresAt(LocalDateTime.now().plusHours(TTL_HOURS));
        repo.save(e);
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] out = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute SHA-256 hash", e);
        }
    }
}
