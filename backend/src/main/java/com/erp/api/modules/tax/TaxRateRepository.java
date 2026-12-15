package com.erp.api.modules.tax;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface TaxRateRepository extends JpaRepository<TaxRate, Long> {
    List<TaxRate> findByTaxCodeIdOrderByEffectiveFromAsc(long taxCodeId);
    List<TaxRate> findAllByOrderByTaxCodeIdAscEffectiveFromAsc();
    boolean existsByTaxCodeIdAndEffectiveFrom(long taxCodeId, LocalDate effectiveFrom);
}
