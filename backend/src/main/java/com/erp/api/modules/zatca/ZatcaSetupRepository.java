package com.erp.api.modules.zatca;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ZatcaSetupRepository extends JpaRepository<ZatcaSetup, Long> {
    Optional<ZatcaSetup> findByLegalEntityId(long legalEntityId);
    boolean existsByLegalEntityId(long legalEntityId);
}
