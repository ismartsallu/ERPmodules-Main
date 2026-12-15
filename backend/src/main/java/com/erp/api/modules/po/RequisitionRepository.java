package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RequisitionRepository extends JpaRepository<Requisition, Long> {
    Optional<Requisition> findByNumber(String number);
}
