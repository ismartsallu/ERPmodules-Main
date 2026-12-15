package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, Long> {
    List<LeaveType> findAllByOrderByCodeAsc();
    List<LeaveType> findByIsActiveTrueOrderByNameAsc();
    List<LeaveType> findByKind(LeaveKind kind);
    Optional<LeaveType> findByCode(String code);
}
