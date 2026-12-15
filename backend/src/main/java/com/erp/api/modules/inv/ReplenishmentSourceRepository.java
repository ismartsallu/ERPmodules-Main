package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReplenishmentSourceRepository extends JpaRepository<ReplenishmentSource, Long> {
    List<ReplenishmentSource> findByOrgIdOrderByIdAsc(long orgId);
    List<ReplenishmentSource> findByOrgIdAndIsActiveTrue(long orgId);
    boolean existsByOrgIdAndSubInventoryIdAndItemIdAndIdNot(long orgId, Long subInventoryId, Long itemId, long id);
}
