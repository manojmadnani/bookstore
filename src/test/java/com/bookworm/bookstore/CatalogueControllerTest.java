package com.bookworm.bookstore;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

class CatalogueControllerTest extends ApiTestBase {

    @Test
    void categoriesAreOpenToGuestsAndSortedByName() throws Exception {
        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(23)))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].name").value("Biography"))
                .andExpect(jsonPath("$[22].name").value("Young Adult"));
    }

    @Test
    void brandsAreOpenToGuestsAndSortedByName() throws Exception {
        mvc.perform(get("/api/brands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("ABC Publishers", "Northlight Books", "Riverbend Press")))
                .andExpect(jsonPath("$[0].id").isNumber());
    }
}
