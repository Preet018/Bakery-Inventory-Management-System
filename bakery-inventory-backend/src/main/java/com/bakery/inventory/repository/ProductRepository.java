package com.bakery.inventory.repository;

import com.bakery.inventory.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;

@Repository
public interface ProductRepository extends JpaRepository<Product, Integer> {
    boolean existsByCategoryId(Integer categoryId);

    // A null filter matches everything, so one query serves the storefront and the admin list.
    @Query("""
            SELECT p
            FROM Product p
            WHERE (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:active IS NULL OR p.isActive = :active)
              AND (:name IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :name, '%')))
              AND (:text IS NULL
                   OR p.id = :textId
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(p.description) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(p.category.name) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(p.supplier.name) LIKE LOWER(CONCAT('%', :text, '%')))
            """)
    Page<Product> search(@Param("categoryId") Integer categoryId,
                         @Param("active") Boolean active,
                         @Param("name") String name,
                         @Param("text") String text,
                         @Param("textId") Integer textId,
                         Pageable pageable);

    /** Just the listed products, e.g. what is in a shopper's cart. */
    Page<Product> findByIdIn(Collection<Integer> ids, Pageable pageable);
}