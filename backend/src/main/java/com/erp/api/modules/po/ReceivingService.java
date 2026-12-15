package com.erp.api.modules.po;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.*;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class ReceivingService {
    public static final String DOC_TYPE = "PO_RECEIPT";

    private final ReceiptRepository receipts;
    private final ReceivingTransactionRepository txns;
    private final PurchaseOrderRepository pos;
    private final PoLineRepository poLines;
    private final PoDistributionRepository poDists;
    private final SupplierRepository suppliers;
    private final ItemRepository items;
    private final UomRepository uoms;
    private final UomService uomSvc;
    private final InventoryOrgRepository orgs;
    private final OnHandBalanceRepository onHand;
    private final TransactionTypeRepository txnTypes;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final InventoryEngine invEngine;
    private final JournalService journals;
    private final EncumbranceService enc;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final AccessService access;
    private final PoPrintService printSvc;
    private final ObjectMapper om;

    public record ReceiptLineInput(long poLineId, Long poDistributionId, BigDecimal quantity,
                                   Long subInventoryId, Long locatorId,
                                   List<InventoryEngine.TxnLotInput> lots, List<String> serials, String comments) {}
    public record ReceiptInput(long supplierId, Long orgId, LocalDate receiptDate, String packingSlip,
                               List<ReceiptLineInput> lines, boolean overrideTolerance, String notes) {}
    public record InspectInput(long transactionId, BigDecimal quantity, Long reasonId, String comments, LocalDate date) {}
    public record DeliverInput(long transactionId, BigDecimal quantity, Long subInventoryId, Long locatorId,
                               List<InventoryEngine.TxnLotInput> lots, List<String> serials, LocalDate date) {}
    public record ReturnInput(long transactionId, BigDecimal quantity, Long reasonId, String comments,
                              LocalDate date, List<InventoryEngine.TxnLotInput> lots, List<String> serials) {}
    public record CorrectInput(long transactionId, BigDecimal quantity, Long reasonId, String comments, LocalDate date) {}
    public record CreateReceiptResult(long receiptId, List<String> warnings, boolean needsOverride, Map<String, Object> detail) {}

    public ReceivingService(
            ReceiptRepository receipts, ReceivingTransactionRepository txns,
            PurchaseOrderRepository pos, PoLineRepository poLines, PoDistributionRepository poDists,
            SupplierRepository suppliers, ItemRepository items, UomRepository uoms, UomService uomSvc,
            InventoryOrgRepository orgs, OnHandBalanceRepository onHand, TransactionTypeRepository txnTypes,
            OperatingUnitRepository ous, LedgerRepository ledgers, AccountingPeriodRepository periods,
            InventoryEngine invEngine, JournalService journals, EncumbranceService enc,
            NumberingService numbering, DocumentSequenceRepository seqs,
            AccessService access, PoPrintService printSvc, ObjectMapper om
    ) {
        this.receipts = receipts;
        this.txns = txns;
        this.pos = pos;
        this.poLines = poLines;
        this.poDists = poDists;
        this.suppliers = suppliers;
        this.items = items;
        this.uoms = uoms;
        this.uomSvc = uomSvc;
        this.orgs = orgs;
        this.onHand = onHand;
        this.txnTypes = txnTypes;
        this.ous = ous;
        this.ledgers = ledgers;
        this.periods = periods;
        this.invEngine = invEngine;
        this.journals = journals;
        this.enc = enc;
        this.numbering = numbering;
        this.seqs = seqs;
        this.access = access;
        this.printSvc = printSvc;
        this.om = om;
    }

    private String nextNumber(long ouId, LocalDate date) {
        if (seqs.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("GRN");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DOC_TYPE, ouId, date);
    }

    @Transactional
    public CreateReceiptResult create(ReceiptInput i) {
        Supplier sup = suppliers.findById(i.supplierId()).orElseThrow(() -> new DomainException("Supplier not found."));
        if (sup.getStatus() == SupplierStatus.Blacklisted || !sup.isActive()) {
            throw new DomainException("Supplier is not active.");
        }
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("At least one receipt line is required.");

        if (i.orgId() != null) {
            if (!orgs.existsById(i.orgId())) throw new DomainException("Inventory organization not found.");
            access.ensure(PoPerm.RECEIVE, ScopeType.InventoryOrg, i.orgId());
        }

        List<Long> plIds = i.lines().stream().map(ReceiptLineInput::poLineId).distinct().toList();
        Map<Long, PoLine> lineMap = new HashMap<>();
        poLines.findAllById(plIds).forEach(l -> lineMap.put(l.getId(), l));
        Set<Long> poIds = new HashSet<>();
        for (PoLine l : lineMap.values()) poIds.add(l.getPoId());
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        if (!poIds.isEmpty()) pos.findAllById(poIds).forEach(p -> poMap.put(p.getId(), p));

        long ouId = -1;
        List<String> warnings = new ArrayList<>();
        for (ReceiptLineInput rl : i.lines()) {
            PoLine line = lineMap.get(rl.poLineId());
            if (line == null) throw new DomainException("PO line " + rl.poLineId() + " not found.");
            PurchaseOrder po = poMap.get(line.getPoId());
            if (po == null || po.getStatus() != PoStatus.Approved || line.getStatus() != PoLineStatus.Open) {
                throw new DomainException("PO line " + line.getLineNumber() + " is not open on an approved purchase order.");
            }
            if (po.getSupplierId() != i.supplierId()) {
                throw new DomainException("PO " + po.getNumber() + " belongs to a different supplier.");
            }
            if (ouId == -1) {
                ouId = po.getOperatingUnitId();
                if (i.orgId() == null) access.ensure(PoPerm.RECEIVE, ScopeType.OperatingUnit, ouId);
            }
            if (rl.quantity() == null || rl.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Quantity must be positive.");
            }
            BigDecimal newRec = line.getQuantityReceived().add(rl.quantity());
            if (newRec.compareTo(line.getQuantity()) > 0) {
                BigDecimal maxQty = line.getQuantity().multiply(
                        BigDecimal.ONE.add(line.getReceiptTolerancePercent().divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)));
                if (newRec.compareTo(maxQty) > 0) {
                    String msg = String.format("PO %s line %d: receiving %s brings received to %s, exceeding ordered %s (+%s%%).",
                            po.getNumber(), line.getLineNumber(), rl.quantity(), newRec, line.getQuantity(), line.getReceiptTolerancePercent());
                    if (line.getToleranceAction() == ToleranceAction.Reject) throw new DomainException(msg);
                    if (line.getToleranceAction() == ToleranceAction.Warning) warnings.add(msg);
                }
            }
        }
        if (!warnings.isEmpty() && !i.overrideTolerance()) {
            return new CreateReceiptResult(0L, warnings, true, Map.of());
        }

        LocalDate date = i.receiptDate() != null ? i.receiptDate() : LocalDate.now();
        Receipt r = new Receipt();
        r.setNumber(nextNumber(ouId, date));
        r.setOperatingUnitId(ouId);
        r.setOrgId(i.orgId());
        r.setSupplierId(i.supplierId());
        r.setReceiptDate(date);
        r.setPackingSlip(i.packingSlip() == null || i.packingSlip().isBlank() ? null : i.packingSlip().trim());
        r.setNotes(i.notes());
        receipts.saveAndFlush(r);

        for (ReceiptLineInput rl : i.lines()) {
            PoLine line = lineMap.get(rl.poLineId());
            ReceivingTransaction t = new ReceivingTransaction();
            t.setReceiptId(r.getId());
            t.setType(ReceivingTxnType.Receive);
            t.setPoLineId(line.getId());
            t.setPoDistributionId(rl.poDistributionId());
            t.setQuantity(rl.quantity());
            t.setTransactionDate(date);
            t.setSubInventoryId(rl.subInventoryId());
            t.setLocatorId(rl.locatorId());
            t.setLotsJson(toJson(rl.lots()));
            t.setSerialsJson(toJson(rl.serials()));
            t.setComments(rl.comments());
            txns.saveAndFlush(t);

            line.setQuantityReceived(line.getQuantityReceived().add(rl.quantity()));
            if (line.getRouting() == ReceiptRouting.Direct) {
                line.setQuantityAccepted(line.getQuantityAccepted().add(rl.quantity()));
            }
            poLines.save(line);

            if (line.getRouting() == ReceiptRouting.Direct) {
                deliverCore(t, rl.quantity(), rl.subInventoryId(), rl.locatorId(), rl.lots(), rl.serials(), date);
            }
        }
        return new CreateReceiptResult(r.getId(), warnings, false, detail(r.getId()));
    }

    @Transactional
    public Map<String, Object> accept(InspectInput i) {
        return inspect(true, i);
    }

    @Transactional
    public Map<String, Object> reject(InspectInput i) {
        return inspect(false, i);
    }

    private Map<String, Object> inspect(boolean accept, InspectInput i) {
        ReceivingTransaction parent = findTxn(i.transactionId());
        if (parent.getType() != ReceivingTxnType.Receive) {
            throw new DomainException("Inspection applies to a Receive transaction.");
        }
        Receipt r = receipts.findById(parent.getReceiptId()).orElseThrow();
        ensurePerm(r);
        PoLine line = poLines.findById(parent.getPoLineId()).orElseThrow();
        if (line.getRouting() != ReceiptRouting.Inspection) {
            throw new DomainException("PO line routing is not Inspection.");
        }
        if (!accept && i.reasonId() == null && (i.comments() == null || i.comments().isBlank())) {
            throw new DomainException("A reason or comment is required when rejecting.");
        }
        BigDecimal avail = awaitingInspection(parent);
        if (i.quantity().compareTo(BigDecimal.ZERO) <= 0 || i.quantity().compareTo(avail) > 0) {
            throw new DomainException("At most " + avail + " is awaiting inspection.");
        }

        ReceivingTransaction child = new ReceivingTransaction();
        child.setReceiptId(r.getId());
        child.setType(accept ? ReceivingTxnType.Accept : ReceivingTxnType.Reject);
        child.setParentId(parent.getId());
        child.setPoLineId(line.getId());
        child.setPoDistributionId(parent.getPoDistributionId());
        child.setQuantity(i.quantity());
        child.setTransactionDate(i.date() != null ? i.date() : LocalDate.now());
        child.setReasonId(i.reasonId());
        child.setComments(i.comments());
        txns.save(child);

        if (accept) line.setQuantityAccepted(line.getQuantityAccepted().add(i.quantity()));
        else line.setQuantityRejected(line.getQuantityRejected().add(i.quantity()));
        poLines.save(line);
        return detail(r.getId());
    }

    @Transactional
    public Map<String, Object> deliver(DeliverInput i) {
        ReceivingTransaction target = findTxn(i.transactionId());
        ReceivingTransaction recv = target.getType() == ReceivingTxnType.Accept
                ? findTxn(target.getParentId()) : target;
        if (recv.getType() != ReceivingTxnType.Receive) {
            throw new DomainException("Deliver requires a Receive or Accept transaction.");
        }
        Receipt r = receipts.findById(recv.getReceiptId()).orElseThrow();
        ensurePerm(r);

        BigDecimal avail = awaitingDelivery(recv, poLines.findById(recv.getPoLineId()).orElseThrow().getRouting());
        if (i.quantity().compareTo(BigDecimal.ZERO) <= 0 || i.quantity().compareTo(avail) > 0) {
            throw new DomainException("At most " + avail + " is awaiting delivery.");
        }
        LocalDate date = i.date() != null ? i.date() : LocalDate.now();
        deliverCore(recv, i.quantity(), i.subInventoryId(), i.locatorId(), i.lots(), i.serials(), date);
        return detail(r.getId());
    }

    private void deliverCore(ReceivingTransaction recv, BigDecimal qty, Long subOpt, Long locOpt,
                             List<InventoryEngine.TxnLotInput> lots, List<String> serials, LocalDate date) {
        Receipt r = receipts.findById(recv.getReceiptId()).orElseThrow();
        PoLine line = poLines.findById(recv.getPoLineId()).orElseThrow();
        PurchaseOrder po = pos.findById(line.getPoId()).orElseThrow();

        List<PoDistribution> dists = poDists.findByPoLineIdOrderByIdAsc(line.getId());
        PoDistribution dist = recv.getPoDistributionId() != null
                ? dists.stream().filter(d -> Objects.equals(d.getId(), recv.getPoDistributionId())).findFirst().orElse(dists.isEmpty() ? null : dists.get(0))
                : dists.stream().filter(d -> d.getQuantity().compareTo(d.getQuantityDelivered()) > 0).findFirst().orElse(dists.isEmpty() ? null : dists.get(0));
        if (dist == null) throw new DomainException("PO line has no distribution.");

        ReceivingTransaction del = new ReceivingTransaction();
        del.setReceiptId(r.getId());
        del.setType(ReceivingTxnType.Deliver);
        del.setParentId(recv.getId());
        del.setPoLineId(line.getId());
        del.setPoDistributionId(dist.getId());
        del.setQuantity(qty);
        del.setTransactionDate(date);
        del.setComments("Delivered");

        if (dist.getDestinationType() == DestinationType.Inventory) {
            Long orgId = dist.getDestinationOrgId() != null ? dist.getDestinationOrgId() : r.getOrgId();
            if (orgId == null) throw new DomainException("Destination inventory organization is required.");
            Long subId = subOpt != null ? subOpt : (recv.getSubInventoryId() != null ? recv.getSubInventoryId() : dist.getSubInventoryId());
            if (subId == null) throw new DomainException("Sub-inventory is required to deliver inventory items.");
            Long locId = locOpt != null ? locOpt : recv.getLocatorId();

            Item item = items.findById(line.getItemId()).orElseThrow();
            BigDecimal uomRate = uomSvc.rate(line.getUomId(), item.getPrimaryUomId(), item.getId());
            BigDecimal unitCostPrim = line.getUnitPrice().multiply(po.getRate()).divide(uomRate, 6, RoundingMode.HALF_UP);

            List<InventoryEngine.TxnLotInput> useLots = lots != null ? lots : fromJsonLots(recv.getLotsJson());
            List<String> useSerials = serials != null ? serials : fromJsonSerials(recv.getSerialsJson());

            List<MaterialTransaction> mrows = invEngine.process(new InventoryEngine.TxnRequest(
                    orgId, "PO_RECEIPT", date, line.getItemId(), qty, line.getUomId(), subId, locId,
                    useLots, useSerials, null, null, null, unitCostPrim, null, null,
                    "GRN " + r.getNumber() + " / PO " + po.getNumber(), "PO", po.getId(), line.getId(), r.getNumber()
            ));
            del.setSubInventoryId(subId);
            del.setLocatorId(locId);
            del.setLotsJson(toJson(useLots));
            del.setSerialsJson(toJson(useSerials));
            if (!mrows.isEmpty()) del.setMaterialTransactionId(mrows.get(0).getId());
        } else {
            BigDecimal amt = PoRules.functional(qty, line.getUnitPrice(), po.getRate());
            Long accrualAcct = orgs.findAll().stream()
                    .filter(o -> Objects.equals(o.getId(), r.getOrgId()) || o.getOperatingUnitId() == po.getOperatingUnitId())
                    .map(InventoryOrg::getReceivingAccountId)
                    .filter(Objects::nonNull)
                    .findFirst().orElse(null);
            if (amt.compareTo(BigDecimal.ZERO) > 0 && accrualAcct != null) {
                OperatingUnit ou = ous.findById(po.getOperatingUnitId()).orElseThrow();
                Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
                AccountingPeriod period = periods.findByCalendar(ledger.getCalendarId(), null).stream()
                        .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                        .findFirst()
                        .orElseThrow(() -> new DomainException("No open accounting period for " + date + "."));
                Journal j = journals.createAndPost(new JournalService.JournalInput(
                        ledger.getId(),
                        "PO Expense Delivery " + r.getNumber(),
                        "PO " + po.getNumber() + " line " + line.getLineNumber(),
                        "PURCHASING", "Receiving",
                        period.getId(), date, ledger.getCurrency(), null, BigDecimal.ONE, false,
                        List.of(
                                new JournalService.JournalLineInput(dist.getChargeAccountId(), amt, BigDecimal.ZERO),
                                new JournalService.JournalLineInput(accrualAcct, BigDecimal.ZERO, amt)
                        ),
                        "PO", r.getNumber()
                ));
                del.setGlJournalId(j.getId());
            }
        }
        txns.save(del);

        BigDecimal relAmt = PoRules.functional(qty, line.getUnitPrice(), po.getRate()).min(dist.getEncumberedAmount());
        if (relAmt.compareTo(BigDecimal.ZERO) > 0) {
            enc.relieve(PoRules.ENC_DOC_TYPE, po.getId(), String.valueOf(dist.getId()), dist.getChargeAccountId(), relAmt, date);
            dist.setEncumberedAmount(dist.getEncumberedAmount().subtract(relAmt));
        }

        dist.setQuantityDelivered(dist.getQuantityDelivered().add(qty));
        poDists.save(dist);

        line.setQuantityDelivered(line.getQuantityDelivered().add(qty));
        if (line.getQuantityDelivered().compareTo(line.getQuantity()) >= 0) {
            line.setStatus(PoLineStatus.Closed);
        }
        poLines.save(line);

        List<PoLine> allLines = poLines.findByPoIdOrderByLineNumberAsc(po.getId());
        if (allLines.stream().allMatch(l -> l.getStatus() != PoLineStatus.Open)) {
            po.setStatus(PoStatus.Closed);
            pos.save(po);
        }
    }

    @Transactional
    public Map<String, Object> returnToVendor(ReturnInput i) {
        ReceivingTransaction target = findTxn(i.transactionId());
        if (target.getType() != ReceivingTxnType.Receive && target.getType() != ReceivingTxnType.Deliver) {
            throw new DomainException("Return only applies to a Receive or Deliver transaction.");
        }
        if (i.reasonId() == null && (i.comments() == null || i.comments().isBlank())) {
            throw new DomainException("A reason or comment is required.");
        }
        Receipt r = receipts.findById(target.getReceiptId()).orElseThrow();
        ensurePerm(r);
        PoLine line = poLines.findById(target.getPoLineId()).orElseThrow();
        PurchaseOrder po = pos.findById(line.getPoId()).orElseThrow();
        LocalDate date = i.date() != null ? i.date() : LocalDate.now();
        if (i.quantity().compareTo(BigDecimal.ZERO) <= 0 || i.quantity().compareTo(target.getQuantity()) > 0) {
            throw new DomainException("Invalid return quantity.");
        }

        ReceivingTransaction ret = new ReceivingTransaction();
        ret.setReceiptId(r.getId());
        ret.setType(ReceivingTxnType.ReturnToVendor);
        ret.setParentId(target.getId());
        ret.setPoLineId(line.getId());
        ret.setPoDistributionId(target.getPoDistributionId());
        ret.setQuantity(i.quantity());
        ret.setTransactionDate(date);
        ret.setReasonId(i.reasonId());
        ret.setComments(i.comments());

        if (target.getType() == ReceivingTxnType.Deliver) {
            if (target.getMaterialTransactionId() != null) {
                Long orgId = r.getOrgId();
                if (orgId == null && target.getPoDistributionId() != null) {
                    orgId = poDists.findById(target.getPoDistributionId()).map(PoDistribution::getDestinationOrgId).orElse(null);
                }
                if (orgId != null && target.getSubInventoryId() != null) {
                    Item item = items.findById(line.getItemId()).orElseThrow();
                    BigDecimal uomRate = uomSvc.rate(line.getUomId(), item.getPrimaryUomId(), item.getId());
                    BigDecimal unitCostPrim = line.getUnitPrice().multiply(po.getRate()).divide(uomRate, 6, RoundingMode.HALF_UP);
                    String txnCode = txnTypes.findByCodeAndIsActiveTrue("RETURN_TO_VENDOR").isPresent()
                            ? "RETURN_TO_VENDOR" : "MISC_ISSUE";
                    List<InventoryEngine.TxnLotInput> useLots = i.lots() != null ? i.lots() : fromJsonLots(target.getLotsJson());
                    List<String> useSer = i.serials() != null ? i.serials() : fromJsonSerials(target.getSerialsJson());
                    List<MaterialTransaction> mrows = invEngine.process(new InventoryEngine.TxnRequest(
                            orgId, txnCode, date, line.getItemId(), i.quantity(), line.getUomId(),
                            target.getSubInventoryId(), target.getLocatorId(), useLots, useSer,
                            null, null, null, unitCostPrim, null, i.reasonId(),
                            "RTV " + r.getNumber(), "PO", po.getId(), line.getId(), r.getNumber()
                    ));
                    if (!mrows.isEmpty()) ret.setMaterialTransactionId(mrows.get(0).getId());
                }
            }
            line.setQuantityDelivered(line.getQuantityDelivered().subtract(i.quantity()).max(BigDecimal.ZERO));
            if (target.getPoDistributionId() != null) {
                poDists.findById(target.getPoDistributionId()).ifPresent(d -> {
                    d.setQuantityDelivered(d.getQuantityDelivered().subtract(i.quantity()).max(BigDecimal.ZERO));
                    poDists.save(d);
                });
            }
        }
        line.setQuantityReceived(line.getQuantityReceived().subtract(i.quantity()).max(BigDecimal.ZERO));
        if (line.getStatus() == PoLineStatus.Closed && line.getQuantityDelivered().compareTo(line.getQuantity()) < 0) {
            line.setStatus(PoLineStatus.Open);
            if (po.getStatus() == PoStatus.Closed) {
                po.setStatus(PoStatus.Approved);
                pos.save(po);
            }
        }
        poLines.save(line);
        txns.save(ret);
        return detail(r.getId());
    }

    @Transactional
    public Map<String, Object> correct(CorrectInput i) {
        ReceivingTransaction target = findTxn(i.transactionId());
        if (target.getType() != ReceivingTxnType.Receive && target.getType() != ReceivingTxnType.Deliver) {
            throw new DomainException("Correction applies only to Receive or Deliver transactions.");
        }
        if (i.quantity() == null || i.quantity().compareTo(BigDecimal.ZERO) == 0) {
            throw new DomainException("Correction quantity cannot be zero.");
        }
        Receipt r = receipts.findById(target.getReceiptId()).orElseThrow();
        ensurePerm(r);
        PoLine line = poLines.findById(target.getPoLineId()).orElseThrow();

        ReceivingTransaction cor = new ReceivingTransaction();
        cor.setReceiptId(r.getId());
        cor.setType(ReceivingTxnType.Correct);
        cor.setParentId(target.getId());
        cor.setPoLineId(line.getId());
        cor.setPoDistributionId(target.getPoDistributionId());
        cor.setQuantity(i.quantity());
        cor.setTransactionDate(i.date() != null ? i.date() : LocalDate.now());
        cor.setReasonId(i.reasonId());
        cor.setComments(i.comments());
        txns.save(cor);

        if (target.getType() == ReceivingTxnType.Receive) {
            BigDecimal next = line.getQuantityReceived().add(i.quantity());
            if (next.compareTo(BigDecimal.ZERO) < 0) throw new DomainException("Received quantity cannot go below zero.");
            line.setQuantityReceived(next);
        } else {
            BigDecimal next = line.getQuantityDelivered().add(i.quantity());
            if (next.compareTo(BigDecimal.ZERO) < 0) throw new DomainException("Delivered quantity cannot go below zero.");
            line.setQuantityDelivered(next);
        }
        poLines.save(line);
        return detail(r.getId());
    }

    public Map<String, Object> listReceipts(Long supplierId, LocalDate from, LocalDate to, int page, int pageSize) {
        List<Long> allowedOus = access.visibleOus(PoPerm.VIEW);
        Map<Long, String> supNames = new HashMap<>();
        suppliers.findAll().forEach(s -> supNames.put(s.getId(), s.getName()));

        List<Receipt> filtered = receipts.findAll().stream()
                .filter(r -> allowedOus == null || allowedOus.contains(r.getOperatingUnitId()))
                .filter(r -> supplierId == null || r.getSupplierId() == supplierId)
                .filter(r -> from == null || !r.getReceiptDate().isBefore(from))
                .filter(r -> to == null || !r.getReceiptDate().isAfter(to))
                .sorted(Comparator.comparingLong(Receipt::getId).reversed())
                .toList();
        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int fromIdx = Math.min((p - 1) * sz, filtered.size());
        int toIdx = Math.min(fromIdx + sz, filtered.size());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Receipt r : filtered.subList(fromIdx, toIdx)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("supplierId", r.getSupplierId());
            m.put("supplierName", supNames.getOrDefault(r.getSupplierId(), ""));
            m.put("orgId", r.getOrgId());
            m.put("receiptDate", r.getReceiptDate());
            m.put("packingSlip", r.getPackingSlip());
            rows.add(m);
        }
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        Receipt r = receipts.findById(id).orElseThrow(() -> new DomainException("Receipt not found."));
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, r.getOperatingUnitId());
        String supName = suppliers.findById(r.getSupplierId()).map(Supplier::getName).orElse("");
        List<ReceivingTransaction> list = txns.findByReceiptIdOrderByIdAsc(id);

        Set<Long> plIds = new HashSet<>();
        for (ReceivingTransaction t : list) plIds.add(t.getPoLineId());
        Map<Long, PoLine> lineMap = new HashMap<>();
        if (!plIds.isEmpty()) poLines.findAllById(plIds).forEach(l -> lineMap.put(l.getId(), l));
        Set<Long> poIds = new HashSet<>();
        for (PoLine l : lineMap.values()) poIds.add(l.getPoId());
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        if (!poIds.isEmpty()) pos.findAllById(poIds).forEach(p -> poMap.put(p.getId(), p));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<Map<String, Object>> txnDtos = new ArrayList<>();
        for (ReceivingTransaction t : list) {
            PoLine l = lineMap.get(t.getPoLineId());
            PurchaseOrder po = l == null ? null : poMap.get(l.getPoId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("receiptId", t.getReceiptId());
            m.put("type", t.getType());
            m.put("parentId", t.getParentId());
            m.put("poLineId", t.getPoLineId());
            m.put("poDistributionId", t.getPoDistributionId());
            m.put("poNumber", po == null ? "" : po.getNumber());
            m.put("lineNumber", l == null ? 0 : l.getLineNumber());
            m.put("description", l == null ? "" : l.getDescription());
            m.put("uom", l == null ? "" : uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("transactionDate", t.getTransactionDate());
            m.put("quantity", t.getQuantity());
            m.put("comments", t.getComments());
            m.put("materialTransactionId", t.getMaterialTransactionId());
            m.put("glJournalId", t.getGlJournalId());
            txnDtos.add(m);
        }

        Map<String, Object> recMap = new LinkedHashMap<>();
        recMap.put("id", r.getId());
        recMap.put("number", r.getNumber());
        recMap.put("operatingUnitId", r.getOperatingUnitId());
        recMap.put("orgId", r.getOrgId());
        recMap.put("supplierId", r.getSupplierId());
        recMap.put("supplierName", supName);
        recMap.put("receiptDate", r.getReceiptDate());
        recMap.put("packingSlip", r.getPackingSlip());
        recMap.put("notes", r.getNotes());

        return Map.of("receipt", recMap, "transactions", txnDtos);
    }

    public List<Map<String, Object>> pendingArea(long orgId) {
        access.ensure(PoPerm.VIEW, ScopeType.InventoryOrg, orgId);
        Map<Long, Receipt> recMap = new HashMap<>();
        receipts.findAll().stream().filter(r -> Objects.equals(r.getOrgId(), orgId)).forEach(r -> recMap.put(r.getId(), r));
        if (recMap.isEmpty()) return List.of();

        List<ReceivingTransaction> allTxns = txns.findAll().stream()
                .filter(t -> recMap.containsKey(t.getReceiptId())).toList();
        Map<Long, List<ReceivingTransaction>> children = new HashMap<>();
        for (ReceivingTransaction t : allTxns) {
            if (t.getParentId() != null) children.computeIfAbsent(t.getParentId(), k -> new ArrayList<>()).add(t);
        }

        Map<Long, String> itemCodes = new HashMap<>();
        items.findAll().forEach(it -> itemCodes.put(it.getId(), it.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (ReceivingTransaction t : allTxns) {
            if (t.getType() != ReceivingTxnType.Receive) continue;
            PoLine l = poLines.findById(t.getPoLineId()).orElse(null);
            if (l == null) continue;
            List<ReceivingTransaction> ch = children.getOrDefault(t.getId(), List.of());
            BigDecimal insp = awaitingInspection(t, ch);
            BigDecimal delv = awaitingDelivery(t, ch, l.getRouting());
            BigDecimal rej = ch.stream().filter(x -> x.getType() == ReceivingTxnType.Reject)
                    .map(ReceivingTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (insp.compareTo(BigDecimal.ZERO) <= 0 && delv.compareTo(BigDecimal.ZERO) <= 0 && rej.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            PurchaseOrder po = pos.findById(l.getPoId()).orElse(null);
            BigDecimal oh = l.getItemId() == null ? BigDecimal.ZERO
                    : onHand.findByOrgIdAndItemId(orgId, l.getItemId()).stream()
                    .map(OnHandBalance::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            Receipt rec = recMap.get(t.getReceiptId());

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("receiptId", rec.getId());
            m.put("receipt", rec.getNumber());
            m.put("poNumber", po == null ? "" : po.getNumber());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemCode", l.getItemId() == null ? null : itemCodes.get(l.getItemId()));
            m.put("description", l.getDescription());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("routing", l.getRouting());
            m.put("received", t.getQuantity());
            m.put("awaitingInspection", l.getRouting() == ReceiptRouting.Inspection ? insp : BigDecimal.ZERO);
            m.put("awaitingDelivery", delv);
            m.put("rejectedToReturn", rej);
            m.put("onHand", oh);
            rows.add(m);
        }
        return rows;
    }

    public byte[] receiptPdf(long id) {
        Receipt r = receipts.findById(id).orElseThrow(() -> new DomainException("Receipt not found."));
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, r.getOperatingUnitId());
        String sup = suppliers.findById(r.getSupplierId()).map(Supplier::getName).orElse("");
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        List<PoPrintService.GrnPdfLine> lines = new ArrayList<>();
        for (ReceivingTransaction t : txns.findByReceiptIdOrderByIdAsc(id)) {
            if (t.getType() != ReceivingTxnType.Receive) continue;
            PoLine l = poLines.findById(t.getPoLineId()).orElseThrow();
            PurchaseOrder po = pos.findById(l.getPoId()).orElseThrow();
            lines.add(new PoPrintService.GrnPdfLine(
                    po.getNumber(), l.getLineNumber(), l.getDescription(),
                    uomCodes.getOrDefault(l.getUomId(), ""), t.getQuantity(), t.getComments()));
        }
        return printSvc.renderGrnPdf(r.getNumber(), r.getReceiptDate(), sup, r.getPackingSlip(), lines);
    }

    private ReceivingTransaction findTxn(long id) {
        return txns.findById(id).orElseThrow(() -> new DomainException("Receiving transaction not found."));
    }

    private void ensurePerm(Receipt r) {
        if (r.getOrgId() != null) access.ensure(PoPerm.RECEIVE, ScopeType.InventoryOrg, r.getOrgId());
        else access.ensure(PoPerm.RECEIVE, ScopeType.OperatingUnit, r.getOperatingUnitId());
    }

    private BigDecimal awaitingInspection(ReceivingTransaction recv) {
        return awaitingInspection(recv, txns.findByParentIdOrderByIdAsc(recv.getId()));
    }

    private BigDecimal awaitingInspection(ReceivingTransaction recv, List<ReceivingTransaction> children) {
        BigDecimal done = children.stream()
                .filter(c -> c.getType() == ReceivingTxnType.Accept || c.getType() == ReceivingTxnType.Reject || c.getType() == ReceivingTxnType.ReturnToVendor)
                .map(ReceivingTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        return recv.getQuantity().subtract(done).max(BigDecimal.ZERO);
    }

    private BigDecimal awaitingDelivery(ReceivingTransaction recv, ReceiptRouting routing) {
        return awaitingDelivery(recv, txns.findByParentIdOrderByIdAsc(recv.getId()), routing);
    }

    private BigDecimal awaitingDelivery(ReceivingTransaction recv, List<ReceivingTransaction> children, ReceiptRouting routing) {
        BigDecimal pool = routing == ReceiptRouting.Inspection
                ? children.stream().filter(c -> c.getType() == ReceivingTxnType.Accept).map(ReceivingTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add)
                : recv.getQuantity().subtract(children.stream().filter(c -> c.getType() == ReceivingTxnType.ReturnToVendor).map(ReceivingTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal delv = children.stream().filter(c -> c.getType() == ReceivingTxnType.Deliver)
                .map(ReceivingTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        return pool.subtract(delv).max(BigDecimal.ZERO);
    }

    private String toJson(Object obj) {
        if (obj == null) return null;
        try { return om.writeValueAsString(obj); } catch (Exception e) { return null; }
    }

    private List<InventoryEngine.TxnLotInput> fromJsonLots(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return Arrays.asList(om.readValue(json, InventoryEngine.TxnLotInput[].class));
        } catch (Exception e) { return null; }
    }

    private List<String> fromJsonSerials(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return Arrays.asList(om.readValue(json, String[].class));
        } catch (Exception e) { return null; }
    }
}
