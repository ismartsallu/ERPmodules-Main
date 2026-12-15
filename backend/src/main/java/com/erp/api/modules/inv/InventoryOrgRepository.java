package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InventoryOrgRepository extends JpaRepository<InventoryOrg, Long> {
    List<InventoryOrg> findAllByOrderByCodeAsc();
    List<InventoryOrg> findByLegalEntityIdOrderByCodeAsc(long legalEntityId);
    List<InventoryOrg> findByLegalEntityIdAndIsActiveTrueOrderByCodeAsc(long legalEntityId);
    List<InventoryOrg> findByIsItemMasterTrueAndIsActiveTrue();
    List<InventoryOrg> findByLegalEntityIdAndIsItemMasterTrueAndIsActiveTrue(long legalEntityId);
    boolean existsByLegalEntityIdAndIsItemMasterTrueAndIdNot(long legalEntityId, long id);
    Optional<InventoryOrg> findByCode(String code);
    List<InventoryOrg> findByCostGroup(String costGroup);
    List<InventoryOrg> findByCostGroupIn(List<String> costGroups);
    List<InventoryOrg> findByIsActiveTrue();
}
