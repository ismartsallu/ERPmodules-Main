package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface QuoteLineRepository extends JpaRepository<QuoteLine, Long> {
    List<QuoteLine> findByQuoteIdIn(Collection<Long> quoteIds);
    List<QuoteLine> findByQuoteIdOrderByIdAsc(long quoteId);
}
