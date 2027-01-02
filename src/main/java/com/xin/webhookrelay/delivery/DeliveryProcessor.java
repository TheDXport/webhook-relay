package com.xin.webhookrelay.delivery;

import com.xin.webhookrelay.domain.DeliveryAttempt;
import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.repository.DeliveryAttemptRepository;
import com.xin.webhookrelay.repository.DeliveryJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// Handles ONE job per call, inside one transaction:
// claim it -> send it -> record the attempt -> update the job -> commit (releases the lock).
@Service
public class DeliveryProcessor {

    private static final Logger log = LoggerFactory.getLogger(DeliveryProcessor.class);

    private final DeliveryJobRepository jobs;
    private final DeliveryAttemptRepository attempts;
    private final WebhookSender sender;
    private final RetryPolicy retryPolicy;
    // Target URLs this process is sending to right now, so a slow target holds at most one worker.
    private final Set<String> busyTargets = ConcurrentHashMap.newKeySet();

    public DeliveryProcessor(DeliveryJobRepository jobs, DeliveryAttemptRepository attempts,
                             WebhookSender sender, RetryPolicy retryPolicy) {
        this.jobs = jobs;
        this.attempts = attempts;
        this.sender = sender;
        this.retryPolicy = retryPolicy;
    }

    /** @return true if a job was processed, false if nothing was due */
    @Transactional
    public boolean processNextJob() {
        DeliveryJob job;
        // Snapshot, claim and mark as one step, else threads waking together all claim the same busy URL.
        synchronized (busyTargets) {
            List<String> busy = new ArrayList<>(busyTargets);
            busy.add(""); // can't be a URL; keeps the list non-empty
            Optional<DeliveryJob> claimed = jobs.claimNextDueJob(busy);
            if (claimed.isEmpty()) {
                return false;
            }
            job = claimed.get();
            busyTargets.add(job.getTargetUrl());
        }
        // shortcut: the limit is per process, so N instances can send to one URL N at a time; add a DB-side per-target lock if a target needs a global limit.
        try {
            deliver(job);
        } finally {
            busyTargets.remove(job.getTargetUrl());
        }
        return true;
        // Leaving the method commits: the job's new status and the attempt row are saved together.
    }

    private void deliver(DeliveryJob job) {
        int attemptNumber = job.getAttemptCount() + 1;

        DeliveryResult result = sender.send(job.getEvent(), job.getTargetUrl(), attemptNumber);
        attempts.save(new DeliveryAttempt(job, result.statusCode(), result.durationMs(), result.error()));

        if (result.succeeded()) {
            job.markSucceeded();
            log.info("Job {} delivered on attempt {} ({} ms)", job.getId(), attemptNumber, result.durationMs());
        } else {
            Optional<Instant> retryAt = retryPolicy.nextAttemptAt(attemptNumber, Instant.now());
            if (retryAt.isPresent()) {
                job.scheduleRetry(retryAt.get());
                log.warn("Job {} failed attempt {} ({}), retrying at {}",
                        job.getId(), attemptNumber, result.error(), retryAt.get());
            } else {
                job.markDead();
                log.error("Job {} failed attempt {} ({}), giving up: DEAD",
                        job.getId(), attemptNumber, result.error());
            }
        }
    }
}