package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.BookFormat;
import java.math.BigDecimal;

/** The optional filters of GET /books. A null value means "no filter". */
public record BookSearch(String q, Long categoryId, Long brandId, String language, BookFormat format,
        BigDecimal minPrice, BigDecimal maxPrice, String sort) {
}
