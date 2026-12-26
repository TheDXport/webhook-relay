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
import java.util.Optional;

// Handles ONE job per call, inside one transaction:
// claim it -> send it -> record the attempt -> update the job -> commit (releases the lock).
@Service
public class DeliveryProcessor {

    private static final Logger log = LoggerFactory.getLogger(DeliveryProcessor.class);

    private final DeliveryJobRepository jobs;
    private final DeliveryAttemptRepository attempts;
    private final WebhookSender sender;
    private final RetryPolicyTest retryPolicy;

    public DeliveryProcessor(DeliveryJobRepository jobs, DeliveryAttemptRepository attempts,
                             WebhookSender sender, RetryPolicyTest retryPolicy) {
        this.jobs = jobs;
        this.attempts = attempts;
        this.sender = sender;
        this.retryPolicy = retryPolicy;
    }

    /** @return true if a job was processed, false if nothing was due */
    @Transactional
    public boolean processNextJob() {
        Optional<DeliveryJob> claimed = jobs.claimNextDueJob();
        if (claimed.isEmpty()) {
            return false;
        }
        DeliveryJob job = claimed.get();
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
        return true;
        // Leaving the method commits: the job's new status and the attempt row are saved together.
    }
}