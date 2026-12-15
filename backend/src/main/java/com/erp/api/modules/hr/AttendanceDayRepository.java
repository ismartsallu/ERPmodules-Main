package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AttendanceDayRepository extends JpaRepository<AttendanceDay, Long> {
    List<AttendanceDay> findByEmployeeIdInAndWorkDateBetweenOrderByWorkDateAsc(Collection<Long> empIds, LocalDate from, LocalDate to);
    List<AttendanceDay> findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(long empId, LocalDate from, LocalDate to);
    List<AttendanceDay> findByOvertimeMinutesGreaterThan(int min);
    List<AttendanceDay> findByPayrollRunId(long runId);
}
