package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Swagger UI shows our own docs/openapi.yaml (copied by the Maven build), and nobody has to sign in to see it. */
class SwaggerSpecTest extends ApiTestBase {

    @Test
    void theSpecificationIsServedWithoutSignInAndIsTheFileFromDocs() throws Exception {
        String served = mvc.perform(get("/openapi.yaml"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String original = Files.readString(Path.of("docs", "openapi.yaml"));
        assertThat(served.replace("\r\n", "\n")).isEqualTo(original.replace("\r\n", "\n"));
        assertThat(served).startsWith("openapi: 3.0.3").contains("bearerAuth");
    }

    @Test
    void theSwaggerPageOpensWithoutSignInAndPointsToTheSpecification() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/openapi.yaml"));
    }
}
