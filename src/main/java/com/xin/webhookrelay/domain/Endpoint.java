package com.xin.webhookrelay.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "endpoints")
public class Endpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @Column(name = "target_url", nullable = false)
    private String targetUrl;

    @Column(name = "signing_secret")
    private String signingSecret;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Endpoint() {
        // JPA needs an empty constructor
    }

    public Endpoint(String name, String token, String targetUrl, String signingSecret) {
        this.name = name;
        this.token = token;
        this.targetUrl = targetUrl;
        this.signingSecret = signingSecret;
    }

    public void deactivate() {
        this.active = false;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getToken() { return token; }
    public String getTargetUrl() { return targetUrl; }
    public String getSigningSecret() { return signingSecret; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}