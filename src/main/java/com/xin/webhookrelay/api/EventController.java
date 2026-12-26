package com.xin.webhookrelay.api;

import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.domain.JobStatus;
import com.xin.webhookrelay.repository.DeliveryAttemptRepository;
import com.xin.webhookrelay.repository.DeliveryJobRepository;
import com.xin.webhookrelay.repository.EventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.service.ReplayService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventRepository events;
    private final DeliveryJobRepository jobs;
    private final DeliveryAttemptRepository attempts;
    private final ReplayService replayService;

    public EventController(EventRepository events, DeliveryJobRepository jobs,
                           DeliveryAttemptRepository attempts, ReplayService replayService) {
        this.events = events;
        this.jobs = jobs;
        this.attempts = attempts;
        this.replayService = replayService;
    }

    // Example: GET /api/events?endpointId=1&status=PENDING&page=0&size=20
    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<EventSummary> search(
            @RequestParam(required = false) Long endpointId,
            @RequestParam(required = false) JobStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        int safeSize = Math.clamp(size, 1, 100); // never let a client ask for a million rows
        PageRequest pageRequest = PageRequest.of(page, safeSize, Sort.by(Sort.Direction.DESC, "receivedAt"));
        return PageResponse.from(
                events.search(endpointId, status, from, to, pageRequest).map(EventSummary::from));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public EventDetail get(@PathVariable Long id) {
        Event event = events.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        return EventDetail.from(event, jobs.findByEventIdOrderByIdAsc(id),
                job -> attempts.findByJobIdOrderByIdAsc(job.getId()));
    }

    @PostMapping("/{id}/replay")
    public ResponseEntity<Map<String, Object>> replay(@PathVariable Long id,
                                                      @Valid @RequestBody(required = false) ReplayRequest request) {
        String override = request == null ? null : request.targetUrl();
        DeliveryJob job = replayService.replayOne(id, override);
        return ResponseEntity.accepted().body(Map.of("jobId", job.getId(), "targetUrl", job.getTargetUrl()));
    }

    @PostMapping("/replay")
    public ResponseEntity<Map<String, Integer>> replayFailed(
            @RequestParam(required = false) Long endpointId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        int count = replayService.replayFailed(endpointId, from, to);
        return ResponseEntity.accepted().body(Map.of("replayed", count));
    }
}