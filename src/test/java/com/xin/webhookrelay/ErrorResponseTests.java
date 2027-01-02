package com.xin.webhookrelay;

import com.xin.webhookrelay.TestcontainersConfiguration;
import com.xin.webhookrelay.domain.ApiKey;
import com.xin.webhookrelay.repository.ApiKeyRepository;
import com.xin.webhookrelay.security.Hashing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks that bad requests get clear JSON errors from GlobalExceptionHandler.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ErrorResponseTests {

    private static final String KEY = "rk_test_key";

    @Autowired MockMvc mvc;
    @Autowired ApiKeyRepository apiKeys;

    @BeforeEach
    void addKey() {
        if (!apiKeys.existsByKeyHash(Hashing.sha256Hex(KEY))) {
            apiKeys.save(new ApiKey("tests", Hashing.sha256Hex(KEY)));
        }
    }

    @Test
    void listsEveryInvalidField() throws Exception {
        mvc.perform(post("/api/endpoints").header("X-API-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"targetUrl\":\"not a url\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.targetUrl").exists());
    }

    @Test
    void explainsAWordWhereANumberBelongs() throws Exception {
        mvc.perform(get("/api/events/EVENT_ID").header("X-API-Key", KEY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("'EVENT_ID' is not a valid value for id"));
    }

    @Test
    void rejectsBrokenJson() throws Exception {
        mvc.perform(post("/api/endpoints").header("X-API-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or is not valid JSON"));
    }

    @Test
    void unknownEventIs404WithAMessage() throws Exception {
        mvc.perform(get("/api/events/999999").header("X-API-Key", KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Event not found"))
                .andExpect(jsonPath("$.path").value("/api/events/999999"));
    }

    @Test
    void misspelledPathIs404() throws Exception {
        mvc.perform(post("/api/events/1/reply").header("X-API-Key", KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No such endpoint"));
    }

    @Test
    void encodedApiPathStillNeedsAKey() throws Exception {
        mvc.perform(get(URI.create("/%61pi/events")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void semicolonApiPathStillNeedsAKey() throws Exception {
        mvc.perform(get("/api;x/events"))
                .andExpect(status().isUnauthorized());
    }
}
