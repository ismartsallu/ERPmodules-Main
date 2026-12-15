package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PriceDiscountRepository extends JpaRepository<PriceDiscount, Long> {
    Optional<PriceDiscount> findByCode(String code);
    List<PriceDiscount> findAllByOrderByCodeAsc();
    List<PriceDiscount> findByIsActiveTrue();
}
