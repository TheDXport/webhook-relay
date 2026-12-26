package com.xin.webhookrelay.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many events belong to one endpoint
    // LAZY = don't load the endpoint unless asked
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "endpoint_id", nullable = false)
    private Endpoint endpoint;

    @CreationTimestamp
    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    // Stored as JSONB
    // Hibernate turns the Map into JSON for us
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, String> headers;

    @Column(name = "content_type")
    private String contentType;

    @Column(name = "body_raw", nullable = false)
    private String bodyRaw;

    // Also JSONB, but we already have valid JSON text, so we store it as-is.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "body_json")
    private String bodyJson;

    @Column(name = "signature_valid")
    private Boolean signatureValid;

    protected Event() {
    }

        public Event(Endpoint endpoint, Map<String, String> headers, String contentType,
                 String bodyRaw, String bodyJson, Boolean signatureValid) {
        this.endpoint = endpoint;
        this.headers = headers;
        this.contentType = contentType;
        this.bodyRaw = bodyRaw;
        this.bodyJson = bodyJson;
        this.signatureValid = signatureValid;
    }

    public Long getId() { return id; }
    public Endpoint getEndpoint() { return endpoint; }
    public Instant getReceivedAt() { return receivedAt; }
    public Map<String, String> getHeaders() { return headers; }
    public String getContentType() { return contentType; }
    public String getBodyRaw() { return bodyRaw; }
    public String getBodyJson() { return bodyJson; }
    public Boolean getSignatureValid() { return signatureValid; }
}