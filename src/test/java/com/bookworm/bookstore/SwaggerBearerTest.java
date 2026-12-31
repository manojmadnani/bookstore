package com.bookworm.bookstore;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Swagger UI reads /v3/api-docs. It must offer the bearer token option ("Authorize" button). */
class SwaggerBearerTest extends ApiTestBase {

    @Test
    void apiDocsDescribeTheBearerTokenScheme() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
    }

    @Test
    void signedInEndpointsUseTheTokenAndGuestEndpointsDoNot() throws Exception {
        // The token is required by default (top level). Only guest endpoints switch it off with an empty list.
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.security[0]", hasKey("bearerAuth")))
                .andExpect(jsonPath("$.paths['/api/books'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/books/{id}'].put.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/books/{id}'].delete.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/auth/logout'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/books'].get.security", empty()))
                .andExpect(jsonPath("$.paths['/api/books/{id}'].get.security", empty()))
                .andExpect(jsonPath("$.paths['/api/books/bestsellers'].get.security", empty()))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security", empty()))
                .andExpect(jsonPath("$.paths['/api/auth/register'].post.security", empty()))
                .andExpect(jsonPath("$.paths['/api/categories'].get.security", empty()))
                .andExpect(jsonPath("$.paths['/api/brands'].get.security", empty()));
    }

    @Test
    void swaggerUiIsOpenToEveryone() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
