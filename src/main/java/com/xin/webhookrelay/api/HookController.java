package com.xin.webhookrelay.api;

import com.xin.webhookrelay.service.IngestResult;
import com.xin.webhookrelay.service.IngestService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;
import com.xin.webhookrelay.service.IngestResult;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

// The public URL that Stripe, GitHub and friends call.
@RestController
public class HookController {

    private static final int MAX_BODY_BYTES = 1_048_576;

    private final IngestService ingestService;

    public HookController(IngestService ingestService) {
        this.ingestService = ingestService;
    }

        @PostMapping("/hooks/{token}")
    public ResponseEntity<Map<String, Object>> receive(@PathVariable String token,
                                                       @RequestHeader HttpHeaders headers,
                                                       HttpServletRequest request) throws IOException {
        String body = readCappedBody(request);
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

    // Read at most 1 MB + 1 byte, so a huge (or chunked, length-less) body can't exhaust memory.
    private static String readCappedBody(HttpServletRequest request) throws IOException {
        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            throw tooLarge();
        }
        byte[] bytes = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length > MAX_BODY_BYTES) {
            throw tooLarge();
        }
        String charset = request.getCharacterEncoding();
        return new String(bytes, charset != null ? Charset.forName(charset) : StandardCharsets.UTF_8);
    }

    private static ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Body larger than 1 MB");
    }

    // Header names lowercased; a header sent twice becomes "a, b".
    private static Map<String, String> flatten(HttpHeaders headers) {
        Map<String, String> result = new TreeMap<>();
        headers.forEach((name, values) -> result.put(name.toLowerCase(), String.join(", ", values)));
        return result;
    }
}