package com.xin.webhookrelay.service;

import com.xin.webhookrelay.domain.DeliveryJob;
import com.xin.webhookrelay.domain.Endpoint;
import com.xin.webhookrelay.domain.Event;
import com.xin.webhookrelay.repository.DeliveryJobRepository;
import com.xin.webhookrelay.repository.EndpointRepository;
import com.xin.webhookrelay.repository.EventRepository;
import com.xin.webhookrelay.security.CatchRateLimiter;
import com.xin.webhookrelay.security.SignatureVerifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;

@Service
public class IngestService {

    private final EndpointRepository endpoints;
    private final EventRepository events;
    private final DeliveryJobRepository jobs;
    private final JsonMapper jsonMapper;
    private final SignatureVerifier signatureVerifier;
    private final CatchRateLimiter rateLimiter;

    public IngestService(EndpointRepository endpoints, EventRepository events,
                         DeliveryJobRepository jobs, JsonMapper jsonMapper,
                         SignatureVerifier signatureVerifier, CatchRateLimiter rateLimiter) {
        this.endpoints = endpoints;
        this.events = events;
        this.jobs = jobs;
        this.jsonMapper = jsonMapper;
        this.signatureVerifier = signatureVerifier;
        this.rateLimiter = rateLimiter;
    }

    // One transaction: the event and its job are saved together, or not at all.
    @Transactional
    public IngestResult ingest(String token, Map<String, String> headers, String contentType, String body) {
        Endpoint endpoint = endpoints.findByTokenAndActiveTrue(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown catch URL"));

        // 1. Too many requests for this catch URL? Refuse before saving anything.
        if (!rateLimiter.tryAcquire(endpoint.getId())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
        }

        String rawBody = body == null ? "" : body;

        // 2. Signature: null = no secret set, so not checked. true/false = checked.
        Boolean signatureValid = null;
        if (endpoint.getSigningSecret() != null && !endpoint.getSigningSecret().isBlank()) {
            signatureValid = signatureVerifier.verify(headers, rawBody, endpoint.getSigningSecret(), Instant.now());
        }

        Event event = events.save(new Event(endpoint, headers, contentType, rawBody,
                jsonOrNull(rawBody), signatureValid));

        // 3. Only queue a delivery if the signature was fine (or not checked).
        if (Boolean.FALSE.equals(signatureValid)) {
            return new IngestResult(event, false);
        }
        jobs.save(new DeliveryJob(event, endpoint.getTargetUrl()));
        return new IngestResult(event, true);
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