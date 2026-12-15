package com.erp.api.modules.inv;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.AccountingPeriod;
import com.erp.api.modules.org.AccountingPeriodRepository;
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
public class InvCoreAndPlanReportsConfig {
    private static InventoryOrg orgArg(Map<String, String> args, InvInquiryHelper inquiry) {
        try {
            long id = Long.parseLong(Objects.requireNonNullElse(args.get("org"), ""));
            return inquiry.org(id, InvPerm.VIEW);
        } catch (Exception e) {
            if (e instanceof DomainException de) throw de;
            throw new DomainException("Inventory org must be a valid id.");
        }
    }

    private static int intArg(Map<String, String> args, String key, int fallback) {
        try {
            String raw = args.get(key);
            if (raw == null || raw.isBlank()) return fallback;
            int v = Integer.parseInt(raw.trim());
            return v >= 0 ? v : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private static long physicalArg(Map<String, String> args, PhysicalInventoryRepository physRepo, InvInquiryHelper inquiry) {
        long id;
        try {
            id = Long.parseLong(Objects.requireNonNullElse(args.get("physical"), ""));
        } catch (Exception e) {
            throw new DomainException("Physical inventory must be a valid id.");
        }
        PhysicalInventory p = physRepo.findById(id).orElseThrow(() -> new DomainException("Physical inventory not found."));
        inquiry.org(p.getOrgId(), InvPerm.VIEW);
        return id;
    }

    @Bean
    public ErpReport invOnHandValuationReport(InvInquiryHelper inquiry, InvValuationHelper val, SubInventoryRepository subRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_ONHAND_VALUATION"; }
            @Override public String title() { return "On-hand valuation"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"),
                        new ReportParameter("asOf", "As of date", ParamType.Date));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                LocalDate asOf = args.get("asOf") != null ? LocalDate.parse(args.get("asOf")) : InvInquiryHelper.today();
                List<InvValuationHelper.ValuationRow> rows = val.asOf(org, asOf);
                Map<Long, InvInquiryHelper.ItemInfo> items = inquiry.items(rows.stream().map(InvValuationHelper.ValuationRow::itemId).toList());
                Map<Long, String> subs = new HashMap<>();
                subRepo.findByOrgId(org.getId()).forEach(s -> subs.put(s.getId(), s.getCode()));
                List<Object[]> list = new ArrayList<>();
                rows.stream()
                        .sorted(Comparator.comparing((InvValuationHelper.ValuationRow r) -> {
                            InvInquiryHelper.ItemInfo i = items.get(r.itemId());
                            return i == null ? "" : i.code();
                        }).thenComparingLong(InvValuationHelper.ValuationRow::subInventoryId))
                        .forEach(r -> {
                            InvInquiryHelper.ItemInfo i = items.get(r.itemId());
                            list.add(new Object[]{i == null ? null : i.code(), i == null ? null : i.description(),
                                    i == null ? null : i.uom(), subs.get(r.subInventoryId()),
                                    r.quantity(), r.unitCost(), r.value()});
                        });
                BigDecimal tot = rows.stream().map(InvValuationHelper.ValuationRow::value).reduce(BigDecimal.ZERO, BigDecimal::add);
                list.add(new Object[]{"Total", null, null, null, null, null, tot});
                return new ReportResult(List.of(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("subInventory", "Sub-inventory"),
                        new ReportColumn("quantity", "Quantity", "number"), new ReportColumn("unitCost", "Unit cost", "number"),
                        new ReportColumn("value", "Value", "number")), list);
            }
        };
    }

    @Bean
    public ErpReport invTxnRegisterReport(InvInquiryHelper inquiry) {
        return new ErpReport() {
            @Override public String code() { return "INV_TXN_REGISTER"; }
            @Override public String title() { return "Inventory transaction register"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"),
                        new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true),
                        new ReportParameter("transactionTypeId", "Transaction type", ParamType.Select, false, "/api/inv/transaction-types"));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                Long typeId = args.get("transactionTypeId") != null ? Long.parseLong(args.get("transactionTypeId")) : null;
                List<InvInquiryHelper.TxnRow> rows = inquiry.transactions(
                        org.getId(), LocalDate.parse(args.get("from")), LocalDate.parse(args.get("to")),
                        null, typeId, null, null);
                List<Object[]> out = rows.stream().limit(ReportRunner.MAX_ROWS + 1)
                        .map(r -> new Object[]{r.transactionDate(), r.transactionType(), r.itemCode(), r.subInventory(),
                                r.locator(), r.lotNumber(), r.quantity(), r.uom(), r.unitCost(), r.value(), r.reference(), r.glJournalId()})
                        .toList();
                return new ReportResult(List.of(
                        new ReportColumn("date", "Date"), new ReportColumn("type", "Type"),
                        new ReportColumn("item", "Item"), new ReportColumn("subInventory", "Sub-inventory"),
                        new ReportColumn("locator", "Locator"), new ReportColumn("lot", "Lot"),
                        new ReportColumn("quantity", "Quantity (primary UOM)", "number"), new ReportColumn("uom", "UOM"),
                        new ReportColumn("unitCost", "Unit cost", "number"), new ReportColumn("value", "Value", "number"),
                        new ReportColumn("reference", "Reference"), new ReportColumn("journal", "GL journal id")), out);
            }
        };
    }

    @Bean
    public ErpReport invExpiryReport(InvInquiryHelper inquiry) {
        return new ErpReport() {
            @Override public String code() { return "INV_EXPIRY"; }
            @Override public String title() { return "Lot expiry"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"),
                        new ReportParameter("days", "Expiring within (days)", ParamType.Number));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                LocalDate today = InvInquiryHelper.today();
                LocalDate cutoff = today.plusDays(intArg(args, "days", 30));
                List<InvInquiryHelper.OnHandRow> rows = inquiry.onHand(org, null, null, null, null, null, null, true)
                        .stream()
                        .filter(r -> r.expiryDate() != null && !r.expiryDate().isAfter(cutoff))
                        .sorted(Comparator.comparing(InvInquiryHelper.OnHandRow::expiryDate)
                                .thenComparing(InvInquiryHelper.OnHandRow::itemCode))
                        .toList();
                List<Object[]> out = rows.stream()
                        .map(r -> new Object[]{r.itemCode(), r.description(), r.lot(), r.expiryDate(),
                                r.expiryDate().toEpochDay() - today.toEpochDay(), r.lotStatus(),
                                r.subInventory(), r.locator(), r.quantity(), r.uom(), r.value()})
                        .toList();
                return new ReportResult(List.of(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("lot", "Lot"), new ReportColumn("expiry", "Expiry date"),
                        new ReportColumn("daysLeft", "Days left", "number"), new ReportColumn("lotStatus", "Lot status"),
                        new ReportColumn("subInventory", "Sub-inventory"), new ReportColumn("locator", "Locator"),
                        new ReportColumn("quantity", "Quantity", "number"), new ReportColumn("uom", "UOM"),
                        new ReportColumn("value", "Value", "number")), out);
            }
        };
    }

    @Bean
    public ErpReport invSlowMovingReport(InvInquiryHelper inquiry, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_SLOW_MOVING"; }
            @Override public String title() { return "Slow-moving items"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"),
                        new ReportParameter("days", "No issue in last (days)", ParamType.Number));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                LocalDate cutoff = InvInquiryHelper.today().minusDays(intArg(args, "days", 90));
                List<InvInquiryHelper.OnHandRow> onHand = InvInquiryHelper.group(
                        inquiry.onHand(org, null, null, null, null, null, null, false), "item");
                Map<Long, LocalDate> lastIssue = new HashMap<>();
                for (MaterialTransaction t : matTxnRepo.findByOrgId(org.getId())) {
                    if (t.getAction() == TxnAction.Issue || t.getAction() == TxnAction.OrgTransferShip) {
                        lastIssue.merge(t.getItemId(), t.getTransactionDate(), (a, b) -> a.isAfter(b) ? a : b);
                    }
                }
                List<Object[]> out = onHand.stream()
                        .filter(r -> r.quantity().compareTo(BigDecimal.ZERO) > 0)
                        .filter(r -> {
                            LocalDate d = lastIssue.get(r.itemId());
                            return d == null || d.isBefore(cutoff);
                        })
                        .sorted(Comparator.comparing(InvInquiryHelper.OnHandRow::value).reversed())
                        .map(r -> new Object[]{r.itemCode(), r.description(), r.uom(), r.quantity(),
                                r.unitCost(), r.value(), lastIssue.get(r.itemId())})
                        .toList();
                return new ReportResult(List.of(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("quantity", "Quantity", "number"),
                        new ReportColumn("unitCost", "Unit cost", "number"), new ReportColumn("value", "Value", "number"),
                        new ReportColumn("lastIssue", "Last issue")), out);
            }
        };
    }

    @Bean
    public ErpReport invGlReconReport(InvInquiryHelper inquiry, InvValuationHelper val,
                                      AccountingPeriodRepository accPeriodRepo, GlBalanceService balanceService,
                                      SubInventoryRepository subRepo, CodeCombinationRepository ccRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_GL_RECON"; }
            @Override public String title() { return "Inventory to GL reconciliation"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"),
                        new ReportParameter("period", "GL period id", ParamType.Number, true));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                long periodId;
                try { periodId = Long.parseLong(args.get("period")); }
                catch (Exception e) { throw new DomainException("Period must be a valid period id."); }
                AccountingPeriod period = accPeriodRepo.findById(periodId).orElseThrow(() -> new DomainException("Period not found."));
                List<GlBalanceService.GlBalanceRow> gl = balanceService.get(org.getLedgerId(), periodId, BalanceType.Actual, 0L, null);
                List<InvValuationHelper.ValuationRow> valuation = val.asOf(org, period.getEndDate());
                Map<Long, Long> subAccounts = new HashMap<>();
                subRepo.findByOrgId(org.getId()).forEach(s -> subAccounts.put(s.getId(), s.getInventoryAccountId()));

                Map<Long, BigDecimal> valByAcct = new HashMap<>();
                for (var v : valuation) {
                    Long a = subAccounts.get(v.subInventoryId());
                    if (a == null) a = org.getInventoryAccountId();
                    long key = a == null ? 0L : a;
                    valByAcct.merge(key, v.value(), BigDecimal::add);
                }
                Set<Long> allAccts = new LinkedHashSet<>(valByAcct.keySet());
                subAccounts.values().stream().filter(Objects::nonNull).forEach(allAccts::add);
                if (org.getInventoryAccountId() != null) allAccts.add(org.getInventoryAccountId());

                Map<Long, String> codes = new HashMap<>();
                Set<Long> nonZeroAccts = allAccts.stream().filter(a -> a != 0L).collect(java.util.stream.Collectors.toSet());
                if (!nonZeroAccts.isEmpty()) ccRepo.findByIdIn(nonZeroAccts).forEach(c -> codes.put(c.getId(), c.getCode()));
                Map<Long, GlBalanceService.GlBalanceRow> glByCcid = new HashMap<>();
                gl.forEach(r -> glByCcid.put(r.ccid(), r));

                record Line(String code, String desc, BigDecimal val, BigDecimal gl) {}
                List<Line> lines = allAccts.stream().map(acc -> {
                    GlBalanceService.GlBalanceRow glRow = glByCcid.get(acc);
                    BigDecimal v = valByAcct.getOrDefault(acc, BigDecimal.ZERO);
                    BigDecimal g = glRow != null ? glRow.ending() : BigDecimal.ZERO;
                    String code = acc == 0L ? "UNMAPPED" : glRow != null ? glRow.code() : codes.getOrDefault(acc, "");
                    String desc = acc == 0L ? "Sub-inventories without an inventory account"
                            : glRow != null ? glRow.description() : code;
                    return new Line(code, desc, v, g);
                }).sorted(Comparator.comparing(Line::code)).toList();

                List<Object[]> rows = new ArrayList<>();
                lines.forEach(x -> rows.add(new Object[]{x.code(), x.desc(), x.val(), x.gl(), x.val().subtract(x.gl())}));
                BigDecimal totVal = lines.stream().map(Line::val).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal totGl = lines.stream().map(Line::gl).reduce(BigDecimal.ZERO, BigDecimal::add);
                rows.add(new Object[]{"Total", null, totVal, totGl, totVal.subtract(totGl)});
                return new ReportResult(List.of(
                        new ReportColumn("account", "Account"), new ReportColumn("description", "Description"),
                        new ReportColumn("valuation", "Inventory valuation", "number"),
                        new ReportColumn("gl", "GL ending balance", "number"),
                        new ReportColumn("difference", "Difference (valuation - GL)", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invPhysicalCountSheetReport(PhysicalInventoryService phys, PhysicalInventoryRepository physRepo, InvInquiryHelper inquiry) {
        ReportParameter piParam = new ReportParameter("physical", "Physical inventory", ParamType.Select, true, "/api/inv/physical/options");
        return new ErpReport() {
            @Override public String code() { return "INV_PHYSICAL_COUNT_SHEET"; }
            @Override public String title() { return "Physical inventory count sheet"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(piParam, new ReportParameter("sortBy", "Sort by (item, subinventory, locator)", ParamType.Text));
            }
            @Override public ReportResult run(Map<String, String> args) {
                long piId = physicalArg(args, physRepo, inquiry);
                List<Object[]> out = phys.tags(piId, "Pending", null, null, null, false, args.get("sortBy")).stream()
                        .map(r -> new Object[]{r.tagNumber(), r.itemCode(), r.itemDescription(), r.subInventory(), r.locator(),
                                r.lotNumber().isEmpty() ? null : r.lotNumber(), r.serialNumber(), r.uom(), null})
                        .toList();
                return new ReportResult(List.of(
                        new ReportColumn("tag", "Tag"), new ReportColumn("item", "Item"),
                        new ReportColumn("description", "Description"), new ReportColumn("subInventory", "Sub-inventory"),
                        new ReportColumn("locator", "Locator"), new ReportColumn("lot", "Lot"),
                        new ReportColumn("serial", "Serial"), new ReportColumn("uom", "UOM"), new ReportColumn("count", "Count")), out);
            }
        };
    }

    @Bean
    public ErpReport invPhysicalDiscrepancyReport(PhysicalInventoryService phys, PhysicalInventoryRepository physRepo, InvInquiryHelper inquiry) {
        ReportParameter piParam = new ReportParameter("physical", "Physical inventory", ParamType.Select, true, "/api/inv/physical/options");
        return new ErpReport() {
            @Override public String code() { return "INV_PHYSICAL_DISCREPANCY"; }
            @Override public String title() { return "Physical inventory discrepancies"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(piParam); }
            @Override public ReportResult run(Map<String, String> args) {
                long piId = physicalArg(args, physRepo, inquiry);
                List<PhysicalInventoryService.PhysicalTagRow> rows = phys.tags(piId, null, null, null, null, true, null);
                List<Object[]> list = new ArrayList<>();
                rows.forEach(r -> list.add(new Object[]{r.tagNumber(), r.itemCode(), r.itemDescription(), r.subInventory(), r.locator(),
                        r.lotNumber().isEmpty() ? null : r.lotNumber(), r.uom(), r.systemQuantity(), r.countQuantity(), r.variance(),
                        r.unitCost(), r.varianceValue(), r.adjustmentType(), r.approvalStatus()}));
                BigDecimal tot = rows.stream().map(r -> r.varianceValue() == null ? BigDecimal.ZERO : r.varianceValue())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                list.add(new Object[]{"Total", null, null, null, null, null, null, null, null, null, null, tot, null, null});
                return new ReportResult(List.of(
                        new ReportColumn("tag", "Tag"), new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("subInventory", "Sub-inventory"), new ReportColumn("locator", "Locator"), new ReportColumn("lot", "Lot"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("system", "System qty", "number"),
                        new ReportColumn("count", "Counted qty", "number"), new ReportColumn("variance", "Variance qty", "number"),
                        new ReportColumn("unitCost", "Unit cost", "number"), new ReportColumn("varianceValue", "Variance value", "number"),
                        new ReportColumn("type", "Adjustment type"), new ReportColumn("approval", "Approval")), list);
            }
        };
    }

    @Bean
    public ErpReport invPhysicalProgressReport(PhysicalInventoryService phys, PhysicalInventoryRepository physRepo, InvInquiryHelper inquiry) {
        ReportParameter piParam = new ReportParameter("physical", "Physical inventory", ParamType.Select, true, "/api/inv/physical/options");
        return new ErpReport() {
            @Override public String code() { return "INV_PHYSICAL_PROGRESS"; }
            @Override public String title() { return "Physical inventory count progress"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(piParam); }
            @Override public ReportResult run(Map<String, String> args) {
                long piId = physicalArg(args, physRepo, inquiry);
                List<PhysicalInventoryService.PhysicalProgress> rows = phys.progress(piId);
                List<Object[]> list = new ArrayList<>();
                rows.forEach(r -> list.add(new Object[]{r.subInventory(), r.total(), r.counted(), r.pending(), r.voidCount(),
                        r.pendingApproval(), r.percentComplete(), r.shortageValue(), r.excessValue(), r.shortageValue().add(r.excessValue())}));
                int live = rows.stream().mapToInt(r -> r.total() - r.voidCount()).sum();
                int counted = rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::counted).sum();
                BigDecimal shortSum = rows.stream().map(PhysicalInventoryService.PhysicalProgress::shortageValue).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal excSum = rows.stream().map(PhysicalInventoryService.PhysicalProgress::excessValue).reduce(BigDecimal.ZERO, BigDecimal::add);
                list.add(new Object[]{"Total", rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::total).sum(),
                        counted, rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::pending).sum(),
                        rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::voidCount).sum(),
                        rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::pendingApproval).sum(),
                        live == 0 ? BigDecimal.valueOf(100) : BigDecimal.valueOf(counted * 100.0 / live).setScale(1, RoundingMode.HALF_UP),
                        shortSum, excSum, shortSum.add(excSum)});
                return new ReportResult(List.of(
                        new ReportColumn("subInventory", "Sub-inventory"), new ReportColumn("total", "Tags", "number"),
                        new ReportColumn("counted", "Counted", "number"), new ReportColumn("pending", "Pending", "number"),
                        new ReportColumn("void", "Void", "number"), new ReportColumn("approval", "Awaiting approval", "number"),
                        new ReportColumn("percent", "% complete", "number"), new ReportColumn("shortage", "Shortage value", "number"),
                        new ReportColumn("excess", "Excess value", "number"), new ReportColumn("net", "Net variance value", "number")), list);
            }
        };
    }

    private static Map<Long, BigDecimal> issuedByItem(MaterialTransactionRepository matTxnRepo, long orgId, LocalDate from, LocalDate to) {
        Map<Long, BigDecimal> map = new HashMap<>();
        for (MaterialTransaction t : matTxnRepo.findByOrgIdAndTransactionDateGreaterThanEqualAndTransactionDateLessThanEqualOrderByTransactionDateDescIdDesc(orgId, from, to)) {
            if (t.getAction() == TxnAction.Issue || t.getAction() == TxnAction.OrgTransferShip) {
                map.merge(t.getItemId(), t.getQuantity().negate(), BigDecimal::add);
            }
        }
        return map;
    }

    @Bean
    public ErpReport invStockRequirementsReport(InvInquiryHelper inquiry, MinMaxService minMax, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_STOCK_REQUIREMENTS"; }
            @Override public String title() { return "Stock requirements"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                LocalDate today = InvInquiryHelper.today();
                List<MinMaxService.MinMaxRow> rows = minMax.plan(org, MinMaxLevel.Organization, null, true, false);
                Map<Long, InvInquiryHelper.ItemInfo> items = inquiry.items(rows.stream().map(MinMaxService.MinMaxRow::itemId).toList());
                Map<Long, BigDecimal> sixMonths = issuedByItem(matTxnRepo, org.getId(), today.minusMonths(6), today);
                Map<Long, BigDecimal> mtd = issuedByItem(matTxnRepo, org.getId(), today.withDayOfMonth(1), today);
                List<Object[]> out = rows.stream().map(r -> {
                    InvInquiryHelper.ItemInfo i = items.get(r.itemId());
                    BigDecimal avgMo = sixMonths.getOrDefault(r.itemId(), BigDecimal.ZERO)
                            .divide(BigDecimal.valueOf(6), 2, RoundingMode.HALF_UP);
                    return new Object[]{i == null ? null : i.code(), i == null ? null : i.description(), i == null ? null : i.uom(),
                            r.onHand(), r.onOrder(), r.openDemand(), r.minQty(), r.maxQty(), avgMo,
                            mtd.getOrDefault(r.itemId(), BigDecimal.ZERO), r.orderQty()};
                }).sorted(Comparator.comparing(r -> Objects.toString(r[0], ""))).toList();
                return new ReportResult(List.of(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("onHand", "On hand", "number"),
                        new ReportColumn("onOrder", "On order / in transit", "number"), new ReportColumn("openDemand", "Open demand", "number"),
                        new ReportColumn("min", "Min", "number"), new ReportColumn("max", "Max", "number"),
                        new ReportColumn("avgMonthly", "Avg monthly movement (6 months)", "number"),
                        new ReportColumn("mtd", "Month-to-date movement", "number"),
                        new ReportColumn("suggested", "Suggested order qty", "number")), out);
            }
        };
    }

    @Bean
    public ErpReport invTransferSuggestionsReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                                  MinMaxService minMax, AccessService access) {
        return new ErpReport() {
            @Override public String code() { return "INV_TRANSFER_SUGGESTIONS"; }
            @Override public String title() { return "Transfer suggestions"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("org", "Inventory org (its legal entity is scanned)", ParamType.Select, true, "/api/inv/orgs"));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                List<InventoryOrg> orgs = orgRepo.findByLegalEntityIdAndIsActiveTrueOrderByCodeAsc(org.getLegalEntityId())
                        .stream().filter(o -> access.can(InvPerm.VIEW, ScopeType.InventoryOrg, o.getId())).toList();
                Map<Long, List<MinMaxService.MinMaxRow>> plans = new LinkedHashMap<>();
                for (InventoryOrg o : orgs) plans.put(o.getId(), minMax.plan(o, MinMaxLevel.Organization, null, false, false));

                final class Surplus {
                    final long orgId, itemId;
                    BigDecimal spare;
                    Surplus(long orgId, long itemId, BigDecimal spare) { this.orgId = orgId; this.itemId = itemId; this.spare = spare; }
                }
                List<Surplus> surplus = new ArrayList<>();
                for (var e : plans.entrySet()) {
                    for (var r : e.getValue()) {
                        if (r.onHand().compareTo(r.maxQty()) > 0) surplus.add(new Surplus(e.getKey(), r.itemId(), r.onHand().subtract(r.maxQty())));
                    }
                }
                Set<Long> allItemIds = new HashSet<>();
                plans.values().forEach(l -> l.forEach(r -> allItemIds.add(r.itemId())));
                Map<Long, InvInquiryHelper.ItemInfo> items = inquiry.items(allItemIds);
                Map<Long, String> code = new HashMap<>();
                orgs.forEach(o -> code.put(o.getId(), o.getCode()));

                record Need(long orgId, MinMaxService.MinMaxRow row) {}
                List<Need> needs = new ArrayList<>();
                plans.forEach((oid, list) -> list.stream().filter(r -> r.available().compareTo(r.minQty()) < 0)
                        .forEach(r -> needs.add(new Need(oid, r))));
                needs.sort(Comparator.comparing((Need n) -> code.get(n.orgId())).thenComparingLong(n -> n.row().itemId()));

                List<Object[]> rows = new ArrayList<>();
                for (Need need : needs) {
                    BigDecimal rem = need.row().maxQty().subtract(need.row().available());
                    List<Surplus> cands = surplus.stream()
                            .filter(s -> s.itemId == need.row().itemId() && s.orgId != need.orgId() && s.spare.compareTo(BigDecimal.ZERO) > 0)
                            .sorted(Comparator.comparing((Surplus s) -> s.spare).reversed()).toList();
                    for (Surplus s : cands) {
                        if (rem.compareTo(BigDecimal.ZERO) <= 0) break;
                        BigDecimal qty = rem.min(s.spare);
                        MinMaxService.MinMaxRow src = plans.get(s.orgId).stream().filter(r -> r.itemId() == s.itemId).findFirst().orElseThrow();
                        InvInquiryHelper.ItemInfo i = items.get(need.row().itemId());
                        rows.add(new Object[]{i == null ? null : i.code(), i == null ? null : i.description(),
                                code.get(need.orgId()), need.row().available(), need.row().minQty(), need.row().maxQty(),
                                code.get(s.orgId), src.onHand(), src.maxQty(), qty});
                        rem = rem.subtract(qty);
                        s.spare = s.spare.subtract(qty);
                    }
                }
                return new ReportResult(List.of(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("toOrg", "Needed in"), new ReportColumn("available", "Available", "number"),
                        new ReportColumn("min", "Min", "number"), new ReportColumn("max", "Max", "number"),
                        new ReportColumn("fromOrg", "Surplus in"), new ReportColumn("fromOnHand", "On hand there", "number"),
                        new ReportColumn("fromMax", "Max there", "number"), new ReportColumn("transfer", "Suggested transfer qty", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invSuggestedMinMaxReport(InvInquiryHelper inquiry, ItemOrgRepository itemOrgRepo,
                                              MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_SUGGESTED_MINMAX"; }
            @Override public String title() { return "Suggested min-max"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("org", "Inventory org", ParamType.Select, true, "/api/inv/orgs"),
                        new ReportParameter("months", "History (months, default 6)", ParamType.Number),
                        new ReportParameter("leadDays", "Lead time (days, default 14)", ParamType.Number),
                        new ReportParameter("safetyDays", "Safety stock (days, default 0)", ParamType.Number));
            }
            @Override public ReportResult run(Map<String, String> args) {
                InventoryOrg org = orgArg(args, inquiry);
                int months = Math.max(1, intArg(args, "months", 6));
                int lead = intArg(args, "leadDays", 14);
                int safety = intArg(args, "safetyDays", 0);
                LocalDate today = InvInquiryHelper.today();
                LocalDate from = today.minusMonths(months);
                int days = (int) (today.toEpochDay() - from.toEpochDay());
                Map<Long, BigDecimal> issued = issuedByItem(matTxnRepo, org.getId(), from, today);
                Map<Long, ItemOrg> levels = new HashMap<>();
                itemOrgRepo.findByOrgIdAndIsActiveTrue(org.getId()).forEach(x -> levels.put(x.getItemId(), x));
                Set<Long> itemIds = new HashSet<>(levels.keySet());
                issued.forEach((k, v) -> { if (v.compareTo(BigDecimal.ZERO) > 0 && levels.containsKey(k)) itemIds.add(k); });
                Map<Long, InvInquiryHelper.ItemInfo> items = inquiry.items(itemIds);

                List<Object[]> rows = levels.keySet().stream()
                        .filter(id -> issued.getOrDefault(id, BigDecimal.ZERO).compareTo(BigDecimal.ZERO) > 0
                                || levels.get(id).getMinQty() != null || levels.get(id).getMaxQty() != null)
                        .distinct()
                        .map(id -> {
                            BigDecimal used = issued.getOrDefault(id, BigDecimal.ZERO).max(BigDecimal.ZERO);
                            ItemOrg lv = levels.get(id);
                            BigDecimal[] sug = MinMaxService.suggest(used, days, months, lead, safety, lv.getEoq());
                            InvInquiryHelper.ItemInfo i = items.get(id);
                            BigDecimal avgDaily = days > 0 ? used.divide(BigDecimal.valueOf(days), 4, RoundingMode.HALF_UP) : BigDecimal.ZERO;
                            BigDecimal avgMonthly = used.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
                            return new Object[]{i == null ? null : i.code(), i == null ? null : i.description(),
                                    i == null ? null : i.uom(), used, avgDaily, avgMonthly,
                                    lv.getMinQty(), lv.getMaxQty(), sug[0], sug[1]};
                        })
                        .sorted(Comparator.comparing(r -> Objects.toString(r[0], "")))
                        .toList();
                return new ReportResult(List.of(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("issued", "Issued in period", "number"),
                        new ReportColumn("avgDaily", "Avg daily usage", "number"),
                        new ReportColumn("avgMonthly", "Avg monthly usage", "number"),
                        new ReportColumn("currentMin", "Current min", "number"), new ReportColumn("currentMax", "Current max", "number"),
                        new ReportColumn("suggestedMin", "Suggested min", "number"),
                        new ReportColumn("suggestedMax", "Suggested max", "number")), rows);
            }
        };
    }
}
