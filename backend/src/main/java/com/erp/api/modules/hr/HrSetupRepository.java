package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface HrSetupRepository extends JpaRepository<HrSetup, Long> {
    Optional<HrSetup> findByLegalEntityId(long legalEntityId);
    List<HrSetup> findAllByOrderByIdAsc();
}
