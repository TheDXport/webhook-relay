package com.xin.webhookrelay.repository;

import com.xin.webhookrelay.domain.DeliveryJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeliveryJobRepository extends JpaRepository<DeliveryJob, Long> {

    List<DeliveryJob> findByEventIdOrderByIdAsc(Long eventId);
}