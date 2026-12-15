package com.erp.api.modules.org;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LedgerPeriodStatusRepository extends JpaRepository<LedgerPeriodStatus, LedgerPeriodStatus.Pk> {
    List<LedgerPeriodStatus> findByLedgerId(long ledgerId);
    Optional<LedgerPeriodStatus> findByLedgerIdAndPeriodId(long ledgerId, long periodId);
}
