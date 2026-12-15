package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItemOrgRepository extends JpaRepository<ItemOrg, Long> {
    List<ItemOrg> findByItemId(long itemId);
    List<ItemOrg> findByOrgId(long orgId);
    List<ItemOrg> findByOrgIdAndIsActiveTrue(long orgId);
    List<ItemOrg> findByOrgIdAndItemIdIn(long orgId, Collection<Long> itemIds);
    List<ItemOrg> findByOrgIdInAndItemIdIn(Collection<Long> orgIds, Collection<Long> itemIds);
    List<ItemOrg> findByOrgIdInAndIsActiveTrue(Collection<Long> orgIds);
    List<ItemOrg> findByOrgIdAndSerialControl(long orgId, SerialControl serialControl);
    List<ItemOrg> findByOrgIdAndLotControlledTrue(long orgId);
    Optional<ItemOrg> findByItemIdAndOrgId(long itemId, long orgId);
    Optional<ItemOrg> findByItemIdAndOrgIdAndIsActiveTrue(long itemId, long orgId);
    boolean existsByItemIdAndOrgId(long itemId, long orgId);
    boolean existsByItemIdAndOrgIdAndIsActiveTrue(long itemId, long orgId);
}
