package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvInquiryController {
    private final InvInquiryHelper inquiry;
    private final SerialNumberRepository serialRepo;
    private final MaterialTransactionRepository matTxnRepo;
    private final AccessService access;

    public InvInquiryController(InvInquiryHelper inquiry, SerialNumberRepository serialRepo,
                                MaterialTransactionRepository matTxnRepo, AccessService access) {
        this.inquiry = inquiry;
        this.serialRepo = serialRepo;
        this.matTxnRepo = matTxnRepo;
        this.access = access;
    }

    @GetMapping("/on-hand")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> onHand(
            @RequestParam long orgId,
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) Long subInventoryId,
            @RequestParam(required = false) Long locatorId,
            @RequestParam(required = false) String lot,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String groupBy) {
        InventoryOrg org = inquiry.org(orgId, InvPerm.VIEW);
        List<InvInquiryHelper.OnHandRow> rows = inquiry.onHand(org, itemId, subInventoryId, locatorId, lot, categoryId, q, false);
        BigDecimal totalQty = rows.stream().map(InvInquiryHelper.OnHandRow::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalVal = rows.stream().map(InvInquiryHelper.OnHandRow::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("groupBy", groupBy);
        out.put("rows", InvInquiryHelper.group(rows, groupBy));
        out.put("totals", Map.of("quantity", totalQty, "value", totalVal));
        return out;
    }

    @GetMapping("/lots")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> lots(@RequestParam long orgId, @RequestParam(required = false) Long itemId,
                                          @RequestParam(required = false) Integer expiringWithinDays) {
        InventoryOrg org = inquiry.org(orgId, InvPerm.VIEW);
        LocalDate today = InvInquiryHelper.today();
        LocalDate cutoff = expiringWithinDays != null ? today.plusDays(expiringWithinDays) : null;
        return inquiry.onHand(org, itemId, null, null, null, null, null, true).stream()
                .filter(r -> cutoff == null || (r.expiryDate() != null && !r.expiryDate().isAfter(cutoff)))
                .sorted(Comparator.<InvInquiryHelper.OnHandRow, Boolean>comparing(r -> r.expiryDate() == null)
                        .thenComparing(r -> r.expiryDate() == null ? LocalDate.MAX : r.expiryDate())
                        .thenComparing(InvInquiryHelper.OnHandRow::itemCode))
                .map(r -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("itemId", r.itemId());
                    m.put("itemCode", r.itemCode());
                    m.put("description", r.description());
                    m.put("lotNumber", r.lot());
                    m.put("expiryDate", r.expiryDate());
                    m.put("lotStatus", r.lotStatus());
                    m.put("daysToExpiry", r.expiryDate() == null ? null : (int) (r.expiryDate().toEpochDay() - today.toEpochDay()));
                    m.put("subInventory", r.subInventory());
                    m.put("locator", r.locator());
                    m.put("quantity", r.quantity());
                    m.put("uom", r.uom());
                    m.put("value", r.value());
                    return m;
                }).toList();
    }

    @GetMapping("/serials")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> serials(@RequestParam long itemId, @RequestParam(required = false) Long orgId,
                                             @RequestParam(required = false) String status) {
        List<SerialNumber> rows = serialRepo.findByItemIdOrderBySerialAsc(itemId);
        if (orgId != null) {
            access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
            rows = rows.stream().filter(s -> Objects.equals(s.getOrgId(), orgId)).toList();
        } else {
            Set<Long> visible = new HashSet<>(inquiry.accessibleOrgIds());
            rows = rows.stream().filter(s -> s.getOrgId() == null || visible.contains(s.getOrgId())).toList();
        }
        if (status != null) {
            SerialStatus st;
            try { st = Arrays.stream(SerialStatus.values()).filter(v -> v.name().equalsIgnoreCase(status)).findFirst().orElseThrow(); }
            catch (Exception e) { throw new DomainException("status must be InStock, Issued or InTransit."); }
            rows = rows.stream().filter(s -> s.getStatus() == st).toList();
        }
        return rows.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("serial", s.getSerial());
            m.put("status", s.getStatus().name());
            m.put("orgId", s.getOrgId());
            m.put("subInventoryId", s.getSubInventoryId());
            m.put("locatorId", s.getLocatorId());
            m.put("lotNumber", s.getLotNumber());
            m.put("lastTransactionId", s.getLastTransactionId());
            return m;
        }).toList();
    }

    @GetMapping("/material-transactions")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> materialTransactions(
            @RequestParam long orgId, @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(required = false) Long itemId, @RequestParam(required = false) Long transactionTypeId,
            @RequestParam(required = false) Long subInventoryId, @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer pageSize) {
        InventoryOrg org = inquiry.org(orgId, InvPerm.VIEW);
        if (to.isBefore(from)) throw new DomainException("to must be on or after from.");
        int size = Math.clamp(pageSize == null ? 50 : pageSize, 1, 200);
        int pg = Math.max(page == null ? 1 : page, 1);
        List<InvInquiryHelper.TxnRow> all = inquiry.transactions(org.getId(), from, to, itemId, transactionTypeId, subInventoryId, sourceType);
        int skip = (pg - 1) * size;
        List<InvInquiryHelper.TxnRow> paged = skip >= all.size() ? List.of() : all.subList(skip, Math.min(all.size(), skip + size));
        List<Map<String, Object>> rows = paged.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id());
            m.put("transactionDate", r.transactionDate());
            m.put("transactionType", r.transactionType());
            m.put("action", r.action().name());
            m.put("itemCode", r.itemCode());
            m.put("subInventory", r.subInventory());
            m.put("locator", r.locator());
            m.put("lot", r.lotNumber());
            m.put("quantity", r.quantity());
            m.put("uom", r.uom());
            m.put("transactionQuantity", r.transactionQuantity());
            m.put("unitCost", r.unitCost());
            m.put("value", r.value());
            m.put("reference", r.reference());
            m.put("glJournalId", r.glJournalId());
            m.put("shipmentNumber", r.shipmentNumber());
            m.put("sourceType", r.sourceType());
            return m;
        }).toList();
        return Map.of("total", all.size(), "page", pg, "pageSize", size, "rows", rows);
    }

    @GetMapping("/items/{id}/cost-history")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> costHistory(@PathVariable long id, @RequestParam long orgId) {
        inquiry.org(orgId, InvPerm.VIEW);
        return matTxnRepo.findByOrgIdAndItemIdOrderByTransactionDateAscIdAsc(orgId, id).stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("transactionId", r.getId());
            m.put("transactionDate", r.getTransactionDate());
            m.put("action", r.getAction().name());
            m.put("quantity", r.getQuantity());
            m.put("unitCost", r.getUnitCost());
            m.put("newAverageCost", r.getNewAverageCost());
            m.put("reference", r.getReference());
            return m;
        }).toList();
    }

    @GetMapping("/shipments/open")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> openShipments(@RequestParam long orgId) {
        inquiry.org(orgId, InvPerm.VIEW);
        List<InvInquiryHelper.ShipmentLine> open = inquiry.shipmentsForOrg(orgId).stream()
                .filter(s -> s.remaining().compareTo(BigDecimal.ZERO) > 0).toList();
        Map<Long, InvInquiryHelper.ItemInfo> items = inquiry.items(open.stream().map(InvInquiryHelper.ShipmentLine::itemId).toList());
        Set<String> numbers = new HashSet<>();
        open.forEach(s -> numbers.add(s.shipmentNumber()));
        Map<String, Map<String, BigDecimal>> lotsByKey = new HashMap<>();
        if (!numbers.isEmpty()) {
            for (MaterialTransaction t : matTxnRepo.findByShipmentNumberIn(numbers)) {
                if (t.getLotNumber() == null) continue;
                boolean match = (t.getAction() == TxnAction.OrgTransferShip && Objects.equals(t.getTransferOrgId(), orgId))
                        || (t.getAction() == TxnAction.OrgTransferReceive && t.getOrgId() == orgId);
                if (!match) continue;
                lotsByKey.computeIfAbsent(t.getShipmentNumber() + ":" + t.getItemId(), k -> new HashMap<>())
                        .merge(t.getLotNumber(), t.getQuantity().negate(), BigDecimal::add);
            }
        }
        return open.stream().map(s -> {
            Map<String, BigDecimal> lotRem = lotsByKey.getOrDefault(s.shipmentNumber() + ":" + s.itemId(), Map.of());
            List<Map<String, Object>> lotList = lotRem.entrySet().stream()
                    .filter(e -> e.getValue().compareTo(BigDecimal.ZERO) > 0)
                    .sorted(Map.Entry.comparingByKey())
                    .map(e -> Map.<String, Object>of("lotNumber", e.getKey(), "remaining", e.getValue()))
                    .toList();
            InvInquiryHelper.ItemInfo it = items.get(s.itemId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("shipmentNumber", s.shipmentNumber());
            m.put("itemId", s.itemId());
            m.put("itemCode", it != null ? it.code() : null);
            m.put("fromOrgId", s.fromOrgId());
            m.put("toOrgId", s.toOrgId());
            m.put("shipDate", s.shipDate());
            m.put("shipped", s.shipped());
            m.put("received", s.received());
            m.put("remaining", s.remaining());
            m.put("lots", lotList);
            return m;
        }).toList();
    }
}
