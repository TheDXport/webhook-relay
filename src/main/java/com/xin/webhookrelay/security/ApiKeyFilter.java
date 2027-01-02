package com.xin.webhookrelay.security;

import com.xin.webhookrelay.repository.ApiKeyRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;

// Runs before every request. Anything under /api/ needs a valid X-API-Key header.
// /hooks/** (Stripe can't send our key) and /actuator/** (health checks) stay open.
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";

    private final ApiKeyRepository apiKeys;

    public ApiKeyFilter(ApiKeyRepository apiKeys) {
        this.apiKeys = apiKeys;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Match the decoded, ;param-stripped path Spring MVC routes on, not the raw URI.
        return !UrlPathHelper.defaultInstance.getPathWithinApplication(request).startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String key = request.getHeader(HEADER);
        // Hash what the caller sent and look for the hash. The real key is never stored.
        if (key == null || key.isBlank() || !apiKeys.existsByKeyHash(Hashing.sha256Hex(key))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":401,\"error\":\"Missing or invalid X-API-Key header\"}");
            return; // stop here: the controller never runs
        }
        chain.doFilter(request, response);
    }
}