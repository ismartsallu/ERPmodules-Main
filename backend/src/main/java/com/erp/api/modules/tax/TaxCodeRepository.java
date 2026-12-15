package com.erp.api.modules.tax;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaxCodeRepository extends JpaRepository<TaxCode, Long> {
    Optional<TaxCode> findByCode(String code);
    Optional<TaxCode> findByCodeAndIsActiveTrue(String code);
    List<TaxCode> findByCodeIn(Collection<String> codes);
    List<TaxCode> findAllByOrderByCodeAsc();
}
