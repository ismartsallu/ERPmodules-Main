package com.erp.api.modules.po;

import com.erp.api.modules.inv.InventoryOrgRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Configuration
public class PoReportsConfig {
    @Bean
    public ErpReport poQuoteComparisonReport(RfqRepository rfqs, RfqService rfqSvc, AccessService access) {
        return new ErpReport() {
            @Override public String code() { return "PO_QUOTE_COMPARISON"; }
            @Override public String title() { return "Quote comparison"; }
            @Override public String module() { return "Purchasing"; }
            @Override public String permission() { return PoPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("rfq", "RFQ number", ParamType.Text, true));
            }

            @Override
            @SuppressWarnings("unchecked")
            public ReportResult run(Map<String, String> args) {
                String num = Objects.requireNonNullElse(args.get("rfq"), "").trim();
                Rfq rfq = rfqs.findByNumber(num).orElseThrow(() -> new DomainException("RFQ not found."));
                access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
                Map<String, Object> detail = rfqSvc.detail(rfq.getId());
                List<Map<String, Object>> sups = (List<Map<String, Object>>) detail.get("suppliers");
                List<Map<String, Object>> lines = (List<Map<String, Object>>) detail.get("lines");

                List<ReportColumn> cols = new ArrayList<>(List.of(
                        new ReportColumn("line", "Line"),
                        new ReportColumn("item", "Item"),
                        new ReportColumn("description", "Description"),
                        new ReportColumn("quantity", "Quantity", "number"),
                        new ReportColumn("uom", "UOM")
                ));
                for (Map<String, Object> s : sups) {
                    cols.add(new ReportColumn("p" + s.get("supplierId"), s.get("name") + " unit price", "number"));
                    cols.add(new ReportColumn("l" + s.get("supplierId"), s.get("name") + " lead (days)", "number"));
                }
                List<Object[]> rows = new ArrayList<>();
                for (Map<String, Object> l : lines) {
                    List<Object> row = new ArrayList<>();
                    row.add(l.get("lineNumber"));
                    row.add(l.get("itemCode"));
                    row.add(l.get("description"));
                    row.add(l.get("quantity"));
                    row.add(l.get("uom"));
                    List<Map<String, Object>> prices = (List<Map<String, Object>>) l.get("prices");
                    for (Map<String, Object> s : sups) {
                        Object sid = s.get("supplierId");
                        Map<String, Object> match = prices.stream()
                                .filter(p -> Objects.equals(p.get("supplierId"), sid))
                                .findFirst().orElse(null);
                        row.add(match == null ? null : match.get("functionalPrice"));
                        row.add(match == null ? null : match.get("leadTimeDays"));
                    }
                    rows.add(row.toArray());
                }
                List<Object> totalRow = new ArrayList<>();
                totalRow.add("Total"); totalRow.add(null); totalRow.add(null); totalRow.add(null); totalRow.add(null);
                for (Map<String, Object> s : sups) {
                    totalRow.add(s.get("total"));
                    totalRow.add(null);
                }
                rows.add(totalRow.toArray());
                return new ReportResult(cols, rows);
            }
        };
    }

    @Bean
    public ErpReport poReceiptsRegisterReport(
            ReceivingTransactionRepository txns, ReceiptRepository receipts,
            SupplierRepository suppliers, PoLineRepository poLines,
            PurchaseOrderRepository pos, AccessService access
    ) {
        return new ErpReport() {
            @Override public String code() { return "PO_RECEIPTS_REGISTER"; }
            @Override public String title() { return "Receipts register"; }
            @Override public String module() { return "Purchasing"; }
            @Override public String permission() { return PoPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true),
                        new ReportParameter("supplier", "Supplier id", ParamType.Number),
                        new ReportParameter("org", "Inventory org", ParamType.Select, false, "/api/inv/orgs")
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                LocalDate from = LocalDate.parse(args.get("from"));
                LocalDate to = LocalDate.parse(args.get("to"));
                Long supId = parseLongOpt(args.get("supplier"));
                Long orgId = parseLongOpt(args.get("org"));
                if (orgId != null) access.ensure(PoPerm.VIEW, ScopeType.InventoryOrg, orgId);

                Map<Long, Receipt> recMap = new HashMap<>();
                receipts.findAll().forEach(r -> recMap.put(r.getId(), r));
                Map<Long, String> supNames = new HashMap<>();
                suppliers.findAll().forEach(s -> supNames.put(s.getId(), s.getName()));
                Map<Long, PoLine> lineMap = new HashMap<>();
                poLines.findAll().forEach(l -> lineMap.put(l.getId(), l));
                Map<Long, PurchaseOrder> poMap = new HashMap<>();
                pos.findAll().forEach(p -> poMap.put(p.getId(), p));

                List<Object[]> rows = new ArrayList<>();
                txns.findAll().stream()
                        .filter(t -> t.getType() == ReceivingTxnType.Receive)
                        .filter(t -> !t.getTransactionDate().isBefore(from) && !t.getTransactionDate().isAfter(to))
                        .filter(t -> {
                            Receipt r = recMap.get(t.getReceiptId());
                            return r != null && (supId == null || r.getSupplierId() == supId)
                                    && (orgId == null || Objects.equals(r.getOrgId(), orgId));
                        })
                        .sorted(Comparator.comparing(ReceivingTransaction::getTransactionDate)
                                .thenComparing(t -> recMap.get(t.getReceiptId()).getNumber()))
                        .forEach(t -> {
                            Receipt r = recMap.get(t.getReceiptId());
                            PoLine l = lineMap.get(t.getPoLineId());
                            PurchaseOrder p = l == null ? null : poMap.get(l.getPoId());
                            BigDecimal val = l == null || p == null ? BigDecimal.ZERO
                                    : t.getQuantity().multiply(l.getUnitPrice()).multiply(p.getRate()).setScale(2, RoundingMode.HALF_UP);
                            rows.add(new Object[]{
                                    t.getTransactionDate(), r.getNumber(), supNames.getOrDefault(r.getSupplierId(), ""),
                                    r.getPackingSlip(), p == null ? "" : p.getNumber(), l == null ? 0 : l.getLineNumber(),
                                    l == null ? "" : l.getDescription(), t.getQuantity(), l == null ? BigDecimal.ZERO : l.getUnitPrice(),
                                    p == null ? "" : p.getCurrency(), val
                            });
                        });
                List<ReportColumn> cols = List.of(
                        new ReportColumn("date", "Date", "date"), new ReportColumn("receipt", "GRN"),
                        new ReportColumn("supplier", "Supplier"), new ReportColumn("packingSlip", "Packing slip"),
                        new ReportColumn("po", "PO"), new ReportColumn("line", "Line", "number"),
                        new ReportColumn("description", "Description"), new ReportColumn("quantity", "Quantity", "number"),
                        new ReportColumn("unitPrice", "Unit price", "number"), new ReportColumn("currency", "Currency"),
                        new ReportColumn("value", "Value (functional)", "number")
                );
                return new ReportResult(cols, rows);
            }
        };
    }

    @Bean
    public ErpReport poUninvoicedReceiptsReport(
            PoLineRepository poLines, PurchaseOrderRepository pos,
            SupplierRepository suppliers, AccessService access
    ) {
        return new ErpReport() {
            @Override public String code() { return "PO_UNINVOICED_RECEIPTS"; }
            @Override public String title() { return "Uninvoiced receipts (accrual)"; }
            @Override public String module() { return "Purchasing"; }
            @Override public String permission() { return PoPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("supplier", "Supplier id", ParamType.Number));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                Long supId = parseLongOpt(args.get("supplier"));
                List<Long> allowed = access.visibleOus(PoPerm.VIEW);
                Map<Long, PurchaseOrder> poMap = new HashMap<>();
                pos.findAll().forEach(p -> {
                    if (allowed == null || allowed.contains(p.getOperatingUnitId())) poMap.put(p.getId(), p);
                });
                Map<Long, String> supNames = new HashMap<>();
                suppliers.findAll().forEach(s -> supNames.put(s.getId(), s.getName()));

                List<Object[]> rows = new ArrayList<>();
                BigDecimal totalVal = BigDecimal.ZERO;
                for (PoLine l : poLines.findAll()) {
                    if (l.getQuantityDelivered().compareTo(l.getQuantityBilled()) <= 0) continue;
                    PurchaseOrder p = poMap.get(l.getPoId());
                    if (p == null || (supId != null && p.getSupplierId() != supId)) continue;
                    BigDecimal uninv = l.getQuantityDelivered().subtract(l.getQuantityBilled());
                    BigDecimal val = uninv.multiply(l.getUnitPrice()).multiply(p.getRate()).setScale(2, RoundingMode.HALF_UP);
                    totalVal = totalVal.add(val);
                    rows.add(new Object[]{
                            p.getNumber(), supNames.getOrDefault(p.getSupplierId(), ""), l.getLineNumber(),
                            l.getDescription(), l.getQuantityDelivered(), l.getQuantityBilled(), uninv,
                            l.getUnitPrice(), val
                    });
                }
                rows.add(new Object[]{"Total", null, null, null, null, null, null, null, totalVal});
                List<ReportColumn> cols = List.of(
                        new ReportColumn("po", "PO"), new ReportColumn("supplier", "Supplier"),
                        new ReportColumn("line", "Line", "number"), new ReportColumn("description", "Description"),
                        new ReportColumn("delivered", "Delivered", "number"), new ReportColumn("billed", "Billed", "number"),
                        new ReportColumn("uninvoiced", "Uninvoiced qty", "number"), new ReportColumn("unitPrice", "Unit price", "number"),
                        new ReportColumn("value", "Value (functional)", "number")
                );
                return new ReportResult(cols, rows);
            }
        };
    }

    private static Long parseLongOpt(String s) {
        if (s == null || s.isBlank()) return null;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return null; }
    }
}
