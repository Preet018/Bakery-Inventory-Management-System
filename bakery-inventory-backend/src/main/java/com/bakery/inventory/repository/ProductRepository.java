package com.bakery.inventory.repository;

import com.bakery.inventory.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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
            """)
    Page<Product> search(@Param("categoryId") Integer categoryId,
                         @Param("active") Boolean active,
                         @Param("name") String name,
                         Pageable pageable);
}