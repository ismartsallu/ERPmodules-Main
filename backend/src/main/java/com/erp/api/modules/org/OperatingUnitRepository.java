package com.erp.api.modules.org;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OperatingUnitRepository extends JpaRepository<OperatingUnit, Long> {
    List<OperatingUnit> findAllByOrderByIdAsc();
    Optional<OperatingUnit> findByCode(String code);
}
