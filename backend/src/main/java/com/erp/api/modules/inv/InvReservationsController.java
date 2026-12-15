package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvReservationsController {
    private final ReservationService svc;
    private final ReservationRepository resRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final AccessService access;

    public InvReservationsController(ReservationService svc, ReservationRepository resRepo,
                                     OnHandBalanceRepository onHandRepo, AccessService access) {
        this.svc = svc;
        this.resRepo = resRepo;
        this.onHandRepo = onHandRepo;
        this.access = access;
    }

    public record ReservationInput(
            long orgId, long itemId, Long subInventoryId, Long locatorId, @Size(max = 80) String lotNumber,
            @NotNull @DecimalMin("0.0001") BigDecimal quantity, Long demandSourceId, LocalDate needByDate) {}

    @GetMapping("/reservations")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> list(@RequestParam long orgId, @RequestParam(required = false) Long itemId,
                                          @RequestParam(required = false) String status) {
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
        return resRepo.findByOrgIdOrderByIdDesc(orgId).stream()
                .filter(r -> itemId == null || r.getItemId() == itemId)
                .filter(r -> status == null || r.getStatus().name().equals(status))
                .limit(500)
                .map(ReservationService::dto)
                .toList();
    }

    @PostMapping("/reservations")
    @RequirePermission(InvPerm.RESERVE)
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody ReservationInput i) {
        access.ensure(InvPerm.RESERVE, ScopeType.InventoryOrg, i.orgId());
        Reservation r = svc.create(i.orgId(), i.itemId(), i.subInventoryId(), i.locatorId(), i.lotNumber(),
                i.quantity(), "MANUAL", i.demandSourceId() == null ? 0L : i.demandSourceId(), null, i.needByDate());
        return ResponseEntity.created(URI.create("/api/inv/reservations/" + r.getId())).body(ReservationService.dto(r));
    }

    @PostMapping("/reservations/{id}/cancel")
    @RequirePermission(InvPerm.RESERVE)
    public Map<String, Object> cancel(@PathVariable long id) {
        Reservation existing = resRepo.findById(id).orElseThrow(NotFoundException::new);
        access.ensure(InvPerm.RESERVE, ScopeType.InventoryOrg, existing.getOrgId());
        return ReservationService.dto(svc.cancel(id));
    }

    @GetMapping("/items/{id}/availability")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> availability(@PathVariable long id, @RequestParam long orgId) {
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
        List<OnHandBalance> rows = onHandRepo.findByOrgIdAndItemId(orgId, id).stream()
                .filter(b -> b.getQuantity().compareTo(BigDecimal.ZERO) != 0)
                .sorted(Comparator.comparingLong(OnHandBalance::getSubInventoryId)
                        .thenComparingLong(OnHandBalance::getLocatorId)
                        .thenComparing(OnHandBalance::getLotNumber))
                .toList();
        List<Reservation> open = svc.open(orgId, id);
        List<Map<String, Object>> lines = rows.stream().map(b -> {
            BigDecimal reserved = open.stream()
                    .filter(r -> (r.getSubInventoryId() == null || r.getSubInventoryId() == b.getSubInventoryId())
                            && (r.getLocatorId() == null || r.getLocatorId() == b.getLocatorId())
                            && (r.getLotNumber() == null || Objects.equals(r.getLotNumber(), b.getLotNumber())))
                    .map(Reservation::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("subInventoryId", b.getSubInventoryId());
            m.put("locatorId", b.getLocatorId());
            m.put("lotNumber", b.getLotNumber());
            m.put("onHand", b.getQuantity());
            m.put("reserved", reserved);
            m.put("available", b.getQuantity().subtract(reserved));
            return m;
        }).toList();
        BigDecimal onHand = rows.stream().map(OnHandBalance::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal reservedAll = open.stream().map(Reservation::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("itemId", id);
        out.put("orgId", orgId);
        out.put("onHand", onHand);
        out.put("reserved", reservedAll);
        out.put("available", onHand.subtract(reservedAll));
        out.put("rows", lines);
        return out;
    }
}
