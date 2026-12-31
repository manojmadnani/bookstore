package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Book;
import java.util.List;
import org.springframework.data.domain.Page;

/** A page of books. {@code page} starts at 1. */
public record BookPage(List<BookResponse> items, int page, int size, long totalItems, int totalPages) {

    public static BookPage from(Page<Book> page) {
        return new BookPage(page.getContent().stream().map(BookResponse::from).toList(),
                page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
