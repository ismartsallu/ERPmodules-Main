package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArSetupRepository extends JpaRepository<ArSetup, Long> {
    Optional<ArSetup> findByOperatingUnitId(long operatingUnitId);
    List<ArSetup> findByOperatingUnitIdIn(Collection<Long> operatingUnitIds);
}
