package com.xin.webhookrelay.delivery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

// A plain unit test: no Spring, no database. Runs in milliseconds.
class RetryPolicyTest {

    private final RetryPolicy policy = new RetryPolicy();
    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @ParameterizedTest(name = "after failure {0}, wait {1} seconds")
    @CsvSource({
            "1, 10",
            "2, 30",
            "3, 120",
            "4, 600",
            "5, 3600"
    })
    void waitsLongerAfterEachFailure(int failedAttempts, long expectedSeconds) {
        assertThat(policy.nextAttemptAt(failedAttempts, now))
                .contains(now.plus(Duration.ofSeconds(expectedSeconds)));
    }

    @Test
    void givesUpAfterTheSixthFailure() {
        assertThat(policy.nextAttemptAt(6, now)).isEmpty();
        assertThat(policy.maxAttempts()).isEqualTo(6);
    }

    @Test
    void rejectsNonsenseInput() {
        assertThat(policy.nextAttemptAt(0, now)).isEmpty();
        assertThat(policy.nextAttemptAt(-1, now)).isEmpty();
    }
}