package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Checkout quote and orders: one calculation, copies kept in the order, and the rules around it. */
class CheckoutOrderTest extends ShopTestBase {

    private ResultActions getJson(String url, String token) throws Exception {
        return mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private long orderCount() {
        flush();
        return jdbc.queryForObject("select count(*) from orders", Long.class);
    }

    // ---------------------------------------------------------------- the worked example

    @Test
    void joyOfMinimalismAndThePathToSuccessWithBook100() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        addToCart(token, PATH, 1);
        long address = createAddress(token);

        quote(token, quoteBody("BOOK100", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(508.00))
                .andExpect(jsonPath("$.taxRate").value(0.12))
                .andExpect(jsonPath("$.tax").value(60.96))
                .andExpect(jsonPath("$.deliveryCharge").value(0.0))
                .andExpect(jsonPath("$.couponCode").value("BOOK100"))
                .andExpect(jsonPath("$.discount").value(100.00))
                .andExpect(jsonPath("$.pointsUsed").value(0))
                .andExpect(jsonPath("$.total").value(468.96))
                .andExpect(jsonPath("$.giftPointsAvailable").value(100))
                .andExpect(jsonPath("$.items", hasSize(2)));

        createOrder(token, orderBody(address, "BOOK100", null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.subtotal").value(508.00))
                .andExpect(jsonPath("$.tax").value(60.96))
                .andExpect(jsonPath("$.discount").value(100.00))
                .andExpect(jsonPath("$.total").value(468.96))
                .andExpect(jsonPath("$.couponCode").value("BOOK100"))
                .andExpect(jsonPath("$.items", hasSize(2)));
    }

    // ---------------------------------------------------------------- order content

    @Test
    void anOrderStartsPendingKeepsItsOwnCopiesAndChangesNothingElse() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 2);
        long address = createAddress(token);

        ResultActions created = createOrder(token, orderBody(address, null, null));
        created.andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/orders/\\d+")))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.shippingAddress.firstName").value("Asha"))
                .andExpect(jsonPath("$.shippingAddress.phone").value("+919876543210"))
                .andExpect(jsonPath("$.shippingAddress.addressLine").value("12 MG Road"))
                .andExpect(jsonPath("$.shippingAddress.pinCode").value("560001"))
                .andExpect(jsonPath("$.items[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(149.00))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].lineTotal").value(298.00))
                .andExpect(jsonPath("$.subtotal").value(298.00))
                .andExpect(jsonPath("$.tax").value(35.76))
                .andExpect(jsonPath("$.total").value(333.76))
                .andExpect(jsonPath("$.couponCode").value(nullValue()))
                .andExpect(jsonPath("$.confirmedAt").value(nullValue()))
                .andExpect(jsonPath("$.estimatedDeliveryDate").isString());
        long id = idOf(created);

        // Stock, gift points and the cart wait for the payment step
        flush();
        assertThat(jdbc.queryForObject("select stock from books where isbn = ?", Integer.class, JOY)).isEqualTo(40);
        assertThat(jdbc.queryForObject("select sum(gift_points) from users where id = "
                + "(select user_id from orders where id = ?)", Integer.class, id)).isEqualTo(100);
        getJson("/api/cart", token).andExpect(jsonPath("$.items", hasSize(1)));
        getJson("/api/orders/" + id, token).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void theOrderKeepsTheAddressAfterTheAddressIsChangedOrDeleted() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        long id = idOf(createOrder(token, orderBody(address, null, null)));

        mvc.perform(put("/api/addresses/" + address).header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(addressJson().replace("Bengaluru", "Mysuru")))
                .andExpect(status().isOk());
        getJson("/api/orders/" + id, token).andExpect(jsonPath("$.shippingAddress.city").value("Bengaluru"));

        mvc.perform(delete("/api/addresses/" + address).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
        getJson("/api/orders/" + id, token).andExpect(status().isOk())
                .andExpect(jsonPath("$.shippingAddress.city").value("Bengaluru"))
                .andExpect(jsonPath("$.shippingAddress.addressLine").value("12 MG Road"));
    }

    @Test
    void theOrderKeepsTheTitleAndPriceAfterThePriceChanges() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        long id = idOf(createOrder(token, orderBody(address, null, null)));

        // The admin changes the price (and, in this test body, the title) of the book
        String changed = bookJson(JOY).replace("\"price\":250.00", "\"price\":999.00");
        mvc.perform(put("/api/books/" + bookId(JOY)).header(HttpHeaders.AUTHORIZATION, bearer(adminToken()))
                .contentType(MediaType.APPLICATION_JSON).content(changed)).andExpect(status().isOk());

        getJson("/api/orders/" + id, token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(149.00))
                .andExpect(jsonPath("$.subtotal").value(149.00))
                .andExpect(jsonPath("$.total").value(166.88));
        getJson("/api/orders", token).andExpect(jsonPath("$.items[0].total").value(166.88));
        // The cart and a new quote use the new price
        getJson("/api/cart", token).andExpect(jsonPath("$.subtotal").value(999.00));
        quote(token, "{}").andExpect(jsonPath("$.subtotal").value(999.00));
    }

    // ---------------------------------------------------------------- same calculation

    @Test
    void quoteAndOrderGiveTheSameAmounts() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 2);
        addToCart(token, KITTEN, 1);
        long address = createAddress(token);

        String quoteJson = quote(token, quoteBody("book100", 37)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String orderJson = createOrder(token, orderBody(address, "book100", 37)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        for (String field : new String[] {"subtotal", "tax", "deliveryCharge", "couponCode", "discount",
                "pointsUsed", "total", "estimatedDeliveryDate"}) {
            Object fromQuote = com.jayway.jsonpath.JsonPath.read(quoteJson, "$." + field);
            Object fromOrder = com.jayway.jsonpath.JsonPath.read(orderJson, "$." + field);
            assertThat(fromOrder).as(field).isEqualTo(fromQuote);
        }
        // 298 + 339 = 637.00; tax 76.44; due 713.44; discount 100; points 37; total 576.44
        assertThat((Object) com.jayway.jsonpath.JsonPath.read(orderJson, "$.total")).isEqualTo(576.44);
        assertThat((Object) com.jayway.jsonpath.JsonPath.read(orderJson, "$.couponCode")).isEqualTo("BOOK100");
    }

    @Test
    void anAmountSentByTheClientIsNeverUsed() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        long before = orderCount();

        quote(token, "{\"total\":1.00}").andExpect(status().isBadRequest());
        createOrder(token, orderBody(address, null, null).replace("}", ",\"total\":1.00}"))
                .andExpect(status().isBadRequest());
        createOrder(token, orderBody(address, null, null).replace("}", ",\"subtotal\":1.00,\"discount\":500}"))
                .andExpect(status().isBadRequest());
        assertThat(orderCount()).isEqualTo(before);

        // Without extra fields the server's own total is used
        createOrder(token, orderBody(address, null, null)).andExpect(jsonPath("$.total").value(166.88));
    }

    @Test
    void theDiscountAndThePointsAreNeverMoreThanWhatIsDueAndTheTotalIsNeverNegative() throws Exception {
        String token = customerToken();
        addToCart(token, VANISHING, 1);   // 99.00 + 11.88 tax = 110.88

        // BOOK100 leaves 10.88; only 10 whole points can be used
        quote(token, quoteBody("BOOK100", 50)).andExpect(jsonPath("$.discount").value(100.0))
                .andExpect(jsonPath("$.pointsUsed").value(10)).andExpect(jsonPath("$.total").value(0.88));

        // A coupon bigger than the amount due is cut down to it
        insertCoupon("BIG500", 500, false, true);
        quote(token, quoteBody("BIG500", 100)).andExpect(jsonPath("$.discount").value(110.88))
                .andExpect(jsonPath("$.pointsUsed").value(0)).andExpect(jsonPath("$.total").value(0.0));

        // Points alone
        quote(token, quoteBody(null, 100)).andExpect(jsonPath("$.pointsUsed").value(100))
                .andExpect(jsonPath("$.total").value(10.88));
    }

    // ---------------------------------------------------------------- the rules

    @Test
    void anEmptyCartIsNotAllowed() throws Exception {
        String token = customerToken();
        long address = createAddress(token);
        long before = orderCount();

        quote(token, "{}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CART_EMPTY"));
        createOrder(token, orderBody(address, null, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CART_EMPTY"));
        assertThat(orderCount()).isEqualTo(before);
    }

    @Test
    void anExpiredCouponIsNotAllowed() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        insertCoupon("OLD50", 50, true, true);
        long before = orderCount();

        quote(token, quoteBody("OLD50", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COUPON"));
        createOrder(token, orderBody(address, "OLD50", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COUPON"));
        assertThat(orderCount()).isEqualTo(before);
    }

    @Test
    void anUnknownOrInactiveCouponIsNotAllowed() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        insertCoupon("OFF10", 10, false, false);

        for (String code : new String[] {"NOSUCH", "OFF10"}) {
            quote(token, quoteBody(code, null)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_COUPON"));
            createOrder(token, orderBody(address, code, null)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_COUPON"));
        }
        quote(token, quoteBody("BAD CODE", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void moreGiftPointsThanTheUserHasIsNotAllowed() throws Exception {
        String token = customerToken();   // starts with 100 points
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        long before = orderCount();

        quote(token, quoteBody(null, 101)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_GIFT_POINTS"));
        createOrder(token, orderBody(address, null, 101)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_GIFT_POINTS"));
        assertThat(orderCount()).isEqualTo(before);

        // Exactly the balance is fine
        createOrder(token, orderBody(address, null, 100)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.pointsUsed").value(100)).andExpect(jsonPath("$.total").value(66.88));
        quote(token, quoteBody(null, -1)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void aHiddenBookOrLowStockStopsTheQuoteAndTheOrder() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        addToCart(token, KITTEN, 3);
        long address = createAddress(token);
        String admin = adminToken();

        // Stock drops below the cart quantity
        mvc.perform(put("/api/books/" + bookId(KITTEN)).header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookJson(KITTEN).replace("\"stock\":10", "\"stock\":2"))).andExpect(status().isOk());
        quote(token, "{}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        createOrder(token, orderBody(address, null, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        // The book is hidden
        mvc.perform(delete("/api/books/" + bookId(KITTEN)).header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isNoContent());
        quote(token, "{}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BOOK_UNAVAILABLE"));
        createOrder(token, orderBody(address, null, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOK_UNAVAILABLE"));
    }

    @Test
    void orderAndQuoteRejectBadInput() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        send("/api/orders", token, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        send("/api/orders", token, "{\"addressId\":0}").andExpect(status().isBadRequest());
        // The quote body is optional
        send("/api/checkout/quote", token, "").andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/checkout/quote")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- another customer

    @Test
    void aCustomerCannotOrderToAnotherCustomersAddress() throws Exception {
        String owner = customerToken();
        String thief = customerToken();
        long ownersAddress = createAddress(owner);
        addToCart(thief, JOY, 1);
        long before = orderCount();

        createOrder(thief, orderBody(ownersAddress, null, null)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADDRESS_NOT_FOUND"));
        assertThat(orderCount()).isEqualTo(before);
        getJson("/api/cart", thief).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(1));
    }

    @Test
    void aCustomerOrdersOnlyFromTheirOwnCart() throws Exception {
        String owner = customerToken();
        String other = customerToken();
        addToCart(owner, PATH, 1);
        long otherAddress = createAddress(other);

        // The other customer has an empty cart, so the owner's books are not used
        quote(other, "{}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CART_EMPTY"));
        createOrder(other, orderBody(otherAddress, null, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CART_EMPTY"));
        // The owner's quote only has the owner's book
        quote(owner, "{}").andExpect(jsonPath("$.subtotal").value(359.00));
    }

    @Test
    void aCustomerCannotReadAnotherCustomersOrder() throws Exception {
        String owner = customerToken();
        String other = customerToken();
        addToCart(owner, JOY, 1);
        long id = idOf(createOrder(owner, orderBody(createAddress(owner), null, null)));

        getJson("/api/orders/" + id, other).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        getJson("/api/orders", other).andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.totalItems").value(0));
        getJson("/api/orders/" + id, owner).andExpect(status().isOk());
        getJson("/api/orders/" + id, adminToken()).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- list and read

    @Test
    void ordersAreListedNewestFirstWithPaging() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        long address = createAddress(token);
        long first = idOf(createOrder(token, orderBody(address, null, null)));
        long second = idOf(createOrder(token, orderBody(address, null, null)));
        long third = idOf(createOrder(token, orderBody(address, null, null)));

        getJson("/api/orders", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[0].id").value(third))
                .andExpect(jsonPath("$.items[1].id").value(second))
                .andExpect(jsonPath("$.items[2].id").value(first))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(3)).andExpect(jsonPath("$.totalPages").value(1));
        getJson("/api/orders?page=2&size=2", token).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(first))
                .andExpect(jsonPath("$.page").value(2)).andExpect(jsonPath("$.totalPages").value(2));
        getJson("/api/orders?page=0", token).andExpect(status().isBadRequest());
        getJson("/api/orders?size=101", token).andExpect(status().isBadRequest());
    }

    @Test
    void anUnknownOrderGives404AndABadIdGives400() throws Exception {
        String token = customerToken();
        getJson("/api/orders/999999", token).andExpect(status().isNotFound());
        getJson("/api/orders/0", token).andExpect(status().isBadRequest());
    }

    @Test
    void quoteAndOrdersNeedASignedInUser() throws Exception {
        send("/api/checkout/quote", null, "{}").andExpect(status().isUnauthorized());
        send("/api/orders", null, "{\"addressId\":1}").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void taxRateIsReturnedAsTwelvePercent() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1);
        quote(token, "{}").andExpect(jsonPath("$.taxRate").value(0.12)).andExpect(jsonPath("$.tax").value(17.88));
    }
}
