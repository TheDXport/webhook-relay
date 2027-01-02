package com.xin.webhookrelay.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

// Checks that a webhook really came from Stripe or GitHub, using the shared signing secret.
@Component
public class SignatureVerifier {

    // Stripe's own libraries reject signatures older than 5 minutes (stops replayed requests).
    private static final Duration STRIPE_TOLERANCE = Duration.ofMinutes(5);

    /** headers use lowercase names. Returns true only if a known signature header is present and valid. */
    public boolean verify(Map<String, String> headers, String rawBody, String secret, Instant now) {
        String stripe = headers.get("stripe-signature");
        if (stripe != null) {
            return verifyStripe(stripe, rawBody, secret, now);
        }
        String github = headers.get("x-hub-signature-256");
        if (github != null) {
            return verifyGitHub(github, rawBody, secret);
        }
        return false; // a secret is set but the request carries no signature at all
    }

    // Header looks like: t=1700000000,v1=5257a869e7ecebeda32affa62cdca3fa51cad7e77a0e56ff536d0ce8e108d8bd
    // Signed text is "<t>.<raw body>".
    private boolean verifyStripe(String header, String rawBody, String secret, Instant now) {
        String timestamp = null;
        // While a secret is being rolled, Stripe sends one v1 per active secret.
        List<String> signatures = new ArrayList<>();
        for (String part : header.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) continue;
            if (kv[0].equals("t")) timestamp = kv[1];
            if (kv[0].equals("v1")) signatures.add(kv[1]);
        }
        if (timestamp == null || signatures.isEmpty()) {
            return false;
        }
        long seconds;
        try {
            seconds = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        Duration age = Duration.between(Instant.ofEpochSecond(seconds), now).abs();
        if (age.compareTo(STRIPE_TOLERANCE) > 0) {
            return false;
        }
        String expected = hmacSha256Hex(secret, timestamp + "." + rawBody);
        return signatures.stream().anyMatch(s -> constantTimeEquals(expected, s));
    }

    // Header looks like: sha256=<hex>. Signed text is just the raw body.
    private boolean verifyGitHub(String header, String rawBody, String secret) {
        if (!header.startsWith("sha256=")) {
            return false;
        }
        return constantTimeEquals(hmacSha256Hex(secret, rawBody), header.substring("sha256=".length()));
    }

    private static String hmacSha256Hex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 failed", e);
        }
    }

    // Compares every character even after a mismatch, so an attacker can't
    // learn how much of their guess was right from how long the check took.
    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}