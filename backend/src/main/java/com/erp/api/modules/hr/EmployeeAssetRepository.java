package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EmployeeAssetRepository extends JpaRepository<EmployeeAsset, Long> {
    List<EmployeeAsset> findByEmployeeIdOrderByAssignedOnDesc(long employeeId);
    List<EmployeeAsset> findByEmployeeIdAndReturnedOnIsNull(long employeeId);
}
