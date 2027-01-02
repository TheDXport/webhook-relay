package com.xin.webhookrelay.repository;

import com.xin.webhookrelay.domain.DeliveryJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DeliveryJobRepository extends JpaRepository<DeliveryJob, Long> {

    List<DeliveryJob> findByEventIdOrderByIdAsc(Long eventId);

    // Grab ONE due job and lock its row until our transaction ends.
    // SKIP LOCKED: if another worker already locked a row, skip it instead of waiting.
    // That is what stops two workers from delivering the same job twice.
    // busyTargets: URLs this process is already sending to. Must be non-empty, Postgres rejects IN ().
    @Query(value = """
            SELECT * FROM delivery_jobs
            WHERE status = 'PENDING' AND next_attempt_at <= now()
              AND target_url NOT IN (:busyTargets)
            ORDER BY next_attempt_at
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<DeliveryJob> claimNextDueJob(@Param("busyTargets") List<String> busyTargets);
}