package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
    List<LeaveRequest> findAllByOrderByIdDesc();
    List<LeaveRequest> findByEmployeeIdOrderByIdDesc(long employeeId);
    List<LeaveRequest> findByEmployeeIdIn(Collection<Long> employeeIds);
    List<LeaveRequest> findByAdvancePaidRunId(long runId);
    Optional<LeaveRequest> findByIdAndEmployeeId(long id, long employeeId);
}
