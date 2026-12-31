package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Adding, changing and removing books: admin only. */
class BookAdminTest extends ApiTestBase {

    private static final String NEW_ISBN = "9781111111111";

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token, String body) {
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, bearer(token));
        }
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    // ---------------------------------------------------------------- create

    @Test
    void adminCanAddABook() throws Exception {
        MvcResult result = mvc.perform(json(post("/api/books"), adminToken(), bookJson(NEW_ISBN)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.matchesPattern("/api/books/\\d+")))
                .andExpect(jsonPath("$.isbn").value(NEW_ISBN))
                .andExpect(jsonPath("$.title").value("New Book"))
                .andExpect(jsonPath("$.brand.name").value("ABC Publishers"))
                .andExpect(jsonPath("$.categories[*].name", contains("Fiction")))
                .andExpect(jsonPath("$.price").value(250.0))
                .andExpect(jsonPath("$.stock").value(10))
                .andExpect(jsonPath("$.copiesSold").value(0))
                .andExpect(jsonPath("$.estimatedDeliveryDate").isString())
                .andReturn();
        String location = result.getResponse().getHeader("Location");
        flush();
        assertThat(jdbc.queryForObject("select active from books where isbn = ?", Boolean.class, NEW_ISBN)).isTrue();

        // The new book can be read by a guest and is the newest launch
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.isbn").value(NEW_ISBN));
        mvc.perform(get("/api/books/new-launches")).andExpect(jsonPath("$.items[0].isbn").value(NEW_ISBN));
    }

    @Test
    void addingABookWithoutATokenGives401() throws Exception {
        mvc.perform(json(post("/api/books"), null, bookJson(NEW_ISBN)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void aCustomerCannotAddAChangeOrRemoveABook() throws Exception {
        String customer = customerToken();
        long id = bookId("9780000000001");

        mvc.perform(json(post("/api/books"), customer, bookJson(NEW_ISBN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(json(put("/api/books/" + id), customer, bookJson("9780000000001")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(delete("/api/books/" + id).header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(jdbc.queryForObject("select count(*) from books", Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("select active from books where id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    void changingOrRemovingABookWithoutATokenGives401() throws Exception {
        long id = bookId("9780000000001");
        mvc.perform(json(put("/api/books/" + id), null, bookJson("9780000000001")))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/books/" + id)).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidBookInputGives400() throws Exception {
        String admin = adminToken();
        Map<String, String[]> cases = new LinkedHashMap<>();
        cases.put("isbn too short", new String[] {"\"isbn\":\"" + NEW_ISBN + "\"", "\"isbn\":\"12345\""});
        cases.put("isbn has letters", new String[] {"\"isbn\":\"" + NEW_ISBN + "\"", "\"isbn\":\"97811111111AB\""});
        cases.put("blank title", new String[] {"\"title\":\"New Book\"", "\"title\":\"  \""});
        cases.put("blank author", new String[] {"\"author\":\"Some Author\"", "\"author\":\"\""});
        cases.put("blank description", new String[] {"\"description\":\"About the book.\"", "\"description\":\"\""});
        cases.put("price zero", new String[] {"\"price\":250.00", "\"price\":0"});
        cases.put("price negative", new String[] {"\"price\":250.00", "\"price\":-1"});
        cases.put("price three decimals", new String[] {"\"price\":250.00", "\"price\":250.123"});
        cases.put("price too large", new String[] {"\"price\":250.00", "\"price\":100000000.00"});
        cases.put("negative stock", new String[] {"\"stock\":10", "\"stock\":-1"});
        cases.put("negative delivery days", new String[] {"\"deliveryDays\":2", "\"deliveryDays\":-1"});
        cases.put("bad format", new String[] {"\"format\":\"PAPERBACK\"", "\"format\":\"PDF\""});
        cases.put("bad date", new String[] {"\"launchDate\":\"2026-12-15\"", "\"launchDate\":\"15/12/2026\""});
        long brandId = jdbc.queryForObject("select id from brands where name = 'ABC Publishers'", Long.class);
        long fiction = jdbc.queryForObject("select id from categories where name = 'Fiction'", Long.class);
        cases.put("zero brand id", new String[] {"\"brandId\":" + brandId, "\"brandId\":0"});
        cases.put("empty categories", new String[] {"\"categoryIds\":[" + fiction + "]", "\"categoryIds\":[]"});
        cases.put("extra field copiesSold", new String[] {"\"stock\":10", "\"stock\":10,\"copiesSold\":99"});
        cases.put("extra field active", new String[] {"\"stock\":10", "\"stock\":10,\"active\":false"});
        cases.put("not json", new String[] {"{", "not json {"});

        for (Map.Entry<String, String[]> c : cases.entrySet()) {
            String body = bookJson(NEW_ISBN).replace(c.getValue()[0], c.getValue()[1]);
            MvcResult result = mvc.perform(json(post("/api/books"), admin, body)).andReturn();
            assertThat(result.getResponse().getStatus()).as(c.getKey()).isEqualTo(400);
        }
        mvc.perform(json(post("/api/books"), admin, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").isString());
        assertThat(jdbc.queryForObject("select count(*) from books", Integer.class)).isEqualTo(9);
    }

    @Test
    void unknownBrandOrCategoryGives400() throws Exception {
        String admin = adminToken();
        long brandId = jdbc.queryForObject("select id from brands where name = 'ABC Publishers'", Long.class);
        long fiction = jdbc.queryForObject("select id from categories where name = 'Fiction'", Long.class);

        mvc.perform(json(post("/api/books"), admin,
                        bookJson(NEW_ISBN).replace("\"brandId\":" + brandId, "\"brandId\":99999")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("brandId")));
        flush();
        assertThat(jdbc.queryForObject("select count(*) from books where isbn = ?", Integer.class, NEW_ISBN)).isZero();
        mvc.perform(json(post("/api/books"), admin,
                        bookJson(NEW_ISBN).replace("\"categoryIds\":[" + fiction + "]",
                                "\"categoryIds\":[" + fiction + ",99999]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("categoryIds")));
        mvc.perform(json(post("/api/books"), admin,
                        bookJson(NEW_ISBN).replace("\"categoryIds\":[" + fiction + "]",
                                "\"categoryIds\":[" + fiction + "," + fiction + "]")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateIsbnGives409() throws Exception {
        mvc.perform(json(post("/api/books"), adminToken(), bookJson("9780000000001")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("ISBN_ALREADY_EXISTS"));
    }

    // ---------------------------------------------------------------- update

    @Test
    void adminCanChangeABookButNotItsCopiesSoldOrVisibility() throws Exception {
        long id = bookId("9780000000001");
        String body = bookJson("9780000000001").replace("\"title\":\"New Book\"", "\"title\":\"Changed Title\"")
                .replace("\"price\":250.00", "\"price\":275.50");

        mvc.perform(json(put("/api/books/" + id), adminToken(), body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Changed Title"))
                .andExpect(jsonPath("$.price").value(275.5))
                .andExpect(jsonPath("$.categories[*].name", contains("Fiction")))
                .andExpect(jsonPath("$.copiesSold").value(120));

        flush();
        assertThat(jdbc.queryForObject("select title from books where id = ?", String.class, id))
                .isEqualTo("Changed Title");
        assertThat(jdbc.queryForObject("select copies_sold from books where id = ?", Integer.class, id))
                .isEqualTo(120);
        assertThat(jdbc.queryForObject("select active from books where id = ?", Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from book_categories where book_id = ?", Integer.class, id))
                .isEqualTo(1);
    }

    @Test
    void changingToAnIsbnOfAnotherBookGives409() throws Exception {
        long id = bookId("9780000000001");
        mvc.perform(json(put("/api/books/" + id), adminToken(), bookJson("9780000000002")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ISBN_ALREADY_EXISTS"));
    }

    @Test
    void changingABookWithInvalidInputGives400() throws Exception {
        long id = bookId("9780000000001");
        mvc.perform(json(put("/api/books/" + id), adminToken(),
                        bookJson("9780000000001").replace("\"price\":250.00", "\"price\":0")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("price"));
    }

    @Test
    void changingAnUnknownBookGives404() throws Exception {
        mvc.perform(json(put("/api/books/999999"), adminToken(), bookJson(NEW_ISBN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"));
    }

    // ---------------------------------------------------------------- delete (hide)

    @Test
    void deletingABookHidesItFromTheWholeCatalogue() throws Exception {
        long id = bookId("9780000000007"); // Joy of Minimalism: bestseller #4, a new launch, related to book 1
        long related = bookId("9780000000001");
        String admin = adminToken();

        mvc.perform(delete("/api/books/" + id).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNoContent());

        flush();
        assertThat(jdbc.queryForObject("select active from books where id = ?", Boolean.class, id)).isFalse();
        mvc.perform(get("/api/books/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/books/" + id + "/related")).andExpect(status().isNotFound());
        mvc.perform(get("/api/books")).andExpect(jsonPath("$.totalItems").value(8))
                .andExpect(jsonPath("$.items[*].id", not(hasItem((int) id))));
        mvc.perform(get("/api/books").param("q", "Minimalism")).andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/books/bestsellers")).andExpect(jsonPath("$.totalItems").value(8))
                .andExpect(jsonPath("$.items[*].id", not(hasItem((int) id))));
        mvc.perform(get("/api/books/new-launches")).andExpect(jsonPath("$.totalItems").value(8))
                .andExpect(jsonPath("$.items[*].id", not(hasItem((int) id))));
        mvc.perform(get("/api/books/" + related + "/related"))
                .andExpect(jsonPath("$.items[*].title", contains("The Path to Success", "The Art of Learning")));
        // It cannot be changed or removed again either
        mvc.perform(json(put("/api/books/" + id), admin, bookJson("9780000000007")))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/books/" + id).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNotFound());
    }

    @Test
    void oldOrdersStillPointToAHiddenBook() throws Exception {
        long id = bookId("9780000000004");
        long adminId = jdbc.queryForObject("select id from users where role = 'ADMIN' limit 1", Long.class);
        long orderId = jdbc.queryForObject("""
                insert into orders (user_id, status, ship_first_name, ship_last_name, ship_email, ship_phone,
                    ship_address_line, ship_city, ship_state, ship_country, ship_pin_code,
                    subtotal, tax, total, estimated_delivery_date)
                values (?, 'CONFIRMED', 'A', 'B', 'a@example.com', '+911234567890',
                    '1 Street', 'City', 'State', 'India', '560001', 299.00, 35.88, 334.88, current_date)
                returning id""", Long.class, adminId);
        jdbc.update("insert into order_items (order_id, book_id, title, unit_price, quantity) values (?, ?, ?, ?, ?)",
                orderId, id, "The Midnight Hour", new BigDecimal("299.00"), 2);

        mvc.perform(delete("/api/books/" + id).header(HttpHeaders.AUTHORIZATION, bearer(adminToken())))
                .andExpect(status().isNoContent());
        flush();

        mvc.perform(get("/api/books/" + id)).andExpect(status().isNotFound());
        // The book row and the order line are still there and still linked
        Map<String, Object> line = jdbc.queryForMap("""
                select oi.title, oi.unit_price, oi.quantity, b.active, b.title as book_title
                from order_items oi join books b on b.id = oi.book_id where oi.order_id = ?""", orderId);
        assertThat(line.get("title")).isEqualTo("The Midnight Hour");
        assertThat(line.get("quantity")).isEqualTo(2);
        assertThat(line.get("active")).isEqualTo(false);
        assertThat(line.get("book_title")).isEqualTo("The Midnight Hour");
        assertThat(jdbc.queryForObject("select count(*) from books where id = ?", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void deletingAnUnknownBookGives404() throws Exception {
        mvc.perform(delete("/api/books/999999").header(HttpHeaders.AUTHORIZATION, bearer(adminToken())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"));
    }

    @Test
    void deletingWithAnInvalidIdGives400() throws Exception {
        mvc.perform(delete("/api/books/0").header(HttpHeaders.AUTHORIZATION, bearer(adminToken())))
                .andExpect(status().isBadRequest());
    }
}
