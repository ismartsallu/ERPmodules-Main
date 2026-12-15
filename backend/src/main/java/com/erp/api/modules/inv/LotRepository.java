package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LotRepository extends JpaRepository<Lot, Long> {
    Optional<Lot> findByOrgIdAndItemIdAndLotNumber(long orgId, long itemId, String lotNumber);
    List<Lot> findByOrgIdAndItemId(long orgId, long itemId);
    List<Lot> findByOrgId(long orgId);
}
