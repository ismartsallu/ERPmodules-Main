package com.erp.api.modules.inv;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class ReservationService {
    public static final Set<String> SOURCE_TYPES = Set.of("SO", "MOVE_ORDER", "MANUAL", "WIP");

    private final ReservationRepository resRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final ItemRepository itemRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;

    public ReservationService(ReservationRepository resRepo, OnHandBalanceRepository onHandRepo,
                              ItemRepository itemRepo, InventoryOrgRepository orgRepo, SubInventoryRepository subRepo) {
        this.resRepo = resRepo;
        this.onHandRepo = onHandRepo;
        this.itemRepo = itemRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
    }

    private static boolean overlaps(Reservation r, Long sub, Long loc, String lot) {
        return (r.getSubInventoryId() == null || sub == null || Objects.equals(r.getSubInventoryId(), sub))
                && (r.getLocatorId() == null || loc == null || Objects.equals(r.getLocatorId(), loc))
                && (r.getLotNumber() == null || lot == null || Objects.equals(r.getLotNumber(), lot));
    }

    public List<Reservation> open(long orgId, long itemId) {
        return resRepo.findByOrgIdAndItemIdAndStatus(orgId, itemId, ReservationStatus.Open);
    }

    public BigDecimal available(long orgId, long itemId, Long sub, Long loc, String lot) {
        BigDecimal onHand = onHandRepo.findByOrgIdAndItemId(orgId, itemId).stream()
                .filter(b -> sub == null || b.getSubInventoryId() == sub)
                .filter(b -> loc == null || b.getLocatorId() == loc)
                .filter(b -> lot == null || Objects.equals(b.getLotNumber(), lot))
                .map(OnHandBalance::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal reserved = open(orgId, itemId).stream()
                .filter(r -> overlaps(r, sub, loc, lot))
                .map(Reservation::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return onHand.subtract(reserved);
    }

    @Transactional
    public Reservation create(long orgId, long itemId, Long sub, Long loc, String lot, BigDecimal qty,
                              String sourceType, long sourceId, Long sourceLineId, LocalDate needBy) {
        if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) throw new DomainException("Reservation quantity must be positive.");
        String st = sourceType == null ? "" : sourceType.toUpperCase(Locale.ROOT);
        if (!SOURCE_TYPES.contains(st)) throw new DomainException("Demand source type must be one of " + String.join(", ", SOURCE_TYPES) + ".");
        if (loc != null && sub == null) throw new DomainException("A locator requires a sub-inventory.");
        itemRepo.lockById(itemId).orElseThrow(() -> new DomainException("Item not found."));
        if (!orgRepo.existsById(orgId)) throw new DomainException("Inventory organization not found.");
        if (sub != null && !subRepo.existsByIdAndOrgId(sub, orgId)) throw new DomainException("Sub-inventory does not belong to the organization.");

        BigDecimal avail = available(orgId, itemId, sub, loc, lot);
        if (avail.compareTo(qty) < 0) {
            throw new DomainException("Insufficient available stock: " + avail.stripTrailingZeros().toPlainString()
                    + " available, " + qty.stripTrailingZeros().toPlainString() + " requested.");
        }
        Reservation r = new Reservation();
        r.setOrgId(orgId);
        r.setItemId(itemId);
        r.setSubInventoryId(sub);
        r.setLocatorId(loc);
        r.setLotNumber(lot);
        r.setQuantity(qty);
        r.setDemandSourceType(st);
        r.setDemandSourceId(sourceId);
        r.setDemandSourceLineId(sourceLineId);
        r.setNeedByDate(needBy);
        return resRepo.save(r);
    }

    @Transactional
    public Reservation consume(long reservationId, BigDecimal qty) {
        Reservation r = resRepo.findById(reservationId).orElseThrow(() -> new DomainException("Reservation not found."));
        if (r.getStatus() != ReservationStatus.Open) throw new DomainException("Reservation is not open.");
        if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0 || qty.compareTo(r.getQuantity()) > 0) {
            throw new DomainException("Consume quantity must be between 0 and " + r.getQuantity().stripTrailingZeros().toPlainString() + ".");
        }
        r.setQuantity(r.getQuantity().subtract(qty));
        if (r.getQuantity().compareTo(BigDecimal.ZERO) == 0) r.setStatus(ReservationStatus.Consumed);
        return resRepo.save(r);
    }

    @Transactional
    public Reservation cancel(long reservationId) {
        Reservation r = resRepo.findById(reservationId).orElseThrow(() -> new DomainException("Reservation not found."));
        if (r.getStatus() != ReservationStatus.Open) throw new DomainException("Only open reservations can be cancelled.");
        r.setStatus(ReservationStatus.Cancelled);
        return resRepo.save(r);
    }

    public static Map<String, Object> dto(Reservation r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("orgId", r.getOrgId());
        m.put("itemId", r.getItemId());
        m.put("subInventoryId", r.getSubInventoryId());
        m.put("locatorId", r.getLocatorId());
        m.put("lotNumber", r.getLotNumber());
        m.put("quantity", r.getQuantity());
        m.put("demandSourceType", r.getDemandSourceType());
        m.put("demandSourceId", r.getDemandSourceId());
        m.put("demandSourceLineId", r.getDemandSourceLineId());
        m.put("needByDate", r.getNeedByDate());
        m.put("status", r.getStatus().name());
        return m;
    }
}
