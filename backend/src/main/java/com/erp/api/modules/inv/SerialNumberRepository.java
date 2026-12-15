package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface SerialNumberRepository extends JpaRepository<SerialNumber, Long> {
    List<SerialNumber> findByItemIdAndSerialIn(long itemId, Collection<String> serials);
    List<SerialNumber> findByItemIdOrderBySerialAsc(long itemId);
    List<SerialNumber> findByOrgIdAndStatusAndSubInventoryIdIn(long orgId, SerialStatus status, Collection<Long> subIds);
}
