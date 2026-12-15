package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Configuration
public class InvAnalysisReportsConfig {
    private static final Set<TxnAction> RECEIPT_ACTIONS = Set.of(
            TxnAction.Receipt, TxnAction.OrgTransferReceive, TxnAction.DirectOrgTransfer);

    private static ReportParameter orgParam() {
        return new ReportParameter("org", "Inventory org (blank = all you can see)", ParamType.Select, false, "/api/inv/orgs");
    }

    private static ReportParameter catParam() { return new ReportParameter("category", "Category code (prefix)", ParamType.Text); }
    private static ReportParameter subParam() { return new ReportParameter("subInventory", "Sub-inventory code", ParamType.Text); }

    private static BigDecimal r2(BigDecimal x) { return x.setScale(2, RoundingMode.HALF_UP); }

    private static BigDecimal numArg(Map<String, String> a, String k, BigDecimal d) {
        try {
            String v = a.get(k);
            return v == null || v.isBlank() ? d : new BigDecimal(v.trim());
        } catch (Exception e) { return d; }
    }

    private static List<InventoryOrg> resolveOrgs(Map<String, String> a, InvInquiryHelper inquiry, InventoryOrgRepository orgRepo) {
        if (a.get("org") != null && !a.get("org").isBlank()) {
            try { return List.of(inquiry.org(Long.parseLong(a.get("org")), InvPerm.VIEW)); }
            catch (Exception e) {
                if (e instanceof DomainException de) throw de;
                throw new DomainException("Inventory org must be a valid id.");
            }
        }
        List<Long> ids = inquiry.accessibleOrgIds();
        if (ids.isEmpty()) return List.of();
        return orgRepo.findAllById(ids).stream().sorted(Comparator.comparing(InventoryOrg::getCode)).toList();
    }

    private static Set<Long> resolveCatItems(Map<String, String> a, CategoryRepository catRepo, ItemCategoryRepository itemCatRepo) {
        String prefix = a.get("category");
        if (prefix == null || prefix.isBlank()) return null;
        Set<Long> catIds = catRepo.findByCodeStartingWithIgnoreCase(prefix.trim()).stream()
                .map(Category::getId).collect(Collectors.toSet());
        if (catIds.isEmpty()) return Set.of();
        return itemCatRepo.findByCategoryIdIn(catIds).stream().map(ItemCategory::getItemId).collect(Collectors.toSet());
    }

    private static Set<Long> resolveSubIds(Map<String, String> a, List<InventoryOrg> orgs, SubInventoryRepository subRepo) {
        String code = a.get("subInventory");
        if (code == null || code.isBlank() || orgs.isEmpty()) return null;
        String up = code.trim().toUpperCase(Locale.ROOT);
        Set<Long> orgIds = orgs.stream().map(InventoryOrg::getId).collect(Collectors.toSet());
        return subRepo.findByOrgIdIn(orgIds).stream()
                .filter(s -> s.getCode().toUpperCase(Locale.ROOT).equals(up))
                .map(SubInventory::getId).collect(Collectors.toSet());
    }

    private static List<MaterialTransaction> txns(MaterialTransactionRepository matTxnRepo, List<InventoryOrg> orgs,
                                                    Set<Long> items, Set<Long> subs) {
        if (orgs.isEmpty()) return List.of();
        Set<Long> orgIds = orgs.stream().map(InventoryOrg::getId).collect(Collectors.toSet());
        return matTxnRepo.findByOrgIdIn(orgIds).stream()
                .filter(t -> items == null || items.contains(t.getItemId()))
                .filter(t -> subs == null || subs.contains(t.getSubInventoryId()))
                .toList();
    }

    record StockRow(long orgId, long itemId, long subId, BigDecimal qty, BigDecimal cost) {
        BigDecimal value() { return qty.multiply(cost).setScale(2, RoundingMode.HALF_UP); }
    }

    record Snap(List<StockRow> rows, Map<String, BigDecimal> costs, Map<Long, String> poolOf) {
        BigDecimal costOf(long orgId, long itemId) {
            return costs.getOrDefault(poolOf.get(orgId) + ":" + itemId, BigDecimal.ZERO);
        }
    }

    private static Snap loadStock(List<InventoryOrg> orgs, Set<Long> items, Set<Long> subs, LocalDate asOf,
                                  OnHandBalanceRepository onHandRepo, ItemCostRepository costRepo,
                                  InventoryOrgRepository orgRepo, MaterialTransactionRepository matTxnRepo) {
        if (orgs.isEmpty()) return new Snap(List.of(), Map.of(), Map.of());
        Set<Long> ids = orgs.stream().map(InventoryOrg::getId).collect(Collectors.toSet());
        Map<String, BigDecimal> cur = new LinkedHashMap<>();
        for (OnHandBalance o : onHandRepo.findByOrgIdIn(ids)) {
            if (items != null && !items.contains(o.getItemId())) continue;
            if (subs != null && !subs.contains(o.getSubInventoryId())) continue;
            cur.merge(o.getOrgId() + ":" + o.getItemId() + ":" + o.getSubInventoryId(), o.getQuantity(), BigDecimal::add);
        }
        boolean past = asOf != null && asOf.isBefore(InvInquiryHelper.today());
        if (past) {
            for (MaterialTransaction t : txns(matTxnRepo, orgs, items, subs)) {
                if (t.getTransactionDate().isAfter(asOf)) {
                    cur.merge(t.getOrgId() + ":" + t.getItemId() + ":" + t.getSubInventoryId(), t.getQuantity().negate(), BigDecimal::add);
                }
            }
        }
        Set<Long> itemIds = new HashSet<>();
        cur.keySet().forEach(k -> itemIds.add(Long.parseLong(k.split(":")[1])));
        Map<Long, String> poolOf = new HashMap<>();
        orgs.forEach(o -> poolOf.put(o.getId(), CostingHelper.pool(o)));
        Map<String, BigDecimal> costs = new HashMap<>();
        if (!past) {
            Set<String> pools = new HashSet<>(poolOf.values());
            if (!pools.isEmpty()) {
                costRepo.findByCostPoolIn(pools).forEach(c -> costs.put(c.getCostPool() + ":" + c.getItemId(), c.getUnitCost()));
            }
        } else {
            List<String> groups = orgs.stream().map(InventoryOrg::getCostGroup).filter(Objects::nonNull).distinct().toList();
            List<InventoryOrg> members = groups.isEmpty() ? List.of() : orgRepo.findByCostGroupIn(groups);
            for (String pool : new HashSet<>(poolOf.values())) {
                List<Long> poolOrgs = pool.startsWith("ORG:")
                        ? List.of(Long.parseLong(pool.substring(4)))
                        : members.stream().filter(m -> pool.equals(m.getCostGroup())).map(InventoryOrg::getId).toList();
                if (poolOrgs.isEmpty()) continue;
                matTxnRepo.findByOrgIdInAndTransactionDateLessThanEqualOrderByTransactionDateAscIdAsc(poolOrgs, asOf)
                        .stream()
                        .filter(t -> itemIds.contains(t.getItemId()))
                        .forEach(t -> costs.put(pool + ":" + t.getItemId(), t.getNewAverageCost()));
            }
        }
        List<StockRow> rows = new ArrayList<>();
        for (var e : cur.entrySet()) {
            if (e.getValue().compareTo(BigDecimal.ZERO) == 0) continue;
            String[] p = e.getKey().split(":");
            long orgId = Long.parseLong(p[0]), itemId = Long.parseLong(p[1]), subId = Long.parseLong(p[2]);
            BigDecimal c = costs.getOrDefault(poolOf.get(orgId) + ":" + itemId, BigDecimal.ZERO);
            rows.add(new StockRow(orgId, itemId, subId, e.getValue(), c));
        }
        return new Snap(rows, costs, poolOf);
    }

    private static Map<Long, String> itemCategoriesMap(Collection<Long> itemIds, ItemCategoryRepository itemCatRepo,
                                                       CategoryRepository catRepo, CategorySetRepository setRepo) {
        if (itemIds.isEmpty()) return Map.of();
        Map<Long, Category> cats = new HashMap<>();
        catRepo.findAll().forEach(c -> cats.put(c.getId(), c));
        Map<Long, CategorySet> sets = new HashMap<>();
        setRepo.findAll().forEach(s -> sets.put(s.getId(), s));
        Map<Long, String> out = new HashMap<>();
        itemCatRepo.findByItemIdIn(itemIds).stream()
                .sorted(Comparator.<ItemCategory, Integer>comparing(ic -> {
                    CategorySet s = sets.get(ic.getCategorySetId());
                    return s != null && "INV".equals(s.getCode()) ? 0 : 1;
                }).thenComparingLong(ItemCategory::getCategorySetId))
                .forEach(ic -> out.putIfAbsent(ic.getItemId(), cats.get(ic.getCategoryId()).getCode()));
        return out;
    }

    private static List<ReportColumn> cols(ReportColumn... list) { return List.of(list); }

    @Bean
    public ErpReport invStockStatusAsOfReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                              CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                              SubInventoryRepository subRepo, OnHandBalanceRepository onHandRepo,
                                              ItemCostRepository costRepo, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_STOCK_STATUS_ASOF"; }
            @Override public String title() { return "Stock status as of date"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("asOf", "As of date", ParamType.Date, true), catParam(), subParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                LocalDate asOf = LocalDate.parse(args.get("asOf"));
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                Set<Long> subs = resolveSubIds(args, orgs, subRepo);
                Snap snap = loadStock(orgs, items, subs, asOf, onHandRepo, costRepo, orgRepo, matTxnRepo);
                LocalDate ms = asOf.withDayOfMonth(1), ys = asOf.withDayOfYear(1);

                Map<String, BigDecimal[]> mv = new HashMap<>(); // [yIn, yOut, mIn, mOut]
                for (MaterialTransaction t : txns(matTxnRepo, orgs, items, subs)) {
                    if (t.getTransactionDate().isBefore(ys) || t.getTransactionDate().isAfter(asOf)) continue;
                    BigDecimal[] a = mv.computeIfAbsent(t.getOrgId() + ":" + t.getItemId() + ":" + t.getSubInventoryId(),
                            k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
                    BigDecimal q = t.getQuantity();
                    if (q.compareTo(BigDecimal.ZERO) > 0) {
                        a[0] = a[0].add(q);
                        if (!t.getTransactionDate().isBefore(ms)) a[2] = a[2].add(q);
                    } else if (q.compareTo(BigDecimal.ZERO) < 0) {
                        a[1] = a[1].add(q.negate());
                        if (!t.getTransactionDate().isBefore(ms)) a[3] = a[3].add(q.negate());
                    }
                }
                Map<String, StockRow> stockMap = new HashMap<>();
                snap.rows().forEach(s -> stockMap.put(s.orgId() + ":" + s.itemId() + ":" + s.subId(), s));
                Set<String> keys = new LinkedHashSet<>(stockMap.keySet());
                keys.addAll(mv.keySet());

                Set<Long> itemIds = keys.stream().map(k -> Long.parseLong(k.split(":")[1])).collect(Collectors.toSet());
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(itemIds);
                Map<Long, String> subCodes = new HashMap<>();
                subRepo.findAll().forEach(s -> subCodes.put(s.getId(), s.getCode()));
                Map<Long, String> orgCodes = new HashMap<>();
                orgs.forEach(o -> orgCodes.put(o.getId(), o.getCode()));

                List<Object[]> rows = keys.stream().sorted(Comparator
                        .comparing((String k) -> orgCodes.getOrDefault(Long.parseLong(k.split(":")[0]), ""))
                        .thenComparing(k -> {
                            InvInquiryHelper.ItemInfo ii = info.get(Long.parseLong(k.split(":")[1]));
                            return ii == null ? "" : ii.code();
                        })
                        .thenComparing(k -> subCodes.getOrDefault(Long.parseLong(k.split(":")[2]), "")))
                        .map(k -> {
                            String[] p = k.split(":");
                            long oId = Long.parseLong(p[0]), iId = Long.parseLong(p[1]), sId = Long.parseLong(p[2]);
                            StockRow s = stockMap.get(k);
                            BigDecimal q = s == null ? BigDecimal.ZERO : s.qty();
                            BigDecimal c = snap.costOf(oId, iId);
                            BigDecimal[] m = mv.get(k);
                            InvInquiryHelper.ItemInfo ii = info.get(iId);
                            return new Object[]{orgCodes.get(oId), ii == null ? null : ii.code(), ii == null ? null : ii.description(),
                                    ii == null ? null : ii.uom(), subCodes.get(sId), q, c, r2(q.multiply(c)),
                                    m == null ? BigDecimal.ZERO : m[2], m == null ? BigDecimal.ZERO : m[3],
                                    m == null ? BigDecimal.ZERO : m[0], m == null ? BigDecimal.ZERO : m[1]};
                        }).toList();
                return new ReportResult(cols(
                        new ReportColumn("org", "Org"), new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("subInventory", "Sub-inventory"),
                        new ReportColumn("quantity", "On hand at date", "number"), new ReportColumn("unitCost", "Unit cost at date", "number"),
                        new ReportColumn("value", "Value at date", "number"), new ReportColumn("mtdIn", "MTD in", "number"),
                        new ReportColumn("mtdOut", "MTD out", "number"), new ReportColumn("ytdIn", "YTD in", "number"),
                        new ReportColumn("ytdOut", "YTD out", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invStockPositionReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                            CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                            SubInventoryRepository subRepo, OnHandBalanceRepository onHandRepo,
                                            ItemCostRepository costRepo, MaterialTransactionRepository matTxnRepo,
                                            ReservationRepository resRepo, MoveOrderRepository moRepo,
                                            MoveOrderLineRepository moLineRepo, InvPoBridge poBridge) {
        return new ErpReport() {
            @Override public String code() { return "INV_STOCK_POSITION"; }
            @Override public String title() { return "Stock position by location"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(orgParam(), catParam(), subParam()); }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                List<Long> ids = orgs.stream().map(InventoryOrg::getId).toList();
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                Set<Long> subs = resolveSubIds(args, orgs, subRepo);
                Map<String, BigDecimal[]> pos = new LinkedHashMap<>();
                java.util.function.BiConsumer<String, BigDecimal[]> emptyInit = (k, v) -> {};
                // helper
                class Acc {
                    void add(long o, long it, long s, int idx, BigDecimal v) {
                        BigDecimal[] a = pos.computeIfAbsent(o + ":" + it + ":" + s,
                                k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
                        a[idx] = a[idx].add(v);
                    }
                }
                Acc acc = new Acc();
                for (StockRow s : loadStock(orgs, items, subs, null, onHandRepo, costRepo, orgRepo, matTxnRepo).rows()) {
                    acc.add(s.orgId(), s.itemId(), s.subId(), 0, s.qty());
                }
                if (!ids.isEmpty()) {
                    for (Reservation r : resRepo.findByOrgIdInAndStatus(ids, ReservationStatus.Open)) {
                        if (r.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
                            acc.add(r.getOrgId(), r.getItemId(), r.getSubInventoryId() == null ? 0L : r.getSubInventoryId(), 1, r.getQuantity());
                        }
                    }
                    for (var r : poBridge.openApprovedRequisitions(ids)) acc.add(r.orgId(), r.itemId(), r.subInventoryId(), 2, r.qtyRemaining());
                    for (var r : poBridge.openPoDeliveries(ids)) acc.add(r.orgId(), r.itemId(), r.subInventoryId(), 3, r.qtyRemaining());
                    for (Long o : ids) {
                        for (var s : inquiry.shipmentsForOrg(o)) {
                            if (Objects.equals(s.toOrgId(), o) && s.remaining().compareTo(BigDecimal.ZERO) > 0) {
                                acc.add(o, s.itemId(), 0L, 4, s.remaining());
                            }
                        }
                    }
                    Set<Long> moIds = moRepo.findByOrgIdInAndStatusIn(ids, List.of(MoveOrderStatus.Approved, MoveOrderStatus.PartiallyTransacted))
                            .stream().map(MoveOrder::getId).collect(Collectors.toSet());
                    Map<Long, Long> moOrg = new HashMap<>();
                    moRepo.findAllById(moIds).forEach(m -> moOrg.put(m.getId(), m.getOrgId()));
                    if (!moIds.isEmpty()) {
                        for (MoveOrderLine l : moLineRepo.findByMoveOrderIdIn(moIds)) {
                            if ((l.getStatus() == MoveOrderLineStatus.Open || l.getStatus() == MoveOrderLineStatus.Allocated)
                                    && l.getQuantity().compareTo(l.getQuantityTransacted()) > 0) {
                                acc.add(moOrg.get(l.getMoveOrderId()), l.getItemId(),
                                        l.getFromSubInventoryId() == null ? 0L : l.getFromSubInventoryId(), 5,
                                        l.getQuantity().subtract(l.getQuantityTransacted()));
                            }
                        }
                    }
                }

                List<String> keys = pos.keySet().stream().filter(k -> {
                    String[] p = k.split(":");
                    long iId = Long.parseLong(p[1]), sId = Long.parseLong(p[2]);
                    return (items == null || items.contains(iId)) && (subs == null || subs.contains(sId));
                }).toList();
                Set<Long> itemIds = keys.stream().map(k -> Long.parseLong(k.split(":")[1])).collect(Collectors.toSet());
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(itemIds);
                Map<Long, String> subCodes = new HashMap<>();
                subRepo.findAll().forEach(s -> subCodes.put(s.getId(), s.getCode()));
                Map<Long, String> orgCodes = new HashMap<>();
                orgs.forEach(o -> orgCodes.put(o.getId(), o.getCode()));

                List<Object[]> rows = keys.stream().sorted(Comparator
                        .comparing((String k) -> orgCodes.getOrDefault(Long.parseLong(k.split(":")[0]), ""))
                        .thenComparing(k -> subCodes.getOrDefault(Long.parseLong(k.split(":")[2]), ""))
                        .thenComparing(k -> {
                            InvInquiryHelper.ItemInfo ii = info.get(Long.parseLong(k.split(":")[1]));
                            return ii == null ? "" : ii.code();
                        }))
                        .map(k -> {
                            String[] p = k.split(":");
                            long oId = Long.parseLong(p[0]), iId = Long.parseLong(p[1]), sId = Long.parseLong(p[2]);
                            BigDecimal[] a = pos.get(k);
                            InvInquiryHelper.ItemInfo ii = info.get(iId);
                            return new Object[]{orgCodes.get(oId), sId == 0L ? "(unassigned)" : subCodes.get(sId),
                                    ii == null ? null : ii.code(), ii == null ? null : ii.description(), ii == null ? null : ii.uom(),
                                    a[0], a[1], a[2], a[3], a[4], a[5], BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, a[0].subtract(a[1])};
                        }).toList();
                return new ReportResult(cols(
                        new ReportColumn("org", "Org"), new ReportColumn("subInventory", "Sub-inventory"),
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("onHand", "On hand", "number"),
                        new ReportColumn("reserved", "Reserved", "number"), new ReportColumn("onRequisition", "On approved requisitions", "number"),
                        new ReportColumn("onPo", "On open POs", "number"), new ReportColumn("inTransit", "In transit (inbound)", "number"),
                        new ReportColumn("onMoveOrder", "On move orders", "number"), new ReportColumn("wip", "WIP", "number"),
                        new ReportColumn("pm", "PM", "number"), new ReportColumn("maintenance", "Maintenance", "number"),
                        new ReportColumn("available", "Available", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invStockValueReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                         CategoryRepository catRepo, CategorySetRepository setRepo,
                                         ItemCategoryRepository itemCatRepo, SubInventoryRepository subRepo,
                                         ItemPlanningRepository planRepo, OnHandBalanceRepository onHandRepo,
                                         ItemCostRepository costRepo, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_STOCK_VALUE"; }
            @Override public String title() { return "Stock value by location / category / group"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("groupBy", "Group by: location, category or group (default location)", ParamType.Text),
                        catParam(), subParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                String by = Objects.requireNonNullElse(args.get("groupBy"), "location").trim().toLowerCase(Locale.ROOT);
                if (!by.equals("location") && !by.equals("category") && !by.equals("group")) {
                    throw new DomainException("Group by must be location, category or group.");
                }
                Snap snap = loadStock(orgs, resolveCatItems(args, catRepo, itemCatRepo), resolveSubIds(args, orgs, subRepo),
                        null, onHandRepo, costRepo, orgRepo, matTxnRepo);
                Set<Long> itemIds = snap.rows().stream().map(StockRow::itemId).collect(Collectors.toSet());
                Map<Long, String> cats = by.equals("category") ? itemCategoriesMap(itemIds, itemCatRepo, catRepo, setRepo) : Map.of();
                Map<Long, String> planCodes = new HashMap<>();
                if (by.equals("group") && !itemIds.isEmpty()) planRepo.findByItemIdIn(itemIds).forEach(p -> planCodes.put(p.getItemId(), p.getMovementCode()));
                Map<Long, String> subCodes = new HashMap<>();
                subRepo.findAll().forEach(s -> subCodes.put(s.getId(), s.getCode()));
                Map<Long, String> orgCodes = new HashMap<>();
                orgs.forEach(o -> orgCodes.put(o.getId(), o.getCode()));

                Map<String, List<StockRow>> grouped = new LinkedHashMap<>();
                for (StockRow s : snap.rows()) {
                    String k = switch (by) {
                        case "category" -> Objects.requireNonNullElse(cats.get(s.itemId()), "(no category)");
                        case "group" -> Objects.requireNonNullElse(planCodes.get(s.itemId()), "(no group)");
                        default -> orgCodes.get(s.orgId()) + " / " + subCodes.get(s.subId());
                    };
                    grouped.computeIfAbsent(k, x -> new ArrayList<>()).add(s);
                }
                record G(String key, int items, BigDecimal qty, BigDecimal val) {}
                List<G> gList = grouped.entrySet().stream()
                        .map(e -> new G(e.getKey(),
                                (int) e.getValue().stream().map(StockRow::itemId).distinct().count(),
                                e.getValue().stream().map(StockRow::qty).reduce(BigDecimal.ZERO, BigDecimal::add),
                                e.getValue().stream().map(StockRow::value).reduce(BigDecimal.ZERO, BigDecimal::add)))
                        .sorted(Comparator.comparing(G::val).reversed()).toList();
                BigDecimal total = gList.stream().map(G::val).reduce(BigDecimal.ZERO, BigDecimal::add);
                List<Object[]> rows = new ArrayList<>();
                for (G g : gList) {
                    BigDecimal pct = total.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                            : r2(g.val().multiply(BigDecimal.valueOf(100)).divide(total, 6, RoundingMode.HALF_UP));
                    rows.add(new Object[]{g.key(), g.items(), g.qty(), g.val(), pct});
                }
                rows.add(new Object[]{"Total", gList.stream().mapToInt(G::items).sum(), null, total,
                        total.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(100)});
                return new ReportResult(cols(
                        new ReportColumn("group", "Group"), new ReportColumn("items", "Items", "number"),
                        new ReportColumn("quantity", "Quantity (mixed UOM)", "number"), new ReportColumn("value", "Value", "number"),
                        new ReportColumn("pct", "% of total", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invAbcReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                  CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                  MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_ABC"; }
            @Override public String title() { return "ABC classification"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true),
                        new ReportParameter("basis", "Basis: value or quantity (default value)", ParamType.Text),
                        new ReportParameter("aPct", "A class share % (default 80)", ParamType.Number),
                        new ReportParameter("bPct", "B class share % (default 15; C is the rest)", ParamType.Number), catParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                LocalDate from = LocalDate.parse(args.get("from")), to = LocalDate.parse(args.get("to"));
                boolean byQty = "quantity".equalsIgnoreCase(Objects.requireNonNullElse(args.get("basis"), "value").trim());
                BigDecimal a = numArg(args, "aPct", BigDecimal.valueOf(80));
                BigDecimal b = numArg(args, "bPct", BigDecimal.valueOf(15));
                if (a.compareTo(BigDecimal.ZERO) <= 0 || b.compareTo(BigDecimal.ZERO) < 0
                        || a.add(b).compareTo(BigDecimal.valueOf(100)) > 0) {
                    throw new DomainException("A and B shares must be positive and total at most 100.");
                }
                Map<Long, BigDecimal[]> agg = new HashMap<>(); // [qty, value]
                for (MaterialTransaction t : txns(matTxnRepo, orgs, resolveCatItems(args, catRepo, itemCatRepo), null)) {
                    if (t.getAction() == TxnAction.Issue && !t.getTransactionDate().isBefore(from) && !t.getTransactionDate().isAfter(to)) {
                        BigDecimal[] arr = agg.computeIfAbsent(t.getItemId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                        BigDecimal negQ = t.getQuantity().negate();
                        arr[0] = arr[0].add(negQ);
                        arr[1] = arr[1].add(negQ.multiply(t.getUnitCost()));
                    }
                }
                record Ranked(long itemId, BigDecimal qty, BigDecimal val, BigDecimal measure) {}
                List<Ranked> ranked = agg.entrySet().stream()
                        .map(e -> new Ranked(e.getKey(), e.getValue()[0], e.getValue()[1], byQty ? e.getValue()[0] : e.getValue()[1]))
                        .filter(x -> x.measure().compareTo(BigDecimal.ZERO) > 0)
                        .sorted(Comparator.comparing(Ranked::measure).reversed()).toList();
                BigDecimal total = ranked.stream().map(Ranked::measure).reduce(BigDecimal.ZERO, BigDecimal::add);
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(ranked.stream().map(Ranked::itemId).toList());
                List<Object[]> rows = new ArrayList<>();
                BigDecimal cum = BigDecimal.ZERO;
                for (int n = 0; n < ranked.size(); n++) {
                    Ranked x = ranked.get(n);
                    BigDecimal before = cum.multiply(BigDecimal.valueOf(100)).divide(total, 6, RoundingMode.HALF_UP);
                    cum = cum.add(x.measure());
                    String cls = before.compareTo(a) < 0 ? "A" : before.compareTo(a.add(b)) < 0 ? "B" : "C";
                    InvInquiryHelper.ItemInfo ii = info.get(x.itemId());
                    rows.add(new Object[]{n + 1, ii == null ? null : ii.code(), ii == null ? null : ii.description(),
                            x.qty(), r2(x.val()), r2(x.measure().multiply(BigDecimal.valueOf(100)).divide(total, 6, RoundingMode.HALF_UP)),
                            r2(cum.multiply(BigDecimal.valueOf(100)).divide(total, 6, RoundingMode.HALF_UP)), cls});
                }
                return new ReportResult(cols(
                        new ReportColumn("rank", "Rank", "number"), new ReportColumn("item", "Item"),
                        new ReportColumn("description", "Description"), new ReportColumn("issuedQty", "Issued quantity", "number"),
                        new ReportColumn("issuedValue", "Issued value", "number"), new ReportColumn("pct", "% of total", "number"),
                        new ReportColumn("cumPct", "Cumulative %", "number"), new ReportColumn("class", "Class")), rows);
            }
        };
    }

    @Bean
    public ErpReport invEvdReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                  CategoryRepository catRepo, CategorySetRepository setRepo,
                                  ItemCategoryRepository itemCatRepo, ItemPlanningRepository planRepo,
                                  OnHandBalanceRepository onHandRepo, ItemCostRepository costRepo,
                                  MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_EVD"; }
            @Override public String title() { return "EVD classification"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("evd", "EVD class (E, V, D)", ParamType.Text), catParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                String filter = args.get("evd") == null ? "" : args.get("evd").trim().toUpperCase(Locale.ROOT);
                Set<Long> catItems = resolveCatItems(args, catRepo, itemCatRepo);
                Map<Long, BigDecimal[]> stock = new HashMap<>(); // [qty, val]
                for (StockRow s : loadStock(orgs, catItems, null, null, onHandRepo, costRepo, orgRepo, matTxnRepo).rows()) {
                    if (s.qty().compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal[] a = stock.computeIfAbsent(s.itemId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                        a[0] = a[0].add(s.qty());
                        a[1] = a[1].add(s.value());
                    }
                }
                Set<Long> itemIds = new HashSet<>(stock.keySet());
                planRepo.findByEvdClassIsNotNull().forEach(p -> {
                    if (catItems == null || catItems.contains(p.getItemId())) itemIds.add(p.getItemId());
                });
                Map<Long, ItemPlanning> plans = new HashMap<>();
                if (!itemIds.isEmpty()) planRepo.findByItemIdIn(itemIds).forEach(p -> plans.put(p.getItemId(), p));
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(itemIds);
                Map<Long, String> cats = itemCategoriesMap(itemIds, itemCatRepo, catRepo, setRepo);

                List<Object[]> rows = itemIds.stream()
                        .filter(id -> {
                            String evd = plans.get(id) != null ? plans.get(id).getEvdClass() : null;
                            return filter.isEmpty() || ("-".equals(filter) ? evd == null : filter.equals(evd));
                        })
                        .sorted(Comparator
                                .comparing((Long id) -> Objects.requireNonNullElse(plans.get(id) != null ? plans.get(id).getEvdClass() : null, "~"))
                                .thenComparing(Comparator.comparing((Long id) -> stock.getOrDefault(id, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO})[1]).reversed())
                                .thenComparing(id -> {
                                    InvInquiryHelper.ItemInfo ii = info.get(id);
                                    return ii == null ? "" : ii.code();
                                }))
                        .map(id -> {
                            ItemPlanning pl = plans.get(id);
                            InvInquiryHelper.ItemInfo ii = info.get(id);
                            BigDecimal[] s = stock.getOrDefault(id, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                            return new Object[]{pl != null && pl.getEvdClass() != null ? pl.getEvdClass() : "-",
                                    ii == null ? null : ii.code(), ii == null ? null : ii.description(), ii == null ? null : ii.uom(),
                                    pl != null ? pl.getMovementCode() : null, cats.get(id), s[0], s[1]};
                        }).toList();
                return new ReportResult(cols(
                        new ReportColumn("evd", "EVD"), new ReportColumn("item", "Item"),
                        new ReportColumn("description", "Description"), new ReportColumn("uom", "UOM"),
                        new ReportColumn("movementCode", "Movement code"), new ReportColumn("category", "Category"),
                        new ReportColumn("quantity", "On hand", "number"), new ReportColumn("value", "Value on hand", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invFastSlowReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                       CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                       SubInventoryRepository subRepo, OnHandBalanceRepository onHandRepo,
                                       ItemCostRepository costRepo, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_FAST_SLOW"; }
            @Override public String title() { return "Fast and slow movers"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true),
                        new ReportParameter("fastMin", "Fast: at least this many issue transactions (default 5)", ParamType.Number),
                        new ReportParameter("slowMax", "Slow: at most this many issue transactions (default 1)", ParamType.Number),
                        catParam(), subParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                LocalDate from = LocalDate.parse(args.get("from")), to = LocalDate.parse(args.get("to"));
                int fastMin = numArg(args, "fastMin", BigDecimal.valueOf(5)).intValue();
                int slowMax = numArg(args, "slowMax", BigDecimal.ONE).intValue();
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                Set<Long> subs = resolveSubIds(args, orgs, subRepo);
                List<MaterialTransaction> allTxns = txns(matTxnRepo, orgs, items, subs);

                Map<Long, BigDecimal> moved = new HashMap<>();
                Map<Long, Integer> issueTxns = new HashMap<>();
                Map<Long, BigDecimal> issueQty = new HashMap<>();
                Map<Long, LocalDate> lastIssue = new HashMap<>();
                for (MaterialTransaction t : allTxns) {
                    if (t.getAction() == TxnAction.Issue) lastIssue.merge(t.getItemId(), t.getTransactionDate(), (a, b) -> a.isAfter(b) ? a : b);
                    if (!t.getTransactionDate().isBefore(from) && !t.getTransactionDate().isAfter(to)) {
                        moved.merge(t.getItemId(), t.getQuantity().abs(), BigDecimal::add);
                        if (t.getAction() == TxnAction.Issue) {
                            issueTxns.merge(t.getItemId(), 1, Integer::sum);
                            issueQty.merge(t.getItemId(), t.getQuantity().negate(), BigDecimal::add);
                        }
                    }
                }
                Map<Long, BigDecimal[]> stock = new HashMap<>();
                for (StockRow s : loadStock(orgs, items, subs, null, onHandRepo, costRepo, orgRepo, matTxnRepo).rows()) {
                    if (s.qty().compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal[] a = stock.computeIfAbsent(s.itemId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                        a[0] = a[0].add(s.qty());
                        a[1] = a[1].add(s.value());
                    }
                }
                Set<Long> ids = new HashSet<>(moved.keySet());
                ids.addAll(stock.keySet());
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(ids);

                List<Object[]> rows = ids.stream().sorted(Comparator.comparing(id -> {
                    InvInquiryHelper.ItemInfo ii = info.get(id);
                    return ii == null ? "" : ii.code();
                })).map(id -> {
                    int n = issueTxns.getOrDefault(id, 0);
                    String cls = n == 0 ? "Non-moving" : n >= fastMin ? "Fast" : n <= slowMax ? "Slow" : "Medium";
                    InvInquiryHelper.ItemInfo ii = info.get(id);
                    BigDecimal[] s = stock.getOrDefault(id, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                    return new Object[]{ii == null ? null : ii.code(), ii == null ? null : ii.description(), ii == null ? null : ii.uom(),
                            moved.getOrDefault(id, BigDecimal.ZERO), n, issueQty.getOrDefault(id, BigDecimal.ZERO),
                            lastIssue.get(id), s[0], s[1], cls};
                }).toList();
                return new ReportResult(cols(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("movement", "Total movement (qty in + out)", "number"),
                        new ReportColumn("issueTxns", "Issue transactions", "number"), new ReportColumn("issueQty", "Issued quantity", "number"),
                        new ReportColumn("lastIssue", "Last issue"), new ReportColumn("onHand", "On hand", "number"),
                        new ReportColumn("value", "Stock value", "number"), new ReportColumn("class", "Classification")), rows);
            }
        };
    }

    private static int ageBucket(int age) {
        return age <= 30 ? 0 : age <= 60 ? 1 : age <= 90 ? 2 : age <= 180 ? 3 : age <= 365 ? 4 : 5;
    }

    @Bean
    public ErpReport invStockAgingReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                         CategoryRepository catRepo, CategorySetRepository setRepo,
                                         ItemCategoryRepository itemCatRepo, SubInventoryRepository subRepo,
                                         ItemOrgRepository itemOrgRepo, ItemPlanningRepository planRepo,
                                         OnHandBalanceRepository onHandRepo, ItemCostRepository costRepo,
                                         MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_STOCK_AGING"; }
            @Override public String title() { return "Stock aging"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("asOf", "As of date (default today)", ParamType.Date),
                        new ReportParameter("groupBy", "Group by: item, category or movementCode (default item)", ParamType.Text),
                        catParam(), subParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                LocalDate asOf = args.get("asOf") != null ? LocalDate.parse(args.get("asOf")) : InvInquiryHelper.today();
                String by = Objects.requireNonNullElse(args.get("groupBy"), "item").trim().toLowerCase(Locale.ROOT);
                if (!by.equals("item") && !by.equals("category") && !by.equals("movementcode")) {
                    throw new DomainException("Group by must be item, category or movementCode.");
                }
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                Set<Long> subs = resolveSubIds(args, orgs, subRepo);
                Snap snap = loadStock(orgs, items, subs, asOf, onHandRepo, costRepo, orgRepo, matTxnRepo);
                Map<String, BigDecimal> onHand = new LinkedHashMap<>();
                snap.rows().stream().filter(s -> s.qty().compareTo(BigDecimal.ZERO) > 0)
                        .forEach(s -> onHand.merge(s.orgId() + ":" + s.itemId(), s.qty(), BigDecimal::add));
                Set<Long> stockItems = new HashSet<>();
                onHand.keySet().forEach(k -> stockItems.add(Long.parseLong(k.split(":")[1])));

                Map<String, List<MaterialTransaction>> receipts = new HashMap<>();
                for (MaterialTransaction t : txns(matTxnRepo, orgs, stockItems, subs)) {
                    if (t.getQuantity().compareTo(BigDecimal.ZERO) > 0 && RECEIPT_ACTIONS.contains(t.getAction())
                            && !t.getTransactionDate().isAfter(asOf)) {
                        receipts.computeIfAbsent(t.getOrgId() + ":" + t.getItemId(), k -> new ArrayList<>()).add(t);
                    }
                }
                receipts.values().forEach(l -> l.sort(Comparator.comparing(MaterialTransaction::getTransactionDate).reversed()));

                Set<Long> orgIds = orgs.stream().map(InventoryOrg::getId).collect(Collectors.toSet());
                Map<String, ItemOrg> ioMap = new HashMap<>();
                if (!orgIds.isEmpty() && !stockItems.isEmpty()) {
                    itemOrgRepo.findByOrgIdInAndItemIdIn(orgIds, stockItems).forEach(io -> ioMap.put(io.getOrgId() + ":" + io.getItemId(), io));
                }
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(stockItems);
                Map<Long, String> cats = itemCategoriesMap(stockItems, itemCatRepo, catRepo, setRepo);
                Map<Long, ItemPlanning> plan = new HashMap<>();
                if (by.equals("movementcode") && !stockItems.isEmpty()) planRepo.findByItemIdIn(stockItems).forEach(p -> plan.put(p.getItemId(), p));
                Map<Long, String> orgCodes = new HashMap<>();
                orgs.forEach(o -> orgCodes.put(o.getId(), o.getCode()));

                record Line(long orgId, long itemId, BigDecimal qty, BigDecimal value, BigDecimal[] buckets, ItemOrg io, boolean excess, LocalDate last) {}
                List<Line> lines = new ArrayList<>();
                for (var kv : onHand.entrySet()) {
                    String[] p = kv.getKey().split(":");
                    long oId = Long.parseLong(p[0]), iId = Long.parseLong(p[1]);
                    BigDecimal cost = snap.costOf(oId, iId);
                    BigDecimal[] q = new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
                    BigDecimal left = kv.getValue();
                    List<MaterialTransaction> rcpts = receipts.getOrDefault(kv.getKey(), List.of());
                    for (MaterialTransaction r : rcpts) {
                        if (left.compareTo(BigDecimal.ZERO) <= 0) break;
                        BigDecimal take = left.min(r.getQuantity());
                        int b = ageBucket((int) Math.max(0L, asOf.toEpochDay() - r.getTransactionDate().toEpochDay()));
                        q[b] = q[b].add(take);
                        left = left.subtract(take);
                    }
                    q[5] = q[5].add(left);
                    BigDecimal[] bVals = new BigDecimal[6];
                    for (int b = 0; b < 6; b++) bVals[b] = r2(q[b].multiply(cost));
                    ItemOrg io = ioMap.get(kv.getKey());
                    boolean excess = io != null && io.getMaxQty() != null && io.getMaxQty().compareTo(BigDecimal.ZERO) > 0
                            && kv.getValue().compareTo(io.getMaxQty()) > 0;
                    lines.add(new Line(oId, iId, kv.getValue(), r2(kv.getValue().multiply(cost)), bVals, io, excess,
                            rcpts.isEmpty() ? null : rcpts.getFirst().getTransactionDate()));
                }

                List<ReportColumn> headBuckets = List.of(
                        new ReportColumn("b0-30", "0-30 days (value)", "number"),
                        new ReportColumn("b31-60", "31-60 days (value)", "number"),
                        new ReportColumn("b61-90", "61-90 days (value)", "number"),
                        new ReportColumn("b91-180", "91-180 days (value)", "number"),
                        new ReportColumn("b181-365", "181-365 days (value)", "number"),
                        new ReportColumn("bgt365", "Over 365 days (value)", "number"));

                if (by.equals("item")) {
                    List<Object[]> rows = lines.stream()
                            .sorted(Comparator.comparing((Line l) -> orgCodes.get(l.orgId()))
                                    .thenComparing(l -> {
                                        InvInquiryHelper.ItemInfo ii = info.get(l.itemId());
                                        return ii == null ? "" : ii.code();
                                    }))
                            .map(l -> {
                                InvInquiryHelper.ItemInfo ii = info.get(l.itemId());
                                List<Object> r = new ArrayList<>(List.of(orgCodes.get(l.orgId()), ii == null ? "" : ii.code(),
                                        ii == null ? "" : ii.description(), Objects.toString(cats.get(l.itemId()), "")));
                                r.add(l.qty()); r.add(l.value());
                                for (BigDecimal bv : l.buckets()) r.add(bv);
                                r.add(l.io() != null ? l.io().getLastGrnNumber() : null);
                                r.add(l.last());
                                r.add(l.io() != null ? l.io().getMaxQty() : null);
                                r.add(l.excess() ? "EXCESS" : "");
                                return r.toArray();
                            }).toList();
                    List<ReportColumn> c = new ArrayList<>(List.of(
                            new ReportColumn("org", "Org"), new ReportColumn("item", "Item"),
                            new ReportColumn("description", "Description"), new ReportColumn("category", "Category"),
                            new ReportColumn("quantity", "On hand", "number"), new ReportColumn("value", "Value", "number")));
                    c.addAll(headBuckets);
                    c.addAll(List.of(new ReportColumn("lastGrn", "Last GRN"), new ReportColumn("lastReceipt", "Last receipt (as of)"),
                            new ReportColumn("maxQty", "Max qty", "number"), new ReportColumn("excess", "Excess")));
                    return new ReportResult(c, rows);
                }

                Map<String, List<Line>> grouped = new TreeMap<>();
                for (Line l : lines) {
                    String key = by.equals("category")
                            ? Objects.requireNonNullElse(cats.get(l.itemId()), "(no category)")
                            : Objects.requireNonNullElse(plan.get(l.itemId()) != null ? plan.get(l.itemId()).getMovementCode() : null, "(no movement code)");
                    grouped.computeIfAbsent(key, x -> new ArrayList<>()).add(l);
                }
                List<Object[]> rows = grouped.entrySet().stream().map(e -> {
                    List<Object> r = new ArrayList<>();
                    r.add(e.getKey());
                    r.add((int) e.getValue().stream().map(Line::itemId).distinct().count());
                    r.add(e.getValue().stream().map(Line::value).reduce(BigDecimal.ZERO, BigDecimal::add));
                    for (int b = 0; b < 6; b++) {
                        final int idx = b;
                        r.add(e.getValue().stream().map(x -> x.buckets()[idx]).reduce(BigDecimal.ZERO, BigDecimal::add));
                    }
                    r.add((int) e.getValue().stream().filter(Line::excess).count());
                    return r.toArray();
                }).toList();
                List<ReportColumn> c = new ArrayList<>(List.of(
                        new ReportColumn("group", by.equals("category") ? "Category" : "Movement code"),
                        new ReportColumn("items", "Items", "number"), new ReportColumn("value", "Value", "number")));
                c.addAll(headBuckets);
                c.add(new ReportColumn("excessLines", "Excess lines", "number"));
                return new ReportResult(c, rows);
            }
        };
    }

    @Bean
    public ErpReport invDaysReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                   CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                   SubInventoryRepository subRepo, OnHandBalanceRepository onHandRepo,
                                   ItemCostRepository costRepo, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_DAYS"; }
            @Override public String title() { return "Inventory days"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("days", "Average issues over (days, default 90)", ParamType.Number),
                        new ReportParameter("asOf", "As of date (default today)", ParamType.Date), catParam(), subParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                int n = Math.max(1, numArg(args, "days", BigDecimal.valueOf(90)).intValue());
                LocalDate asOf = args.get("asOf") != null ? LocalDate.parse(args.get("asOf")) : InvInquiryHelper.today();
                LocalDate from = asOf.minusDays(n - 1);
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                Set<Long> subs = resolveSubIds(args, orgs, subRepo);
                Map<Long, BigDecimal[]> stock = new HashMap<>();
                for (StockRow s : loadStock(orgs, items, subs, asOf, onHandRepo, costRepo, orgRepo, matTxnRepo).rows()) {
                    if (s.qty().compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal[] a = stock.computeIfAbsent(s.itemId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                        a[0] = a[0].add(s.qty());
                        a[1] = a[1].add(s.value());
                    }
                }
                Map<Long, BigDecimal> issued = new HashMap<>();
                for (MaterialTransaction t : txns(matTxnRepo, orgs, items, subs)) {
                    if (t.getAction() == TxnAction.Issue && !t.getTransactionDate().isBefore(from) && !t.getTransactionDate().isAfter(asOf)) {
                        issued.merge(t.getItemId(), t.getQuantity().negate(), BigDecimal::add);
                    }
                }
                Set<Long> ids = new HashSet<>(stock.keySet());
                ids.addAll(issued.keySet());
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(ids);
                List<Object[]> rows = ids.stream().sorted(Comparator.comparing(id -> {
                    InvInquiryHelper.ItemInfo ii = info.get(id);
                    return ii == null ? "" : ii.code();
                })).map(id -> {
                    InvInquiryHelper.ItemInfo ii = info.get(id);
                    BigDecimal[] s = stock.getOrDefault(id, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                    BigDecimal iss = issued.getOrDefault(id, BigDecimal.ZERO);
                    BigDecimal daily = iss.divide(BigDecimal.valueOf(n), 10, RoundingMode.HALF_UP);
                    BigDecimal invDays = daily.compareTo(BigDecimal.ZERO) > 0 ? s[0].divide(daily, 1, RoundingMode.HALF_UP) : null;
                    return new Object[]{ii == null ? null : ii.code(), ii == null ? null : ii.description(), ii == null ? null : ii.uom(),
                            s[0], s[1], iss, daily.setScale(4, RoundingMode.HALF_UP), invDays};
                }).toList();
                return new ReportResult(cols(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("onHand", "On hand at date", "number"),
                        new ReportColumn("value", "Value", "number"), new ReportColumn("issued", "Issued in period", "number"),
                        new ReportColumn("avgDaily", "Average daily issues", "number"),
                        new ReportColumn("days", "Inventory days (blank = no issues)", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invNewItemsReport(ItemRepository itemRepo, UomRepository uomRepo, CategoryRepository catRepo,
                                       CategorySetRepository setRepo, ItemCategoryRepository itemCatRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_NEW_ITEMS"; }
            @Override public String title() { return "New items added"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true), catParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                Instant fromAt = LocalDate.parse(args.get("from")).atStartOfDay(ZoneOffset.UTC).toInstant();
                Instant toAt = LocalDate.parse(args.get("to")).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                Set<Long> cat = resolveCatItems(args, catRepo, itemCatRepo);
                Map<Long, String> uoms = new HashMap<>();
                uomRepo.findAll().forEach(u -> uoms.put(u.getId(), u.getCode()));
                List<Item> list = itemRepo.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAscCodeAsc(fromAt, toAt)
                        .stream().filter(i -> cat == null || cat.contains(i.getId())).limit(ReportRunner.MAX_ROWS + 1).toList();
                Map<Long, String> cats = itemCategoriesMap(list.stream().map(Item::getId).toList(), itemCatRepo, catRepo, setRepo);
                List<Object[]> rows = list.stream().map(i -> new Object[]{
                        i.getCode(), i.getDescription(), uoms.get(i.getPrimaryUomId()), i.getItemType().name(), i.getStatusCode(),
                        cats.get(i.getId()), i.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate()}).toList();
                return new ReportResult(cols(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("type", "Type"),
                        new ReportColumn("status", "Status"), new ReportColumn("category", "Category"),
                        new ReportColumn("created", "Created")), rows);
            }
        };
    }

    @Bean
    public ErpReport invCostCompareReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                          CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                          ItemCostRepository costRepo, InvPoBridge poBridge) {
        return new ErpReport() {
            @Override public String code() { return "INV_COST_COMPARE"; }
            @Override public String title() { return "Item cost comparison"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(catParam()); }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                Set<Long> cat = resolveCatItems(args, catRepo, itemCatRepo);
                Set<String> pools = orgs.stream().map(CostingHelper::pool).collect(Collectors.toSet());
                Map<String, BigDecimal> costs = new HashMap<>();
                Set<Long> ids = new HashSet<>();
                if (!pools.isEmpty()) {
                    for (ItemCost c : costRepo.findByCostPoolIn(pools)) {
                        if (c.getUnitCost().compareTo(BigDecimal.ZERO) > 0 && (cat == null || cat.contains(c.getItemId()))) {
                            costs.put(c.getCostPool() + ":" + c.getItemId(), c.getUnitCost());
                            ids.add(c.getItemId());
                        }
                    }
                }
                Map<Long, BigDecimal> lastPo = poBridge.latestPoPrices(ids);
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(ids);
                List<Object[]> rows = ids.stream().sorted(Comparator.comparing(id -> {
                    InvInquiryHelper.ItemInfo ii = info.get(id);
                    return ii == null ? "" : ii.code();
                })).map(id -> {
                    InvInquiryHelper.ItemInfo ii = info.get(id);
                    List<BigDecimal> perOrg = orgs.stream().map(o -> costs.get(CostingHelper.pool(o) + ":" + id)).toList();
                    List<BigDecimal> have = perOrg.stream().filter(Objects::nonNull).toList();
                    BigDecimal avg = have.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                            .divide(BigDecimal.valueOf(Math.max(1, have.size())), 6, RoundingMode.HALF_UP);
                    BigDecimal po = lastPo.get(id);
                    BigDecimal varPct = po != null && po.compareTo(BigDecimal.ZERO) > 0
                            ? avg.subtract(po).multiply(BigDecimal.valueOf(100)).divide(po, 2, RoundingMode.HALF_UP) : null;
                    List<Object> row = new ArrayList<>();
                    row.add(ii == null ? null : ii.code());
                    row.add(ii == null ? null : ii.description());
                    row.addAll(perOrg);
                    row.add(avg.setScale(4, RoundingMode.HALF_UP));
                    row.add(po);
                    row.add(varPct);
                    return row.toArray();
                }).toList();
                List<ReportColumn> c = new ArrayList<>(List.of(new ReportColumn("item", "Item"), new ReportColumn("description", "Description")));
                orgs.forEach(o -> c.add(new ReportColumn("org" + o.getId(), o.getCode() + " avg cost", "number")));
                c.addAll(List.of(new ReportColumn("avg", "Average of orgs", "number"),
                        new ReportColumn("lastPo", "Last PO price", "number"),
                        new ReportColumn("variance", "Variance % (avg cost vs last PO)", "number")));
                return new ReportResult(c, rows);
            }
        };
    }

    @Bean
    public ErpReport invLimitCrossingReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                            CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                            SubInventoryRepository subRepo, ItemOrgRepository itemOrgRepo,
                                            ItemSubInventoryRepository itemSubRepo, OnHandBalanceRepository onHandRepo,
                                            ItemCostRepository costRepo, MaterialTransactionRepository matTxnRepo) {
        return new ErpReport() {
            @Override public String code() { return "INV_LIMIT_CROSSING"; }
            @Override public String title() { return "Stock limit crossing"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(orgParam(), catParam(), subParam()); }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                List<Long> ids = orgs.stream().map(InventoryOrg::getId).toList();
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                Set<Long> subs = resolveSubIds(args, orgs, subRepo);
                List<StockRow> stock = loadStock(orgs, items, null, null, onHandRepo, costRepo, orgRepo, matTxnRepo).rows();
                Map<String, BigDecimal> byOrg = new HashMap<>(), bySub = new HashMap<>();
                for (StockRow s : stock) {
                    byOrg.merge(s.orgId() + ":" + s.itemId(), s.qty(), BigDecimal::add);
                    bySub.merge(s.orgId() + ":" + s.itemId() + ":" + s.subId(), s.qty(), BigDecimal::add);
                }
                record Hit(String level, long orgId, long subId, long itemId, BigDecimal qty, BigDecimal min, BigDecimal max, String status, BigDecimal gap) {}
                List<Hit> found = new ArrayList<>();
                class Checker {
                    void check(String lvl, long o, long s, long it, BigDecimal q, BigDecimal min, BigDecimal max) {
                        if (items != null && !items.contains(it)) return;
                        if (min != null && min.compareTo(BigDecimal.ZERO) > 0 && q.compareTo(min) < 0)
                            found.add(new Hit(lvl, o, s, it, q, min, max, "Below minimum", min.subtract(q)));
                        else if (max != null && max.compareTo(BigDecimal.ZERO) > 0 && q.compareTo(max) > 0)
                            found.add(new Hit(lvl, o, s, it, q, min, max, "Above maximum", q.subtract(max)));
                    }
                }
                Checker ck = new Checker();
                if (!ids.isEmpty()) {
                    if (subs == null) {
                        for (ItemOrg x : itemOrgRepo.findByOrgIdInAndIsActiveTrue(ids)) {
                            if ((x.getMinQty() != null && x.getMinQty().compareTo(BigDecimal.ZERO) > 0)
                                    || (x.getMaxQty() != null && x.getMaxQty().compareTo(BigDecimal.ZERO) > 0)) {
                                ck.check("Organization", x.getOrgId(), 0L, x.getItemId(),
                                        byOrg.getOrDefault(x.getOrgId() + ":" + x.getItemId(), BigDecimal.ZERO), x.getMinQty(), x.getMaxQty());
                            }
                        }
                    }
                    for (ItemSubInventory x : itemSubRepo.findByOrgIdIn(ids)) {
                        if (subs == null || subs.contains(x.getSubInventoryId())) {
                            if ((x.getMinQty() != null && x.getMinQty().compareTo(BigDecimal.ZERO) > 0)
                                    || (x.getMaxQty() != null && x.getMaxQty().compareTo(BigDecimal.ZERO) > 0)) {
                                ck.check("Sub-inventory", x.getOrgId(), x.getSubInventoryId(), x.getItemId(),
                                        bySub.getOrDefault(x.getOrgId() + ":" + x.getItemId() + ":" + x.getSubInventoryId(), BigDecimal.ZERO),
                                        x.getMinQty(), x.getMaxQty());
                            }
                        }
                    }
                }
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(found.stream().map(Hit::itemId).toList());
                Map<Long, String> subCodes = new HashMap<>();
                subRepo.findAll().forEach(s -> subCodes.put(s.getId(), s.getCode()));
                Map<Long, String> orgCodes = new HashMap<>();
                orgs.forEach(o -> orgCodes.put(o.getId(), o.getCode()));
                List<Object[]> rows = found.stream()
                        .sorted(Comparator.comparing((Hit f) -> orgCodes.get(f.orgId())).thenComparing(Hit::level)
                                .thenComparing(f -> {
                                    InvInquiryHelper.ItemInfo ii = info.get(f.itemId());
                                    return ii == null ? "" : ii.code();
                                }))
                        .map(f -> {
                            InvInquiryHelper.ItemInfo ii = info.get(f.itemId());
                            return new Object[]{f.level(), orgCodes.get(f.orgId()), f.subId() == 0L ? null : subCodes.get(f.subId()),
                                    ii == null ? null : ii.code(), ii == null ? null : ii.description(), f.qty(), f.min(), f.max(), f.status(), f.gap()};
                        }).toList();
                return new ReportResult(cols(
                        new ReportColumn("level", "Level"), new ReportColumn("org", "Org"),
                        new ReportColumn("subInventory", "Sub-inventory"), new ReportColumn("item", "Item"),
                        new ReportColumn("description", "Description"), new ReportColumn("onHand", "On hand", "number"),
                        new ReportColumn("min", "Min", "number"), new ReportColumn("max", "Max", "number"),
                        new ReportColumn("status", "Status"), new ReportColumn("gap", "Shortfall / excess", "number")), rows);
            }
        };
    }

    @Bean
    public ErpReport invPartMicroReport(InvInquiryHelper inquiry, InventoryOrgRepository orgRepo,
                                        CategoryRepository catRepo, ItemCategoryRepository itemCatRepo,
                                        ItemRepository itemRepo, SubInventoryRepository subRepo,
                                        OnHandBalanceRepository onHandRepo, ItemCostRepository costRepo,
                                        MaterialTransactionRepository matTxnRepo, InvPoBridge poBridge) {
        return new ErpReport() {
            @Override public String code() { return "INV_PART_MICRO"; }
            @Override public String title() { return "Part micro analysis"; }
            @Override public String module() { return "Inventory"; }
            @Override public String permission() { return InvPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(orgParam(), new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true),
                        new ReportParameter("bucket", "Period: monthly or daily (default monthly)", ParamType.Text),
                        new ReportParameter("item", "Item code", ParamType.Text), catParam());
            }
            @Override public ReportResult run(Map<String, String> args) {
                List<InventoryOrg> orgs = resolveOrgs(args, inquiry, orgRepo);
                List<Long> ids = orgs.stream().map(InventoryOrg::getId).toList();
                LocalDate from = LocalDate.parse(args.get("from")), to = LocalDate.parse(args.get("to"));
                boolean daily = "daily".equalsIgnoreCase(Objects.requireNonNullElse(args.get("bucket"), "monthly").trim());
                if (daily && to.toEpochDay() - from.toEpochDay() > 366) throw new DomainException("Daily analysis is limited to 366 days.");
                Set<Long> items = resolveCatItems(args, catRepo, itemCatRepo);
                String code = args.get("item");
                if (code != null && !code.isBlank()) {
                    Set<Long> one = itemRepo.findByCodeIgnoreCase(code.trim()).map(Item::getId).map(Set::of).orElse(Set.of());
                    items = items == null ? one : items.stream().filter(one::contains).collect(Collectors.toSet());
                }

                Map<String, BigDecimal[]> cells = new LinkedHashMap<>(); // [rcv, iss, ordered]
                Map<Long, Map<LocalDate, BigDecimal>> netByItem = new HashMap<>();
                for (MaterialTransaction t : txns(matTxnRepo, orgs, items, null)) {
                    if (t.getTransactionDate().isBefore(from)) continue;
                    netByItem.computeIfAbsent(t.getItemId(), k -> new HashMap<>())
                            .merge(t.getTransactionDate(), t.getQuantity(), BigDecimal::add);
                    if (!t.getTransactionDate().isAfter(to)) {
                        LocalDate bucketStart = daily ? t.getTransactionDate() : t.getTransactionDate().withDayOfMonth(1);
                        BigDecimal[] c = cells.computeIfAbsent(t.getItemId() + ":" + bucketStart,
                                k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
                        if (t.getAction() == TxnAction.Receipt && t.getQuantity().compareTo(BigDecimal.ZERO) > 0) c[0] = c[0].add(t.getQuantity());
                        if (t.getAction() == TxnAction.Issue) c[1] = c[1].add(t.getQuantity().negate());
                    }
                }
                Instant fromAt = from.atStartOfDay(ZoneOffset.UTC).toInstant();
                Instant toAt = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                for (var o : poBridge.orderedPoLines(ids, fromAt, toAt)) {
                    if (items != null && !items.contains(o.itemId())) continue;
                    LocalDate d = o.createdAt().atZone(ZoneOffset.UTC).toLocalDate();
                    LocalDate bucketStart = daily ? d : d.withDayOfMonth(1);
                    BigDecimal[] c = cells.computeIfAbsent(o.itemId() + ":" + bucketStart,
                            k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
                    c[2] = c[2].add(o.quantity());
                }
                Map<Long, BigDecimal> cur = new HashMap<>();
                for (StockRow s : loadStock(orgs, items, null, null, onHandRepo, costRepo, orgRepo, matTxnRepo).rows()) {
                    cur.merge(s.itemId(), s.qty(), BigDecimal::add);
                }
                Map<Long, BigDecimal> onOrder = new HashMap<>();
                for (var p : poBridge.openPoDeliveries(ids)) {
                    if (items == null || items.contains(p.itemId())) onOrder.merge(p.itemId(), p.qtyRemaining(), BigDecimal::add);
                }

                Set<Long> cellItems = new HashSet<>();
                cells.keySet().forEach(k -> cellItems.add(Long.parseLong(k.split(":")[0])));
                Map<Long, InvInquiryHelper.ItemInfo> info = inquiry.items(cellItems);

                List<Object[]> rows = cells.entrySet().stream()
                        .filter(kv -> kv.getValue()[0].compareTo(BigDecimal.ZERO) != 0
                                || kv.getValue()[1].compareTo(BigDecimal.ZERO) != 0
                                || kv.getValue()[2].compareTo(BigDecimal.ZERO) != 0)
                        .sorted(Comparator.comparing((Map.Entry<String, BigDecimal[]> kv) -> {
                            InvInquiryHelper.ItemInfo ii = info.get(Long.parseLong(kv.getKey().split(":")[0]));
                            return ii == null ? "" : ii.code();
                        }).thenComparing(kv -> LocalDate.parse(kv.getKey().split(":")[1])))
                        .map(kv -> {
                            String[] p = kv.getKey().split(":");
                            long itemId = Long.parseLong(p[0]);
                            LocalDate start = LocalDate.parse(p[1]);
                            LocalDate end = daily ? start : start.plusMonths(1).minusDays(1);
                            BigDecimal after = BigDecimal.ZERO;
                            for (var me : netByItem.getOrDefault(itemId, Map.of()).entrySet()) {
                                if (me.getKey().isAfter(end)) after = after.add(me.getValue());
                            }
                            InvInquiryHelper.ItemInfo ii = info.get(itemId);
                            BigDecimal[] v = kv.getValue();
                            return new Object[]{ii == null ? null : ii.code(), ii == null ? null : ii.description(), ii == null ? null : ii.uom(),
                                    start, v[0], v[1], v[2], cur.getOrDefault(itemId, BigDecimal.ZERO).subtract(after),
                                    onOrder.getOrDefault(itemId, BigDecimal.ZERO)};
                        }).toList();
                return new ReportResult(cols(
                        new ReportColumn("item", "Item"), new ReportColumn("description", "Description"),
                        new ReportColumn("uom", "UOM"), new ReportColumn("period", daily ? "Day" : "Month starting"),
                        new ReportColumn("received", "Received", "number"), new ReportColumn("issued", "Issued", "number"),
                        new ReportColumn("ordered", "Ordered (PO lines created)", "number"),
                        new ReportColumn("onHandEnd", "On hand at period end", "number"),
                        new ReportColumn("onOrder", "On order (open POs, now)", "number")), rows);
            }
        };
    }
}
