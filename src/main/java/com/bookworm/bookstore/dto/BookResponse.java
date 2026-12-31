package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Book;
import com.bookworm.bookstore.entity.BookFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

public record BookResponse(Long id, String isbn, String title, String author, String description,
        BrandResponse brand, List<CategoryResponse> categories, String language, BookFormat format,
        BigDecimal price, int stock, int copiesSold, int deliveryDays, LocalDate estimatedDeliveryDate,
        LocalDate launchDate) {

    public static BookResponse from(Book book) {
        return new BookResponse(book.getId(), book.getIsbn(), book.getTitle(), book.getAuthor(),
                book.getDescription(), BrandResponse.from(book.getBrand()),
                book.getCategories().stream()
                        .sorted(Comparator.comparing(c -> c.getName()))
                        .map(CategoryResponse::from).toList(),
                book.getLanguage(), book.getFormat(), book.getPrice(), book.getStock(), book.getCopiesSold(),
                book.getDeliveryDays(), LocalDate.now().plusDays(book.getDeliveryDays()), book.getLaunchDate());
    }
}
