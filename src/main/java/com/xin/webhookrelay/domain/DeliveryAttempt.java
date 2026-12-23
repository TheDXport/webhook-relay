package com.xin.webhookrelay.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

// One row per delivery try. Never updated, only inserted: a history log.
@Entity
@Table(name = "delivery_attempts")
public class DeliveryAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private DeliveryJob job;

    @CreationTimestamp
    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    @Column(name = "response_code")
    private Integer responseCode; // null when we never got a response

    @Column(name = "duration_ms", nullable = false)
    private int durationMs;

    @Column(name = "error")
    private String error;

    protected DeliveryAttempt() {
    }

    public DeliveryAttempt(DeliveryJob job, Integer responseCode, int durationMs, String error) {
        this.job = job;
        this.responseCode = responseCode;
        this.durationMs = durationMs;
        this.error = error;
    }

    public Long getId() { return id; }
    public DeliveryJob getJob() { return job; }
    public Instant getAttemptedAt() { return attemptedAt; }
    public Integer getResponseCode() { return responseCode; }
    public int getDurationMs() { return durationMs; }
    public String getError() { return error; }
}