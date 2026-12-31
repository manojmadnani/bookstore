package com.bookworm.bookstore;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Helpers for the cart, address, quote and order tests. */
abstract class ShopTestBase extends ApiTestBase {

    static final String JOY = "9780000000007";          // Joy of Minimalism, 149.00
    static final String PATH = "9780000000003";         // The Path to Success, 359.00
    static final String VANISHING = "9780000000008";    // The Vanishing House, 99.00, ebook
    static final String KITTEN = "9780000000009";       // The Lost Kitten, 339.00, stock 3

    protected ResultActions send(String url, String token, String body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, bearer(token));
        }
        return mvc.perform(request);
    }

    protected ResultActions addToCart(String token, String isbn, int quantity) throws Exception {
        return send("/api/cart/items", token,
                "{\"bookId\":" + bookId(isbn) + ",\"quantity\":" + quantity + "}");
    }

    protected static String addressJson() {
        return """
                {"firstName":"Asha","lastName":"Rao","email":"asha@example.com","phoneCountryCode":"+91",
                "phoneNumber":"9876543210","addressLine":"12 MG Road","city":"Bengaluru","state":"Karnataka",
                "country":"India","pinCode":"560001"}""";
    }

    protected long createAddress(String token) throws Exception {
        return idOf(send("/api/addresses", token, addressJson()));
    }

    /** Body for POST /orders. A null coupon or points value is left out. */
    protected static String orderBody(long addressId, String coupon, Integer points) {
        return "{\"addressId\":" + addressId + extras(coupon, points) + "}";
    }

    /** Body for POST /checkout/quote. A null coupon or points value is left out. */
    protected static String quoteBody(String coupon, Integer points) {
        String extras = extras(coupon, points);
        return extras.isEmpty() ? "{}" : "{" + extras.substring(1) + "}";
    }

    private static String extras(String coupon, Integer points) {
        return (coupon == null ? "" : ",\"couponCode\":\"" + coupon + "\"")
                + (points == null ? "" : ",\"pointsToUse\":" + points);
    }

    protected ResultActions quote(String token, String body) throws Exception {
        return send("/api/checkout/quote", token, body);
    }

    protected ResultActions createOrder(String token, String body) throws Exception {
        return send("/api/orders", token, body);
    }

    protected static long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    /** Inserts a coupon that is valid for a day, or one that has already expired. */
    protected void insertCoupon(String code, int amount, boolean expired, boolean active) {
        jdbc.update("insert into coupons (code, discount_amount, expires_at, active) values (?, ?, "
                + (expired ? "now() - interval '1 day'" : "now() + interval '1 day'") + ", ?)", code, amount, active);
    }
}
