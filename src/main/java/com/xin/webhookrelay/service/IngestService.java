package com.xin.webhookrelay.service;

import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.domain.Endpoint;
import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.repository.DeliveryJobRepository;
import com.xin.webhookrelay.repository.EndpointRepository;
import com.xin.webhookrelay.repository.EventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Service
public class IngestService {

    private final EndpointRepository endpoints;
    private final EventRepository events;
    private final DeliveryJobRepository jobs;
    private final JsonMapper jsonMapper;

    public IngestService(EndpointRepository endpoints, EventRepository events,
                         DeliveryJobRepository jobs, JsonMapper jsonMapper) {
        this.endpoints = endpoints;
        this.events = events;
        this.jobs = jobs;
        this.jsonMapper = jsonMapper;
    }

    // One transaction: the event and its job are saved together, or not at all.
    @Transactional
    public Event ingest(String token, Map<String, String> headers, String contentType, String body) {
        Endpoint endpoint = endpoints.findByTokenAndActiveTrue(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown catch URL"));

        String rawBody = body == null ? "" : body;
        Event event = events.save(new Event(endpoint, headers, contentType, rawBody, jsonOrNull(rawBody)));
        jobs.save(new DeliveryJob(event, endpoint.getTargetUrl()));
        return event;
    }

    // Returns the body if it is valid JSON, otherwise null (body_json stays empty).
    private String jsonOrNull(String body) {
        if (body.isBlank()) {
            return null;
        }
        try {
            jsonMapper.readTree(body);
            return body;
        } catch (JacksonException e) {
            return null;
        }
    }
}