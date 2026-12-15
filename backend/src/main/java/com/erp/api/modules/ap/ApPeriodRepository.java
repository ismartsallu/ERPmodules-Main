package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApPeriodRepository extends JpaRepository<ApPeriod, ApPeriodId> {
    boolean existsByLedgerId(long ledgerId);
    List<ApPeriod> findByLedgerId(long ledgerId);
    boolean existsByLedgerIdAndPeriodIdAndStatus(long ledgerId, long periodId, ApPeriodStatus status);
}
