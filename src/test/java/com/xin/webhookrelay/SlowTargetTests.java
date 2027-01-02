package com.xin.webhookrelay;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import com.xin.webhookrelay.delivery.DeliveryProcessor;
import com.xin.webhookrelay.domain.ApiKey;
import com.xin.webhookrelay.repository.ApiKeyRepository;
import com.xin.webhookrelay.security.Hashing;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// One slow target must hold at most one delivery thread, so other targets keep getting delivered.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SlowTargetTests {

    private static final String KEY = "rk_test_key";
    private static final Duration WAIT = Duration.ofSeconds(8); // below the sender's 10 s timeout

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApiKeyRepository apiKeys;
    @Autowired DeliveryProcessor processor;

    @Test
    void aSlowTargetGetsOneRequestAtATimeWhileOthersAreDelivered() throws Exception {
        if (!apiKeys.existsByKeyHash(Hashing.sha256Hex(KEY))) {
            apiKeys.save(new ApiKey("tests", Hashing.sha256Hex(KEY)));
        }
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger inFlight = new AtomicInteger();
        AtomicInteger maxInFlight = new AtomicInteger();
        HttpServer slow = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        slow.setExecutor(Executors.newCachedThreadPool()); // so parallel requests would really overlap
        slow.createContext("/hook", exchange -> {
            maxInFlight.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
            try {
                exchange.getRequestBody().readAllBytes();
                release.await(WAIT.toSeconds(), TimeUnit.SECONDS);
                exchange.sendResponseHeaders(200, -1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                inFlight.decrementAndGet();
                exchange.close();
            }
        });
        slow.start();
        ExecutorService workers = Executors.newFixedThreadPool(4);
        try (FakeTarget fast = new FakeTarget()) {
            String slowToken = createCatchUrl("http://localhost:" + slow.getAddress().getPort() + "/hook");
            String fastToken = createCatchUrl(fast.url());
            long[] slowEvents = {sendWebhook(slowToken), sendWebhook(slowToken), sendWebhook(slowToken)};
            sendWebhook(fastToken);

            // Four threads hammer the processor at once, like a multi-threaded worker would.
            for (int i = 0; i < 4; i++) {
                workers.submit(() -> {
                    while (!Thread.currentThread().isInterrupted()) {
                        if (!processor.processNextJob()) {
                            Thread.sleep(20);
                        }
                    }
                    return null;
                });
            }

            await().atMost(WAIT).until(() -> fast.receivedBodies().size() == 1 && inFlight.get() == 1);
            assertThat(maxInFlight.get()).isEqualTo(1);

            release.countDown();
            await().atMost(WAIT).until(() -> {
                for (long eventId : slowEvents) {
                    if (!"SUCCEEDED".equals(jobStatus(eventId))) return false;
                }
                return true;
            });
            assertThat(maxInFlight.get()).isEqualTo(1);
        } finally {
            release.countDown();
            workers.shutdownNow();
            workers.awaitTermination(15, TimeUnit.SECONDS);
            slow.stop(0);
        }
    }

    private String createCatchUrl(String targetUrl) throws Exception {
        String json = mvc.perform(post("/api/endpoints").header("X-API-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"slow-test\",\"targetUrl\":\"" + targetUrl + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String catchUrl = JsonPath.read(json, "$.catchUrl");
        return catchUrl.substring(catchUrl.lastIndexOf('/') + 1);
    }

    private long sendWebhook(String token) throws Exception {
        String json = mvc.perform(post("/hooks/" + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.eventId")).longValue();
    }

    private String jobStatus(long eventId) {
        return jdbc.queryForObject(
                "SELECT status FROM delivery_jobs WHERE event_id = ? ORDER BY id DESC LIMIT 1", String.class, eventId);
    }
}
