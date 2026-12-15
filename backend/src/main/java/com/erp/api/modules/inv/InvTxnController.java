package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvTxnController {
    private static final Set<String> ALLOWED = Set.of(
            "MISC_RECEIPT", "MISC_ISSUE", "SUBINV_TRANSFER", "DIRECT_ORG_TRANSFER", "INTERORG_SHIP", "INTERORG_RECEIPT");

    private final InventoryEngine engine;
    private final AccessService access;
    private final MaterialTransactionRepository matTxnRepo;
    private final InventoryOrgRepository orgRepo;
    private final ItemCostRepository costRepo;
    private final CostingHelper costing;

    public InvTxnController(InventoryEngine engine, AccessService access, MaterialTransactionRepository matTxnRepo,
                            InventoryOrgRepository orgRepo, ItemCostRepository costRepo, CostingHelper costing) {
        this.engine = engine;
        this.access = access;
        this.matTxnRepo = matTxnRepo;
        this.orgRepo = orgRepo;
        this.costRepo = costRepo;
        this.costing = costing;
    }

    public record CostUpdateInput(long orgId, long itemId, @NotNull @DecimalMin("0") @DecimalMax("1000000000000") BigDecimal newUnitCost,
                                  @NotNull LocalDate date, @Size(max = 240) String reference) {}

    @PostMapping("/transactions")
    @RequirePermission(InvPerm.TRANSACT)
    public List<MaterialTransaction> createTransaction(@RequestBody InventoryEngine.TxnRequest q) {
        if (!ALLOWED.contains(q.transactionTypeCode())) {
            throw new DomainException("Transaction type " + q.transactionTypeCode() + " cannot be entered here.");
        }
        access.ensure(InvPerm.TRANSACT, ScopeType.InventoryOrg, q.orgId());
        if (q.transferOrgId() != null) access.ensure(InvPerm.TRANSACT, ScopeType.InventoryOrg, q.transferOrgId());
        return engine.process(q);
    }

    @PostMapping("/cost-updates")
    @RequirePermission(InvPerm.COST_UPDATE)
    public List<MaterialTransaction> updateCost(@Valid @RequestBody CostUpdateInput i) {
        access.ensure(InvPerm.COST_UPDATE, ScopeType.InventoryOrg, i.orgId());
        return engine.process(new InventoryEngine.TxnRequest(
                i.orgId(), "AVG_COST_UPDATE", i.date(), i.itemId(), BigDecimal.ZERO, null, 0L, null,
                null, null, null, null, null, i.newUnitCost(), null, null, i.reference(),
                null, null, null, null));
    }

    @GetMapping("/shipments")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> shipments(@RequestParam long orgId) {
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
        List<MaterialTransaction> ships = matTxnRepo
                .findByShipmentNumberIsNotNullAndActionAndOrgIdOrShipmentNumberIsNotNullAndActionAndTransferOrgId(
                        TxnAction.OrgTransferShip, orgId, TxnAction.OrgTransferShip, orgId);
        Set<String> nums = new HashSet<>();
        ships.forEach(s -> { if (s.getShipmentNumber() != null) nums.add(s.getShipmentNumber()); });
        List<MaterialTransaction> recvs = nums.isEmpty() ? List.of() : matTxnRepo.findByShipmentNumberInAndAction(nums, TxnAction.OrgTransferReceive);
        record Key(String shp, long itemId, long from, Long to) {}
        Map<Key, List<MaterialTransaction>> grouped = new LinkedHashMap<>();
        for (MaterialTransaction t : ships) {
            grouped.computeIfAbsent(new Key(t.getShipmentNumber(), t.getItemId(), t.getOrgId(), t.getTransferOrgId()), k -> new ArrayList<>()).add(t);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (var e : grouped.entrySet()) {
            Key k = e.getKey();
            BigDecimal shippedQty = e.getValue().stream().map(t -> t.getQuantity().negate()).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal receivedQty = recvs.stream()
                    .filter(t -> Objects.equals(t.getShipmentNumber(), k.shp()) && t.getItemId() == k.itemId() && Objects.equals(t.getOrgId(), k.to()))
                    .map(MaterialTransaction::getQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal rem = shippedQty.subtract(receivedQty);
            if (rem.compareTo(BigDecimal.ZERO) <= 0) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("shipmentNumber", k.shp());
            m.put("itemId", k.itemId());
            m.put("fromOrgId", k.from());
            m.put("toOrgId", k.to());
            m.put("shipped", shippedQty);
            m.put("received", receivedQty);
            m.put("remaining", rem);
            m.put("unitCost", e.getValue().getFirst().getUnitCost());
            m.put("shipDate", e.getValue().stream().map(MaterialTransaction::getTransactionDate).min(LocalDate::compareTo).orElse(null));
            out.add(m);
        }
        out.sort(Comparator.comparing(m -> (String) m.get("shipmentNumber")));
        return out;
    }

    @GetMapping("/items/{id}/cost")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> itemCost(@PathVariable long id, @RequestParam long orgId) {
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
        InventoryOrg org = orgRepo.findById(orgId).orElseThrow(() -> new DomainException("Inventory organisation not found."));
        String pool = CostingHelper.pool(org);
        ItemCost c = costRepo.findById(new ItemCostId(pool, id)).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("itemId", id);
        m.put("orgId", orgId);
        m.put("costPool", pool);
        m.put("unitCost", c != null ? c.getUnitCost() : BigDecimal.ZERO);
        m.put("updatedAt", c != null ? c.getUpdatedAt() : null);
        m.put("onHand", costing.poolQty(pool, id));
        return m;
    }
}
