package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SalaryComponentRepository extends JpaRepository<SalaryComponent, Long> {
    List<SalaryComponent> findAllByOrderBySeqAscCodeAsc();
    List<SalaryComponent> findByIdInAndEosbApplicableTrue(Collection<Long> ids);
    Optional<SalaryComponent> findByCode(String code);
}
