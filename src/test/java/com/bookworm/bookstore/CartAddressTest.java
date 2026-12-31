package com.bookworm.bookstore;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/** Cart and address endpoints, including that a customer cannot touch another customer's data. */
class CartAddressTest extends ShopTestBase {

    private org.springframework.test.web.servlet.ResultActions putJson(String url, String token, String body)
            throws Exception {
        return mvc.perform(put(url).header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private org.springframework.test.web.servlet.ResultActions del(String url, String token) throws Exception {
        return mvc.perform(delete(url).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private org.springframework.test.web.servlet.ResultActions getJson(String url, String token) throws Exception {
        return mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    // ---------------------------------------------------------------- cart

    @Test
    void anEmptyCartHasNoLinesAndSubtotalZero() throws Exception {
        getJson("/api/cart", customerToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.subtotal").value(0.0));
    }

    @Test
    void addingABookTwiceKeepsOneLineAndAddsTheQuantity() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 1).andExpect(status().isCreated())
                .andExpect(jsonPath("$.book.title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.quantity").value(1))
                .andExpect(jsonPath("$.lineTotal").value(149.0));
        addToCart(token, JOY, 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(3))
                .andExpect(jsonPath("$.lineTotal").value(447.0));
        addToCart(token, PATH, 1).andExpect(status().isCreated());

        getJson("/api/cart", token).andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.subtotal").value(806.0));
    }

    @Test
    void cartLineCanBeChangedAndRemoved() throws Exception {
        String token = customerToken();
        long line = idOf(addToCart(token, JOY, 1));

        putJson("/api/cart/items/" + line, token, "{\"quantity\":4}").andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(4)).andExpect(jsonPath("$.lineTotal").value(596.0));
        del("/api/cart/items/" + line, token).andExpect(status().isNoContent());
        getJson("/api/cart", token).andExpect(jsonPath("$.items", hasSize(0)));
        del("/api/cart/items/" + line, token).andExpect(status().isNotFound());
    }

    @Test
    void cartRejectsBadInput() throws Exception {
        String token = customerToken();
        addToCart(token, JOY, 0).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        send("/api/cart/items", token, "{\"quantity\":1}").andExpect(status().isBadRequest());
        send("/api/cart/items", token, "{\"bookId\":1,\"quantity\":1,\"price\":1}").andExpect(status().isBadRequest());
        long line = idOf(addToCart(token, JOY, 1));
        putJson("/api/cart/items/" + line, token, "{\"quantity\":0}").andExpect(status().isBadRequest());
        putJson("/api/cart/items/0", token, "{\"quantity\":1}").andExpect(status().isBadRequest());
    }

    @Test
    void cannotAddMoreThanTheStockOrAnUnknownOrHiddenBook() throws Exception {
        String token = customerToken();
        addToCart(token, KITTEN, 4).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        long line = idOf(addToCart(token, KITTEN, 3));
        addToCart(token, KITTEN, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        putJson("/api/cart/items/" + line, token, "{\"quantity\":4}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        send("/api/cart/items", token, "{\"bookId\":999999,\"quantity\":1}").andExpect(status().isNotFound());
        long hidden = bookId(VANISHING);
        del("/api/books/" + hidden, adminToken()).andExpect(status().isNoContent());
        addToCart(token, VANISHING, 1).andExpect(status().isNotFound());
    }

    @Test
    void aCustomerCannotSeeOrChangeAnotherCustomersCart() throws Exception {
        String owner = customerToken();
        String other = customerToken();
        long line = idOf(addToCart(owner, JOY, 1));

        getJson("/api/cart", other).andExpect(jsonPath("$.items", hasSize(0)));
        putJson("/api/cart/items/" + line, other, "{\"quantity\":5}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CART_ITEM_NOT_FOUND"));
        del("/api/cart/items/" + line, other).andExpect(status().isNotFound());

        // The owner's line is unchanged
        getJson("/api/cart", owner).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(1));
    }

    // ---------------------------------------------------------------- addresses

    @Test
    void addressCanBeSavedListedChangedAndDeleted() throws Exception {
        String token = customerToken();
        long id = createAddress(token);

        getJson("/api/addresses", token).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id)).andExpect(jsonPath("$[0].pinCode").value("560001"));
        putJson("/api/addresses/" + id, token, addressJson().replace("Bengaluru", "Mysuru").replace("560001", "012345"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Mysuru"))
                .andExpect(jsonPath("$.pinCode").value("012345"));
        del("/api/addresses/" + id, token).andExpect(status().isNoContent());
        getJson("/api/addresses", token).andExpect(jsonPath("$", hasSize(0)));
        del("/api/addresses/" + id, token).andExpect(status().isNotFound());
    }

    @Test
    void addressRejectsBadInput() throws Exception {
        String token = customerToken();
        send("/api/addresses", token, addressJson().replace("+91", "91")).andExpect(status().isBadRequest());
        send("/api/addresses", token, addressJson().replace("9876543210", "12ab")).andExpect(status().isBadRequest());
        send("/api/addresses", token, addressJson().replace("560001", "56")).andExpect(status().isBadRequest());
        send("/api/addresses", token, addressJson().replace("Asha", "")).andExpect(status().isBadRequest());
        send("/api/addresses", token, addressJson().replace("asha@example.com", "nope")).andExpect(status().isBadRequest());
        send("/api/addresses", token, addressJson().replace("\"city\"", "\"id\":5,\"city\"")).andExpect(status().isBadRequest());
        send("/api/addresses", token, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void aCustomerCannotSeeOrChangeAnotherCustomersAddress() throws Exception {
        String owner = customerToken();
        String other = customerToken();
        long id = createAddress(owner);

        getJson("/api/addresses", other).andExpect(jsonPath("$", hasSize(0)));
        putJson("/api/addresses/" + id, other, addressJson().replace("Bengaluru", "Mysuru"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ADDRESS_NOT_FOUND"));
        del("/api/addresses/" + id, other).andExpect(status().isNotFound());

        getJson("/api/addresses", owner).andExpect(jsonPath("$[0].city").value("Bengaluru"));
    }

    // ---------------------------------------------------------------- sign-in

    @Test
    void cartAndAddressNeedASignedInUser() throws Exception {
        mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/addresses")).andExpect(status().isUnauthorized());
        send("/api/cart/items", null, "{\"bookId\":1,\"quantity\":1}").andExpect(status().isUnauthorized());
        send("/api/addresses", null, addressJson()).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/cart/items/1")).andExpect(status().isUnauthorized());
    }
}
