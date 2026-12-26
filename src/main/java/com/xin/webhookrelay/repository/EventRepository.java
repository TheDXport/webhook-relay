package com.xin.webhookrelay.repository;

import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.domain.JobStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.time.Instant;

public interface EventRepository extends JpaRepository<Event, Long> {

    @Query("""
            select e from Event e
            where (:endpointId is null or e.endpoint.id = :endpointId)
              and (cast(:from as Instant) is null or e.receivedAt >= :from)
              and (cast(:to as Instant) is null or e.receivedAt < :to)
              and (:status is null or exists (
                    select j from DeliveryJob j where j.event = e and j.status = :status))
            """)
    Page<Event> search(@Param("endpointId") Long endpointId,
                       @Param("status") JobStatus status,
                       @Param("from") Instant from,
                       @Param("to") Instant to,
                       Pageable pageable);

    @Query("""
            select e from Event e
            where (:endpointId is null or e.endpoint.id = :endpointId)
              and (cast(:from as Instant) is null or e.receivedAt >= :from)
              and (cast(:to as Instant) is null or e.receivedAt < :to)
              and exists (select j from DeliveryJob j
                          where j.event = e and j.status = com.xin.webhookrelay.domain.JobStatus.DEAD)
              and not exists (select j2 from DeliveryJob j2
                              where j2.event = e and j2.status <> com.xin.webhookrelay.domain.JobStatus.DEAD)
            order by e.receivedAt
            """)
    List<Event> findReplayable(@Param("endpointId") Long endpointId,
                               @Param("from") Instant from,
                               @Param("to") Instant to);

}