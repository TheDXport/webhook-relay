package com.xin.webhookrelay.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "api_keys")
public class ApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    // The column is CHAR(64), not VARCHAR. @JdbcTypeCode tells Hibernate's validator to expect that.
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "key_hash", nullable = false, unique = true, length = 64)
    private String keyHash;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ApiKey() {
    }

    public ApiKey(String name, String keyHash) {
        this.name = name;
        this.keyHash = keyHash;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getKeyHash() { return keyHash; }
    public Instant getCreatedAt() { return createdAt; }
}