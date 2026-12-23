package com.xin.webhookrelay.api;

import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.domain.JobStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record EventDetail(Long id, Long endpointId, Instant receivedAt, String contentType,
                          Map<String, String> headers, String body, List<JobInfo> jobs) {

    public record JobInfo(Long id, JobStatus status, int attemptCount, Instant nextAttemptAt) {
    }

    public static EventDetail from(Event e, List<DeliveryJob> jobs) {
        List<JobInfo> jobInfos = jobs.stream()
                .map(j -> new JobInfo(j.getId(), j.getStatus(), j.getAttemptCount(), j.getNextAttemptAt()))
                .toList();
        return new EventDetail(e.getId(), e.getEndpoint().getId(), e.getReceivedAt(),
                e.getContentType(), e.getHeaders(), e.getBodyRaw(), jobInfos);
    }
}