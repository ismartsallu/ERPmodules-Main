package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface FinalSettlementRepository extends JpaRepository<FinalSettlement, Long> {
    List<FinalSettlement> findAllByOrderByIdDesc();
    List<FinalSettlement> findByStatusNot(SettlementStatus status);
    boolean existsByEmployeeIdAndStatusNot(long employeeId, SettlementStatus status);
    Optional<FinalSettlement> findByNumber(String number);
}
