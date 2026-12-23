package com.xin.webhookrelay.api;

import com.xin.webhookrelay.domain.Event;

import java.time.Instant;

public record EventSummary(Long id, Long endpointId, Instant receivedAt, String contentType) {

    public static EventSummary from(Event e) {
        return new EventSummary(e.getId(), e.getEndpoint().getId(), e.getReceivedAt(), e.getContentType());
    }
}