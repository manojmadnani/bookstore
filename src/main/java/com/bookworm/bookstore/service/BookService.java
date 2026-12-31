package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.BookInput;
import com.bookworm.bookstore.dto.BookPage;
import com.bookworm.bookstore.dto.BookResponse;
import com.bookworm.bookstore.dto.BookSearch;
import com.bookworm.bookstore.entity.Book;
import com.bookworm.bookstore.entity.Brand;
import com.bookworm.bookstore.entity.Category;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.BookRepository;
import com.bookworm.bookstore.repository.BrandRepository;
import com.bookworm.bookstore.repository.CategoryRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Hidden books (active = false) are never returned by any method here. */
@Service
@Transactional(readOnly = true)
public class BookService {

    private final BookRepository books;
    private final BrandRepository brands;
    private final CategoryRepository categories;

    public BookService(BookRepository books, BrandRepository brands, CategoryRepository categories) {
        this.books = books;
        this.brands = brands;
        this.categories = categories;
    }

    public BookPage search(BookSearch search, int page, int size) {
        List<Specification<Book>> filters = new ArrayList<>();
        filters.add((root, query, cb) -> cb.isTrue(root.get("active")));
        if (search.q() != null) {
            String pattern = "%" + escapeLike(search.q().toLowerCase(Locale.ROOT)) + "%";
            filters.add((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, '\\'),
                    cb.like(cb.lower(root.get("author")), pattern, '\\'),
                    cb.like(cb.lower(root.get("isbn")), pattern, '\\')));
        }
        if (search.categoryId() != null) {
            filters.add((root, query, cb) -> cb.equal(root.join("categories").get("id"), search.categoryId()));
        }
        if (search.brandId() != null) {
            filters.add((root, query, cb) -> cb.equal(root.get("brand").get("id"), search.brandId()));
        }
        if (search.language() != null) {
            String language = search.language().toLowerCase(Locale.ROOT);
            filters.add((root, query, cb) -> cb.equal(cb.lower(root.get("language")), language));
        }
        if (search.format() != null) {
            filters.add((root, query, cb) -> cb.equal(root.get("format"), search.format()));
        }
        if (search.minPrice() != null) {
            filters.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.<BigDecimal>get("price"),
                    search.minPrice()));
        }
        if (search.maxPrice() != null) {
            filters.add((root, query, cb) -> cb.lessThanOrEqualTo(root.<BigDecimal>get("price"),
                    search.maxPrice()));
        }
        if (search.minPrice() != null && search.maxPrice() != null
                && search.minPrice().compareTo(search.maxPrice()) > 0) {
            throw badRequest("minPrice must not be more than maxPrice.");
        }
        Pageable pageable = PageRequest.of(page - 1, size, sortFor(search.sort()));
        return BookPage.from(books.findAll(Specification.allOf(filters), pageable));
    }

    /** Sorted by copies sold, highest first. */
    public BookPage bestsellers(int page, int size) {
        return BookPage.from(books.findByActiveTrue(PageRequest.of(page - 1, size,
                Sort.by(Sort.Order.desc("copiesSold"), Sort.Order.asc("id")))));
    }

    /** Sorted by launch date, newest first. */
    public BookPage newLaunches(int page, int size) {
        return BookPage.from(books.findByActiveTrue(PageRequest.of(page - 1, size,
                Sort.by(Sort.Order.desc("launchDate"), Sort.Order.asc("id")))));
    }

    public BookResponse get(Long id) {
        return BookResponse.from(activeBook(id));
    }

    /** Books that share a category with this book. The book itself is left out. */
    public BookPage related(Long id, int page, int size) {
        Book book = activeBook(id);
        List<Long> categoryIds = book.getCategories().stream().map(Category::getId).toList();
        if (categoryIds.isEmpty()) {
            return BookPage.from(Page.empty(PageRequest.of(page - 1, size)));
        }
        return BookPage.from(books.findRelated(book.getId(), categoryIds, PageRequest.of(page - 1, size,
                Sort.by(Sort.Order.desc("copiesSold"), Sort.Order.asc("id")))));
    }

    @Transactional
    public BookResponse create(BookInput input) {
        if (books.existsByIsbn(input.isbn())) {
            throw isbnTaken();
        }
        Book book = new Book();
        apply(book, input);
        try {
            return BookResponse.from(books.saveAndFlush(book));
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same ISBN at the same moment: both passed the check above,
            // the database unique key stopped the second one
            throw isbnTaken();
        }
    }

    /** Copies sold and active are not changed here. */
    @Transactional
    public BookResponse update(Long id, BookInput input) {
        Book book = activeBook(id);
        if (books.existsByIsbnAndIdNot(input.isbn(), id)) {
            throw isbnTaken();
        }
        apply(book, input);
        return BookResponse.from(book);
    }

    /** The book is hidden, not deleted, so old orders that point to it keep working. */
    @Transactional
    public void delete(Long id) {
        activeBook(id).setActive(false);
    }

    private Book activeBook(Long id) {
        return books.findByIdAndActiveTrue(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "No book with this id."));
    }

    private void apply(Book book, BookInput input) {
        Brand brand = brands.findById(input.brandId())
                .orElseThrow(() -> badRequest("brandId does not exist."));
        Set<Long> ids = new HashSet<>(input.categoryIds());
        if (ids.size() != input.categoryIds().size()) {
            throw badRequest("categoryIds must not contain the same id twice.");
        }
        List<Category> found = categories.findAllById(ids);
        if (found.size() != ids.size()) {
            throw badRequest("A value in categoryIds does not exist.");
        }
        book.setIsbn(input.isbn());
        book.setTitle(input.title().trim());
        book.setAuthor(input.author().trim());
        book.setDescription(input.description().trim());
        book.setBrand(brand);
        book.setCategories(new LinkedHashSet<>(found));
        book.setLanguage(input.language().trim());
        book.setFormat(input.format());
        book.setPrice(input.price());
        book.setStock(input.stock());
        book.setDeliveryDays(input.deliveryDays());
        book.setLaunchDate(input.launchDate());
    }

    /** Ties are always broken by id, so the order is the same on every call. */
    private Sort sortFor(String sort) {
        String value = sort == null ? "launch_date_desc" : sort;
        Sort.Order order = switch (value) {
            case "launch_date_desc" -> Sort.Order.desc("launchDate");
            case "price_asc" -> Sort.Order.asc("price");
            case "price_desc" -> Sort.Order.desc("price");
            case "title_asc" -> Sort.Order.asc("title");
            case "title_desc" -> Sort.Order.desc("title");
            case "copies_sold_desc" -> Sort.Order.desc("copiesSold");
            default -> throw badRequest("sort is not valid.");
        };
        return Sort.by(order, Sort.Order.asc("id"));
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    private static ApiException isbnTaken() {
        return new ApiException(HttpStatus.CONFLICT, "ISBN_ALREADY_EXISTS", "Another book already has this ISBN.");
    }
}
