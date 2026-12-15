package com.erp.api.modules.org;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LedgerRepository extends JpaRepository<Ledger, Long> {
    List<Ledger> findAllByOrderByIdAsc();
    List<Ledger> findByLegalEntityIdIn(List<Long> legalEntityIds);
    Optional<Ledger> findByName(String name);
}
