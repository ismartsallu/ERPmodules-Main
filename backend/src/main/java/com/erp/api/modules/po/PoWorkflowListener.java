package com.erp.api.modules.po;

import com.erp.api.modules.gl.EncumbranceEntry;
import com.erp.api.modules.gl.EncumbranceEntryRepository;
import com.erp.api.modules.gl.EncumbranceService;
import com.erp.api.modules.org.AccountingPeriod;
import com.erp.api.modules.org.AccountingPeriodRepository;
import com.erp.api.modules.workflow.WorkflowListener;
import com.erp.api.shared.Notifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class PoWorkflowListener implements WorkflowListener {
    private final PurchaseOrderRepository pos;
    private final PoLineRepository poLines;
    private final PoDistributionRepository poDists;
    private final RequisitionLineRepository reqLines;
    private final EncumbranceEntryRepository encRepo;
    private final AccountingPeriodRepository periodRepo;
    private final EncumbranceService enc;
    private final PoRevisionHelper revisions;
    private final Notifier notifier;

    public PoWorkflowListener(
            PurchaseOrderRepository pos,
            PoLineRepository poLines,
            PoDistributionRepository poDists,
            RequisitionLineRepository reqLines,
            EncumbranceEntryRepository encRepo,
            AccountingPeriodRepository periodRepo,
            EncumbranceService enc,
            PoRevisionHelper revisions,
            Notifier notifier
    ) {
        this.pos = pos;
        this.poLines = poLines;
        this.poDists = poDists;
        this.reqLines = reqLines;
        this.encRepo = encRepo;
        this.periodRepo = periodRepo;
        this.enc = enc;
        this.revisions = revisions;
        this.notifier = notifier;
    }

    @Override
    public String documentType() { return PoRules.DOC_TYPE; }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        PurchaseOrder po = pos.findById(documentId).orElse(null);
        if (po == null || po.getStatus() != PoStatus.PendingApproval) return;

        if ("Approved".equals(outcome)) {
            po.setStatus(PoStatus.Approved);
            po.setApprovedAt(Instant.now());
            pos.save(po);
            revisions.recordRevision(po.getId(), po.getRevision(), po.getRevision() == 0 ? "Initial approval" : "Amendment");
            applyReqLineQuantities(po.getId());
            notifier.notifyUser(po.getBuyerUserId(),
                    "PO " + po.getNumber() + " approved",
                    "Purchase order " + po.getNumber() + " was approved.",
                    "/po/orders/" + po.getId());
        } else {
            po.setStatus("Rejected".equals(outcome) ? PoStatus.Rejected : PoStatus.Draft);
            pos.save(po);
            releasePoEncumbrance(po.getId());
            notifier.notifyUser(po.getBuyerUserId(),
                    "PO " + po.getNumber() + " " + outcome.toLowerCase(Locale.ROOT),
                    "Purchase order " + po.getNumber() + " was " + outcome.toLowerCase(Locale.ROOT) + ".",
                    "/po/orders/" + po.getId());
        }
    }

    private void applyReqLineQuantities(long poId) {
        List<PoLine> lines = poLines.findByPoIdOrderByLineNumberAsc(poId);
        List<Long> lIds = lines.stream().map(PoLine::getId).toList();
        if (lIds.isEmpty()) return;
        List<PoDistribution> dists = poDists.findByPoLineIdInOrderByIdAsc(lIds);
        Set<Long> reqIds = new HashSet<>();
        for (PoDistribution d : dists) {
            if (d.getRequisitionLineId() != null) reqIds.add(d.getRequisitionLineId());
        }
        if (reqIds.isEmpty()) return;
        Map<Long, RequisitionLine> rlMap = new HashMap<>();
        reqLines.findAllById(reqIds).forEach(r -> rlMap.put(r.getId(), r));
        for (RequisitionLine rl : rlMap.values()) {
            List<PoDistribution> allDistsForRl = poDists.findByRequisitionLineIdIn(List.of(rl.getId()));
            Set<Long> distLineIds = new HashSet<>();
            for (PoDistribution d : allDistsForRl) distLineIds.add(d.getPoLineId());
            Map<Long, PoLine> plMap = new HashMap<>();
            if (!distLineIds.isEmpty()) poLines.findAllById(distLineIds).forEach(pl -> plMap.put(pl.getId(), pl));
            Set<Long> pIds = new HashSet<>();
            for (PoLine pl : plMap.values()) pIds.add(pl.getPoId());
            Map<Long, PurchaseOrder> pMap = new HashMap<>();
            if (!pIds.isEmpty()) pos.findAllById(pIds).forEach(p -> pMap.put(p.getId(), p));

            BigDecimal ordered = BigDecimal.ZERO;
            for (PoDistribution d : allDistsForRl) {
                PoLine pl = plMap.get(d.getPoLineId());
                if (pl == null || pl.getStatus() == PoLineStatus.Cancelled) continue;
                PurchaseOrder p = pMap.get(pl.getPoId());
                if (p == null || (p.getStatus() != PoStatus.Approved && p.getStatus() != PoStatus.Closed && p.getStatus() != PoStatus.FinallyClosed)) continue;
                ordered = ordered.add(d.getQuantity());
            }
            rl.setQuantityOrdered(ordered);
            if (ordered.compareTo(rl.getQuantity()) >= 0 && rl.getStatus() != RequisitionLineStatus.Cancelled) {
                rl.setStatus(RequisitionLineStatus.Ordered);
            }
            reqLines.save(rl);
        }
    }

    private void releasePoEncumbrance(long poId) {
        List<EncumbranceEntry> entries = encRepo.findByDocumentTypeAndDocumentIdOrderByIdAsc(PoRules.ENC_DOC_TYPE, poId);
        if (entries.isEmpty()) return;
        LocalDate start = entries.stream()
                .map(EncumbranceEntry::getPeriodId)
                .distinct()
                .map(pid -> periodRepo.findById(pid).map(AccountingPeriod::getStartDate).orElse(null))
                .filter(Objects::nonNull)
                .min(LocalDate::compareTo)
                .orElse(LocalDate.now(ZoneOffset.UTC));
        enc.release(PoRules.ENC_DOC_TYPE, poId, start);
        List<PoLine> lines = poLines.findByPoIdOrderByLineNumberAsc(poId);
        List<Long> lIds = lines.stream().map(PoLine::getId).toList();
        if (!lIds.isEmpty()) {
            List<PoDistribution> dists = poDists.findByPoLineIdInOrderByIdAsc(lIds);
            for (PoDistribution d : dists) d.setEncumberedAmount(BigDecimal.ZERO);
            poDists.saveAll(dists);
        }
    }
}
