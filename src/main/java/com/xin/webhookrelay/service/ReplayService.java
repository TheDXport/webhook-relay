package com.xin.webhookrelay.service;

import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.repository.DeliveryJobRepository;
import com.xin.webhookrelay.repository.EventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
@Service
public class ReplayService {

    private final EventRepository events;
    private final DeliveryJobRepository jobs;

    public ReplayService(EventRepository events, DeliveryJobRepository jobs) {
        this.events = events;
        this.jobs = jobs;
    }

    @Transactional
    public DeliveryJob replayOne(Long eventId, String targetUrlOverride) {
        Event event = events.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (Boolean.FALSE.equals(event.getSignatureValid())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This event failed its signature check and will not be replayed");
        }
        String target = targetUrlOverride != null ? targetUrlOverride : event.getEndpoint().getTargetUrl();
        return jobs.save(new DeliveryJob(event, target));
    }

    /** Replays every event whose delivery died, optionally filtered. Returns how many were queued. */
    @Transactional
    public int replayFailed(Long endpointId, Instant from, Instant to) {
        List<Event> failed = events.findReplayable(endpointId, from, to);
        for (Event event : failed) {
            jobs.save(new DeliveryJob(event, event.getEndpoint().getTargetUrl()));
        }
        return failed.size();
    }
}