package com.example.bank.jpa.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "idempotency_key")
public class IdempotencyKeyEntity {

    @Id
    @Column(name = "key_value", length = 64)
    private String keyValue;

    @Column(name = "endpoint", nullable = false, length = 128)
    private String endpoint;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "response_json", nullable = false, columnDefinition = "TEXT")
    private String responseJson;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    public IdempotencyKeyEntity() {
    }

    public String getKeyValue() {
        return keyValue;
    }

    public void setKeyValue(String k) {
        this.keyValue = k;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String e) {
        this.endpoint = e;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public void setRequestHash(String h) {
        this.requestHash = h;
    }

    public String getResponseJson() {
        return responseJson;
    }

    public void setResponseJson(String j) {
        this.responseJson = j;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime t) {
        this.createdAt = t;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime t) {
        this.expiresAt = t;
    }
}
