package com.bookworm.bookstore;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import java.util.Base64;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Helpers for the payment, cancel, buy-again and recommendation tests. Payment and cancel change rows with
 * bulk updates, so after each request the pending changes are written and the persistence context is
 * cleared; the next request (and every check) then reads the real database state.
 */
abstract class OrderFlowTestBase extends ShopTestBase {

    static final String SUCCESS = "{\"method\":\"UPI\",\"token\":\"tok_success\"}";
    static final String DECLINE = "{\"method\":\"UPI\",\"token\":\"tok_decline\"}";

    /** Makes an address, fills the cart with (isbn, quantity) pairs and creates the order. Returns its id. */
    protected long placeOrder(String token, Integer points, Object... isbnAndQuantity) throws Exception {
        for (int i = 0; i < isbnAndQuantity.length; i += 2) {
            addToCart(token, (String) isbnAndQuantity[i], (Integer) isbnAndQuantity[i + 1]).andReturn();
        }
        long order = idOf(createOrder(token, orderBody(createAddress(token), null, points)));
        settle();
        return order;
    }

    protected ResultActions pay(String token, long orderId, String body) throws Exception {
        return after(send("/api/orders/" + orderId + "/payments", token, body));
    }

    protected ResultActions cancel(String token, long orderId) throws Exception {
        return after(send("/api/orders/" + orderId + "/cancel", token, ""));
    }

    protected ResultActions buyAgain(String token, long orderId) throws Exception {
        return after(send("/api/orders/" + orderId + "/buy-again", token, ""));
    }

    /** Places an order and pays it successfully. */
    protected long paidOrder(String token, Integer points, Object... isbnAndQuantity) throws Exception {
        long order = placeOrder(token, points, isbnAndQuantity);
        pay(token, order, SUCCESS).andReturn();
        return order;
    }

    private ResultActions after(ResultActions result) {
        settle();
        return result;
    }

    protected void settle() {
        flush();
        em.clear();
    }

    protected static long userId(String token) {
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        return Long.parseLong(JsonPath.read(payload, "$.sub"));
    }

    protected int stock(String isbn) {
        return jdbc.queryForObject("select stock from books where isbn = ?", Integer.class, isbn);
    }

    protected int copiesSold(String isbn) {
        return jdbc.queryForObject("select copies_sold from books where isbn = ?", Integer.class, isbn);
    }

    protected int points(String token) {
        return jdbc.queryForObject("select gift_points from users where id = ?", Integer.class, userId(token));
    }

    protected int cartLines(String token) {
        return jdbc.queryForObject("select count(*) from cart_items where user_id = ?", Integer.class,
                userId(token));
    }

    protected String orderStatus(long orderId) {
        return jdbc.queryForObject("select status from orders where id = ?", String.class, orderId);
    }

    protected int paymentCount(long orderId, String status) {
        return jdbc.queryForObject("select count(*) from payments where order_id = ? and status = ?",
                Integer.class, orderId, status);
    }

    protected ResultActions getAs(String url, String token) throws Exception {
        var request = get(url);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, bearer(token));
        }
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON));
    }
}
