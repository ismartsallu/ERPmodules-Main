package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ArPeriodRepository extends JpaRepository<ArPeriod, ArPeriodId> {
    boolean existsByLedgerId(long ledgerId);
    List<ArPeriod> findByLedgerId(long ledgerId);
    boolean existsByLedgerIdAndPeriodIdAndStatus(long ledgerId, long periodId, ArPeriodStatus status);
}
