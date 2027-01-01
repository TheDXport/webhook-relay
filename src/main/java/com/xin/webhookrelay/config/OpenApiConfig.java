package com.xin.webhookrelay.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Describes the API for the Swagger page: its title, and that it needs an X-API-Key header.
// This is what makes the "Authorize" button appear.
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI reboundApi() {
        SecurityScheme apiKey = new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name("X-API-Key");

        return new OpenAPI()
                .info(new Info()
                        .title("Rebound API")
                        .version("1.0")
                        .description("Catch, store, deliver and replay webhooks."))
                .components(new Components().addSecuritySchemes("apiKey", apiKey))
                .addSecurityItem(new SecurityRequirement().addList("apiKey"));
    }
}