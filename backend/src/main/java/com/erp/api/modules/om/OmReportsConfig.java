package com.erp.api.modules.om;

import com.erp.api.modules.inv.Item;
import com.erp.api.modules.inv.ItemRepository;
import com.erp.api.modules.inv.Uom;
import com.erp.api.modules.inv.UomRepository;
import com.erp.api.modules.reports.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Configuration
public class OmReportsConfig {
    private static final Set<SalesLineStatus> BACKLOG = Set.of(
            SalesLineStatus.AwaitingShipping, SalesLineStatus.PickReleased, SalesLineStatus.Backordered, SalesLineStatus.Picked);

    @Bean
    public ErpReport omOrderRegisterReport(
            SalesOrderRepository orders, OrderTypeRepository types, OmArBridge arBridge, SalesOrderService orderSvc
    ) {
        return new ErpReport() {
            @Override public String code() { return "OM_ORDER_REGISTER"; }
            @Override public String title() { return "Sales order register"; }
            @Override public String module() { return "Order Management"; }
            @Override public String permission() { return OmPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "Order date from", ParamType.Date),
                        new ReportParameter("to", "Order date to", ParamType.Date),
                        new ReportParameter("status", "Status", ParamType.Text),
                        new ReportParameter("customer", "Customer name contains", ParamType.Text)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> allowed = orderSvc.allowedOus(null);
                LocalDate from = parseDate(args.get("from"));
                LocalDate to = parseDate(args.get("to"));
                SalesOrderStatus st = parseEnum(SalesOrderStatus.class, args.get("status"));
                String custFilter = args.get("customer") == null ? "" : args.get("customer").trim().toLowerCase(Locale.ROOT);

                Map<Long, String> tMap = new HashMap<>();
                types.findAll().forEach(t -> tMap.put(t.getId(), t.getCode()));
                Map<Long, OmArBridge.CustomerInfo> cMap = arBridge.customerMap(
                        orders.findAll().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));

                List<Object[]> rows = new ArrayList<>();
                orders.findAll().stream()
                        .filter(o -> allowed.contains(o.getOperatingUnitId()))
                        .filter(o -> (from == null || !o.getOrderDate().isBefore(from)) && (to == null || !o.getOrderDate().isAfter(to)))
                        .filter(o -> st == null || o.getStatus() == st)
                        .filter(o -> custFilter.isEmpty() || Optional.ofNullable(cMap.get(o.getCustomerId()))
                                .map(c -> c.name().toLowerCase(Locale.ROOT).contains(custFilter)).orElse(false))
                        .sorted(Comparator.comparing(SalesOrder::getOrderDate).thenComparing(SalesOrder::getNumber))
                        .forEach(o -> {
                            String cName = Optional.ofNullable(cMap.get(o.getCustomerId())).map(OmArBridge.CustomerInfo::name).orElse("");
                            rows.add(new Object[]{
                                    o.getNumber(), o.getOrderDate(), tMap.getOrDefault(o.getOrderTypeId(), ""), cName,
                                    o.getCustomerPo(), o.getStatus().name(), o.getCurrency(),
                                    o.getSubtotal(), o.getTaxTotal(), o.getTotal(), o.isOnHold() ? "Yes" : "No"
                            });
                        });
                return new ReportResult(List.of(
                        new ReportColumn("number", "Order"), new ReportColumn("date", "Date", "date"),
                        new ReportColumn("type", "Type"), new ReportColumn("customer", "Customer"),
                        new ReportColumn("po", "Customer PO"), new ReportColumn("status", "Status"),
                        new ReportColumn("currency", "Currency"), new ReportColumn("subtotal", "Subtotal", "number"),
                        new ReportColumn("tax", "VAT", "number"), new ReportColumn("total", "Total", "number"),
                        new ReportColumn("hold", "On hold")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport omBacklogReport(
            SalesOrderRepository orders, SalesOrderLineRepository lines,
            ItemRepository items, UomRepository uoms, OmArBridge arBridge, SalesOrderService orderSvc
    ) {
        return new ErpReport() {
            @Override public String code() { return "OM_BACKLOG"; }
            @Override public String title() { return "Order backlog"; }
            @Override public String module() { return "Order Management"; }
            @Override public String permission() { return OmPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("asOf", "As of date", ParamType.Date),
                        new ReportParameter("customer", "Customer name contains", ParamType.Text)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> allowed = orderSvc.allowedOus(null);
                LocalDate asOf = Optional.ofNullable(parseDate(args.get("asOf"))).orElse(LocalDate.now(ZoneOffset.UTC));
                String custFilter = args.get("customer") == null ? "" : args.get("customer").trim().toLowerCase(Locale.ROOT);

                Map<Long, SalesOrder> oMap = new HashMap<>();
                orders.findAll().forEach(o -> { if (allowed.contains(o.getOperatingUnitId())) oMap.put(o.getId(), o); });
                Map<Long, OmArBridge.CustomerInfo> cMap = arBridge.customerMap(
                        oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
                Map<Long, String> itemCodes = new HashMap<>();
                items.findAll().forEach(it -> itemCodes.put(it.getId(), it.getCode()));
                Map<Long, String> uomCodes = new HashMap<>();
                uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

                List<Object[]> rows = new ArrayList<>();
                lines.findByStatusIn(BACKLOG).stream()
                        .filter(l -> oMap.containsKey(l.getSalesOrderId()))
                        .filter(l -> {
                            if (custFilter.isEmpty()) return true;
                            SalesOrder o = oMap.get(l.getSalesOrderId());
                            return Optional.ofNullable(cMap.get(o.getCustomerId()))
                                    .map(c -> c.name().toLowerCase(Locale.ROOT).contains(custFilter)).orElse(false);
                        })
                        .sorted(Comparator.comparing((SalesOrderLine l) -> l.getRequestDate() != null ? l.getRequestDate() : oMap.get(l.getSalesOrderId()).getOrderDate()))
                        .forEach(l -> {
                            SalesOrder o = oMap.get(l.getSalesOrderId());
                            String cName = Optional.ofNullable(cMap.get(o.getCustomerId())).map(OmArBridge.CustomerInfo::name).orElse("");
                            BigDecimal open = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped());
                            LocalDate due = l.getRequestDate() != null ? l.getRequestDate() : (o.getRequestDate() != null ? o.getRequestDate() : o.getOrderDate());
                            long late = Math.max(0L, ChronoUnit.DAYS.between(due, asOf));
                            rows.add(new Object[]{
                                    o.getNumber(), l.getLineNumber(), cName, itemCodes.getOrDefault(l.getItemId(), ""),
                                    l.getDescription(), uomCodes.getOrDefault(l.getUomId(), ""), open, l.getQuantityReserved(),
                                    open.multiply(l.getUnitPrice()).setScale(2, RoundingMode.HALF_UP), due, late, o.isOnHold() ? "Yes" : "No"
                            });
                        });
                return new ReportResult(List.of(
                        new ReportColumn("order", "Order"), new ReportColumn("line", "Line", "number"),
                        new ReportColumn("customer", "Customer"), new ReportColumn("item", "Item"),
                        new ReportColumn("description", "Description"), new ReportColumn("uom", "UOM"),
                        new ReportColumn("open", "Open quantity", "number"), new ReportColumn("reserved", "Reserved", "number"),
                        new ReportColumn("amount", "Open amount (excl. VAT)", "number"), new ReportColumn("due", "Due", "date"),
                        new ReportColumn("late", "Days late", "number"), new ReportColumn("hold", "On hold")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport omReturnsRegisterReport(
            SalesOrderRepository orders, SalesOrderLineRepository lines,
            OmArBridge arBridge, SalesOrderService orderSvc
    ) {
        return new ErpReport() {
            @Override public String code() { return "OM_RETURNS_REGISTER"; }
            @Override public String title() { return "Returns register"; }
            @Override public String module() { return "Order Management"; }
            @Override public String permission() { return OmPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "Return date from", ParamType.Date),
                        new ReportParameter("to", "Return date to", ParamType.Date),
                        new ReportParameter("status", "Status", ParamType.Text),
                        new ReportParameter("customer", "Customer name contains", ParamType.Text)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> allowed = orderSvc.allowedOus(null);
                LocalDate from = parseDate(args.get("from"));
                LocalDate to = parseDate(args.get("to"));
                SalesOrderStatus st = parseEnum(SalesOrderStatus.class, args.get("status"));
                String custFilter = args.get("customer") == null ? "" : args.get("customer").trim().toLowerCase(Locale.ROOT);

                Map<Long, SalesOrder> oMap = new HashMap<>();
                orders.findAll().forEach(o -> oMap.put(o.getId(), o));
                Map<Long, OmArBridge.CustomerInfo> cMap = arBridge.customerMap(
                        oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));

                List<Object[]> rows = new ArrayList<>();
                oMap.values().stream()
                        .filter(o -> o.getCategory() == OrderCategory.Return && allowed.contains(o.getOperatingUnitId()))
                        .filter(o -> (from == null || !o.getOrderDate().isBefore(from)) && (to == null || !o.getOrderDate().isAfter(to)))
                        .filter(o -> st == null || o.getStatus() == st)
                        .filter(o -> custFilter.isEmpty() || Optional.ofNullable(cMap.get(o.getCustomerId()))
                                .map(c -> c.name().toLowerCase(Locale.ROOT).contains(custFilter)).orElse(false))
                        .sorted(Comparator.comparing(SalesOrder::getOrderDate).thenComparing(SalesOrder::getNumber))
                        .forEach(o -> {
                            String cName = Optional.ofNullable(cMap.get(o.getCustomerId())).map(OmArBridge.CustomerInfo::name).orElse("");
                            String origNum = o.getReturnOfOrderId() == null ? "No reference"
                                    : Optional.ofNullable(oMap.get(o.getReturnOfOrderId())).map(SalesOrder::getNumber).orElse("No reference");
                            List<SalesOrderLine> rLines = lines.findBySalesOrderIdOrderByLineNumberAsc(o.getId());
                            String reasons = String.join("; ", rLines.stream().map(SalesOrderLine::getReturnReason).filter(Objects::nonNull).distinct().toList());
                            BigDecimal recv = rLines.stream().map(SalesOrderLine::getQuantityShipped).reduce(BigDecimal.ZERO, BigDecimal::add);
                            String memos = String.join(", ", arBridge.rmaCreditMemos(o.getId()).stream().map(OmArBridge.InvoiceSummary::number).toList());
                            rows.add(new Object[]{
                                    o.getNumber(), o.getOrderDate(), cName, origNum, o.getStatus().name(),
                                    reasons, recv, o.getCurrency(), o.getSubtotal(), o.getTaxTotal(), o.getTotal(), memos
                            });
                        });
                return new ReportResult(List.of(
                        new ReportColumn("number", "Return"), new ReportColumn("date", "Date", "date"),
                        new ReportColumn("customer", "Customer"), new ReportColumn("original", "Original order"),
                        new ReportColumn("status", "Status"), new ReportColumn("reasons", "Reasons"),
                        new ReportColumn("received", "Quantity received", "number"), new ReportColumn("currency", "Currency"),
                        new ReportColumn("subtotal", "Subtotal", "number"), new ReportColumn("tax", "VAT", "number"),
                        new ReportColumn("total", "Total", "number"), new ReportColumn("credit", "Credit memos")
                ), rows);
            }
        };
    }

    private static LocalDate parseDate(String v) {
        if (v == null || v.isBlank()) return null;
        try { return LocalDate.parse(v.trim()); } catch (Exception e) { return null; }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String v) {
        if (v == null || v.isBlank()) return null;
        for (E c : cls.getEnumConstants()) if (c.name().equalsIgnoreCase(v.trim())) return c;
        return null;
    }
}
