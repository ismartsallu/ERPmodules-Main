package com.erp.api.modules.inv;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OnHandBalanceRepository extends JpaRepository<OnHandBalance, OnHandBalanceId> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OnHandBalance o where o.orgId = :orgId and o.itemId = :itemId and o.subInventoryId = :subId and o.locatorId = :locId and o.lotNumber = :lot")
    Optional<OnHandBalance> lockKey(@Param("orgId") long orgId, @Param("itemId") long itemId,
                                    @Param("subId") long subId, @Param("locId") long locId, @Param("lot") String lot);

    List<OnHandBalance> findByOrgIdAndItemId(long orgId, long itemId);
    List<OnHandBalance> findByOrgIdAndItemIdIn(long orgId, Collection<Long> itemIds);
    List<OnHandBalance> findByItemIdAndOrgIdIn(long itemId, Collection<Long> orgIds);
    List<OnHandBalance> findByOrgIdIn(Collection<Long> orgIds);
    List<OnHandBalance> findByOrgId(long orgId);
}
