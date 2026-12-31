package com.bookworm.bookstore.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Adds the "Authorize" button to Swagger UI. Paste the token from /api/auth/login (without the word
 * Bearer). Endpoints that guests can use are marked with an empty security list in their controllers.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI bookwormOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Book Worm Bookstore API").version("1.0.0"))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Token from /api/auth/login. Customers and admins use the same header.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
