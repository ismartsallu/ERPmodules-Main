package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SupplierChangeRequestRepository extends JpaRepository<SupplierChangeRequest, Long> {
    List<SupplierChangeRequest> findBySupplierIdOrderByIdDesc(long supplierId);
    List<SupplierChangeRequest> findBySupplierIdAndStatus(long supplierId, ChangeRequestStatus status);
}
