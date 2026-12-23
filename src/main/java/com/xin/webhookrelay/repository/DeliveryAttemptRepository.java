package com.xin.webhookrelay.repository;

import com.xin.webhookrelay.domain.DeliveryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, Long> {

    List<DeliveryAttempt> findByJobIdOrderByIdAsc(Long jobId);
}