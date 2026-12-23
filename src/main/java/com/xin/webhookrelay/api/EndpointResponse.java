package com.xin.webhookrelay.api;

import com.xin.webhookrelay.domain.Endpoint;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Instant;

public record EndpointResponse(
        Long id,
        String name,
        String catchUrl,
        String targetUrl,
        boolean active,
        Instant createdAt
) {
    public static EndpointResponse from(Endpoint e) {
        String catchUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/hooks/{token}")
                .buildAndExpand(e.getToken())
                .toUriString();
        return new EndpointResponse(e.getId(), e.getName(), catchUrl,
                e.getTargetUrl(), e.isActive(), e.getCreatedAt());
    }
}