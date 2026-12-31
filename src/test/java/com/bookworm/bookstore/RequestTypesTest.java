package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The request types are exact (docs/openapi.yaml): text or a decimal is not accepted for an integer, and so on. */
class RequestTypesTest extends OrderFlowTestBase {

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"bookId\":BOOK,\"quantity\":\"1\"}", "{\"bookId\":BOOK,\"quantity\":1.5}",
            "{\"bookId\":\"BOOK\",\"quantity\":1}", "{\"bookId\":BOOK.7,\"quantity\":1}"})
    void aCartLineWithTheWrongNumberTypeGives400AndAddsNothing(String body) throws Exception {
        String token = customerToken();

        send("/api/cart/items", token, body.replace("BOOK", String.valueOf(bookId(JOY))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        assertThat(cartLines(token)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"pointsToUse\":1.5}", "{\"pointsToUse\":\"5\"}"})
    void aQuoteWithTheWrongPointsTypeGives400(String body) throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1).andExpect(status().isCreated());

        quote(token, body).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"method\":1,\"token\":\"tok_success\"}", "{\"method\":\"UPI\",\"token\":5}"})
    void aPaymentWithTheWrongTypeGives400(String body) throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);

        pay(token, order, body).andExpect(status().isBadRequest());

        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"price\":\"250.00\",\"stock\":10", "\"price\":250.00,\"stock\":1.5",
            "\"price\":250.00,\"stock\":\"10\""})
    void aBookWithTheWrongNumberTypeGives400AndIsNotCreated(String fields) throws Exception {
        String body = bookJson("9781111111111").replace("\"price\":250.00,\"stock\":10", fields);

        send("/api/books", adminToken(), body).andExpect(status().isBadRequest());

        assertThat(jdbc.queryForObject("select count(*) from books where isbn = '9781111111111'", Integer.class))
                .isZero();
    }
}
