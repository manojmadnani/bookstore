package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.Book;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {

    Optional<Book> findByIdAndActiveTrue(Long id);

    Page<Book> findByActiveTrue(Pageable pageable);

    boolean existsByIsbn(String isbn);

    boolean existsByIsbnAndIdNot(String isbn, Long id);

    /** Active books that share at least one of the categories, without the book itself. Each book once. */
    @Query(value = "select distinct b from Book b join b.categories c "
            + "where b.active = true and b.id <> :bookId and c.id in :categoryIds",
            countQuery = "select count(distinct b) from Book b join b.categories c "
                    + "where b.active = true and b.id <> :bookId and c.id in :categoryIds")
    Page<Book> findRelated(@Param("bookId") Long bookId, @Param("categoryIds") Collection<Long> categoryIds,
            Pageable pageable);
}
