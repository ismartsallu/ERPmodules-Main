package com.erp.api.modules.po;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class InternalRequisitionService {
    private final RequisitionRepository reqs;
    private final RequisitionLineRepository reqLines;
    private final InventoryOrgRepository orgs;
    private final SubInventoryRepository subs;
    private final ItemRepository items;
    private final InventoryEngine engine;
    private final AccessService access;
    private final RequisitionService reqSvc;

    public record InternalLineAction(long lineId, BigDecimal quantity, Long subInventoryId, Long locatorId,
                                     List<InventoryEngine.TxnLotInput> lots, List<String> serials) {}
    public record InternalMoveInput(List<InternalLineAction> lines, LocalDate date) {}

    public InternalRequisitionService(
            RequisitionRepository reqs, RequisitionLineRepository reqLines,
            InventoryOrgRepository orgs, SubInventoryRepository subs,
            ItemRepository items, InventoryEngine engine,
            AccessService access, RequisitionService reqSvc
    ) {
        this.reqs = reqs;
        this.reqLines = reqLines;
        this.orgs = orgs;
        this.subs = subs;
        this.items = items;
        this.engine = engine;
        this.access = access;
        this.reqSvc = reqSvc;
    }

    @Transactional
    public Requisition createFromReorder(long orgId) {
        access.ensure(PoPerm.REQ_ENTER, ScopeType.InventoryOrg, orgId);
        orgs.findById(orgId).orElseThrow(() -> new DomainException("Inventory organization not found."));
        throw new DomainException("Use Inventory -> Min-Max Replenishment to generate requisitions from reorder rules.");
    }

    @Transactional
    public Requisition shipInternal(long id, InternalMoveInput input) {
        Requisition r = reqSvc.get(id);
        if (r.getType() != RequisitionType.Internal || r.getStatus() != RequisitionStatus.Approved) {
            throw new DomainException("Only approved internal requisitions can be shipped.");
        }
        LocalDate date = input.date() != null ? input.date() : LocalDate.now(ZoneOffset.UTC);
        Map<Long, RequisitionLine> lineMap = new HashMap<>();
        reqLines.findByRequisitionIdOrderByLineNumberAsc(id).forEach(l -> lineMap.put(l.getId(), l));

        for (InternalLineAction a : input.lines()) {
            RequisitionLine l = lineMap.get(a.lineId());
            if (l == null) throw new DomainException("Line does not belong to this requisition.");
            access.ensure(InvPerm.TRANSACT, ScopeType.InventoryOrg, l.getSourceOrgId());
            BigDecimal rem = l.getQuantity().subtract(l.getQuantityOrdered());
            if (a.quantity().compareTo(BigDecimal.ZERO) <= 0 || a.quantity().compareTo(rem) > 0) {
                throw new DomainException("Line " + l.getLineNumber() + ": invalid ship quantity.");
            }
            Long subId = a.subInventoryId() != null ? a.subInventoryId() : l.getSourceSubInventoryId();
            if (subId == null) {
                subId = subs.findByOrgIdOrderByCodeAsc(l.getSourceOrgId()).stream().findFirst()
                        .map(SubInventory::getId).orElseThrow(() -> new DomainException("Source sub-inventory required."));
            }
            engine.process(new InventoryEngine.TxnRequest(
                    l.getSourceOrgId(), "INTERORG_SHIP", date, l.getItemId(), a.quantity(), l.getUomId(),
                    subId, a.locatorId(), a.lots(), a.serials(),
                    l.getDestinationOrgId(), l.getSubInventoryId(), null, null, null, null,
                    "Internal requisition " + r.getNumber(), "INTERNAL_REQ", r.getId(), l.getId(), r.getNumber()
            ));
            l.setQuantityOrdered(l.getQuantityOrdered().add(a.quantity()));
            if (l.getQuantityOrdered().compareTo(l.getQuantity()) >= 0) l.setStatus(RequisitionLineStatus.Ordered);
            reqLines.save(l);
        }
        return r;
    }

    @Transactional
    public Requisition receiveInternal(long id, InternalMoveInput input) {
        Requisition r = reqSvc.get(id);
        if (r.getType() != RequisitionType.Internal || r.getStatus() != RequisitionStatus.Approved) {
            throw new DomainException("Only approved internal requisitions can be received.");
        }
        LocalDate date = input.date() != null ? input.date() : LocalDate.now(ZoneOffset.UTC);
        Map<Long, RequisitionLine> lineMap = new HashMap<>();
        reqLines.findByRequisitionIdOrderByLineNumberAsc(id).forEach(l -> lineMap.put(l.getId(), l));

        for (InternalLineAction a : input.lines()) {
            RequisitionLine l = lineMap.get(a.lineId());
            if (l == null) throw new DomainException("Line does not belong to this requisition.");
            access.ensure(InvPerm.TRANSACT, ScopeType.InventoryOrg, l.getDestinationOrgId());
            BigDecimal rem = l.getQuantityOrdered().subtract(l.getQuantityReceived());
            if (a.quantity().compareTo(BigDecimal.ZERO) <= 0 || a.quantity().compareTo(rem) > 0) {
                throw new DomainException("Line " + l.getLineNumber() + ": invalid receive quantity.");
            }
            Long subId = a.subInventoryId() != null ? a.subInventoryId() : l.getSubInventoryId();
            if (subId == null) {
                subId = subs.findByOrgIdOrderByCodeAsc(l.getDestinationOrgId()).stream().findFirst()
                        .map(SubInventory::getId).orElseThrow(() -> new DomainException("Destination sub-inventory required."));
            }
            engine.process(new InventoryEngine.TxnRequest(
                    l.getDestinationOrgId(), "INTERORG_RECEIPT", date, l.getItemId(), a.quantity(), l.getUomId(),
                    subId, a.locatorId(), a.lots(), a.serials(),
                    l.getSourceOrgId(), null, null, null, null, null,
                    "Internal requisition " + r.getNumber(), "INTERNAL_REQ", r.getId(), l.getId(), r.getNumber()
            ));
            l.setQuantityReceived(l.getQuantityReceived().add(a.quantity()));
            reqLines.save(l);
        }
        return r;
    }
}
