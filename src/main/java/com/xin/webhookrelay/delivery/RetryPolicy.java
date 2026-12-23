package com.xin.webhookrelay.delivery;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

// Decides how long to wait before the next try. Pure logic, no database: easy to unit test.
@Component
public class RetryPolicy {

    // Wait after the 1st failure, the 2nd failure, and so on.
    private static final List<Duration> DELAYS = List.of(
            Duration.ofSeconds(10),
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            Duration.ofHours(1));

    /**
     * @param failedAttempts how many tries have failed so far, counting the one that just failed
     * @return when to try again, or empty if we should give up (the job becomes DEAD)
     */
    public Optional<Instant> nextAttemptAt(int failedAttempts, Instant now) {
        if (failedAttempts < 1 || failedAttempts > DELAYS.size()) {
            return Optional.empty();
        }
        return Optional.of(now.plus(DELAYS.get(failedAttempts - 1)));
    }

    public int maxAttempts() {
        return DELAYS.size() + 1; // the first try plus one per delay
    }
}