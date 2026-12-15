package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SubInventoryRepository extends JpaRepository<SubInventory, Long> {
    List<SubInventory> findByOrgIdOrderByCodeAsc(long orgId);
    List<SubInventory> findByOrgId(long orgId);
    List<SubInventory> findByOrgIdAndIsActiveTrueOrderByIdAsc(long orgId);
    List<SubInventory> findByOrgIdAndQuantityTrackedTrue(long orgId);
    List<SubInventory> findByOrgIdIn(Collection<Long> orgIds);
    Optional<SubInventory> findByIdAndOrgId(long id, long orgId);
    Optional<SubInventory> findByIdAndOrgIdAndIsActiveTrue(long id, long orgId);
    boolean existsByIdAndOrgId(long id, long orgId);
    boolean existsByIdAndOrgIdAndIsActiveTrue(long id, long orgId);
}
