package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface LeaveEntryRepository extends JpaRepository<LeaveEntry, Long> {
    List<LeaveEntry> findByEmployeeIdOrderByDateDescIdDesc(long employeeId);
    List<LeaveEntry> findByEmployeeIdAndLeaveTypeId(long employeeId, long leaveTypeId);
    List<LeaveEntry> findByDateLessThanEqual(LocalDate asOf);
    List<LeaveEntry> findByLeaveRequestIdAndKind(long requestId, LeaveEntryKind kind);
    boolean existsByLeaveRequestIdAndKind(long requestId, LeaveEntryKind kind);
    List<LeaveEntry> findByKindAndDateBetween(LeaveEntryKind kind, LocalDate from, LocalDate to);
    List<LeaveEntry> findByLeaveTypeIdAndDateLessThanEqual(long typeId, LocalDate end);
    List<LeaveEntry> findByLeaveTypeIdAndKindAndReference(long typeId, LeaveEntryKind kind, String ref);
}
