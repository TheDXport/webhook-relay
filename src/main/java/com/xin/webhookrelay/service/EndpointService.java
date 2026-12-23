package com.xin.webhookrelay.service;

import com.xin.webhookrelay.api.CreateEndpointRequest;
import com.xin.webhookrelay.domain.Endpoint;
import com.xin.webhookrelay.repository.EndpointRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

@Service
public class EndpointService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final EndpointRepository endpoints;

    public EndpointService(EndpointRepository endpoints) {
        this.endpoints = endpoints;
    }

    @Transactional
    public Endpoint create(CreateEndpointRequest request) {
        Endpoint endpoint = new Endpoint(request.name(), newToken(),
                request.targetUrl(), request.signingSecret());
        return endpoints.save(endpoint);
    }

    @Transactional(readOnly = true)
    public List<Endpoint> listAll() {
        return endpoints.findAll();
    }

    @Transactional
    public void deactivate(Long id) {
        Endpoint endpoint = endpoints.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Endpoint not found"));
        endpoint.deactivate();
        // No save() needed: changes to a loaded entity are written when the transaction ends.
    }

    // 24 random bytes -> 32 URL-safe characters. Impossible to guess.
    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}