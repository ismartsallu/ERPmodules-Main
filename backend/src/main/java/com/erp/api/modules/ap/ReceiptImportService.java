package com.erp.api.modules.ap;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class ReceiptImportService {
    private static final ReentrantLock IMPORT_LOCK = new ReentrantLock();

    private final ReceivingTransactionRepository recvTxns;
    private final ReceiptRepository receipts;
    private final PoLineRepository poLines;
    private final PoDistributionRepository poDists;
    private final PurchaseOrderRepository pos;
    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final ApInvoiceRepository invoices;
    private final ApInvoiceLineRepository invLines;
    private final ApReceiptImportRunRepository runs;
    private final ApReceiptImportResultRepository results;
    private final InvoiceService invoiceSvc;
    private final AccessService access;
    private final PlatformTransactionManager txManager;

    public ReceiptImportService(
            ReceivingTransactionRepository recvTxns, ReceiptRepository receipts,
            PoLineRepository poLines, PoDistributionRepository poDists,
            PurchaseOrderRepository pos, SupplierRepository suppliers,
            SupplierSiteRepository sites, ApInvoiceRepository invoices,
            ApInvoiceLineRepository invLines, ApReceiptImportRunRepository runs,
            ApReceiptImportResultRepository results, InvoiceService invoiceSvc,
            AccessService access, PlatformTransactionManager txManager
    ) {
        this.recvTxns = recvTxns;
        this.receipts = receipts;
        this.poLines = poLines;
        this.poDists = poDists;
        this.pos = pos;
        this.suppliers = suppliers;
        this.sites = sites;
        this.invoices = invoices;
        this.invLines = invLines;
        this.runs = runs;
        this.results = results;
        this.invoiceSvc = invoiceSvc;
        this.access = access;
        this.txManager = txManager;
    }

    public record ReceiptImportInput(
            Long operatingUnitId, Long supplierId, Long supplierSiteId, Long receiptId,
            LocalDate receiptFrom, LocalDate receiptTo, ReceiptImportGrouping groupBy,
            LocalDate invoiceDate, LocalDate glDate, Boolean validate, Boolean payOnReceiptOnly
    ) {}

    public record ReceiptCandidate(
            long operatingUnitId, long supplierId, String supplierName, long poSiteId,
            long poId, String poNumber, String currency, Long paymentTermId,
            long receiptId, String receiptNumber, LocalDate receiptDate, long transactionId,
            long poLineId, int poLineNumber, long poDistributionId, String description,
            BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount
    ) {}

    public List<ReceiptCandidate> candidates(ReceiptImportInput p) {
        if (p.operatingUnitId() != null) access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, p.operatingUnitId());
        List<Long> allowedOus = access.visibleOus(ApPerm.INVOICE_ENTER);
        Set<Long> ousSet = allowedOus == null ? null : new HashSet<>(allowedOus);

        Map<Long, Receipt> rcptMap = new HashMap<>();
        receipts.findAll().forEach(r -> rcptMap.put(r.getId(), r));
        Map<Long, PoLine> plMap = new HashMap<>();
        poLines.findAll().forEach(pl -> plMap.put(pl.getId(), pl));
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        pos.findAll().forEach(po -> poMap.put(po.getId(), po));
        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));

        List<ReceivingTransaction> deliveries = recvTxns.findAll().stream()
                .filter(t -> t.getType() == ReceivingTxnType.Deliver && t.getPoDistributionId() != null)
                .toList();
        if (deliveries.isEmpty()) return List.of();

        Set<Long> matchedDistIds = new HashSet<>();
        List<ReceivingTransaction> matchingRows = new ArrayList<>();
        for (ReceivingTransaction t : deliveries) {
            Receipt r = rcptMap.get(t.getReceiptId());
            PoLine pl = plMap.get(t.getPoLineId());
            if (r == null || pl == null || pl.getStatus() == PoLineStatus.Cancelled) continue;
            PurchaseOrder po = poMap.get(pl.getPoId());
            if (po == null || po.getType() != PoType.Standard
                    || (po.getStatus() != PoStatus.Approved && po.getStatus() != PoStatus.Closed)) continue;
            if (ousSet != null && !ousSet.contains(r.getOperatingUnitId())) continue;
            if (p.operatingUnitId() != null && r.getOperatingUnitId() != p.operatingUnitId()) continue;
            if (p.supplierId() != null && po.getSupplierId() != p.supplierId()) continue;
            if (p.receiptId() != null && r.getId() != p.receiptId()) continue;
            if (p.receiptFrom() != null && r.getReceiptDate().isBefore(p.receiptFrom())) continue;
            if (p.receiptTo() != null && r.getReceiptDate().isAfter(p.receiptTo())) continue;
            matchingRows.add(t);
            matchedDistIds.add(t.getPoDistributionId());
        }
        if (matchingRows.isEmpty()) return List.of();

        Map<Long, PoDistribution> distMap = new HashMap<>();
        poDists.findAllById(matchedDistIds).forEach(d -> distMap.put(d.getId(), d));

        Map<Long, ApInvoice> invMap = new HashMap<>();
        invoices.findAll().forEach(i -> invMap.put(i.getId(), i));
        Map<Long, BigDecimal> draftDistQty = new HashMap<>();
        for (ApInvoiceLine l : invLines.findByPoDistributionIdIn(matchedDistIds)) {
            ApInvoice inv = invMap.get(l.getInvoiceId());
            if (inv != null && inv.getStatus() == ApInvoiceStatus.Draft && inv.getType() == ApInvoiceType.Standard && l.getPoDistributionId() != null) {
                draftDistQty.merge(l.getPoDistributionId(), l.getQuantity() == null ? BigDecimal.ZERO : l.getQuantity(), BigDecimal::add);
            }
        }

        List<ReceivingTransaction> allDistDeliveries = deliveries.stream()
                .filter(t -> matchedDistIds.contains(t.getPoDistributionId()))
                .sorted(Comparator.comparing(ReceivingTransaction::getTransactionDate).thenComparingLong(ReceivingTransaction::getId))
                .toList();
        List<Long> txnIds = allDistDeliveries.stream().map(ReceivingTransaction::getId).toList();
        Map<Long, BigDecimal> linkedTxnQty = new HashMap<>();
        if (!txnIds.isEmpty()) {
            for (ApInvoiceLine l : invLines.findByReceivingTransactionIdIn(txnIds)) {
                ApInvoice inv = invMap.get(l.getInvoiceId());
                if (inv != null && inv.getStatus() != ApInvoiceStatus.Cancelled && l.getReceivingTransactionId() != null) {
                    linkedTxnQty.merge(l.getReceivingTransactionId(), l.getQuantity() == null ? BigDecimal.ZERO : l.getQuantity(), BigDecimal::add);
                }
            }
        }

        Map<Long, List<ReceivingTransaction>> byDist = new HashMap<>();
        for (ReceivingTransaction t : allDistDeliveries) {
            byDist.computeIfAbsent(t.getPoDistributionId(), k -> new ArrayList<>()).add(t);
        }
        Map<Long, BigDecimal> openByTxn = new HashMap<>();
        for (Map.Entry<Long, List<ReceivingTransaction>> e : byDist.entrySet()) {
            PoDistribution d = distMap.get(e.getKey());
            if (d == null) continue;
            BigDecimal invoiced = d.getQuantityBilled().add(draftDistQty.getOrDefault(d.getId(), BigDecimal.ZERO));
            BigDecimal cap = d.getQuantityDelivered().subtract(invoiced).max(BigDecimal.ZERO);
            BigDecimal totalLinked = e.getValue().stream().map(t -> linkedTxnQty.getOrDefault(t.getId(), BigDecimal.ZERO))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal unlinked = invoiced.subtract(totalLinked).max(BigDecimal.ZERO);
            for (ReceivingTransaction t : e.getValue()) {
                BigDecimal left = t.getQuantity().subtract(linkedTxnQty.getOrDefault(t.getId(), BigDecimal.ZERO)).max(BigDecimal.ZERO);
                BigDecimal taken = left.min(unlinked);
                unlinked = unlinked.subtract(taken);
                BigDecimal bill = left.subtract(taken).min(cap);
                cap = cap.subtract(bill);
                openByTxn.put(t.getId(), bill);
            }
        }

        List<ReceiptCandidate> out = new ArrayList<>();
        for (ReceivingTransaction t : matchingRows) {
            BigDecimal openQty = openByTxn.getOrDefault(t.getId(), BigDecimal.ZERO);
            if (openQty.compareTo(BigDecimal.ZERO) <= 0) continue;
            Receipt r = rcptMap.get(t.getReceiptId());
            PoLine pl = plMap.get(t.getPoLineId());
            PurchaseOrder po = poMap.get(pl.getPoId());
            Supplier sup = supMap.get(po.getSupplierId());
            out.add(new ReceiptCandidate(
                    r.getOperatingUnitId(), po.getSupplierId(), sup == null ? "" : sup.getName(), po.getSupplierSiteId(),
                    po.getId(), po.getNumber(), po.getCurrency(), po.getPaymentTermId(),
                    r.getId(), r.getNumber(), r.getReceiptDate(), t.getId(),
                    pl.getId(), pl.getLineNumber(), t.getPoDistributionId(), pl.getDescription(),
                    openQty, pl.getUnitPrice(), ApRules.round2(openQty.multiply(pl.getUnitPrice()))
            ));
        }
        out.sort(Comparator.comparing(ReceiptCandidate::receiptDate)
                .thenComparing(ReceiptCandidate::receiptNumber)
                .thenComparingInt(ReceiptCandidate::poLineNumber));
        return out;
    }

    public ApReceiptImportRun run(ReceiptImportInput p, boolean automatic) {
        if (!IMPORT_LOCK.tryLock()) {
            throw new DomainException("Another receipt import is running. Try again when it has finished.");
        }
        try {
            return runLocked(p, automatic);
        } finally {
            IMPORT_LOCK.unlock();
        }
    }

    private ApReceiptImportRun runLocked(ReceiptImportInput p, boolean automatic) {
        LocalDate glDate = p.glDate() != null ? p.glDate() : LocalDate.now(ZoneOffset.UTC);
        ReceiptImportGrouping grpBy = p.groupBy() == null ? ReceiptImportGrouping.Receipt : p.groupBy();
        boolean validate = p.validate() == null || p.validate();
        boolean porOnly = Boolean.TRUE.equals(p.payOnReceiptOnly());

        List<ReceiptCandidate> cands = candidates(p);
        List<SupplierSite> allSites = sites.findAll();

        ApReceiptImportRun run = new ApReceiptImportRun();
        run.setAutomatic(automatic);
        run.setOperatingUnitId(p.operatingUnitId());
        run.setSupplierId(p.supplierId());
        run.setSupplierSiteId(p.supplierSiteId());
        run.setReceiptId(p.receiptId());
        run.setReceiptFrom(p.receiptFrom());
        run.setReceiptTo(p.receiptTo());
        run.setGroupBy(grpBy);
        run.setInvoiceDate(p.invoiceDate());
        run.setGlDate(glDate);
        run.setValidateFlag(validate);
        run.setPayOnReceiptOnly(porOnly);
        runs.saveAndFlush(run);
        run.setNumber(String.format("RI-%06d", run.getId()));
        run = runs.saveAndFlush(run);

        record Key(long ouId, long supId, Long siteId, String cur, long rcptKey) {}
        record Pair(ReceiptCandidate c, SupplierSite site) {}

        Map<Key, List<ReceiptCandidate>> grouped = new LinkedHashMap<>();
        for (ReceiptCandidate c : cands) {
            SupplierSite poSite = allSites.stream().filter(s -> s.getId() == c.poSiteId()).findFirst().orElse(null);
            SupplierSite paySite = (poSite != null && poSite.isPay() && poSite.isActive()) ? poSite
                    : allSites.stream().filter(s -> s.getSupplierId() == c.supplierId()
                                    && s.getOperatingUnitId() == c.operatingUnitId()
                                    && s.isPay() && s.isActive())
                            .min(Comparator.comparingLong(SupplierSite::getId)).orElse(null);
            if (p.supplierSiteId() != null && (paySite == null || paySite.getId() != p.supplierSiteId())) continue;
            if (porOnly && (paySite == null || !paySite.isPayOnReceipt())) continue;
            Key k = new Key(c.operatingUnitId(), c.supplierId(), paySite == null ? null : paySite.getId(),
                    c.currency(), grpBy == ReceiptImportGrouping.Receipt ? c.receiptId() : 0L);
            grouped.computeIfAbsent(k, x -> new ArrayList<>()).add(c);
        }

        List<ApReceiptImportResult> resList = new ArrayList<>();
        int kNum = 0;
        TransactionTemplate tt = new TransactionTemplate(txManager);
        tt.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        for (Map.Entry<Key, List<ReceiptCandidate>> e : grouped.entrySet()) {
            Key k = e.getKey();
            List<ReceiptCandidate> lines = e.getValue();
            ReceiptCandidate first = lines.get(0);
            String rcptNames = String.join(", ", lines.stream().map(ReceiptCandidate::receiptNumber).distinct().toList());

            ApReceiptImportResult res = new ApReceiptImportResult();
            res.setRunId(run.getId());
            res.setOperatingUnitId(k.ouId());
            res.setSupplierId(k.supId());
            res.setSupplierSiteId(k.siteId());
            res.setReceipts(rcptNames.length() > 1000 ? rcptNames.substring(0, 1000) : rcptNames);
            res.setLineCount(lines.size());
            res.setCurrency(k.cur());
            res.setAmount(lines.stream().map(ReceiptCandidate::amount).reduce(BigDecimal.ZERO, BigDecimal::add));

            final int seqIdx = ++kNum;
            final ApReceiptImportRun curRun = run;
            try {
                if (k.siteId() == null) {
                    throw new DomainException("Supplier " + first.supplierName() + " has no active pay site in this operating unit.");
                }
                ApInvoice createdInv = tt.execute(st -> {
                    String num = freeNumber(first.supplierId(),
                            grpBy == ReceiptImportGrouping.Receipt ? "ERS-" + first.receiptNumber() : "ERS-" + curRun.getNumber() + "-" + seqIdx);
                    LocalDate invDate = p.invoiceDate() != null ? p.invoiceDate()
                            : lines.stream().map(ReceiptCandidate::receiptDate).max(LocalDate::compareTo).orElse(glDate);
                    List<Long> distinctTerms = lines.stream().map(ReceiptCandidate::paymentTermId).filter(Objects::nonNull).distinct().toList();
                    Long termId = distinctTerms.size() == 1 ? distinctTerms.get(0) : null;
                    LocalDate useGl = glDate.isBefore(invDate) ? invDate : glDate;

                    List<InvoiceService.ApInvoiceLineInput> invLineInputs = lines.stream()
                            .map(l -> new InvoiceService.ApInvoiceLineInput(
                                    ApLineType.Item,
                                    l.poNumber() + "/" + l.poLineNumber() + " " + l.description() + " (GRN " + l.receiptNumber() + ")",
                                    l.quantity(), l.unitPrice(), null, null, null,
                                    l.poLineId(), l.poDistributionId(), null, l.transactionId()
                            )).toList();

                    return invoiceSvc.save(new InvoiceService.ApInvoiceInput(
                            k.ouId(), ApInvoiceType.Standard, k.supId(), k.siteId(), num, invDate, useGl,
                            k.cur(), null, termId, "Pay on receipt: " + rcptNames, invLineInputs
                    ), null, null);
                });

                res.setInvoiceId(createdInv.getId());
                res.setAmount(createdInv.getAmount());
                res.setStatus(ReceiptImportResultStatus.Draft);

                if (validate) {
                    try {
                        ApInvoice valInv = tt.execute(st -> invoiceSvc.validate(createdInv.getId()));
                        res.setStatus(valInv.isHasOpenHolds() ? ReceiptImportResultStatus.OnHold : ReceiptImportResultStatus.Validated);
                    } catch (DomainException ex) {
                        res.setMessage("Created as draft; validation failed: " + ex.getMessage());
                    }
                }
            } catch (DomainException ex) {
                res.setStatus(ReceiptImportResultStatus.Error);
                res.setMessage(ex.getMessage());
            }
            results.save(res);
            resList.add(res);
        }

        List<ApReceiptImportResult> made = resList.stream().filter(r -> r.getInvoiceId() != null).toList();
        run.setInvoicesCreated(made.size());
        run.setTotalAmount(made.stream().map(ApReceiptImportResult::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        int errCount = (int) resList.stream().filter(r -> r.getStatus() == ReceiptImportResultStatus.Error || r.getMessage() != null).count();
        run.setErrors(errCount);
        run.setStatus(resList.isEmpty() ? ReceiptImportRunStatus.NothingToImport
                : errCount > 0 ? ReceiptImportRunStatus.CompletedWithErrors : ReceiptImportRunStatus.Completed);
        return runs.save(run);
    }

    private String freeNumber(long supplierId, String wanted) {
        Set<String> taken = new HashSet<>();
        invoices.findBySupplierIdAndSupplierInvoiceNumberStartingWith(supplierId, wanted)
                .forEach(i -> taken.add(i.getSupplierInvoiceNumber()));
        if (!taken.contains(wanted)) return wanted;
        for (int n = 2; ; n++) {
            String candidate = wanted + "-" + n;
            if (!taken.contains(candidate)) return candidate;
        }
    }

    public List<ApReceiptImportRun> listRuns() {
        List<Long> ous = access.visibleOus(ApPerm.VIEW);
        return runs.findAllByOrderByIdDesc().stream()
                .filter(r -> ous == null
                        || (r.getOperatingUnitId() != null ? ous.contains(r.getOperatingUnitId())
                                : results.existsByRunIdAndOperatingUnitIdIn(r.getId(), ous)))
                .limit(100)
                .toList();
    }

    public Map<String, Object> runDetail(long id) {
        ApReceiptImportRun run = runs.findById(id).orElse(null);
        if (run == null) return null;
        List<Long> ous = access.visibleOus(ApPerm.VIEW);
        Set<Long> ouSet = ous == null ? null : new HashSet<>(ous);
        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, ApInvoice> invMap = new HashMap<>();
        invoices.findAll().forEach(i -> invMap.put(i.getId(), i));

        List<Map<String, Object>> resViews = results.findByRunIdOrderByIdAsc(id).stream()
                .filter(r -> ouSet == null || ouSet.contains(r.getOperatingUnitId()))
                .map(r -> {
                    Supplier sp = supMap.get(r.getSupplierId());
                    ApInvoice inv = r.getInvoiceId() == null ? null : invMap.get(r.getInvoiceId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", r.getId());
                    m.put("operatingUnitId", r.getOperatingUnitId());
                    m.put("supplierId", r.getSupplierId());
                    m.put("supplierName", sp == null ? "" : sp.getName());
                    m.put("receipts", r.getReceipts());
                    m.put("lines", r.getLineCount());
                    m.put("currency", r.getCurrency());
                    m.put("amount", r.getAmount());
                    m.put("invoiceId", r.getInvoiceId());
                    m.put("invoiceNumber", inv == null ? null : inv.getNumber());
                    m.put("supplierInvoiceNumber", inv == null ? null : inv.getSupplierInvoiceNumber());
                    m.put("status", r.getStatus().name());
                    m.put("message", r.getMessage());
                    return m;
                }).toList();
        return Map.of("run", run, "results", resViews);
    }
}
