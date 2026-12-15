package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SupplierSiteRepository extends JpaRepository<SupplierSite, Long> {
    List<SupplierSite> findBySupplierIdOrderByCodeAsc(long supplierId);
    Optional<SupplierSite> findBySupplierIdAndCodeAndOperatingUnitId(long supplierId, String code, long operatingUnitId);
    List<SupplierSite> findByIdIn(Collection<Long> ids);
}
