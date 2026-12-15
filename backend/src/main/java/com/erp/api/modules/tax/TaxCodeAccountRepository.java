package com.erp.api.modules.tax;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaxCodeAccountRepository extends JpaRepository<TaxCodeAccount, Long> {
    List<TaxCodeAccount> findByTaxCodeId(long taxCodeId);
    Optional<TaxCodeAccount> findByTaxCodeIdAndLedgerId(long taxCodeId, long ledgerId);
}
