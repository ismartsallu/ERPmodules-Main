package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PhysicalTagRepository extends JpaRepository<PhysicalTag, Long> {
    List<PhysicalTag> findByPhysicalInventoryIdOrderByTagNumberAsc(long physicalInventoryId);
    List<PhysicalTag> findByPhysicalInventoryId(long physicalInventoryId);
    List<PhysicalTag> findByPhysicalInventoryIdIn(Collection<Long> physicalInventoryIds);
    Optional<PhysicalTag> findByIdAndPhysicalInventoryId(long id, long physicalInventoryId);
    Optional<PhysicalTag> findByPhysicalInventoryIdAndTagNumber(long physicalInventoryId, String tagNumber);
    long countByPhysicalInventoryId(long physicalInventoryId);
}
