package com.xin.webhookrelay.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "delivery_jobs")
public class DeliveryJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(name = "target_url", nullable = false)
    private String targetUrl;

    // Saved as the text 'PENDING', 'SUCCEEDED' or 'DEAD'
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status = JobStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DeliveryJob() {
    }

    public DeliveryJob(Event event, String targetUrl) {
        this.event = event;
        this.targetUrl = targetUrl;
    }

    public void markSucceeded() {
        this.attemptCount++;
        this.status = JobStatus.SUCCEEDED;
    }

    public void scheduleRetry(Instant nextAttemptAt) {
        this.attemptCount++;
        this.nextAttemptAt = nextAttemptAt;
    }

    public void markDead() {
        this.attemptCount++;
        this.status = JobStatus.DEAD;
    }
    
    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public String getTargetUrl() { return targetUrl; }
    public JobStatus getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}