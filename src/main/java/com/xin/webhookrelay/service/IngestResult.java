package com.xin.webhookrelay.service;

import com.xin.webhookrelay.domain.Event;

// accepted = false means the signature check failed: the event was saved as evidence,
// but no delivery job was created, so a forged webhook never reaches your app.
public record IngestResult(Event event, boolean accepted) {
}