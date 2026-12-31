package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Cancel rules. The clock is moved by the test, so the 48 hour limit is checked to the second. */
class CancelTest extends OrderFlowTestBase {

    private static final Instant CONFIRMED_AT = Instant.parse("2030-01-10T10:00:00Z");
    private static final Duration LIMIT = Duration.ofHours(48);

    /** An order for 2 x Joy with 50 gift points, paid at {@link #CONFIRMED_AT}. */
    private long confirmedOrder(String token) throws Exception {
        long order = placeOrder(token, 50, JOY, 2);
        clock.set(CONFIRMED_AT);
        pay(token, order, SUCCESS).andExpect(status().isCreated()).andReturn();
        return order;
    }

    private void assertCancelled(String token, long order) {
        assertThat(orderStatus(order)).isEqualTo("CANCELLED");
        assertThat(stock(JOY)).isEqualTo(40);
        assertThat(copiesSold(JOY)).isEqualTo(145);
        assertThat(points(token)).isEqualTo(100);
        assertThat(paymentCount(order, "REFUNDED")).isEqualTo(1);
        assertThat(paymentCount(order, "SUCCESS")).isZero();
        assertThat(jdbc.queryForObject("select refunded_at is not null from payments where order_id = ?",
                Boolean.class, order)).isTrue();
    }

    private void assertStillConfirmed(String token, long order) {
        assertThat(orderStatus(order)).isEqualTo("CONFIRMED");
        assertThat(stock(JOY)).isEqualTo(38);
        assertThat(copiesSold(JOY)).isEqualTo(147);
        assertThat(points(token)).isEqualTo(50);
        assertThat(paymentCount(order, "SUCCESS")).isEqualTo(1);
        assertThat(paymentCount(order, "REFUNDED")).isZero();
    }

    @Test
    void cancellingAConfirmedOrderGivesBackStockPointsAndCopiesAndRefundsThePayment() throws Exception {
        String token = customerToken();
        long order = confirmedOrder(token);
        assertStillConfirmed(token, order);

        clock.set(CONFIRMED_AT.plus(Duration.ofHours(1)));
        cancel(token, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(order))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").value("2030-01-10T11:00:00Z"));

        assertCancelled(token, order);
        assertThat(cartLines(token)).isZero();
    }

    @Test
    void justBefore48HoursTheOrderCanStillBeCancelled() throws Exception {
        String token = customerToken();
        long order = confirmedOrder(token);

        clock.set(CONFIRMED_AT.plus(LIMIT).minusSeconds(1));
        cancel(token, order).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));

        assertCancelled(token, order);
    }

    @Test
    void exactly48HoursAfterConfirmationIsStillWithinTheLimit() throws Exception {
        String token = customerToken();
        long order = confirmedOrder(token);

        clock.set(CONFIRMED_AT.plus(LIMIT));
        cancel(token, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").value("2030-01-12T10:00:00Z"));

        assertCancelled(token, order);
    }

    @Test
    void justAfter48HoursCancelGives409AndNothingChanges() throws Exception {
        String token = customerToken();
        long order = confirmedOrder(token);

        clock.set(CONFIRMED_AT.plus(LIMIT).plusSeconds(1));
        cancel(token, order).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_WINDOW_EXPIRED"));

        assertStillConfirmed(token, order);
    }

    @Test
    void cancellingASecondTimeGives409AndDoesNotGiveBackAnythingTwice() throws Exception {
        String token = customerToken();
        long order = confirmedOrder(token);
        cancel(token, order).andExpect(status().isOk());

        cancel(token, order).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELLABLE"));

        assertCancelled(token, order);
    }

    @Test
    void anOrderThatIsStillPendingCannotBeCancelled() throws Exception {
        String token = customerToken();
        long order = placeOrder(token, null, JOY, 1);

        cancel(token, order).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELLABLE"));

        assertThat(orderStatus(order)).isEqualTo("PENDING_PAYMENT");
        assertThat(stock(JOY)).isEqualTo(40);
        assertThat(copiesSold(JOY)).isEqualTo(145);
        assertThat(points(token)).isEqualTo(100);
        assertThat(cartLines(token)).isEqualTo(1);
        assertThat(paymentCount(order, "REFUNDED")).isZero();
    }

    @Test
    void anotherUsersOrderIsNotFoundAndGuestsAreRefused() throws Exception {
        String owner = customerToken();
        long order = confirmedOrder(owner);

        cancel(customerToken(), order).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        cancel(owner, order + 100000).andExpect(status().isNotFound());
        cancel(null, order).andExpect(status().isUnauthorized());

        assertStillConfirmed(owner, order);
    }

    @Test
    void aBookHiddenAfterPaymentStillGetsItsStockBack() throws Exception {
        String token = customerToken();
        long order = confirmedOrder(token);
        jdbc.update("update books set active = false where isbn = ?", JOY);

        cancel(token, order).andExpect(status().isOk());

        assertCancelled(token, order);
    }
}
