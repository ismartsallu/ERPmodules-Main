package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface AttendancePunchRepository extends JpaRepository<AttendancePunch, Long> {
    List<AttendancePunch> findByEmployeeIdInAndPunchAtBetweenOrderByPunchAtAsc(Collection<Long> empIds, Instant from, Instant to);
    List<AttendancePunch> findByEmployeeIdInAndPunchAtBetweenOrderByPunchAtDesc(Collection<Long> empIds, Instant from, Instant to);
    boolean existsByEmployeeIdAndPunchAtAfter(long employeeId, Instant after);
    boolean existsByEmployeeIdAndPunchAt(long employeeId, Instant punchAt);
}
