package com.erp.api.modules.org;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, Long> {
    @Query("SELECT r FROM ExchangeRate r WHERE (:from IS NULL OR r.fromCurrency = :from) AND (:to IS NULL OR r.toCurrency = :to) ORDER BY r.rateDate DESC")
    List<ExchangeRate> search(@Param("from") String from, @Param("to") String to, Pageable pageable);
}
