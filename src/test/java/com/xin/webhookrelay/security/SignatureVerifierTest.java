package com.xin.webhookrelay.security;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SignatureVerifierTest {

    private static final String SECRET = "whsec_test";
    private static final String BODY = "{\"type\":\"payment_intent.succeeded\"}";

    private final SignatureVerifier verifier = new SignatureVerifier();
    private final Instant now = Instant.ofEpochSecond(1_800_000_000L);

    // Signs the text the same way Stripe and GitHub do, so the test builds real signatures.
    private static String hmac(String text) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static String stripeHeader(long timestamp, String body) throws Exception {
        return "t=" + timestamp + ",v1=" + hmac(timestamp + "." + body);
    }

    @Test
    void acceptsAValidStripeSignature() throws Exception {
        long t = now.getEpochSecond();
        var headers = Map.of("stripe-signature", stripeHeader(t, BODY));
        assertThat(verifier.verify(headers, BODY, SECRET, now)).isTrue();
    }

    @Test
    void acceptsAStripeSignatureWhileTheSecretIsBeingRolled() throws Exception {
        long t = now.getEpochSecond();
        // Our secret's signature comes first; the last v1 is for a different (new) secret.
        var headers = Map.of("stripe-signature", stripeHeader(t, BODY) + ",v1=" + "ab".repeat(32));
        assertThat(verifier.verify(headers, BODY, SECRET, now)).isTrue();
    }

    @Test
    void rejectsAStripeBodyThatWasChanged() throws Exception {
        long t = now.getEpochSecond();
        var headers = Map.of("stripe-signature", stripeHeader(t, BODY));
        assertThat(verifier.verify(headers, "{\"type\":\"evil\"}", SECRET, now)).isFalse();
    }

    @Test
    void rejectsAStripeSignatureOlderThanFiveMinutes() throws Exception {
        long tenMinutesAgo = now.getEpochSecond() - 600;
        var headers = Map.of("stripe-signature", stripeHeader(tenMinutesAgo, BODY));
        assertThat(verifier.verify(headers, BODY, SECRET, now)).isFalse();
    }

    @Test
    void rejectsTheWrongSecret() throws Exception {
        long t = now.getEpochSecond();
        var headers = Map.of("stripe-signature", stripeHeader(t, BODY));
        assertThat(verifier.verify(headers, BODY, "some_other_secret", now)).isFalse();
    }

    @Test
    void rejectsAGarbledStripeHeader() {
        var headers = Map.of("stripe-signature", "this is not a signature");
        assertThat(verifier.verify(headers, BODY, SECRET, now)).isFalse();
    }

    @Test
    void acceptsAValidGitHubSignature() throws Exception {
        var headers = Map.of("x-hub-signature-256", "sha256=" + hmac(BODY));
        assertThat(verifier.verify(headers, BODY, SECRET, now)).isTrue();
    }

    @Test
    void rejectsAGitHubSignatureWithoutThePrefix() throws Exception {
        var headers = Map.of("x-hub-signature-256", hmac(BODY));
        assertThat(verifier.verify(headers, BODY, SECRET, now)).isFalse();
    }

    @Test
    void rejectsARequestWithNoSignatureHeader() {
        assertThat(verifier.verify(Map.of(), BODY, SECRET, now)).isFalse();
    }
}