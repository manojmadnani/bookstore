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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Payments that really run at the same time, and payments that fail half way. These tests are NOT wrapped in
 * a rolled-back test transaction: every request commits or rolls back for real, in its own database
 * transaction. They make their own users and books, and delete them again in {@link #cleanUp()}.
 */
class PaymentConcurrencyTest extends IntegrationTestBase {

    private static final String PASSWORD = "Password123";
    private static final String SUCCESS = "{\"method\":\"UPI\",\"token\":\"tok_success\"}";

    private record Customer(long id, String token) {
    }

    private record PayCall(Customer customer, long orderId) {
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> bookIds = new ArrayList<>();

    /** Removes everything these tests made, children first. Always runs, also after a failed test. */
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
        for (Long book : bookIds) {
            jdbc.update("delete from order_items where book_id = ?", book);
            jdbc.update("delete from cart_items where book_id = ?", book);
            jdbc.update("delete from book_categories where book_id = ?", book);
            jdbc.update("delete from books where id = ?", book);
        }
        userIds.clear();
        bookIds.clear();
    }

    // ---------------------------------------------------------------- the tests

    @Test
    void twoPaymentsForTheLastCopyOnlyOneSucceedsAndStockIsZero() throws Exception {
        long book = newBook(1);
        Customer first = newCustomer();
        Customer second = newCustomer();
        long firstOrder = newOrder(first, book, 1, null);
        long secondOrder = newOrder(second, book, 1, null);

        List<MvcResult> results = payAtTheSameTime(new PayCall(first, firstOrder), new PayCall(second, secondOrder));

        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(201, 409);
        MvcResult loser = results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertThat(code(loser)).isEqualTo("INSUFFICIENT_STOCK");

        assertThat(stock(book)).isZero();
        assertThat(copiesSold(book)).isEqualTo(1);
        assertThat(count("select count(*) from orders where id in (?, ?) and status = 'CONFIRMED'", firstOrder,
                secondOrder)).isEqualTo(1);
        assertThat(count("select count(*) from orders where id in (?, ?) and status = 'PENDING_PAYMENT'", firstOrder,
                secondOrder)).isEqualTo(1);
        assertThat(count("select count(*) from payments where order_id in (?, ?)", firstOrder, secondOrder))
                .isEqualTo(1);
        assertThat(count("select count(*) from cart_items where book_id = ?", book)).isEqualTo(1);   // the loser's
        // No points were used, so neither customer's 100 points changed
        assertThat(points(first)).isEqualTo(100);
        assertThat(points(second)).isEqualTo(100);
    }

    @Test
    void theSameOrderPaidTwiceAtTheSameTimeIsPaidOnce() throws Exception {
        long book = newBook(5);
        Customer customer = newCustomer();
        long order = newOrder(customer, book, 1, null);

        List<MvcResult> results = payAtTheSameTime(new PayCall(customer, order), new PayCall(customer, order));

        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(201, 409);
        MvcResult loser = results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertThat(code(loser)).isEqualTo("ORDER_NOT_PAYABLE");
        assertThat(stock(book)).isEqualTo(4);
        assertThat(copiesSold(book)).isEqualTo(1);
        assertThat(count("select count(*) from payments where order_id = ? and status = 'SUCCESS'", order))
                .isEqualTo(1);
    }

    @Test
    void twoOrdersUsingTheSameGiftPointsAtTheSameTimeOnlyOneIsPaid() throws Exception {
        long book = newBook(10);
        Customer customer = newCustomer();                                  // starts with 100 points
        long firstOrder = newOrder(customer, book, 1, 100);
        long secondOrder = createOrder(customer, addressOf(customer), 100);   // same cart, so the same 1 copy

        List<MvcResult> results = payAtTheSameTime(new PayCall(customer, firstOrder),
                new PayCall(customer, secondOrder));

        assertThat(results).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(201, 409);
        MvcResult loser = results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertThat(code(loser)).isEqualTo("INSUFFICIENT_GIFT_POINTS");
        assertThat(points(customer)).isZero();
        assertThat(stock(book)).isEqualTo(9);                               // the loser's stock was put back
        assertThat(copiesSold(book)).isEqualTo(1);
        assertThat(count("select count(*) from orders where id in (?, ?) and status = 'PENDING_PAYMENT'",
                firstOrder, secondOrder)).isEqualTo(1);
    }

    @Test
    void ifALaterBookIsShortNothingIsChangedForTheEarlierBooks() throws Exception {
        long first = newBook(10);
        long second = newBook(5);
        Customer customer = newCustomer();
        postJson(customer, "/api/cart/items", "{\"bookId\":" + first + ",\"quantity\":2}");
        long order = newOrder(customer, second, 1, 30);                     // cart: first x2 and second x1
        jdbc.update("update books set stock = 0 where id = ?", second);

        MvcResult result = pay(customer, order);

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(code(result)).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(stock(first)).isEqualTo(10);
        assertThat(copiesSold(first)).isZero();
        assertThat(copiesSold(second)).isZero();
        assertThat(points(customer)).isEqualTo(100);
        assertThat(count("select count(*) from cart_items where user_id = ?", customer.id())).isEqualTo(2);
        assertThat(count("select count(*) from orders where id = ? and status = 'PENDING_PAYMENT'", order))
                .isEqualTo(1);
        assertThat(count("select count(*) from payments where order_id = ?", order)).isZero();
    }

    @Test
    void ifTheGiftPointsAreNoLongerEnoughTheStockIsNotChanged() throws Exception {
        long book = newBook(10);
        Customer customer = newCustomer();
        long order = newOrder(customer, book, 2, 60);
        jdbc.update("update users set gift_points = 10 where id = ?", customer.id());

        MvcResult result = pay(customer, order);

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(code(result)).isEqualTo("INSUFFICIENT_GIFT_POINTS");
        assertThat(stock(book)).isEqualTo(10);
        assertThat(copiesSold(book)).isZero();
        assertThat(points(customer)).isEqualTo(10);
        assertThat(count("select count(*) from cart_items where user_id = ?", customer.id())).isEqualTo(1);
        assertThat(count("select count(*) from orders where id = ? and status = 'PENDING_PAYMENT'", order))
                .isEqualTo(1);
        assertThat(count("select count(*) from payments where order_id = ?", order)).isZero();
    }

    // ---------------------------------------------------------------- helpers

    /** Both calls start together (a barrier releases the two threads at once). */
    private List<MvcResult> payAtTheSameTime(PayCall... calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.length);
        try {
            CyclicBarrier start = new CyclicBarrier(calls.length);
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (PayCall call : calls) {
                Callable<MvcResult> task = () -> {
                    start.await(10, TimeUnit.SECONDS);
                    return pay(call.customer(), call.orderId());
                };
                futures.add(pool.submit(task));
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

    private MvcResult pay(Customer customer, long orderId) throws Exception {
        return postJson(customer, "/api/orders/" + orderId + "/payments", SUCCESS);
    }

    private MvcResult postJson(Customer customer, String url, String body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (customer != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + customer.token());
        }
        return mvc.perform(request).andReturn();
    }

    private Customer newCustomer() throws Exception {
        String email = "concurrency-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(
                "{\"firstName\":\"Asha\",\"lastName\":\"Rao\",\"email\":\"" + email + "\",\"password\":\""
                        + PASSWORD + "\"}")).andReturn();
        long id = jdbc.queryForObject("select id from users where email = ?", Long.class, email);
        userIds.add(id);
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return new Customer(id, JsonPath.read(login, "$.accessToken"));
    }

    /** A book of its own, price 100.00, so the sample books are never touched. */
    private long newBook(int stock) {
        String isbn = String.format("979%010d", ThreadLocalRandom.current().nextLong(10_000_000_000L));
        long id = jdbc.queryForObject("insert into books (isbn, title, author, description, brand_id, language, "
                + "format, price, stock, copies_sold, delivery_days, launch_date) select ?, 'Concurrency Book', "
                + "'Test Author', 'For a test.', id, 'English', 'PAPERBACK', 100.00, ?, 0, 2, current_date "
                + "from brands where name = 'ABC Publishers' returning id", Long.class, isbn, stock);
        bookIds.add(id);
        jdbc.update("insert into book_categories (book_id, category_id) select ?, id from categories "
                + "where name = 'Fiction'", id);
        return id;
    }

    /** Adds the book to the customer's cart, makes an address and creates the order. Returns its id. */
    private long newOrder(Customer customer, long book, int quantity, Integer points) throws Exception {
        postJson(customer, "/api/cart/items", "{\"bookId\":" + book + ",\"quantity\":" + quantity + "}");
        return createOrder(customer, addressOf(customer), points);
    }

    private long addressOf(Customer customer) throws Exception {
        MvcResult address = postJson(customer, "/api/addresses", """
                {"firstName":"Asha","lastName":"Rao","email":"asha@example.com","phoneCountryCode":"+91",
                "phoneNumber":"9876543210","addressLine":"12 MG Road","city":"Bengaluru","state":"Karnataka",
                "country":"India","pinCode":"560001"}""");
        return ((Number) JsonPath.read(address.getResponse().getContentAsString(), "$.id")).longValue();
    }

    /** Creates an order from the customer's current cart. */
    private long createOrder(Customer customer, long addressId, Integer points) throws Exception {
        MvcResult order = postJson(customer, "/api/orders", "{\"addressId\":" + addressId
                + (points == null ? "" : ",\"pointsToUse\":" + points) + "}");
        assertThat(order.getResponse().getStatus()).isEqualTo(201);
        return ((Number) JsonPath.read(order.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static String code(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.code");
    }

    private int stock(long book) {
        return jdbc.queryForObject("select stock from books where id = ?", Integer.class, book);
    }

    private int copiesSold(long book) {
        return jdbc.queryForObject("select copies_sold from books where id = ?", Integer.class, book);
    }

    private int points(Customer customer) {
        return jdbc.queryForObject("select gift_points from users where id = ?", Integer.class, customer.id());
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
