package com.xin.webhookrelay.api;

import com.xin.webhookrelay.service.IngestResult;
import com.xin.webhookrelay.service.IngestService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.xin.webhookrelay.service.IngestResult;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.TreeMap;

// The public URL that Stripe, GitHub and friends call.
@RestController
public class HookController {

    private final IngestService ingestService;

    public HookController(IngestService ingestService) {
        this.ingestService = ingestService;
    }

        @PostMapping("/hooks/{token}")
    public ResponseEntity<Map<String, Object>> receive(@PathVariable String token,
                                                       @RequestHeader HttpHeaders headers,
                                                       @RequestBody(required = false) String body) {
        IngestResult result = ingestService.ingest(token, flatten(headers),
                headers.getFirst(HttpHeaders.CONTENT_TYPE), body);
        Long eventId = result.event().getId();

        if (!result.accepted()) {
            // Saved for the record, but NOT delivered.
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("eventId", eventId, "error", "Invalid or missing signature"));
        }
        // 202 Accepted = "got it, will deliver later". Reply fast so the sender never times out.
        return ResponseEntity.accepted().body(Map.of("eventId", eventId));
    }

    // Header names lowercased; a header sent twice becomes "a, b".
    private static Map<String, String> flatten(HttpHeaders headers) {
        Map<String, String> result = new TreeMap<>();
        headers.forEach((name, values) -> result.put(name.toLowerCase(), String.join(", ", values)));
        return result;
    }
}