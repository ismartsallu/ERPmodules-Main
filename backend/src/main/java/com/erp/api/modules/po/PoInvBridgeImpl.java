package com.erp.api.modules.po;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
@Primary
public class PoInvBridgeImpl implements InvPoBridge {
    private final SupplierRepository suppliers;
    private final PurchaseOrderRepository pos;
    private final PoLineRepository poLines;
    private final PoDistributionRepository poDists;
    private final RequisitionRepository reqs;
    private final RequisitionLineRepository reqLines;
    private final ItemRepository items;
    private final InventoryOrgRepository invOrgs;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final UomService uoms;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final CurrentUser currentUser;

    public PoInvBridgeImpl(
            SupplierRepository suppliers,
            PurchaseOrderRepository pos,
            PoLineRepository poLines,
            PoDistributionRepository poDists,
            RequisitionRepository reqs,
            RequisitionLineRepository reqLines,
            ItemRepository items,
            InventoryOrgRepository invOrgs,
            OperatingUnitRepository ous,
            LedgerRepository ledgers,
            UomService uoms,
            NumberingService numbering,
            DocumentSequenceRepository seqs,
            CurrentUser currentUser
    ) {
        this.suppliers = suppliers;
        this.pos = pos;
        this.poLines = poLines;
        this.poDists = poDists;
        this.reqs = reqs;
        this.reqLines = reqLines;
        this.items = items;
        this.invOrgs = invOrgs;
        this.ous = ous;
        this.ledgers = ledgers;
        this.uoms = uoms;
        this.numbering = numbering;
        this.seqs = seqs;
        this.currentUser = currentUser;
    }

    @Override
    public boolean supplierExists(long supplierId) {
        return suppliers.existsById(supplierId);
    }

    @Override
    public List<OpenPoRow> openPoDeliveries(Collection<Long> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) return List.of();
        Set<Long> orgSet = new HashSet<>(orgIds);
        List<PurchaseOrder> openPos = pos.findByStatusAndType(PoStatus.Approved, PoType.Standard);
        if (openPos.isEmpty()) return List.of();
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        for (PurchaseOrder p : openPos) poMap.put(p.getId(), p);
        List<PoLine> lines = poLines.findByPoIdInOrderByPoIdAscLineNumberAsc(poMap.keySet());
        if (lines.isEmpty()) return List.of();
        Map<Long, PoLine> lineMap = new HashMap<>();
        Set<Long> itemIds = new HashSet<>();
        for (PoLine l : lines) {
            if (l.getStatus() == PoLineStatus.Open && l.getItemId() != null) {
                lineMap.put(l.getId(), l);
                itemIds.add(l.getItemId());
            }
        }
        if (lineMap.isEmpty()) return List.of();
        Map<Long, Long> primUoms = new HashMap<>();
        items.findAllById(itemIds).forEach(it -> primUoms.put(it.getId(), it.getPrimaryUomId()));

        List<PoDistribution> dists = poDists.findByPoLineIdInOrderByIdAsc(lineMap.keySet());
        List<OpenPoRow> out = new ArrayList<>();
        for (PoDistribution d : dists) {
            if (d.getDestinationType() != DestinationType.Inventory) continue;
            if (d.getDestinationOrgId() == null || !orgSet.contains(d.getDestinationOrgId())) continue;
            PoLine l = lineMap.get(d.getPoLineId());
            if (l == null || l.getItemId() == null) continue;
            BigDecimal rem = d.getQuantity().subtract(d.getQuantityDelivered());
            if (rem.compareTo(BigDecimal.ZERO) <= 0) continue;
            long prim = primUoms.getOrDefault(l.getItemId(), l.getUomId());
            BigDecimal qtyPrim = uoms.convert(rem, l.getUomId(), prim, l.getItemId());
            if (qtyPrim.compareTo(BigDecimal.ZERO) > 0) {
                out.add(new OpenPoRow(d.getDestinationOrgId(), l.getItemId(), d.getSubInventoryId() == null ? 0L : d.getSubInventoryId(), qtyPrim));
            }
        }
        return out;
    }

    @Override
    public List<OpenReqRow> openReqDeliveries(long orgId, Long subInventoryId, Collection<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) return List.of();
        Set<Long> itemSet = new HashSet<>(itemIds);
        List<RequisitionLine> lines = reqLines.findByStatus(RequisitionLineStatus.Open);
        if (lines.isEmpty()) return List.of();
        Set<Long> reqIds = new HashSet<>();
        for (RequisitionLine rl : lines) reqIds.add(rl.getRequisitionId());
        Map<Long, Requisition> reqMap = new HashMap<>();
        reqs.findAllById(reqIds).forEach(r -> {
            if (r.getStatus() == RequisitionStatus.Approved && r.getType() == RequisitionType.Internal) {
                reqMap.put(r.getId(), r);
            }
        });
        Map<Long, Long> primUoms = new HashMap<>();
        items.findAllById(itemSet).forEach(it -> primUoms.put(it.getId(), it.getPrimaryUomId()));

        List<OpenReqRow> out = new ArrayList<>();
        for (RequisitionLine rl : lines) {
            if (!reqMap.containsKey(rl.getRequisitionId())) continue;
            if (rl.getItemId() == null || !itemSet.contains(rl.getItemId())) continue;
            if (!Objects.equals(rl.getSourceOrgId(), orgId)) continue;
            if (subInventoryId != null && !Objects.equals(rl.getSourceSubInventoryId(), subInventoryId)) continue;
            BigDecimal rem = rl.getQuantity().subtract(rl.getQuantityOrdered());
            if (rem.compareTo(BigDecimal.ZERO) <= 0) continue;
            long prim = primUoms.getOrDefault(rl.getItemId(), rl.getUomId());
            BigDecimal qtyPrim = uoms.convert(rem, rl.getUomId(), prim, rl.getItemId());
            if (qtyPrim.compareTo(BigDecimal.ZERO) > 0) {
                out.add(new OpenReqRow(orgId, rl.getItemId(), rl.getSourceSubInventoryId() == null ? 0L : rl.getSourceSubInventoryId(), qtyPrim));
            }
        }
        return out;
    }

    @Override
    public List<OpenReqRow> openApprovedRequisitions(Collection<Long> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) return List.of();
        Set<Long> orgSet = new HashSet<>(orgIds);
        List<RequisitionLine> lines = reqLines.findByStatus(RequisitionLineStatus.Open);
        if (lines.isEmpty()) return List.of();
        Set<Long> reqIds = new HashSet<>();
        Set<Long> itemIds = new HashSet<>();
        for (RequisitionLine rl : lines) {
            reqIds.add(rl.getRequisitionId());
            if (rl.getItemId() != null) itemIds.add(rl.getItemId());
        }
        Map<Long, Requisition> reqMap = new HashMap<>();
        reqs.findAllById(reqIds).forEach(r -> {
            if (r.getStatus() == RequisitionStatus.Approved) reqMap.put(r.getId(), r);
        });
        Map<Long, Long> primUoms = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(it -> primUoms.put(it.getId(), it.getPrimaryUomId()));

        List<OpenReqRow> out = new ArrayList<>();
        for (RequisitionLine rl : lines) {
            if (!reqMap.containsKey(rl.getRequisitionId())) continue;
            if (rl.getDestinationType() != DestinationType.Inventory) continue;
            if (rl.getDestinationOrgId() == null || !orgSet.contains(rl.getDestinationOrgId())) continue;
            if (rl.getItemId() == null) continue;
            BigDecimal rem = rl.getQuantity().subtract(rl.getQuantityOrdered());
            if (rem.compareTo(BigDecimal.ZERO) <= 0) continue;
            long prim = primUoms.getOrDefault(rl.getItemId(), rl.getUomId());
            BigDecimal qtyPrim = uoms.convert(rem, rl.getUomId(), prim, rl.getItemId());
            if (qtyPrim.compareTo(BigDecimal.ZERO) > 0) {
                out.add(new OpenReqRow(rl.getDestinationOrgId(), rl.getItemId(), rl.getSubInventoryId() == null ? 0L : rl.getSubInventoryId(), qtyPrim));
            }
        }
        return out;
    }

    @Override
    public Optional<BigDecimal> latestPoUnitPrice(long itemId) {
        return poLines.findByItemIdOrderByIdDesc(itemId).stream()
                .filter(l -> {
                    PurchaseOrder p = pos.findById(l.getPoId()).orElse(null);
                    return p != null && (p.getStatus() == PoStatus.Approved || p.getStatus() == PoStatus.Closed);
                })
                .map(PoLine::getUnitPrice)
                .findFirst();
    }

    @Override
    public List<PoOrderedLine> orderedPoLines(Collection<Long> orgIds, Instant from, Instant to) {
        if (orgIds == null || orgIds.isEmpty()) return List.of();
        Set<Long> orgSet = new HashSet<>(orgIds);
        List<PurchaseOrder> validPos = pos.findByStatusIn(List.of(PoStatus.Approved, PoStatus.Closed, PoStatus.FinallyClosed));
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        for (PurchaseOrder p : validPos) {
            if (!p.getCreatedAt().isBefore(from) && !p.getCreatedAt().isAfter(to)) poMap.put(p.getId(), p);
        }
        if (poMap.isEmpty()) return List.of();
        List<PoLine> lines = poLines.findByPoIdInOrderByPoIdAscLineNumberAsc(poMap.keySet());
        Map<Long, PoLine> lineMap = new HashMap<>();
        for (PoLine l : lines) if (l.getItemId() != null) lineMap.put(l.getId(), l);
        if (lineMap.isEmpty()) return List.of();

        List<PoDistribution> dists = poDists.findByPoLineIdInOrderByIdAsc(lineMap.keySet());
        List<PoOrderedLine> out = new ArrayList<>();
        for (PoDistribution d : dists) {
            if (d.getDestinationOrgId() == null || !orgSet.contains(d.getDestinationOrgId())) continue;
            PoLine l = lineMap.get(d.getPoLineId());
            if (l == null || l.getItemId() == null) continue;
            PurchaseOrder p = poMap.get(l.getPoId());
            out.add(new PoOrderedLine(l.getItemId(), p.getCreatedAt(), d.getQuantity()));
        }
        return out;
    }

    @Override
    public Map<Long, BigDecimal> latestPoPrices(Collection<Long> itemIds) {
        Map<Long, BigDecimal> map = new HashMap<>();
        if (itemIds == null) return map;
        for (Long id : itemIds) {
            latestPoUnitPrice(id).ifPresent(v -> map.put(id, v));
        }
        return map;
    }

    @Override
    @Transactional
    public SupplyDoc createRequisition(long operatingUnitId, String type, String description, List<ReqLineSpec> specs) {
        if (specs == null || specs.isEmpty()) throw new DomainException("At least one requisition line is required.");
        OperatingUnit ou = ous.findById(operatingUnitId).orElseThrow(() -> new DomainException("Operating unit not found."));
        String cur = ledgers.findById(ou.getLedgerId()).map(Ledger::getCurrency).orElse("SAR");
        RequisitionType reqType = "Internal".equalsIgnoreCase(type) ? RequisitionType.Internal : RequisitionType.Item;

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (seqs.findByDocumentType("REQUISITION").isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType("REQUISITION");
            seq.setPrefix("REQ");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }

        Requisition req = new Requisition();
        req.setNumber(numbering.next("REQUISITION", operatingUnitId, today));
        req.setOperatingUnitId(operatingUnitId);
        req.setType(reqType);
        req.setDescription(description == null || description.isBlank() ? "Auto-replenishment" : description);
        req.setPreparerUserId(currentUser.getId() == null ? 0L : currentUser.getId());
        req.setCurrency(cur);
        req.setStatus(RequisitionStatus.Approved);
        req.setApprovedAt(Instant.now());

        List<RequisitionLine> built = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int n = 0;
        for (ReqLineSpec spec : specs) {
            n++;
            Item it = items.findById(spec.itemId()).orElseThrow(() -> new DomainException("Item not found."));
            InventoryOrg org = invOrgs.findById(spec.destinationOrgId()).orElseThrow(() -> new DomainException("Destination org not found."));
            Long acct = org.getInventoryAccountId();
            if (acct == null) throw new DomainException("Inventory org " + org.getCode() + " has no inventory valuation account.");
            RequisitionLine line = new RequisitionLine();
            line.setLineNumber(n);
            line.setItemId(spec.itemId());
            line.setDescription(it.getDescription());
            line.setUomId(spec.uomId());
            line.setQuantity(spec.quantity());
            BigDecimal up = spec.unitPrice() == null ? BigDecimal.ZERO : spec.unitPrice();
            line.setUnitPrice(up);
            BigDecimal amt = spec.quantity().multiply(up).setScale(2, RoundingMode.HALF_UP);
            line.setAmount(amt);
            line.setDestinationType(DestinationType.Inventory);
            line.setDestinationOrgId(spec.destinationOrgId());
            line.setSubInventoryId(spec.subInventoryId());
            line.setChargeAccountId(acct);
            line.setSuggestedSupplierId(spec.supplierId());
            line.setSourceOrgId(spec.sourceOrgId());
            line.setStatus(RequisitionLineStatus.Open);
            built.add(line);
            total = total.add(amt);
        }
        req.setTotal(total);
        reqs.saveAndFlush(req);
        for (RequisitionLine line : built) line.setRequisitionId(req.getId());
        reqLines.saveAll(built);
        return new SupplyDoc(req.getId(), req.getNumber());
    }

    @Override
    public Map<Long, String> requisitionNumbers(Collection<Long> ids) {
        Map<Long, String> out = new HashMap<>();
        if (ids == null || ids.isEmpty()) return out;
        reqs.findAllById(ids).forEach(r -> out.put(r.getId(), r.getNumber()));
        return out;
    }
}
