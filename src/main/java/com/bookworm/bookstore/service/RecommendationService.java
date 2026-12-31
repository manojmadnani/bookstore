package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.BookPage;
import com.bookworm.bookstore.entity.Book;
import com.bookworm.bookstore.repository.BookRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RecommendationService {

    private final BookRepository books;

    public RecommendationService(BookRepository books) {
        this.books = books;
    }

    /**
     * Books in the categories of the caller's confirmed orders, without the books already bought. If there
     * are none (no history, or nothing left), the bestsellers that the caller has not bought.
     */
    public BookPage recommend(Long userId, int page, int size) {
        Pageable pageable = PageRequest.of(page - 1, size,
                Sort.by(Sort.Order.desc("copiesSold"), Sort.Order.asc("id")));
        Page<Book> result = books.findRecommended(userId, pageable);
        if (result.getTotalElements() == 0) {
            result = books.findNotBought(userId, pageable);
        }
        return BookPage.from(result);
    }
}
