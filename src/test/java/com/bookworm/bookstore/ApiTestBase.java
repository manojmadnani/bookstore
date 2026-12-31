package com.bookworm.bookstore;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base for the API tests. Every test runs in a transaction that is rolled back at the end, so the
 * sample data in bookstore_test is the same at the start of each test.
 */
@Transactional
abstract class ApiTestBase extends IntegrationTestBase {

    static final String PASSWORD = "Password123";

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @PersistenceContext
    EntityManager em;
    @Value("${app.admin.email}")
    String adminEmail;
    @Value("${app.admin.password}")
    String adminPassword;

    /** Registers a new customer with a unique email and returns a token for it. */
    protected String customerToken() throws Exception {
        String email = "customer-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerJson(email, PASSWORD)));
        return login(email, PASSWORD);
    }

    protected String adminToken() throws Exception {
        return login(adminEmail, adminPassword);
    }

    protected String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    protected static String registerJson(String email, String password) {
        return """
                {"firstName":"Asha","lastName":"Rao","email":"%s","password":"%s"}""".formatted(email, password);
    }

    /** Writes the pending JPA changes to the database, so the JDBC checks in a test can see them. */
    protected void flush() {
        em.flush();
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected long bookId(String isbn) {
        return jdbc.queryForObject("select id from books where isbn = ?", Long.class, isbn);
    }

    /** A valid book body. Tests change one field at a time with String.replace. */
    protected String bookJson(String isbn) {
        long brandId = jdbc.queryForObject("select id from brands where name = 'ABC Publishers'", Long.class);
        long categoryId = jdbc.queryForObject("select id from categories where name = 'Fiction'", Long.class);
        return """
                {"isbn":"%s","title":"New Book","author":"Some Author","description":"About the book.",
                "brandId":%d,"categoryIds":[%d],"language":"English","format":"PAPERBACK",
                "price":250.00,"stock":10,"deliveryDays":2,"launchDate":"2026-12-15"}"""
                .formatted(isbn, brandId, categoryId);
    }
}
