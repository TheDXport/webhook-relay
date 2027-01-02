package com.xin.webhookrelay;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

// Real Tomcat, because MockMvc always reports a Content-Length and can't send a chunked body.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class HookBodyLimitTests {

    @Value("${local.server.port}") int port;
    @Autowired JdbcTemplate jdbc;

    @Test
    void rejectsAChunkedBodyOverOneMegabyteAndStoresNothing() throws Exception {
        String token = "chunked-limit-test";
        jdbc.update("INSERT INTO endpoints (name, token, target_url) VALUES ('chunked', ?, 'http://localhost:1/')", token);

        // ofInputStream has no known length, so HttpClient sends Transfer-Encoding: chunked.
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/hooks/" + token))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(new byte[1_048_576 + 1])))
                .build();
        HttpResponse<String> response = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(413);
        Integer events = jdbc.queryForObject(
                "SELECT count(*) FROM events e JOIN endpoints p ON p.id = e.endpoint_id WHERE p.token = ?",
                Integer.class, token);
        assertThat(events).isZero();
    }
}
