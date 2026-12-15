package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LocatorRepository extends JpaRepository<Locator, Long> {
    List<Locator> findBySubInventoryIdOrderByCodeAsc(long subInventoryId);
    List<Locator> findByOrgId(long orgId);
    Optional<Locator> findByIdAndSubInventoryId(long id, long subInventoryId);
    boolean existsBySubInventoryIdAndIsActiveTrue(long subInventoryId);
    boolean existsByIdAndSubInventoryId(long id, long subInventoryId);
    boolean existsByIdAndSubInventoryIdAndIsActiveTrue(long id, long subInventoryId);
    boolean existsByIdAndOrgIdAndSubInventoryIdAndIsActiveTrue(long id, long orgId, long subInventoryId);
}
