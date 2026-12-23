package com.xin.webhookrelay.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

// What the client sends to create a catch URL
// Spring checks these rules before your code runs
public record CreateEndpointRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @URL String targetUrl,
        String signingSecret
) {
}