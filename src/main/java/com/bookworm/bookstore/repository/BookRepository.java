package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.Book;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookRepository extends JpaRepository<Book, Long>, JpaSpecificationExecutor<Book> {

    /** The ids of the books in the caller's confirmed orders. */
    String BOUGHT = "select oi.book.id from OrderItem oi where oi.order.user.id = :userId "
            + "and oi.order.status = com.bookworm.bookstore.entity.OrderStatus.CONFIRMED";

    /**
     * One conditional update: it changes the row only if the book is active and has enough stock, so stock
     * never goes below zero even when two payments run at the same time (the second one waits for the row
     * lock and then sees the new stock). Returns the number of rows changed: 1, or 0 if it was refused.
     */
    @Modifying(flushAutomatically = true)
    @Query("update Book b set b.stock = b.stock - :quantity, b.copiesSold = b.copiesSold + :quantity "
            + "where b.id = :id and b.active = true and b.stock >= :quantity")
    int reduceStock(@Param("id") Long id, @Param("quantity") int quantity);

    /** Gives the copies back after a cancel. A hidden book gets its stock back too. */
    @Modifying(flushAutomatically = true)
    @Query("update Book b set b.stock = b.stock + :quantity, b.copiesSold = b.copiesSold - :quantity "
            + "where b.id = :id")
    int restoreStock(@Param("id") Long id, @Param("quantity") int quantity);

    /** Read straight from the database, not from the persistence context. */
    @Query("select b.stock from Book b where b.id = :id")
    int currentStock(@Param("id") Long id);

    @Query("select b.active from Book b where b.id = :id")
    boolean isActive(@Param("id") Long id);

    /** Active books in the categories of the caller's confirmed orders, without the books already bought. */
    @Query(value = "select distinct b from Book b join b.categories c where b.active = true "
            + "and c.id in (select c2.id from OrderItem oi join oi.book ob join ob.categories c2 "
            + "where oi.order.user.id = :userId "
            + "and oi.order.status = com.bookworm.bookstore.entity.OrderStatus.CONFIRMED) "
            + "and b.id not in (" + BOUGHT + ")",
            countQuery = "select count(distinct b) from Book b join b.categories c where b.active = true "
                    + "and c.id in (select c2.id from OrderItem oi join oi.book ob join ob.categories c2 "
                    + "where oi.order.user.id = :userId "
                    + "and oi.order.status = com.bookworm.bookstore.entity.OrderStatus.CONFIRMED) "
                    + "and b.id not in (" + BOUGHT + ")")
    Page<Book> findRecommended(@Param("userId") Long userId, Pageable pageable);

    /** Active books the caller has not bought. The sort comes from the pageable. */
    @Query(value = "select b from Book b where b.active = true and b.id not in (" + BOUGHT + ")",
            countQuery = "select count(b) from Book b where b.active = true and b.id not in (" + BOUGHT + ")")
    Page<Book> findNotBought(@Param("userId") Long userId, Pageable pageable);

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
