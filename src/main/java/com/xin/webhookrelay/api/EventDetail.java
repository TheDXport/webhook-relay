package com.xin.webhookrelay.api;

import com.xin.webhookrelay.domain.DeliveryAttempt;
import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.domain.JobStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public record EventDetail(Long id, Long endpointId, Instant receivedAt, String contentType,
                          Map<String, String> headers, String body, List<JobInfo> jobs) {

    public record JobInfo(Long id, JobStatus status, int attemptCount, Instant nextAttemptAt,
                          List<AttemptInfo> attempts) {
    }

    public record AttemptInfo(Instant attemptedAt, Integer responseCode, int durationMs, String error) {
    }

    // attemptsFor: given a job, returns its attempts (the controller passes in a repository lookup)
    public static EventDetail from(Event e, List<DeliveryJob> jobs,
                                   Function<DeliveryJob, List<DeliveryAttempt>> attemptsFor) {
        List<JobInfo> jobInfos = jobs.stream()
                .map(j -> new JobInfo(j.getId(), j.getStatus(), j.getAttemptCount(), j.getNextAttemptAt(),
                        attemptsFor.apply(j).stream()
                                .map(a -> new AttemptInfo(a.getAttemptedAt(), a.getResponseCode(),
                                        a.getDurationMs(), a.getError()))
                                .toList()))
                .toList();
        return new EventDetail(e.getId(), e.getEndpoint().getId(), e.getReceivedAt(),
                e.getContentType(), e.getHeaders(), e.getBodyRaw(), jobInfos);
    }
}