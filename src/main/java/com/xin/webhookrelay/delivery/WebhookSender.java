package com.xin.webhookrelay.delivery;

import com.xin.webhookrelay.domain.Event;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

// Sends one event to one URL over HTTP. Knows nothing about jobs or retries.
@Component
public class WebhookSender {

    // Headers we must not copy: they describe the ORIGINAL connection, and Java's
    // HttpClient refuses to let you set some of them anyway.
    private static final Set<String> SKIP_HEADERS = Set.of(
            "host", "content-length", "connection", "transfer-encoding",
            "expect", "upgrade", "keep-alive", "http2-settings", "te");

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1) // plain HTTP/1.1: works with every server
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public DeliveryResult send(Event event, String targetUrl, int attemptNumber) {
        long start = System.nanoTime();
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(targetUrl))
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(event.getBodyRaw()));

            // Copy the original headers (Content-Type, Stripe-Signature, ...) so the
            // target app sees the webhook exactly as Stripe sent it.
            for (Map.Entry<String, String> h : event.getHeaders().entrySet()) {
                if (!SKIP_HEADERS.contains(h.getKey())) {
                    request.header(h.getKey(), h.getValue());
                }
            }
            request.header("X-Relay-Event-Id", String.valueOf(event.getId()));
            request.header("X-Relay-Attempt", String.valueOf(attemptNumber));

            HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
            String error = response.statusCode() >= 300 ? "HTTP " + response.statusCode() : null;
            return new DeliveryResult(response.statusCode(), elapsedMs(start), error);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new DeliveryResult(null, elapsedMs(start), "Interrupted");
        } catch (Exception e) {
            // Connection refused, timeout, bad URL... no response at all.
            return new DeliveryResult(null, elapsedMs(start), describe(e));
        }
    }

    // "ConnectException" or "HttpTimeoutException: request timed out"
    private static String describe(Exception e) {
        String name = e.getClass().getSimpleName();
        return e.getMessage() == null ? name : name + ": " + e.getMessage();
    }

    private static int elapsedMs(long startNanos) {
        return (int) ((System.nanoTime() - startNanos) / 1_000_000);
    }
}