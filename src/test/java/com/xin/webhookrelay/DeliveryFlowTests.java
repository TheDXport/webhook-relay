package com.xin.webhookrelay;

import com.jayway.jsonpath.JsonPath;
import com.xin.webhookrelay.domain.ApiKey;
import com.xin.webhookrelay.repository.ApiKeyRepository;
import com.xin.webhookrelay.security.Hashing;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Integration tests: the whole app runs (API, worker, real Postgres in Docker),
// and a fake target app stands in for "your app".
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DeliveryFlowTests {

    private static final String KEY = "rk_test_key";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApiKeyRepository apiKeys;

    FakeTarget target;

    @BeforeEach
    void setUp() throws Exception {
        if (!apiKeys.existsByKeyHash(Hashing.sha256Hex(KEY))) {
            apiKeys.save(new ApiKey("tests", Hashing.sha256Hex(KEY)));
        }
        target = new FakeTarget();
    }

    @AfterEach
    void tearDown() {
        target.close();
    }

    // ---------- helpers ----------

    // Creates a catch URL pointing at the fake target and returns its token.
    private String createCatchUrl(String signingSecret) throws Exception {
        return createCatchUrl(target.url(), signingSecret);
    }

    private String createCatchUrl(String targetUrl, String signingSecret) throws Exception {
        String secretJson = signingSecret == null ? "" : ",\"signingSecret\":\"" + signingSecret + "\"";
        String json = mvc.perform(post("/api/endpoints").header("X-API-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"test\",\"targetUrl\":\"" + targetUrl + "\"" + secretJson + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String catchUrl = JsonPath.read(json, "$.catchUrl");
        return catchUrl.substring(catchUrl.lastIndexOf('/') + 1);
    }

    // Sends a webhook to the catch URL and returns the new event id.
    private long sendWebhook(String token, String body) throws Exception {
        String json = mvc.perform(post("/hooks/" + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.eventId")).longValue();
    }

    // Status of the newest job for an event, e.g. "PENDING".
    private String latestJobStatus(long eventId) {
        return jdbc.queryForObject(
                "SELECT status FROM delivery_jobs WHERE event_id = ? ORDER BY id DESC LIMIT 1", String.class, eventId);
    }

    private int attemptCount(long eventId) {
        return jdbc.queryForObject(
                "SELECT attempt_count FROM delivery_jobs WHERE event_id = ? ORDER BY id DESC LIMIT 1", Integer.class, eventId);
    }

    // The same trick you used in psql: skip the backoff wait so the worker retries now.
    private void makeRetryDueNow(long eventId) {
        jdbc.update("UPDATE delivery_jobs SET next_attempt_at = now() WHERE event_id = ? AND status = 'PENDING'", eventId);
    }

    // ---------- tests ----------

    @Test
    void catchesAndDeliversAWebhook() throws Exception {
        String token = createCatchUrl(null);

        long eventId = sendWebhook(token, "{\"type\":\"payment.ok\"}");

        await().atMost(WAIT).until(() -> "SUCCEEDED".equals(latestJobStatus(eventId)));
        assertThat(target.receivedBodies()).containsExactly("{\"type\":\"payment.ok\"}");
        assertThat(attemptCount(eventId)).isEqualTo(1);
    }

    @Test
    void retriesAfterAFailureAndThenSucceeds() throws Exception {
        String token = createCatchUrl(null);
        target.respondWith(500);

        long eventId = sendWebhook(token, "{\"n\":1}");

        // First try fails: the job stays PENDING with one attempt.
        await().atMost(WAIT).until(() -> attemptCount(eventId) == 1);
        assertThat(latestJobStatus(eventId)).isEqualTo("PENDING");

        // The app "comes back", and we skip the 10 s wait.
        target.respondWith(200);
        makeRetryDueNow(eventId);

        await().atMost(WAIT).until(() -> "SUCCEEDED".equals(latestJobStatus(eventId)));
        assertThat(attemptCount(eventId)).isEqualTo(2);
        assertThat(target.receivedBodies()).hasSize(2);
    }

    @Test
    void goesDeadAfterSixFailuresAndBulkReplayRevivesIt() throws Exception {
        String token = createCatchUrl(null);
        target.respondWith(500);
        long eventId = sendWebhook(token, "{\"n\":2}");

        // Fail 6 times in a row.
        for (int attempt = 1; attempt <= 6; attempt++) {
            int expected = attempt;
            await().atMost(WAIT).until(() -> attemptCount(eventId) == expected);
            makeRetryDueNow(eventId);
        }
        await().atMost(WAIT).until(() -> "DEAD".equals(latestJobStatus(eventId)));

        // Fix the app, then replay everything that died.
        target.respondWith(200);
        mvc.perform(post("/api/events/replay").header("X-API-Key", KEY))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.replayed").value(1));

        await().atMost(WAIT).until(() -> "SUCCEEDED".equals(latestJobStatus(eventId)));
        Integer jobCount = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_jobs WHERE event_id = ?", Integer.class, eventId);
        assertThat(jobCount).isEqualTo(2); // the dead job is kept, a new one was added
    }

    @Test
    void singleReplaySendsTheEventAgain() throws Exception {
        String token = createCatchUrl(null);
        long eventId = sendWebhook(token, "{\"type\":\"replay.me\"}");
        await().atMost(WAIT).until(() -> "SUCCEEDED".equals(latestJobStatus(eventId)));

        mvc.perform(post("/api/events/" + eventId + "/replay").header("X-API-Key", KEY))
                .andExpect(status().isAccepted());

        await().atMost(WAIT).until(() -> target.receivedBodies().size() == 2);
    }

    @Test
    void storesButNeverDeliversAForgedWebhook() throws Exception {
        String token = createCatchUrl("whsec_test");

        String json = mvc.perform(post("/hooks/" + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", "t=123,v1=forged")
                        .content("{\"type\":\"evil\"}"))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        long eventId = ((Number) JsonPath.read(json, "$.eventId")).longValue();

        Integer jobCount = jdbc.queryForObject(
                "SELECT count(*) FROM delivery_jobs WHERE event_id = ?", Integer.class, eventId);
        assertThat(jobCount).isZero();

        mvc.perform(post("/api/events/" + eventId + "/replay").header("X-API-Key", KEY))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsABodyOverOneMegabyteAndStoresNothing() throws Exception {
        String token = createCatchUrl(null);

        mvc.perform(post("/hooks/" + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new byte[1_048_576 + 1]))
                .andExpect(status().isContentTooLarge());

        Integer eventCount = jdbc.queryForObject(
                "SELECT count(*) FROM events e JOIN endpoints p ON p.id = e.endpoint_id WHERE p.token = ?",
                Integer.class, token);
        assertThat(eventCount).isZero();
    }

    @Test
    void slowTargetDoesNotDelayOtherTargets() throws Exception {
        FakeTarget slow = new FakeTarget();
        try {
            slow.respondAfter(Duration.ofSeconds(12)); // past the relay's 10 s timeout: each try costs ~10 s
            String slowToken = createCatchUrl(slow.url(), null);
            String fastToken = createCatchUrl(null);

            for (int i = 0; i < 6; i++) {
                sendWebhook(slowToken, "{\"slow\":" + i + "}");
            }
            long fastEventId = sendWebhook(fastToken, "{\"fast\":true}");

            // Queued last, but must not wait behind the slow target's ~10 s attempts.
            await().atMost(Duration.ofSeconds(8)).until(() -> "SUCCEEDED".equals(latestJobStatus(fastEventId)));
        } finally {
            // Drop the slow jobs: retries would hold the worker in later tests, and DEAD ones would skew bulk replay.
            jdbc.update("DELETE FROM delivery_jobs WHERE target_url = ?", slow.url());
            slow.close();
        }
    }

    @Test
    void apiNeedsAKey() throws Exception {
        mvc.perform(get("/api/endpoints")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/endpoints").header("X-API-Key", "rk_wrong")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/endpoints").header("X-API-Key", KEY)).andExpect(status().isOk());
    }
}