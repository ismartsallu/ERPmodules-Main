package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface QuoteRepository extends JpaRepository<Quote, Long> {
    List<Quote> findByRfqIdOrderByIdAsc(long rfqId);
    Optional<Quote> findByRfqIdAndSupplierId(long rfqId, long supplierId);
}
