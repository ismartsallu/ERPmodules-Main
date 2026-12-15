package com.erp.api.modules.demo;

import com.erp.api.modules.ap.*;
import com.erp.api.modules.po.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Component
public class ApInvoiceDemoStep implements DemoStep {
    private final InvoiceService svc;
    private final ApSetupRepository setupsRepo;
    private final PurchaseOrderRepository posRepo;
    private final PoLineRepository poLinesRepo;
    private final ReceivingTransactionRepository recvRepo;
    private final ApHoldRepository holdsRepo;
    private final SupplierRepository supRepo;
    private final SupplierSiteRepository sitesRepo;

    public ApInvoiceDemoStep(
            InvoiceService svc, ApSetupRepository setupsRepo,
            PurchaseOrderRepository posRepo, PoLineRepository poLinesRepo,
            ReceivingTransactionRepository recvRepo, ApHoldRepository holdsRepo,
            SupplierRepository supRepo, SupplierSiteRepository sitesRepo
    ) {
        this.svc = svc;
        this.setupsRepo = setupsRepo;
        this.posRepo = posRepo;
        this.poLinesRepo = poLinesRepo;
        this.recvRepo = recvRepo;
        this.holdsRepo = holdsRepo;
        this.supRepo = supRepo;
        this.sitesRepo = sitesRepo;
    }

    @Override
    public int order() {
        return 170;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        LocalDate lastOpen = LocalDate.of(2026, 10, 28);

        long liab = c.acc("21010"), prepay = c.acc("12020"), variance = c.acc("53010"),
                gain = c.acc("41030"), loss = c.acc("52100");
        for (long ou : c.operatingUnits.values()) {
            ApSetup s = new ApSetup();
            s.setOperatingUnitId(ou);
            s.setLiabilityAccountId(liab);
            s.setPrepaymentAccountId(prepay);
            s.setPriceVarianceAccountId(variance);
            s.setDiscountTakenAccountId(gain);
            s.setExchangeGainAccountId(gain);
            s.setExchangeLossAccountId(loss);
            s.setQtyTolerancePercent(new BigDecimal("5"));
            s.setPriceTolerancePercent(new BigDecimal("2"));
            s.setAmountToleranceAbs(new BigDecimal("100"));
            s.setInvoiceApprovalThreshold(new BigDecimal("100000"));
            setupsRepo.save(s);
        }

        List<PurchaseOrder> pos = posRepo.findAll().stream()
                .filter(p -> p.getType() == PoType.Standard && (p.getStatus() == PoStatus.Approved || p.getStatus() == PoStatus.Closed))
                .sorted(Comparator.comparing(p -> p.getApprovedAt() != null ? p.getApprovedAt() : p.getCreatedAt()))
                .toList();

        int n = 0;
        boolean heldQty = false;
        for (PurchaseOrder po : pos) {
            List<PoLine> lines = poLinesRepo.findByPoIdOrderByLineNumberAsc(po.getId()).stream()
                    .filter(l -> l.getQuantityDelivered().compareTo(l.getQuantityBilled()) > 0)
                    .toList();
            if (lines.isEmpty() || ++n % 4 == 0) continue;

            List<Long> lIds = lines.stream().map(PoLine::getId).toList();
            LocalDate received = recvRepo.findByPoLineIdInOrderByIdAsc(lIds).stream()
                    .filter(t -> t.getType() == ReceivingTxnType.Receive)
                    .map(ReceivingTransaction::getTransactionDate)
                    .max(LocalDate::compareTo)
                    .orElse(lastOpen);
            LocalDate date = received.plusDays(3);
            if (date.isAfter(lastOpen)) date = lastOpen;

            boolean partial = lines.stream().anyMatch(l -> l.getQuantityDelivered().compareTo(l.getQuantity()) < 0);
            boolean overbill = partial && !heldQty;
            boolean dearer = n == 1;

            List<InvoiceService.ApInvoiceLineInput> lineInputs = new ArrayList<>();
            for (PoLine l : lines) {
                BigDecimal qty = overbill ? l.getQuantity().subtract(l.getQuantityBilled())
                        : l.getQuantityDelivered().subtract(l.getQuantityBilled());
                BigDecimal unitPrice = dearer ? l.getUnitPrice().multiply(new BigDecimal("1.08")).setScale(2, RoundingMode.HALF_UP) : null;
                lineInputs.add(new InvoiceService.ApInvoiceLineInput(
                        ApLineType.Item, null, qty, unitPrice, null,
                        l.getTaxCode() != null ? l.getTaxCode() : "VAT15", null,
                        l.getId(), null, null, null
                ));
            }
            ApInvoice inv = svc.save(new InvoiceService.ApInvoiceInput(
                    po.getOperatingUnitId(), ApInvoiceType.Standard, po.getSupplierId(), po.getSupplierSiteId(),
                    "SI-" + po.getNumber(), date, null, po.getCurrency(), null, null,
                    "Invoice for " + po.getNumber(), lineInputs
            ), null, null);
            svc.validate(inv.getId());

            if (overbill) {
                heldQty = true;
                for (ApHold h : holdsRepo.findByInvoiceIdAndStatus(inv.getId(), HoldStatus.Open)) {
                    svc.releaseHold(h.getId(), "Balance confirmed by the supplier as shipped; the buyer accepted the invoice.");
                }
            }
        }

        Map<String, Supplier> sups = new HashMap<>();
        supRepo.findAll().forEach(s -> sups.put(s.getName(), s));
        List<SupplierSite> allSites = sitesRepo.findAll();

        expense(c, sups, allSites, "Red Sea Logistics Co.", "ANT-JED", "RSL-OCT-RENT", c.d(10, 1),
                "Jeddah warehouse rent, October 2026", new BigDecimal("18500"), "200.52020", null, "VAT15", null, ApInvoiceType.Standard);
        expense(c, sups, allSites, "Saudi Electricity Company", "ANT-RUH", "SEC-SEP-2026", c.d(10, 5),
                "Electricity, Riyadh warehouse, September 2026", new BigDecimal("6240"), "140.52030", null, "VAT15", null, ApInvoiceType.Standard);
        expense(c, sups, allSites, "Metrology Partners Ltd", "ANT-RUH", "MP-2026-0117", c.d(10, 12),
                "Technical services: calibration software support, Q3 2026", new BigDecimal("4000"), "100.52070", "WHT5-TECH", "OOS", "USD", ApInvoiceType.Standard);
        expense(c, sups, allSites, "Hijaz Fasteners and Tools Trading", "ANT-JED", "HFT-ADV-1014", c.d(10, 14),
                "Advance payment, Q4 fasteners blanket order", new BigDecimal("15000"), null, null, "VAT15", null, ApInvoiceType.Prepayment);

        recvRepo.findAll().stream()
                .filter(t -> t.getType() == ReceivingTxnType.ReturnToVendor)
                .min(Comparator.comparingLong(ReceivingTransaction::getId))
                .ifPresent(rtv -> svc.validate(svc.debitMemoFromReturn(rtv.getId()).getId()));
    }

    private void expense(
            DemoContext c, Map<String, Supplier> sups, List<SupplierSite> sites,
            String supName, String ouCode, String num, LocalDate date, String desc,
            BigDecimal amount, String acc, String wht, String tax, String cur, ApInvoiceType type
    ) {
        Supplier s = sups.get(supName);
        long ouId = c.operatingUnits.get(ouCode);
        SupplierSite site = sites.stream()
                .filter(x -> x.getSupplierId() == s.getId() && x.getOperatingUnitId() == ouId)
                .findFirst().orElseThrow();
        InvoiceService.ApInvoiceLineInput line = new InvoiceService.ApInvoiceLineInput(
                ApLineType.Item, desc, null, null, amount, tax, wht, null, null,
                type == ApInvoiceType.Prepayment || acc == null ? null : c.acc(acc), null
        );
        ApInvoice inv = svc.save(new InvoiceService.ApInvoiceInput(
                ouId, type, s.getId(), site.getId(), num, date, null, cur, null, null, desc, List.of(line)
        ), null, null);
        svc.validate(inv.getId());
    }
}
