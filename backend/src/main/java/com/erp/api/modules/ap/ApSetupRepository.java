package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApSetupRepository extends JpaRepository<ApSetup, Long> {
    Optional<ApSetup> findByOperatingUnitId(long operatingUnitId);
    List<ApSetup> findByOperatingUnitIdIn(Collection<Long> operatingUnitIds);
}
