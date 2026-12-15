package com.erp.api.modules.om;

import com.erp.api.modules.ar.Customer;
import com.erp.api.modules.ar.CustomerRepository;
import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.inv.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class OmDemoStep implements DemoStep {
    private final OrderTypeRepository orderTypes;
    private final OmPricingService pricing;
    private final SalesOrderService orderSvc;
    private final CustomerRepository customers;
    private final InventoryOrgRepository orgs;
    private final ItemRepository items;
    private final OnHandBalanceRepository onHand;

    public OmDemoStep(
            OrderTypeRepository orderTypes, OmPricingService pricing,
            SalesOrderService orderSvc, CustomerRepository customers,
            InventoryOrgRepository orgs, ItemRepository items,
            OnHandBalanceRepository onHand
    ) {
        this.orderTypes = orderTypes;
        this.pricing = pricing;
        this.orderSvc = orderSvc;
        this.customers = customers;
        this.orgs = orgs;
        this.items = items;
        this.onHand = onHand;
    }

    @Override
    public int order() {
        return 250;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        long rwh = orgs.findByCode("RWH").orElseThrow().getId();
        long jwh = orgs.findByCode("JWH").orElseThrow().getId();

        OrderType stdRuh = ensureType("STD", "Standard Sales Order - Riyadh", OrderCategory.Order, rwh, true, true);
        OrderType stdJed = ensureType("JED-STD", "Standard Sales Order - Jeddah", OrderCategory.Order, jwh, true, true);
        ensureType("RMA", "Customer Sales Return", OrderCategory.Return, rwh, false, false);

        PriceList pl = pricing.createPriceList(new OmPricingService.PriceListInput(
                "STD-SAR", "Standard SAR Selling List 2026", "SAR", null,
                c.d(1, 1), c.d(12, 31), true
        ));

        Map<String, Item> itemByCode = new HashMap<>();
        items.findAll().forEach(it -> itemByCode.put(it.getCode(), it));

        Map<String, BigDecimal> prices = new LinkedHashMap<>();
        prices.put("PPE-HLM-WHT", new BigDecimal("29.00"));
        prices.put("PPE-HLM-YLW", new BigDecimal("29.00"));
        prices.put("PPE-GOG", new BigDecimal("19.50"));
        prices.put("SPM-BRG-6205", new BigDecimal("35.00"));
        prices.put("SPM-BRG-6308", new BigDecimal("74.00"));
        prices.put("SPE-MCB-32A", new BigDecimal("58.00"));
        prices.put("SPE-LED-50W", new BigDecimal("82.00"));
        prices.put("OFC-PPR-A4", new BigDecimal("21.00"));
        prices.put("OFC-TNR-85A", new BigDecimal("175.00"));

        for (Map.Entry<String, BigDecimal> e : prices.entrySet()) {
            Item it = itemByCode.get(e.getKey());
            if (it == null) continue;
            pricing.addLine(pl.getId(), new OmPricingService.PriceListLineInput(
                    it.getId(), it.getPrimaryUomId(), BigDecimal.ONE, e.getValue(), c.d(1, 1), c.d(12, 31)
            ));
        }

        List<Customer> custs = customers.findAllByOrderByNumberAsc();
        if (custs.isEmpty()) return;
        Customer rmm = custs.stream().filter(cu -> cu.getName().contains("Riyadh")).findFirst().orElse(custs.get(0));
        Customer jrg = custs.stream().filter(cu -> cu.getName().contains("Jeddah")).findFirst().orElse(custs.get(0));
        Customer ecc = custs.stream().filter(cu -> cu.getName().contains("Eastern")).findFirst().orElse(custs.get(0));

        pricing.createDiscount(new OmPricingService.DiscountInput(
                "VIP-5", "VIP Key Account 5%", rmm.getId(), null, null,
                new BigDecimal("5.00"), c.d(1, 1), c.d(12, 31), true
        ));

        // Pick non-lot/non-serial items that actually have on-hand stock in RWH & JWH
        List<Item> rwhSafe = safeStockedItems(rwh, itemByCode, List.of("PPE-HLM-WHT", "PPE-HLM-YLW", "SPE-LED-50W", "SPM-BRG-6205"));
        List<Item> jwhSafe = safeStockedItems(jwh, itemByCode, List.of("OFC-PPR-A4", "PPE-GOG", "SPM-BRG-6308", "SPE-MCB-32A"));
        if (rwhSafe.size() < 2 || jwhSafe.isEmpty()) return;

        // 1. Open Sales Quotation (Reem Al-Shehri)
        LocalDate quoteExpiry = c.d(12, 31);
        if (quoteExpiry.isBefore(LocalDate.now(ZoneOffset.UTC))) {
            quoteExpiry = LocalDate.now(ZoneOffset.UTC).plusDays(30);
        }
        orderSvc.create(new SalesOrderService.SalesOrderInput(
                stdRuh.getId(), ecc.getId(), null, null, null, rwh, pl.getId(), "SAR", null, null,
                c.d(10, 12), c.d(10, 20), quoteExpiry, "RFQ-ECC-401", "Reem Al-Shehri",
                "Q4 project safety gear quotation", true,
                List.of(
                        new SalesOrderService.OrderLineInput(null, rwhSafe.get(0).getId(), null, null, BigDecimal.valueOf(20), null, null, null, null),
                        new SalesOrderService.OrderLineInput(null, rwhSafe.get(1).getId(), null, null, BigDecimal.valueOf(10), null, null, null, null)
                )
        ));

        // 2. Booked SO #1 (RWH -> Riyadh Mega Mart, will be shipped & invoiced in FulfilDemoStep and partially returned in ReturnDemoStep)
        long so1 = idOf(orderSvc.create(new SalesOrderService.SalesOrderInput(
                stdRuh.getId(), rmm.getId(), null, null, null, rwh, pl.getId(), "SAR", null, null,
                c.d(9, 12), c.d(9, 18), null, "PO-RMM-OM-101", "Reem Al-Shehri",
                "September replenishment order", false,
                List.of(
                        new SalesOrderService.OrderLineInput(null, rwhSafe.get(0).getId(), null, null, BigDecimal.valueOf(25), null, null, null, null),
                        new SalesOrderService.OrderLineInput(null, rwhSafe.get(1).getId(), null, null, BigDecimal.valueOf(10), null, null, null, null)
                )
        )));
        orderSvc.book(so1);

        // 3. Booked SO #2 (RWH -> Eastern Contracting)
        long so2 = idOf(orderSvc.create(new SalesOrderService.SalesOrderInput(
                stdRuh.getId(), ecc.getId(), null, null, null, rwh, pl.getId(), "SAR", null, null,
                c.d(10, 4), c.d(10, 10), null, "PO-ECC-OM-205", "Reem Al-Shehri",
                "October contracting site kit", false,
                List.of(new SalesOrderService.OrderLineInput(null, rwhSafe.get(0).getId(), null, null, BigDecimal.valueOf(12), null, null, null, null))
        )));
        orderSvc.book(so2);

        // 4. Booked SO #3 (JWH -> Jeddah Retail Group)
        long so3 = idOf(orderSvc.create(new SalesOrderService.SalesOrderInput(
                stdJed.getId(), jrg.getId(), null, null, null, jwh, pl.getId(), "SAR", null, null,
                c.d(10, 8), c.d(10, 14), null, "PO-JRG-OM-301", "Reem Al-Shehri",
                "Jeddah showroom supply", false,
                List.of(new SalesOrderService.OrderLineInput(null, jwhSafe.get(0).getId(), null, null, BigDecimal.valueOf(15), null, null, null, null))
        )));
        orderSvc.book(so3);

        // 5. Draft SO left unbooked for OM workbench
        orderSvc.create(new SalesOrderService.SalesOrderInput(
                stdRuh.getId(), rmm.getId(), null, null, null, rwh, pl.getId(), "SAR", null, null,
                c.d(10, 22), c.d(10, 28), null, "PO-RMM-DRAFT", "Reem Al-Shehri",
                "Draft order awaiting confirmation", false,
                List.of(new SalesOrderService.OrderLineInput(null, rwhSafe.get(0).getId(), null, null, BigDecimal.valueOf(5), null, null, null, null))
        ));
    }

    private OrderType ensureType(String code, String name, OrderCategory cat, long whId, boolean reserve, boolean credit) {
        return orderTypes.findByCode(code).orElseGet(() -> {
            OrderType t = new OrderType();
            t.setCode(code);
            t.setName(name);
            t.setCategory(cat);
            t.setDefaultWarehouseId(whId);
            t.setReserveOnBooking(reserve);
            t.setCreditCheck(credit);
            t.setActive(true);
            return orderTypes.save(t);
        });
    }

    private List<Item> safeStockedItems(long orgId, Map<String, Item> byCode, List<String> candidates) {
        List<Item> out = new ArrayList<>();
        for (String code : candidates) {
            Item it = byCode.get(code);
            if (it == null) continue;
            BigDecimal qty = onHand.findByOrgIdAndItemId(orgId, it.getId()).stream()
                    .map(OnHandBalance::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (qty.compareTo(BigDecimal.valueOf(25)) >= 0) out.add(it);
        }
        return out;
    }

    private static long idOf(Map<String, Object> detail) {
        return ((Number) detail.get("id")).longValue();
    }
}
