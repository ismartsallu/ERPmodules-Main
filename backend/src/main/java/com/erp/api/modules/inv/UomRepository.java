package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UomRepository extends JpaRepository<Uom, Long> {
    List<Uom> findAllByOrderByCodeAsc();
    List<Uom> findByClassIdOrderByCodeAsc(long classId);
    List<Uom> findByIsActiveTrue();
    Optional<Uom> findByCode(String code);
    boolean existsByClassIdAndRateToBase(long classId, java.math.BigDecimal rateToBase);
    long countByIdIn(List<Long> ids);
}
