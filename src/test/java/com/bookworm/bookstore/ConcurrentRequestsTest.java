package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Two requests that really run at the same time: creating the same ISBN, and adding the same book to the
 * same cart. Like {@link PaymentConcurrencyTest}, these tests are NOT wrapped in a rolled-back transaction.
 * They make their own users and books and delete them again in {@link #cleanUp()}.
 */
class ConcurrentRequestsTest extends IntegrationTestBase {

    private static final String PASSWORD = "Password123";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Value("${app.admin.email}")
    String adminEmail;
    @Value("${app.admin.password}")
    String adminPassword;

    private final List<Long> userIds = new ArrayList<>();
    private final List<String> isbns = new ArrayList<>();
    private final List<Long> bookIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Long user : userIds) {
            jdbc.update("delete from payments where order_id in (select id from orders where user_id = ?)", user);
            jdbc.update("delete from order_items where order_id in (select id from orders where user_id = ?)", user);
            jdbc.update("delete from orders where user_id = ?", user);
            jdbc.update("delete from cart_items where user_id = ?", user);
            jdbc.update("delete from addresses where user_id = ?", user);
            jdbc.update("delete from users where id = ?", user);
        }
        for (String isbn : isbns) {
            jdbc.update("delete from cart_items where book_id in (select id from books where isbn = ?)", isbn);
            jdbc.update("delete from book_categories where book_id in (select id from books where isbn = ?)", isbn);
            jdbc.update("delete from books where isbn = ?", isbn);
        }
        for (Long book : bookIds) {
            jdbc.update("delete from cart_items where book_id = ?", book);
            jdbc.update("delete from book_categories where book_id = ?", book);
            jdbc.update("delete from books where id = ?", book);
        }
        userIds.clear();
        isbns.clear();
        bookIds.clear();
    }

    // ---------------------------------------------------------------- the same ISBN

    @Test
    void twoAdminsCreatingTheSameIsbnAtTheSameTimeGetOneCreatedAndOneConflictNeverA500() throws Exception {
        String isbn = newIsbn();
        String admin = login(adminEmail, adminPassword);
        String body = bookJson(isbn);

        // Several rounds, so that the slow path (both pass the "already exists" check) is met as well
        List<Callable<MvcResult>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            calls.add(() -> postJson(admin, "/api/books", body));
        }
        List<MvcResult> results = atTheSameTime(calls);

        assertThat(results).extracting(r -> r.getResponse().getStatus())
                .containsOnly(201, 409)
                .filteredOn(status -> status == 201).hasSize(1);
        for (MvcResult result : results) {
            if (result.getResponse().getStatus() == 409) {
                assertThat((String) JsonPath.read(result.getResponse().getContentAsString(), "$.code"))
                        .isEqualTo("ISBN_ALREADY_EXISTS");
            }
        }
        assertThat(count("select count(*) from books where isbn = ?", isbn)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- the same book in the cart

    @Test
    void twoAddsOfTheSameBookAtTheSameTimeMakeOneLineWithTheSummedQuantity() throws Exception {
        long book = newBook(20);
        String customer = newCustomer();
        String addOne = "{\"bookId\":" + book + ",\"quantity\":1}";
        String addTwo = "{\"bookId\":" + book + ",\"quantity\":2}";

        List<MvcResult> results = atTheSameTime(List.of(
                () -> postJson(customer, "/api/cart/items", addOne),
                () -> postJson(customer, "/api/cart/items", addTwo)));

        // One request made the line (201), the other one added to it (200). No 500.
        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(201, 200);
        assertThat(count("select count(*) from cart_items where book_id = ?", book)).isEqualTo(1);
        assertThat(count("select quantity from cart_items where book_id = ?", book)).isEqualTo(3);
    }

    @Test
    void manyAddsOfTheSameBookAtTheSameTimeAreAllCounted() throws Exception {
        long book = newBook(50);
        String customer = newCustomer();
        String addOne = "{\"bookId\":" + book + ",\"quantity\":1}";
        List<Callable<MvcResult>> calls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            calls.add(() -> postJson(customer, "/api/cart/items", addOne));
        }

        List<MvcResult> results = atTheSameTime(calls);

        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsOnly(200, 201)
                .filteredOn(status -> status == 201).hasSize(1);
        assertThat(count("select count(*) from cart_items where book_id = ?", book)).isEqualTo(1);
        assertThat(count("select quantity from cart_items where book_id = ?", book)).isEqualTo(5);
    }

    @Test
    void concurrentAddsStillCheckTheStockOfTheWholeLine() throws Exception {
        long book = newBook(3);
        String customer = newCustomer();
        String addTwo = "{\"bookId\":" + book + ",\"quantity\":2}";

        List<MvcResult> results = atTheSameTime(List.of(
                () -> postJson(customer, "/api/cart/items", addTwo),
                () -> postJson(customer, "/api/cart/items", addTwo)));

        // 2 + 2 is more than the 3 copies in stock: the second add is refused, the first stays
        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(201, 409);
        assertThat(count("select quantity from cart_items where book_id = ?", book)).isEqualTo(2);
    }

    // ---------------------------------------------------------------- buy again

    @Test
    void twoBuyAgainRequestsAtTheSameTimeMakeOneCartLineWithTheSummedQuantity() throws Exception {
        long book = newBook(20);
        String customer = newCustomer();
        long order = newOrderAndEmptyTheCart(customer, book, 1);

        List<MvcResult> results = atTheSameTime(List.of(
                () -> postJson(customer, "/api/orders/" + order + "/buy-again", ""),
                () -> postJson(customer, "/api/orders/" + order + "/buy-again", "")));

        // Both are answered 200 (no 500). One made the line, the other one added to it.
        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactly(200, 200);
        assertThat(count("select count(*) from cart_items where book_id = ?", book)).isEqualTo(1);
        assertThat(count("select quantity from cart_items where book_id = ?", book)).isEqualTo(2);
    }

    @Test
    void buyAgainAtTheSameTimeAsAnAddOfTheSameBookIsAlsoCountedOnce() throws Exception {
        long book = newBook(20);
        String customer = newCustomer();
        long order = newOrderAndEmptyTheCart(customer, book, 1);
        String addTwo = "{\"bookId\":" + book + ",\"quantity\":2}";

        List<MvcResult> results = atTheSameTime(List.of(
                () -> postJson(customer, "/api/orders/" + order + "/buy-again", ""),
                () -> postJson(customer, "/api/cart/items", addTwo)));

        assertThat(results).extracting(r -> r.getResponse().getStatus()).allMatch(status -> status < 300);
        assertThat(count("select count(*) from cart_items where book_id = ?", book)).isEqualTo(1);
        assertThat(count("select quantity from cart_items where book_id = ?", book)).isEqualTo(3);
    }

    @Test
    void buyAgainAtTheSameTimeStillChecksTheStockOfTheWholeLine() throws Exception {
        long book = newBook(3);
        String customer = newCustomer();
        long order = newOrderAndEmptyTheCart(customer, book, 2);

        List<MvcResult> results = atTheSameTime(List.of(
                () -> postJson(customer, "/api/orders/" + order + "/buy-again", ""),
                () -> postJson(customer, "/api/orders/" + order + "/buy-again", "")));

        // 2 + 2 is more than the 3 copies: the second request has nothing it can add (409 NOTHING_ADDED)
        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(200, 409);
        assertThat(count("select quantity from cart_items where book_id = ?", book)).isEqualTo(2);
    }

    /** Puts the book in the cart, creates an order from it (so the order has the book), then empties the cart. */
    private long newOrderAndEmptyTheCart(String token, long book, int quantity) throws Exception {
        postJson(token, "/api/cart/items", "{\"bookId\":" + book + ",\"quantity\":" + quantity + "}");
        MvcResult address = postJson(token, "/api/addresses", """
                {"firstName":"Asha","lastName":"Rao","email":"asha@example.com","phoneCountryCode":"+91",
                "phoneNumber":"9876543210","addressLine":"12 MG Road","city":"Bengaluru","state":"Karnataka",
                "country":"India","pinCode":"560001"}""");
        long addressId = ((Number) JsonPath.read(address.getResponse().getContentAsString(), "$.id")).longValue();
        MvcResult order = postJson(token, "/api/orders", "{\"addressId\":" + addressId + "}");
        assertThat(order.getResponse().getStatus()).isEqualTo(201);
        jdbc.update("delete from cart_items where book_id = ?", book);
        return ((Number) JsonPath.read(order.getResponse().getContentAsString(), "$.id")).longValue();
    }


    // ---------------------------------------------------------------- helpers

    /** All calls start together (a barrier releases the threads at once). */
    private List<MvcResult> atTheSameTime(List<Callable<MvcResult>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            CyclicBarrier start = new CyclicBarrier(calls.size());
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (Callable<MvcResult> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return call.call();
                }));
            }
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private MvcResult postJson(String token, String url, String body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(request).andReturn();
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private String newCustomer() throws Exception {
        String email = "concurrent-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                "{\"firstName\":\"Asha\",\"lastName\":\"Rao\",\"email\":\"" + email + "\",\"password\":\""
                        + PASSWORD + "\"}")).andReturn();
        userIds.add(jdbc.queryForObject("select id from users where email = ?", Long.class, email));
        return login(email, PASSWORD);
    }

    private String newIsbn() {
        String isbn = String.format("978%010d", ThreadLocalRandom.current().nextLong(10_000_000_000L));
        isbns.add(isbn);
        return isbn;
    }

    private String bookJson(String isbn) {
        long brandId = jdbc.queryForObject("select id from brands where name = 'ABC Publishers'", Long.class);
        long categoryId = jdbc.queryForObject("select id from categories where name = 'Fiction'", Long.class);
        return """
                {"isbn":"%s","title":"Concurrent Book","author":"Some Author","description":"About the book.",
                "brandId":%d,"categoryIds":[%d],"language":"English","format":"PAPERBACK",
                "price":250.00,"stock":10,"deliveryDays":2,"launchDate":"2026-12-15"}"""
                .formatted(isbn, brandId, categoryId);
    }

    /** A book of its own, so the sample books are never touched. */
    private long newBook(int stock) {
        String isbn = newIsbn();
        long id = jdbc.queryForObject("insert into books (isbn, title, author, description, brand_id, language, "
                + "format, price, stock, copies_sold, delivery_days, launch_date) select ?, 'Concurrent Book', "
                + "'Test Author', 'For a test.', id, 'English', 'PAPERBACK', 100.00, ?, 0, 2, current_date "
                + "from brands where name = 'ABC Publishers' returning id", Long.class, isbn, stock);
        bookIds.add(id);
        jdbc.update("insert into book_categories (book_id, category_id) select ?, id from categories "
                + "where name = 'Fiction'", id);
        return id;
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
