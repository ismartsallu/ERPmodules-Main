package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findByOrgIdAndItemIdAndStatus(long orgId, long itemId, ReservationStatus status);
    List<Reservation> findByOrgIdAndStatusAndItemIdIn(long orgId, ReservationStatus status, Collection<Long> itemIds);
    List<Reservation> findByOrgIdOrderByIdDesc(long orgId);
    List<Reservation> findByOrgIdAndStatus(long orgId, ReservationStatus status);
    List<Reservation> findByOrgIdInAndStatus(Collection<Long> orgIds, ReservationStatus status);
    List<Reservation> findByIdInAndStatus(Collection<Long> ids, ReservationStatus status);
    List<Reservation> findByDemandSourceTypeAndDemandSourceIdAndStatus(String demandSourceType, long demandSourceId, ReservationStatus status);
}
