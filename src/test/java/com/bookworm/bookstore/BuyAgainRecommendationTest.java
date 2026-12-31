package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Buy again and recommendations. */
class BuyAgainRecommendationTest extends OrderFlowTestBase {

    static final String FOCUS = "9780000000001";        // 120 sold, Non-fiction + Self-help
    static final String LEARNING = "9780000000002";     // 95 sold, Non-fiction + Self-help
    static final String MIDNIGHT = "9780000000004";     // 320 sold, Fiction + Thriller + Horror
    static final String BENEATH = "9780000000005";      // 290 sold, Fiction + Romance + Drama
    static final String FRONTIER = "9780000000006";     // 260 sold, Fiction + Thriller

    private int cartQuantity(String token, String isbn) {
        settle();
        return jdbc.queryForObject("select coalesce(sum(c.quantity), 0) from cart_items c "
                + "join books b on b.id = c.book_id where c.user_id = ? and b.isbn = ?", Integer.class,
                userId(token), isbn);
    }

    // ---------------------------------------------------------------- buy again

    @Test
    void buyAgainAddsTheAvailableBooksAndNamesTheOnesThatAreNot() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, JOY, 2, VANISHING, 1);
        jdbc.update("update books set active = false where isbn = ?", VANISHING);

        buyAgain(token, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.added", hasSize(1)))
                .andExpect(jsonPath("$.added[0].book.title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.added[0].quantity").value(2))
                .andExpect(jsonPath("$.skipped", hasSize(1)))
                .andExpect(jsonPath("$.skipped[0].bookId").value(bookId(VANISHING)))
                .andExpect(jsonPath("$.skipped[0].title").value("The Vanishing House"))
                .andExpect(jsonPath("$.skipped[0].reason").value("BOOK_UNAVAILABLE"))
                .andExpect(jsonPath("$.cart.items", hasSize(1)))
                .andExpect(jsonPath("$.cart.subtotal").value(298.00));

        assertThat(cartQuantity(token, JOY)).isEqualTo(2);
        assertThat(cartQuantity(token, VANISHING)).isZero();
    }

    @Test
    void buyAgainAddsToALineThatIsAlreadyInTheCart() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, JOY, 2);
        addToCart(token, JOY, 1).andReturn();

        buyAgain(token, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.added[0].quantity").value(3))
                .andExpect(jsonPath("$.skipped", hasSize(0)));

        assertThat(cartQuantity(token, JOY)).isEqualTo(3);
        assertThat(cartLines(token)).isEqualTo(1);
    }

    @Test
    void aBookWithTooLittleStockForTheNewCartQuantityIsSkipped() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, JOY, 2, PATH, 1);
        addToCart(token, JOY, 1).andReturn();
        jdbc.update("update books set stock = 2 where isbn = ?", JOY);
        settle();   // forget the book copy that addToCart loaded, which still shows the old stock

        buyAgain(token, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.added", hasSize(1)))
                .andExpect(jsonPath("$.added[0].book.title").value("The Path to Success"))
                .andExpect(jsonPath("$.skipped[0].title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.skipped[0].reason").value("INSUFFICIENT_STOCK"));

        assertThat(cartQuantity(token, JOY)).isEqualTo(1);
        assertThat(cartQuantity(token, PATH)).isEqualTo(1);
    }

    @Test
    void aBookThatIsSoldOutAfterTheOrderIsSkipped() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, KITTEN, 3, JOY, 1);   // the last 3 Kittens are gone now

        buyAgain(token, order).andExpect(status().isOk())
                .andExpect(jsonPath("$.added[0].book.title").value("Joy of Minimalism"))
                .andExpect(jsonPath("$.skipped[0].title").value("The Lost Kitten"))
                .andExpect(jsonPath("$.skipped[0].reason").value("INSUFFICIENT_STOCK"));
    }

    @Test
    void whenNoBookCanBeAddedTheAnswerIs409AndTheCartIsUnchanged() throws Exception {
        String token = customerToken();
        long order = paidOrder(token, null, JOY, 1);
        jdbc.update("update books set active = false where isbn = ?", JOY);

        buyAgain(token, order).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTHING_ADDED"));

        assertThat(cartLines(token)).isZero();
    }

    @Test
    void buyAgainWorksForPendingAndCancelledOrdersToo() throws Exception {
        String token = customerToken();
        long pending = placeOrder(token, null, JOY, 1);
        buyAgain(token, pending).andExpect(status().isOk()).andExpect(jsonPath("$.added[0].quantity").value(2));

        String other = customerToken();
        long cancelled = paidOrder(other, null, PATH, 1);
        cancel(other, cancelled).andExpect(status().isOk());
        buyAgain(other, cancelled).andExpect(status().isOk()).andExpect(jsonPath("$.added[0].quantity").value(1));
    }

    @Test
    void buyAgainOnAnotherUsersOrderIsNotFoundAndGuestsAreRefused() throws Exception {
        String owner = customerToken();
        long order = paidOrder(owner, null, JOY, 1);
        String stranger = customerToken();

        buyAgain(stranger, order).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        buyAgain(null, order).andExpect(status().isUnauthorized());

        assertThat(cartLines(stranger)).isZero();
    }

    // ---------------------------------------------------------------- recommendations

    @Test
    void withoutOrderHistoryTheBestsellersAreShown() throws Exception {
        getAs("/api/recommendations", customerToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].isbn", contains(MIDNIGHT, BENEATH, FRONTIER, JOY, FOCUS, PATH,
                        LEARNING, VANISHING, KITTEN)))
                .andExpect(jsonPath("$.totalItems").value(9));
    }

    @Test
    void recommendationsComeFromTheCategoriesOfBoughtBooksWithoutThoseBooks() throws Exception {
        String token = customerToken();
        paidOrder(token, null, JOY, 1);

        getAs("/api/recommendations", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].isbn", contains(FOCUS, PATH, LEARNING)))
                .andExpect(jsonPath("$.totalItems").value(3));
    }

    @Test
    void severalCategoriesGiveEachBookOnceSortedByCopiesSold() throws Exception {
        String token = customerToken();
        paidOrder(token, null, MIDNIGHT, 1);   // Fiction, Thriller, Horror

        getAs("/api/recommendations", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].isbn", contains(BENEATH, FRONTIER, VANISHING, KITTEN)))
                .andExpect(jsonPath("$.totalItems").value(4));
    }

    @Test
    void whenNothingIsLeftInThoseCategoriesTheBestsellersNotBoughtAreShown() throws Exception {
        String token = customerToken();
        paidOrder(token, null, FOCUS, 1, LEARNING, 1, PATH, 1, JOY, 1);   // every Non-fiction / Self-help book

        getAs("/api/recommendations", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].isbn", contains(MIDNIGHT, BENEATH, FRONTIER, VANISHING, KITTEN)))
                .andExpect(jsonPath("$.totalItems").value(5));
    }

    @Test
    void onlyConfirmedOrdersCountAsHistory() throws Exception {
        String token = customerToken();
        long pending = placeOrder(token, null, JOY, 1);
        pay(token, pending, DECLINE).andReturn();
        String other = customerToken();
        cancel(other, paidOrder(other, null, JOY, 1)).andReturn();

        for (String who : new String[] {token, other}) {
            getAs("/api/recommendations", who).andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[*].isbn", contains(MIDNIGHT, BENEATH, FRONTIER, JOY, FOCUS, PATH,
                            LEARNING, VANISHING, KITTEN)));
        }
    }

    @Test
    void hiddenBooksAreNeverRecommended() throws Exception {
        String token = customerToken();
        paidOrder(token, null, JOY, 1);
        jdbc.update("update books set active = false where isbn = ?", PATH);

        getAs("/api/recommendations", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].isbn", contains(FOCUS, LEARNING)));
    }

    @Test
    void anotherCustomersOrdersDoNotChangeMyRecommendations() throws Exception {
        paidOrder(customerToken(), null, JOY, 1);

        getAs("/api/recommendations", customerToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].isbn").value(MIDNIGHT))
                .andExpect(jsonPath("$.totalItems").value(9));
    }

    @Test
    void recommendationsArePaged() throws Exception {
        String token = customerToken();
        paidOrder(token, null, JOY, 1);

        getAs("/api/recommendations?page=2&size=1", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].isbn", contains(PATH)))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void recommendationsNeedSignInAndAValidPageSize() throws Exception {
        getAs("/api/recommendations", null).andExpect(status().isUnauthorized());
        getAs("/api/recommendations?size=0", customerToken()).andExpect(status().isBadRequest());
        getAs("/api/recommendations?page=0", customerToken()).andExpect(status().isBadRequest());
    }
}
