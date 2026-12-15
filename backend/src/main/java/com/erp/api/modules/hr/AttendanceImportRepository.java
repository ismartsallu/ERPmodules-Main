package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AttendanceImportRepository extends JpaRepository<AttendanceImport, Long> {
    List<AttendanceImport> findTop50ByOrderByIdDesc();
}
