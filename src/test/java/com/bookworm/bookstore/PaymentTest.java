package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** Payment rules that can be checked in a rolled-back test transaction. */
class PaymentTest extends OrderFlowTestBase {

    @Test
    void successfulPaymentConfirmsTheOrderAndChangesEverythingOnce() throws Exception {
        Instant now = Instant.parse("2030-01-10T10:00:00Z");
        String token = customerToken();
        long order = placeOrder(token, 50, JOY, 2, PATH, 1);
        clock.set(now);

        pay(token, order, SUCCESS).andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.status").value("SUCCESS"))
                .andExpect(jsonPath("$.payment.orderId").value(order))
                .andExpect(jsonPath("$.payment.method").value("UPI"))
                .andExpect(jsonPath("$.payment.amount").value(685.84))
                .andExpect(jsonPath("$.payment.reference", startsWith("PAY-")))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.order.confirmedAt").value("2030-01-10T10:00:00Z"))
                .andExpect(jsonPath("$.order.total").value(685.84))
                .andExpect(jsonPath("$.order.pointsUsed").value(50))
                .andExpect(jsonPath("$.order.items", hasSize(2)))
                .andExpect(jsonPath("$.order.items[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.order.items[0].quantity").value(2))
                .andExpect(jsonPath("$.order.items[1].title").value("The Path to Success"))
                .andExpect(jsonPath("$.order.estimatedDeliveryDate")
                        .value(LocalDate.ofInstant(now, ZoneId.systemDefault()).plusDays(3).toString()));

        assertThat(stock(JOY)).isEqualTo(38);
        assertThat(copiesSold(JOY)).isEqualTo(147);
        assertThat(stock(PATH)).isEqualTo(19);
        assertThat(copiesSold(PATH)).isEqualTo(111);
        assertThat(points(token)).isEqualTo(50);
        assertThat(cartLines(token)).isZero();
        assertThat(orderStatus(order)).isEqualTo("CONFIRMED");
        assertThat(paymentCount(order, "SUCCESS")).isEqualTo(1);
    }

    @Test
    void theConfirmedOrderCanBeReadAgainWithTheSameBooksTotalAndDeliveryDate() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, JOY, 1);

        getAs("/api/orders/" + order, token).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.items[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.total").value(166.88))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value(LocalDate.now().plusDays(3).toString()));
    }

    @Test
    void aDeclinedPaymentKeepsTheOrderPendingAndChangesNothing() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, 30, JOY, 1);

        pay(token, order, DECLINE).andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.status").value("DECLINED"))
                .andExpect(jsonPath("$.order.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.order.confirmedAt").value(nullValue()));

        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
        assertThat(paymentCount(order, "DECLINED")).isEqualTo(1);
        assertThat(stock(JOY)).isEqualTo(40);
        assertThat(copiesSold(JOY)).isEqualTo(145);
        assertThat(points(token)).isEqualTo(100);
        assertThat(cartLines(token)).isEqualTo(1);
    }

    @Test
    void afterADeclineTheCustomerCanTryAgainAndPay() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);
        pay(token, order, DECLINE).andExpect(jsonPath("$.payment.status").value("DECLINED")).andReturn();
        pay(token, order, DECLINE).andExpect(jsonPath("$.payment.status").value("DECLINED")).andReturn();

        pay(token, order, SUCCESS).andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.status").value("SUCCESS"))
                .andExpect(jsonPath("$.order.status").value("CONFIRMED"));

        assertThat(paymentCount(order, "DECLINED")).isEqualTo(2);
        assertThat(paymentCount(order, "SUCCESS")).isEqualTo(1);
        assertThat(stock(JOY)).isEqualTo(39);
    }

    @Test
    void payingAgainForAConfirmedOrderGives409AndChangesNothing() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, 20, JOY, 1);

        pay(token, order, SUCCESS).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));
        pay(token, order, DECLINE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));

        assertThat(stock(JOY)).isEqualTo(39);
        assertThat(copiesSold(JOY)).isEqualTo(146);
        assertThat(points(token)).isEqualTo(80);
        assertThat(paymentCount(order, "SUCCESS")).isEqualTo(1);
        assertThat(paymentCount(order, "DECLINED")).isZero();
    }

    @Test
    void aCancelledOrderCannotBePaid() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, JOY, 1);
        cancel(token, order).andExpect(status().isOk());

        pay(token, order, SUCCESS).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));

        assertThat(stock(JOY)).isEqualTo(40);
    }

    @Test
    void whenStockIsShortPaymentGives409AndNothingChanges() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, 40, KITTEN, 3);
        jdbc.update("update books set stock = 2 where isbn = ?", KITTEN);

        pay(token, order, SUCCESS).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        assertThat(stock(KITTEN)).isEqualTo(2);
        assertThat(copiesSold(KITTEN)).isEqualTo(35);
        assertThat(points(token)).isEqualTo(100);
        assertThat(cartLines(token)).isEqualTo(1);
        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
        assertThat(paymentCount(order, "SUCCESS") + paymentCount(order, "DECLINED")).isZero();
    }

    @Test
    void aBookHiddenAfterTheOrderWasMadeGives409() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);
        jdbc.update("update books set active = false where isbn = ?", JOY);

        pay(token, order, SUCCESS).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOK_UNAVAILABLE"));

        assertThat(stock(JOY)).isEqualTo(40);
        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void theRequestMustBeAMethodAndAKnownTokenOnly() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);

        for (String body : new String[] {
                "{\"method\":\"BITCOIN\",\"token\":\"tok_success\"}",
                "{\"method\":\"UPI\",\"token\":\"tok_other\"}",
                "{\"method\":\"UPI\"}",
                "{\"token\":\"tok_success\"}",
                "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\",\"cardNumber\":\"4111111111111111\"}",
                "{\"method\":\"CREDIT_CARD\",\"token\":\"tok_success\",\"cvv\":\"123\"}",
                "{\"method\":\"UPI\",\"token\":\"tok_success\",\"amount\":1.00}",
                "{}"}) {
            pay(token, order, body).andExpect(status().isBadRequest());
        }
        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
        assertThat(paymentCount(order, "SUCCESS") + paymentCount(order, "DECLINED")).isZero();
    }

    @Test
    void paymentNeedsSignInAndAnotherUsersOrderIsNotFound() throws Exception {
        String owner = customerToken();
        long order = placeOrder(owner, null, JOY, 1);

        pay(null, order, SUCCESS).andExpect(status().isUnauthorized());
        pay(customerToken(), order, SUCCESS).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        pay(owner, order + 100000, SUCCESS).andExpect(status().isNotFound());

        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(JOY)).isEqualTo(40);
    }

    @Test
    void paymentRemovesOnlyTheBooksOfTheOrderAndLeavesOtherBooksInTheCart() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);
        addToCart(token, PATH, 2).andReturn();                 // added after the order was made

        pay(token, order, SUCCESS).andExpect(status().isCreated());

        assertThat(cartLines(token)).isEqualTo(1);
        assertThat(cartQuantity(token, JOY)).isNull();         // the paid book is gone
        assertThat(cartQuantity(token, PATH)).isEqualTo(2);    // the other book is untouched
    }

    @Test
    void paymentTakesOffOnlyTheOrderedQuantityWhenTheCartHasMoreCopiesOfThePaidBook() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 2);
        addToCart(token, JOY, 3).andReturn();                  // the cart now has 5, the order has 2

        pay(token, order, SUCCESS).andExpect(status().isCreated());

        assertThat(cartLines(token)).isEqualTo(1);
        assertThat(cartQuantity(token, JOY)).isEqualTo(3);
    }

    @Test
    void paymentRemovesTheLineWhenTheCartHasFewerCopiesThanTheOrderBecauseTheCustomerRemovedSome() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 3);
        jdbc.update("update cart_items set quantity = 1 where user_id = ?", userId(token));   // changed after the order

        pay(token, order, SUCCESS).andExpect(status().isCreated());

        assertThat(cartLines(token)).isZero();
    }

    @Test
    void paymentDoesNotFailWhenAPaidBookIsNoLongerInTheCart() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1, PATH, 1);
        jdbc.update("delete from cart_items where user_id = ? and book_id = (select id from books where isbn = ?)",
                userId(token), JOY);

        pay(token, order, SUCCESS).andExpect(status().isCreated());

        assertThat(orderStatus(order)).isEqualTo("CONFIRMED");
        assertThat(cartLines(token)).isZero();
    }

    @Test
    void aFailedPaymentLeavesTheCartAsItWas() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);
        addToCart(token, PATH, 1).andReturn();

        pay(token, order, DECLINE).andExpect(jsonPath("$.payment.status").value("DECLINED"));

        assertThat(cartLines(token)).isEqualTo(2);
    }

    private Integer cartQuantity(String token, String isbn) {
        var rows = jdbc.queryForList("select quantity from cart_items where user_id = ? and book_id = "
                + "(select id from books where isbn = ?)", Integer.class, userId(token), isbn);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
