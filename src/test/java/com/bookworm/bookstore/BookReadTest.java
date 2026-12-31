package com.bookworm.bookstore;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Reading books: details, search with filters, sort and paging, bestsellers, new launches, related. */
class BookReadTest extends ApiTestBase {

    // ---------------------------------------------------------------- details

    @Test
    void bookDetailsAreOpenToGuests() throws Exception {
        long id = bookId("9780000000001");
        mvc.perform(get("/api/books/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.isbn").value("9780000000001"))
                .andExpect(jsonPath("$.title").value("The Art of Focus"))
                .andExpect(jsonPath("$.author").value("Arjun Patel"))
                .andExpect(jsonPath("$.brand.name").value("ABC Publishers"))
                .andExpect(jsonPath("$.categories[*].name", contains("Non-fiction", "Self-help")))
                .andExpect(jsonPath("$.language").value("English"))
                .andExpect(jsonPath("$.format").value("PAPERBACK"))
                .andExpect(jsonPath("$.price").value(399.0))
                .andExpect(jsonPath("$.stock").value(25))
                .andExpect(jsonPath("$.copiesSold").value(120))
                .andExpect(jsonPath("$.deliveryDays").value(3))
                .andExpect(jsonPath("$.estimatedDeliveryDate").value(LocalDate.now().plusDays(3).toString()))
                .andExpect(jsonPath("$.launchDate").value("2025-02-10"))
                .andExpect(jsonPath("$.active").doesNotExist());
    }

    @Test
    void unknownBookGives404() throws Exception {
        mvc.perform(get("/api/books/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5", "abc"})
    void invalidBookIdGives400(String id) throws Exception {
        mvc.perform(get("/api/books/" + id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // ---------------------------------------------------------------- search and filters

    @Test
    void searchWithoutFiltersReturnsAllActiveBooksNewestLaunchFirst() throws Exception {
        mvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(9))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items", hasSize(9)))
                .andExpect(jsonPath("$.items[0].title").value("The Lost Kitten"))
                .andExpect(jsonPath("$.items[8].title").value("The Midnight Hour"));
    }

    @Test
    void qMatchesTitleAuthorAndIsbnIgnoringCase() throws Exception {
        mvc.perform(get("/api/books").param("q", "FOCUS"))
                .andExpect(jsonPath("$.items[*].title", contains("The Art of Focus")));
        mvc.perform(get("/api/books").param("q", "patel"))
                .andExpect(jsonPath("$.items[*].author", contains("Raj Patel", "Arjun Patel")));
        mvc.perform(get("/api/books").param("q", "9780000000004"))
                .andExpect(jsonPath("$.items[*].title", contains("The Midnight Hour")));
        mvc.perform(get("/api/books").param("q", "no such book"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void qTreatsPercentAndUnderscoreAsPlainCharacters() throws Exception {
        mvc.perform(get("/api/books").param("q", "%")).andExpect(jsonPath("$.items", empty()));
        mvc.perform(get("/api/books").param("q", "_")).andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void filterByCategory() throws Exception {
        long horror = jdbc.queryForObject("select id from categories where name = 'Horror'", Long.class);
        mvc.perform(get("/api/books").param("categoryId", String.valueOf(horror)))
                .andExpect(jsonPath("$.items[*].title", contains("The Vanishing House", "The Midnight Hour")))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void filterByBrand() throws Exception {
        long riverbend = jdbc.queryForObject("select id from brands where name = 'Riverbend Press'", Long.class);
        mvc.perform(get("/api/books").param("brandId", String.valueOf(riverbend)))
                .andExpect(jsonPath("$.items[*].title",
                        contains("The Lost Kitten", "The Final Frontier", "Beneath the Stars")));
    }

    @Test
    void filterByLanguageIgnoresCase() throws Exception {
        mvc.perform(get("/api/books").param("language", "english")).andExpect(jsonPath("$.totalItems").value(9));
        mvc.perform(get("/api/books").param("language", "Hindi")).andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void filterByFormat() throws Exception {
        mvc.perform(get("/api/books").param("format", "EBOOK"))
                .andExpect(jsonPath("$.items[*].title", contains("The Vanishing House")));
        mvc.perform(get("/api/books").param("format", "HARDCOVER"))
                .andExpect(jsonPath("$.items[*].title", contains("The Lost Kitten", "Beneath the Stars")));
    }

    @Test
    void filterByPriceRangeIncludesBothEnds() throws Exception {
        mvc.perform(get("/api/books").param("minPrice", "339").param("maxPrice", "399").param("sort", "price_asc"))
                .andExpect(jsonPath("$.items[*].title", contains(
                        "The Lost Kitten", "The Path to Success", "The Final Frontier", "The Art of Focus")));
        mvc.perform(get("/api/books").param("minPrice", "399.00"))
                .andExpect(jsonPath("$.items[*].price", contains(499.0, 399.0)));
        mvc.perform(get("/api/books").param("maxPrice", "99"))
                .andExpect(jsonPath("$.items[*].title", contains("The Vanishing House")));
    }

    @Test
    void filtersAreCombinedWithAnd() throws Exception {
        long fiction = jdbc.queryForObject("select id from categories where name = 'Fiction'", Long.class);
        long riverbend = jdbc.queryForObject("select id from brands where name = 'Riverbend Press'", Long.class);
        mvc.perform(get("/api/books")
                        .param("categoryId", String.valueOf(fiction))
                        .param("brandId", String.valueOf(riverbend))
                        .param("format", "HARDCOVER")
                        .param("sort", "price_desc"))
                .andExpect(jsonPath("$.items[*].title", contains("Beneath the Stars", "The Lost Kitten")));
    }

    @Test
    void sortOptionsOrderTheResults() throws Exception {
        mvc.perform(get("/api/books").param("sort", "price_asc"))
                .andExpect(jsonPath("$.items[0].title").value("The Vanishing House"))
                .andExpect(jsonPath("$.items[8].title").value("Beneath the Stars"));
        mvc.perform(get("/api/books").param("sort", "price_desc"))
                .andExpect(jsonPath("$.items[0].title").value("Beneath the Stars"));
        mvc.perform(get("/api/books").param("sort", "title_asc"))
                .andExpect(jsonPath("$.items[0].title").value("Beneath the Stars"))
                .andExpect(jsonPath("$.items[8].title").value("The Vanishing House"));
        mvc.perform(get("/api/books").param("sort", "title_desc"))
                .andExpect(jsonPath("$.items[0].title").value("The Vanishing House"));
        mvc.perform(get("/api/books").param("sort", "copies_sold_desc"))
                .andExpect(jsonPath("$.items[0].title").value("The Midnight Hour"));
        mvc.perform(get("/api/books").param("sort", "launch_date_desc"))
                .andExpect(jsonPath("$.items[0].title").value("The Lost Kitten"));
    }

    @Test
    void equalPricesAreOrderedByIdSoTheOrderIsStable() throws Exception {
        mvc.perform(get("/api/books").param("minPrice", "359").param("maxPrice", "359").param("sort", "price_asc"))
                .andExpect(jsonPath("$.items[*].title", contains("The Path to Success", "The Final Frontier")));
    }

    @Test
    void pagingUsesPagesThatStartAtOne() throws Exception {
        mvc.perform(get("/api/books").param("page", "2").param("size", "2"))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalItems").value(9))
                .andExpect(jsonPath("$.totalPages").value(5))
                .andExpect(jsonPath("$.items[*].title", contains("Joy of Minimalism", "The Final Frontier")));
        mvc.perform(get("/api/books").param("page", "6").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minPrice=500&maxPrice=100", "minPrice=-1", "maxPrice=-0.5", "minPrice=10.123", "minPrice=abc",
            "format=PDF", "format=paperback", "sort=bogus", "sort=PRICE_ASC", "page=0", "page=-1", "page=abc",
            "size=0", "size=101", "q=", "categoryId=0", "brandId=-1", "categoryId=abc"})
    void invalidSearchParametersGive400(String query) throws Exception {
        mvc.perform(get("/api/books?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void invalidParameterIsNamedInTheDetails() throws Exception {
        mvc.perform(get("/api/books").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("size"));
    }

    // ---------------------------------------------------------------- bestsellers, new launches

    @Test
    void bestsellersAreSortedByCopiesSoldHighestFirst() throws Exception {
        mvc.perform(get("/api/books/bestsellers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].copiesSold", contains(320, 290, 260, 145, 120, 110, 95, 40, 35)))
                .andExpect(jsonPath("$.items[0].title").value("The Midnight Hour"))
                .andExpect(jsonPath("$.totalItems").value(9));
    }

    @Test
    void bestsellersCanBePaged() throws Exception {
        mvc.perform(get("/api/books/bestsellers").param("page", "2").param("size", "3"))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.items[*].copiesSold", contains(145, 120, 110)));
    }

    @Test
    void newLaunchesAreSortedByLaunchDateNewestFirst() throws Exception {
        mvc.perform(get("/api/books/new-launches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].launchDate", contains("2026-12-01", "2026-11-20", "2026-11-05",
                        "2025-06-18", "2025-05-08", "2025-04-20", "2025-03-15", "2025-02-10", "2025-01-12")))
                .andExpect(jsonPath("$.items[0].title").value("The Lost Kitten"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/books/bestsellers", "/api/books/new-launches"})
    void bestsellersAndNewLaunchesRejectBadPaging(String path) throws Exception {
        mvc.perform(get(path).param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get(path).param("page", "0")).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- related

    @Test
    void relatedBooksShareACategoryAndNeverIncludeTheBookItself() throws Exception {
        long id = bookId("9780000000001");
        mvc.perform(get("/api/books/" + id + "/related"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].title",
                        contains("Joy of Minimalism", "The Path to Success", "The Art of Learning")))
                .andExpect(jsonPath("$.items[*].id", not(hasItem((int) id))))
                .andExpect(jsonPath("$.totalItems").value(3));
    }

    @Test
    void aRelatedBookThatSharesTwoCategoriesIsListedOnlyOnce() throws Exception {
        // "The Midnight Hour" is Fiction, Thriller and Horror. The others share one or two of these.
        long id = bookId("9780000000004");
        mvc.perform(get("/api/books/" + id + "/related"))
                .andExpect(jsonPath("$.items[*].title", contains("Beneath the Stars", "The Final Frontier",
                        "The Vanishing House", "The Lost Kitten")))
                .andExpect(jsonPath("$.totalItems").value(4))
                .andExpect(jsonPath("$.items[*].title", not(hasItem("The Midnight Hour"))));
    }

    @Test
    void relatedBooksCanBePaged() throws Exception {
        long id = bookId("9780000000004");
        mvc.perform(get("/api/books/" + id + "/related").param("page", "2").param("size", "3"))
                .andExpect(jsonPath("$.items[*].title", contains("The Lost Kitten")))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void relatedOfAnUnknownBookGives404() throws Exception {
        mvc.perform(get("/api/books/999999/related"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOK_NOT_FOUND"));
    }

    @Test
    void relatedRejectsBadIdAndPaging() throws Exception {
        mvc.perform(get("/api/books/0/related")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/books/" + bookId("9780000000001") + "/related").param("size", "101"))
                .andExpect(status().isBadRequest());
    }
}
