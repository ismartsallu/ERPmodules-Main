package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface PhysicalInventoryRepository extends JpaRepository<PhysicalInventory, Long> {
    List<PhysicalInventory> findByOrgIdOrderByIdDesc(long orgId);
    List<PhysicalInventory> findByOrgIdInOrderByIdDesc(Collection<Long> orgIds);
    List<PhysicalInventory> findByOrgIdAndStatus(long orgId, PhysicalInventoryStatus status);
}
