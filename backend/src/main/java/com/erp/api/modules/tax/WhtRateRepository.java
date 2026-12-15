package com.erp.api.modules.tax;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface WhtRateRepository extends JpaRepository<WhtRate, Long> {
    List<WhtRate> findByServiceTypeAndResidency(String serviceType, Residency residency);
    List<WhtRate> findAllByOrderByServiceTypeAscResidencyAscEffectiveFromAsc();
    boolean existsByServiceTypeAndResidencyAndEffectiveFrom(String serviceType, Residency residency, LocalDate effectiveFrom);
}
