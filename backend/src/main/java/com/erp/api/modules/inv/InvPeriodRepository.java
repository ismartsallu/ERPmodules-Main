package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InvPeriodRepository extends JpaRepository<InvPeriod, Long> {
    List<InvPeriod> findByOrgId(long orgId);
    Optional<InvPeriod> findByOrgIdAndPeriodId(long orgId, long periodId);
}
