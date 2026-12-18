package com.bakery.inventory.repository;

import com.bakery.inventory.entity.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SupplierRepository extends JpaRepository<Supplier, Integer> {
    @Query("""
            SELECT s
            FROM Supplier s
            WHERE (:active IS NULL OR s.isActive = :active)
              AND (:name IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :name, '%')))
            """)
    Page<Supplier> search(@Param("active") Boolean active, @Param("name") String name, Pageable pageable);
}