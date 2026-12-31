package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

/**
 * Test cases from docs/TEST_CASES.md that no earlier test checked completely. Each method name starts with the
 * test case id, so the column "Automated test" in that document can point to it.
 */
class TestCaseGapsTest extends OrderFlowTestBase {

    /** An old, hidden book and a new, active book both match the search text; only the active one is returned. */
    @Test
    void tc08_aGuestSearchReturnsTheActiveBookAndNotTheHiddenOne() throws Exception {
        String admin = adminToken();
        send("/api/books", admin, bookJson("9781111111101").replace("New Book", "Quasarwhale Active"))
                .andExpect(status().isCreated());
        long hidden = idOf(send("/api/books", admin,
                bookJson("9781111111102").replace("New Book", "Quasarwhale Hidden")));
        mvcDelete("/api/books/" + hidden, admin).andExpect(status().isNoContent());

        getAs("/api/books?q=Quasarwhale", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].isbn").value("9781111111101"));
    }

    @Test
    void tc07_aLoggedOutTokenGives401OnTheCart() throws Exception {
        String token = customerToken();
        send("/api/auth/logout", token, "").andExpect(status().isNoContent());

        getAs("/api/cart", token).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tc10_aHiddenBookIsNotRevealedToAGuest() throws Exception {
        long id = bookId(JOY);
        mvcDelete("/api/books/" + id, adminToken()).andExpect(status().isNoContent());

        getAs("/api/books/" + id, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"))
                .andExpect(content().string(not(containsString("Minimalism"))));
        // Same answer as for a book that never existed
        getAs("/api/books/999999", null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"));
    }

    @Test
    void tc14_aGuestCannotReadTheCart() throws Exception {
        getAs("/api/cart", null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tc15_addingABookToAnEmptyCartCreatesALineWithPriceTimesQuantity() throws Exception {
        String token = customerToken();

        addToCart(token, JOY, 2).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.book.isbn").value(JOY))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.lineTotal").value(298.00));
        getAs("/api/cart", token).andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    void tc17_addingMoreThanTheStockGives409AndTheCartIsUnchanged() throws Exception {
        String token = customerToken();
        jdbc.update("update books set stock = 5 where isbn = ?", JOY);
        settle();
        addToCart(token, JOY, 3).andExpect(status().isCreated());

        addToCart(token, JOY, 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        getAs("/api/cart", token).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.subtotal").value(447.00));
    }

    @Test
    void tc18_aQuantityOfZeroGives400AndNamesTheQuantityField() throws Exception {
        String token = customerToken();

        addToCart(token, JOY, 0).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"))
                .andExpect(jsonPath("$.details[0].message").value("must be 1 or more"));
        assertThat(cartLines(token)).isZero();
    }

    @Test
    void tc20_aSavedAddressEchoesEveryFieldAndGetsAnId() throws Exception {
        String token = customerToken();

        send("/api/addresses", token, addressJson()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.firstName").value("Asha"))
                .andExpect(jsonPath("$.lastName").value("Rao"))
                .andExpect(jsonPath("$.email").value("asha@example.com"))
                .andExpect(jsonPath("$.phoneCountryCode").value("+91"))
                .andExpect(jsonPath("$.phoneNumber").value("9876543210"))
                .andExpect(jsonPath("$.addressLine").value("12 MG Road"))
                .andExpect(jsonPath("$.city").value("Bengaluru"))
                .andExpect(jsonPath("$.state").value("Karnataka"))
                .andExpect(jsonPath("$.country").value("India"))
                .andExpect(jsonPath("$.pinCode").value("560001"));
    }

    /** The cart of TC-21 to TC-25: 2 copies of a book that costs 100.00, and a coupon worth 30. */
    private String cartWithTwoBooksAndACoupon() throws Exception {
        String token = customerToken();
        jdbc.update("update books set price = 100.00 where isbn = ?", JOY);
        settle();
        insertCoupon("VALIDCODE", 30, false, true);
        addToCart(token, JOY, 2).andExpect(status().isCreated());
        return token;
    }

    private long orderCount() {
        flush();
        return jdbc.queryForObject("select count(*) from orders", Long.class);
    }

    @Test
    void tc21_aQuoteWithALowerCaseCouponShowsEveryAmountAndChangesNothing() throws Exception {
        String token = cartWithTwoBooksAndACoupon();
        long orders = orderCount();

        quote(token, quoteBody("validcode", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.couponCode").value("VALIDCODE"))
                .andExpect(jsonPath("$.subtotal").value(200.00))
                .andExpect(jsonPath("$.tax").value(24.00))
                .andExpect(jsonPath("$.deliveryCharge").value(0.00))
                .andExpect(jsonPath("$.discount").value(30.00))
                .andExpect(jsonPath("$.total").value(194.00));

        assertThat(orderCount()).isEqualTo(orders);
        assertThat(stock(JOY)).isEqualTo(40);
        assertThat(points(token)).isEqualTo(100);
        assertThat(cartLines(token)).isEqualTo(1);
    }

    @Test
    void tc25_anOrderWithACouponAndPointsIsPendingAndChangesNoStockPointsOrCart() throws Exception {
        String token = cartWithTwoBooksAndACoupon();
        long address = createAddress(token);

        createOrder(token, orderBody(address, "VALIDCODE", 50)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.couponCode").value("VALIDCODE"))
                .andExpect(jsonPath("$.discount").value(30.00))
                .andExpect(jsonPath("$.pointsUsed").value(50))
                .andExpect(jsonPath("$.total").value(144.00));   // 224.00 - 30 - 50

        settle();
        assertThat(stock(JOY)).isEqualTo(40);
        assertThat(copiesSold(JOY)).isEqualTo(145);
        assertThat(points(token)).isEqualTo(100);
        assertThat(cartLines(token)).isEqualTo(1);
    }

    @Test
    void tc31_afterADeclineASuccessfulPaymentChangesStockPointsAndCopiesOnceAndEmptiesTheCart() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, 50, JOY, 2);
        pay(token, order, DECLINE).andExpect(jsonPath("$.payment.status").value("DECLINED")).andReturn();

        pay(token, order, "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.status").value("SUCCESS"))
                .andExpect(jsonPath("$.payment.method").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"));

        assertThat(orderStatus(order)).isEqualTo("CONFIRMED");
        assertThat(stock(JOY)).isEqualTo(38);
        assertThat(copiesSold(JOY)).isEqualTo(147);
        assertThat(points(token)).isEqualTo(50);
        assertThat(cartLines(token)).isZero();
        assertThat(paymentCount(order, "DECLINED")).isEqualTo(1);
        assertThat(paymentCount(order, "SUCCESS")).isEqualTo(1);
    }

    private org.springframework.test.web.servlet.ResultActions mvcDelete(String url, String token) throws Exception {
        return mvc.perform(delete(url).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }
}
