package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bookworm.bookstore.dto.BookInput;
import com.bookworm.bookstore.entity.Book;
import com.bookworm.bookstore.entity.BookFormat;
import com.bookworm.bookstore.entity.Brand;
import com.bookworm.bookstore.entity.Category;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.BookRepository;
import com.bookworm.bookstore.repository.BrandRepository;
import com.bookworm.bookstore.repository.CategoryRepository;
import com.bookworm.bookstore.service.BookService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

/**
 * The exact moment of the ISBN race, without threads: the "already exists" check says no, and then the database
 * unique key refuses the insert because the other request got there first. The answer must be 409, not 500.
 */
class BookServiceIsbnRaceTest {

    @Test
    void whenTheDatabaseRefusesADuplicateIsbnAfterTheCheckPassedTheAnswerIsAConflict() {
        BookRepository books = mock(BookRepository.class);
        BrandRepository brands = mock(BrandRepository.class);
        CategoryRepository categories = mock(CategoryRepository.class);
        Category category = mock(Category.class);
        when(category.getId()).thenReturn(1L);
        when(books.existsByIsbn("9781234567890")).thenReturn(false);
        when(brands.findById(1L)).thenReturn(Optional.of(mock(Brand.class)));
        when(categories.findAllById(any())).thenReturn(List.of(category));
        when(books.saveAndFlush(any(Book.class))).thenThrow(new DataIntegrityViolationException("uq_books_isbn"));
        BookService service = new BookService(books, brands, categories);
        BookInput input = new BookInput("9781234567890", "Title", "Author", "Description", 1L, List.of(1L),
                "English", BookFormat.PAPERBACK, new BigDecimal("100.00"), 5, 2, LocalDate.of(2026, 1, 1));

        assertThatThrownBy(() -> service.create(input)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getCode()).isEqualTo("ISBN_ALREADY_EXISTS");
        });
    }
}
