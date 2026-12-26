package com.xin.webhookrelay.security;

import com.xin.webhookrelay.domain.ApiKey;
import com.xin.webhookrelay.repository.ApiKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

// On startup: if there are no API keys yet, make one and print it ONCE.
// Only its hash is saved, so if you lose it, delete the row and restart to get a new one.
@Component
public class ApiKeyBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyBootstrap.class);

    private final ApiKeyRepository apiKeys;

    public ApiKeyBootstrap(ApiKeyRepository apiKeys) {
        this.apiKeys = apiKeys;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (apiKeys.count() > 0) {
            return;
        }
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        String key = "rk_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        apiKeys.save(new ApiKey("first key", Hashing.sha256Hex(key)));
        log.warn("""

                ==============================================================
                  Your API key (shown only once, copy it now):
                  {}
                ==============================================================
                """, key);
    }
}