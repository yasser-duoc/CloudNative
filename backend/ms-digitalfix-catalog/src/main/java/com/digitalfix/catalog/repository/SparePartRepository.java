package com.digitalfix.catalog.repository;

import com.digitalfix.catalog.domain.SparePart;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SparePartRepository extends JpaRepository<SparePart, Long> {

    List<SparePart> findByActiveTrue();

    Optional<SparePart> findBySku(String sku);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update SparePart part
            set part.stock = part.stock - :quantity
            where part.id = :id and part.active = true and part.stock >= :quantity
            """)
    int consumeStock(@Param("id") Long id, @Param("quantity") int quantity);
}
