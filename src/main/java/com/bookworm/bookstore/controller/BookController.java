package com.bookworm.bookstore.controller;

import com.bookworm.bookstore.dto.BookInput;
import com.bookworm.bookstore.dto.BookPage;
import com.bookworm.bookstore.dto.BookResponse;
import com.bookworm.bookstore.dto.BookSearch;
import com.bookworm.bookstore.entity.BookFormat;
import com.bookworm.bookstore.service.BookService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reading is open to everyone. Create, change and remove need the ADMIN role (see SecurityConfig). */
@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    @SecurityRequirements
    public BookPage search(
            @RequestParam(required = false) @Size(min = 1, max = 100) String q,
            @RequestParam(required = false) @Min(1) Long categoryId,
            @RequestParam(required = false) @Min(1) Long brandId,
            @RequestParam(required = false) @Size(max = 50) String language,
            @RequestParam(required = false) BookFormat format,
            @RequestParam(required = false) @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal maxPrice,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return bookService.search(
                new BookSearch(q, categoryId, brandId, language, format, minPrice, maxPrice, sort), page, size);
    }

    @PostMapping
    public ResponseEntity<BookResponse> create(@Valid @RequestBody BookInput input) {
        BookResponse created = bookService.create(input);
        return ResponseEntity.created(URI.create("/api/books/" + created.id())).body(created);
    }

    @GetMapping("/bestsellers")
    @SecurityRequirements
    public BookPage bestsellers(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return bookService.bestsellers(page, size);
    }

    @GetMapping("/new-launches")
    @SecurityRequirements
    public BookPage newLaunches(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return bookService.newLaunches(page, size);
    }

    @GetMapping("/{id}")
    @SecurityRequirements
    public BookResponse get(@PathVariable @Min(1) Long id) {
        return bookService.get(id);
    }

    @PutMapping("/{id}")
    public BookResponse update(@PathVariable @Min(1) Long id, @Valid @RequestBody BookInput input) {
        return bookService.update(id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable @Min(1) Long id) {
        bookService.delete(id);
    }

    @GetMapping("/{id}/related")
    @SecurityRequirements
    public BookPage related(@PathVariable @Min(1) Long id,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return bookService.related(id, page, size);
    }
}
