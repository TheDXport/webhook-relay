package com.xin.webhookrelay.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// One "token bucket" per catch URL. Each request takes a token; tokens refill over time.
// Bursts up to 20 are fine; after that, roughly 10 requests per second get through.
@Component
public class CatchRateLimiter {

    private final Map<Long, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean tryAcquire(Long endpointId) {
        return buckets.computeIfAbsent(endpointId, id -> newBucket()).tryConsume(1);
    }

    private static Bucket newBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(20)
                        .refillGreedy(10, Duration.ofSeconds(1))
                        .build())
                .build();
    }
}