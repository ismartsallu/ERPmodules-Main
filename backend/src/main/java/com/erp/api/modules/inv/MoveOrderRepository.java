package com.erp.api.modules.inv;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MoveOrderRepository extends JpaRepository<MoveOrder, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MoveOrder m where m.id = :id")
    Optional<MoveOrder> lockById(@Param("id") long id);

    List<MoveOrder> findByOrgIdOrderByIdDesc(long orgId);
    List<MoveOrder> findByOrgIdAndStatusIn(long orgId, Collection<MoveOrderStatus> statuses);
    List<MoveOrder> findByOrgIdInAndStatusIn(Collection<Long> orgIds, Collection<MoveOrderStatus> statuses);
}
