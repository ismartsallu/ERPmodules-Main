package com.erp.api.modules.om;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.tax.TaxCode;
import com.erp.api.modules.tax.TaxCodeRepository;
import com.erp.api.modules.tax.TaxKind;
import com.erp.api.modules.tax.TaxService;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ReturnService {
    private static final Set<SalesLineStatus> OPEN_LINE = Set.of(SalesLineStatus.Draft, SalesLineStatus.AwaitingReturn);

    private final SalesOrderRepository orders;
    private final SalesOrderLineRepository lines;
    private final OrderTypeRepository types;
    private final DeliveryRepository deliveries;
    private final DeliveryLineRepository delivLines;
    private final MaterialTransactionRepository matTxns;
    private final ItemRepository items;
    private final ItemOrgRepository itemOrgs;
    private final UomRepository uoms;
    private final InventoryOrgRepository orgs;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ExchangeRateRepository rates;
    private final TaxCodeRepository taxCodes;
    private final TaxService tax;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final InventoryEngine engine;
    private final OmArBridge arBridge;
    private final AccessService access;

    public record ReturnLineInput(Long orderLineId, Long itemId, Long uomId, BigDecimal quantity,
                                  BigDecimal unitPrice, String reason, String taxCode) {}
    public record ReturnInput(Long orderId, Long customerId, Long orderTypeId, Long warehouseId,
                              Long subInventoryId, String description, List<ReturnLineInput> lines) {}
    public record ReceiveLineInput(long lineId, BigDecimal quantity, Long subInventoryId, Long locatorId,
                                   String lot, LocalDate lotExpiry, List<String> serials, String inspectionResult) {}
    public record ReceiveInput(List<ReceiveLineInput> lines) {}
    public record ReceiveResult(long deliveryId, String deliveryNumber, List<Long> creditMemoIds, String creditError) {}

    public ReturnService(
            SalesOrderRepository orders, SalesOrderLineRepository lines, OrderTypeRepository types,
            DeliveryRepository deliveries, DeliveryLineRepository delivLines, MaterialTransactionRepository matTxns,
            ItemRepository items, ItemOrgRepository itemOrgs, UomRepository uoms,
            InventoryOrgRepository orgs, OperatingUnitRepository ous, LedgerRepository ledgers,
            ExchangeRateRepository rates, TaxCodeRepository taxCodes, TaxService tax,
            NumberingService numbering, DocumentSequenceRepository seqs, InventoryEngine engine,
            OmArBridge arBridge, AccessService access
    ) {
        this.orders = orders;
        this.lines = lines;
        this.types = types;
        this.deliveries = deliveries;
        this.delivLines = delivLines;
        this.matTxns = matTxns;
        this.items = items;
        this.itemOrgs = itemOrgs;
        this.uoms = uoms;
        this.orgs = orgs;
        this.ous = ous;
        this.ledgers = ledgers;
        this.rates = rates;
        this.taxCodes = taxCodes;
        this.tax = tax;
        this.numbering = numbering;
        this.seqs = seqs;
        this.engine = engine;
        this.arBridge = arBridge;
        this.access = access;
    }

    public SalesOrder get(long id) {
        SalesOrder o = orders.findById(id).orElseThrow(() -> new DomainException("Return order not found."));
        if (o.getCategory() != OrderCategory.Return) throw new DomainException("Return order not found.");
        return o;
    }

    private String nextSeq(String doc, String prefix, long ouId, LocalDate date) {
        if (seqs.findByDocumentType(doc).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(doc);
            seq.setPrefix(prefix);
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(doc, ouId, date);
    }

    private Map<Long, Long> invoicesByOrigLine(Collection<Long> lineIds) {
        if (lineIds.isEmpty()) return Map.of();
        List<DeliveryLine> dls = delivLines.findBySalesOrderLineIdIn(lineIds);
        if (dls.isEmpty()) return Map.of();
        Map<Long, Delivery> dMap = new HashMap<>();
        deliveries.findAllById(dls.stream().map(DeliveryLine::getDeliveryId).collect(java.util.stream.Collectors.toSet()))
                .forEach(d -> { if (!d.isReturn() && d.getArTransactionId() != null) dMap.put(d.getId(), d); });
        Map<Long, Long> out = new HashMap<>();
        dls.stream().sorted(Comparator.comparingLong(DeliveryLine::getDeliveryId)).forEach(dl -> {
            Delivery d = dMap.get(dl.getDeliveryId());
            if (d != null) out.putIfAbsent(dl.getSalesOrderLineId(), d.getArTransactionId());
        });
        return out;
    }

    private Map<Long, BigDecimal> openRmaQty(Collection<Long> origLineIds) {
        if (origLineIds.isEmpty()) return Map.of();
        List<SalesOrderLine> rLines = lines.findByReturnOfLineIdIn(origLineIds);
        if (rLines.isEmpty()) return Map.of();
        Map<Long, SalesOrder> hMap = new HashMap<>();
        orders.findAllById(rLines.stream().map(SalesOrderLine::getSalesOrderId).collect(java.util.stream.Collectors.toSet()))
                .forEach(h -> hMap.put(h.getId(), h));
        Map<Long, BigDecimal> out = new HashMap<>();
        for (SalesOrderLine l : rLines) {
            SalesOrder h = hMap.get(l.getSalesOrderId());
            if (h == null || h.getStatus() == SalesOrderStatus.Cancelled || !OPEN_LINE.contains(l.getStatus())) continue;
            BigDecimal rem = l.getQuantity().subtract(l.getQuantityShipped()).subtract(l.getQuantityCancelled());
            out.merge(l.getReturnOfLineId(), rem, BigDecimal::add);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> create(ReturnInput i) {
        return create(i, LocalDate.now(ZoneOffset.UTC));
    }

    @Transactional
    public Map<String, Object> create(ReturnInput i, LocalDate date) {
        LocalDate today = date != null ? date : LocalDate.now(ZoneOffset.UTC);
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("A return needs at least one line.");
        if (i.lines().stream().anyMatch(l -> l.reason() == null || l.reason().isBlank())) {
            throw new DomainException("A return reason is required on every line.");
        }
        SalesOrder orig = null;
        if (i.orderId() != null) {
            orig = orders.findById(i.orderId()).orElseThrow(() -> new DomainException("Original order not found."));
            if (orig.getCategory() != OrderCategory.Order
                    || orig.getStatus() == SalesOrderStatus.Quote || orig.getStatus() == SalesOrderStatus.Cancelled) {
                throw new DomainException("Only shipped sales orders can be returned.");
            }
        }
        Long customerId = orig != null ? orig.getCustomerId() : i.customerId();
        if (customerId == null) throw new DomainException("Choose the original order or a customer.");
        OmArBridge.CustomerInfo customer = arBridge.findCustomer(customerId).orElseThrow(() -> new DomainException("Customer not found."));
        if (!customer.isActive()) throw new DomainException("Customer is inactive.");

        OrderType type = i.orderTypeId() != null
                ? types.findById(i.orderTypeId()).orElseThrow(() -> new DomainException("Order type not found."))
                : types.findByIsActiveTrueOrderByCodeAsc().stream().filter(t -> t.getCategory() == OrderCategory.Return)
                .findFirst().orElseThrow(() -> new DomainException("No active order type of category Return exists."));
        if (type.getCategory() != OrderCategory.Return || !type.isActive()) {
            throw new DomainException("Choose an active order type of category Return.");
        }

        Long whId = i.warehouseId() != null ? i.warehouseId()
                : (orig != null ? orig.getWarehouseId() : type.getDefaultWarehouseId());
        if (whId == null) throw new DomainException("A warehouse is required.");
        InventoryOrg wh = orgs.findById(whId).orElseThrow(() -> new DomainException("Warehouse not found."));
        long ouId = orig != null ? orig.getOperatingUnitId() : wh.getOperatingUnitId();
        if (wh.getOperatingUnitId() != ouId) throw new DomainException("Warehouse belongs to another operating unit.");
        access.ensure(OmPerm.RETURN, ScopeType.OperatingUnit, ouId);

        long billId, shipId;
        if (orig != null) {
            billId = orig.getBillToSiteId();
            shipId = orig.getShipToSiteId();
        } else {
            List<OmArBridge.CustomerSiteInfo> sites = arBridge.customerSites(customerId).stream()
                    .filter(s -> s.isActive() && s.operatingUnitId() == ouId).toList();
            billId = sites.stream().filter(OmArBridge.CustomerSiteInfo::isBillTo).findFirst()
                    .orElseThrow(() -> new DomainException("Customer has no active bill-to site in this OU.")).id();
            shipId = sites.stream().filter(OmArBridge.CustomerSiteInfo::isShipTo).findFirst()
                    .orElseThrow(() -> new DomainException("Customer has no active ship-to site in this OU.")).id();
        }

        List<SalesOrderLine> built = new ArrayList<>();
        if (orig != null) {
            if (i.lines().stream().anyMatch(l -> l.orderLineId() == null)) {
                throw new DomainException("Every line of a return against an order needs the original order line.");
            }
            Map<Long, SalesOrderLine> origLines = new HashMap<>();
            lines.findBySalesOrderIdOrderByLineNumberAsc(orig.getId()).forEach(l -> origLines.put(l.getId(), l));
            List<Long> reqOrigIds = i.lines().stream().map(ReturnLineInput::orderLineId).distinct().toList();
            Map<Long, BigDecimal> open = openRmaQty(reqOrigIds);

            Map<Long, List<ReturnLineInput>> grouped = new LinkedHashMap<>();
            for (ReturnLineInput li : i.lines()) grouped.computeIfAbsent(li.orderLineId(), k -> new ArrayList<>()).add(li);
            for (Map.Entry<Long, List<ReturnLineInput>> g : grouped.entrySet()) {
                SalesOrderLine ol = origLines.get(g.getKey());
                if (ol == null) throw new DomainException("A line does not belong to the original order.");
                BigDecimal sumQty = g.getValue().stream().map(ReturnLineInput::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal returnable = ol.getQuantityShipped().subtract(ol.getQuantityReturned())
                        .subtract(open.getOrDefault(ol.getId(), BigDecimal.ZERO));
                if (sumQty.compareTo(returnable) > 0) {
                    throw new DomainException("Line " + ol.getLineNumber() + ": only " + returnable.max(BigDecimal.ZERO) + " remain returnable.");
                }
                for (ReturnLineInput li : g.getValue()) {
                    BigDecimal amt = li.quantity().multiply(ol.getUnitPrice()).setScale(2, RoundingMode.HALF_UP);
                    SalesOrderLine sol = new SalesOrderLine();
                    sol.setItemId(ol.getItemId());
                    sol.setDescription(ol.getDescription());
                    sol.setUomId(ol.getUomId());
                    sol.setQuantity(li.quantity());
                    sol.setListPrice(ol.getListPrice());
                    sol.setDiscountPercent(ol.getDiscountPercent());
                    sol.setUnitPrice(ol.getUnitPrice());
                    sol.setAmount(amt);
                    sol.setTaxCode(ol.getTaxCode());
                    sol.setTaxAmount(tax.calculate(ol.getTaxCode(), today, amt, false).tax());
                    sol.setSubInventoryId(i.subInventoryId() != null ? i.subInventoryId() : ol.getSubInventoryId());
                    sol.setStatus(SalesLineStatus.Draft);
                    sol.setReturnOfLineId(ol.getId());
                    sol.setReturnReason(li.reason().trim());
                    built.add(sol);
                }
            }
        } else {
            String defTax = customer.defaultTaxCode() != null ? customer.defaultTaxCode()
                    : taxCodes.findAllByOrderByCodeAsc().stream().filter(c -> c.isActive() && c.getTaxType() == TaxKind.Vat)
                    .map(TaxCode::getCode).findFirst().orElse("VAT15");
            for (ReturnLineInput li : i.lines()) {
                if (li.itemId() == null) throw new DomainException("A no-reference return needs an item on every line.");
                if (li.unitPrice() == null) throw new DomainException("A no-reference return needs a unit price on every line.");
                Item it = items.findById(li.itemId()).orElseThrow(() -> new DomainException("Item not found."));
                long uomId = li.uomId() != null ? li.uomId() : it.getPrimaryUomId();
                String code = li.taxCode() != null && !li.taxCode().isBlank() ? li.taxCode().trim().toUpperCase(Locale.ROOT) : defTax;
                BigDecimal amt = li.quantity().multiply(li.unitPrice()).setScale(2, RoundingMode.HALF_UP);
                SalesOrderLine sol = new SalesOrderLine();
                sol.setItemId(it.getId());
                sol.setDescription(it.getDescription());
                sol.setUomId(uomId);
                sol.setQuantity(li.quantity());
                sol.setListPrice(li.unitPrice());
                sol.setUnitPrice(li.unitPrice());
                sol.setAmount(amt);
                sol.setTaxCode(code);
                sol.setTaxAmount(tax.calculate(code, today, amt, false).tax());
                sol.setSubInventoryId(i.subInventoryId());
                sol.setStatus(SalesLineStatus.Draft);
                sol.setReturnReason(li.reason().trim());
                built.add(sol);
            }
        }

        String cur = orig != null ? orig.getCurrency() : customer.currency();
        String ledgerCur = ledgers.findById(ous.findById(ouId).orElseThrow().getLedgerId()).map(Ledger::getCurrency).orElse("SAR");
        BigDecimal rate = orig != null ? orig.getRate() : (cur.equals(ledgerCur) ? BigDecimal.ONE
                : rates.findAll().stream().filter(x -> x.getFromCurrency().equals(cur) && x.getToCurrency().equals(ledgerCur)
                && "CORPORATE".equals(x.getRateType()) && !x.getRateDate().isAfter(today))
                .max(Comparator.comparing(ExchangeRate::getRateDate)).map(ExchangeRate::getRate)
                .orElseThrow(() -> new DomainException("No exchange rate " + cur + "->" + ledgerCur + ".")));

        SalesOrder h = new SalesOrder();
        h.setNumber(nextSeq(SalesOrderService.ORDER_DOC, "SO", ouId, today));
        h.setOrderTypeId(type.getId());
        h.setCategory(OrderCategory.Return);
        h.setOperatingUnitId(ouId);
        h.setCustomerId(customerId);
        h.setBillToSiteId(billId);
        h.setShipToSiteId(shipId);
        h.setWarehouseId(whId);
        h.setPriceListId(orig == null ? null : orig.getPriceListId());
        h.setCurrency(cur);
        h.setRate(rate);
        h.setPaymentTermId(orig == null ? null : orig.getPaymentTermId());
        h.setOrderDate(today);
        h.setReturnOfOrderId(orig == null ? null : orig.getId());
        h.setCustomerPo(orig == null ? null : orig.getCustomerPo());
        h.setDescription(i.description() != null && !i.description().isBlank() ? i.description().trim()
                : (orig == null ? "No-reference return" : "Return of " + orig.getNumber()));
        h.setStatus(SalesOrderStatus.Draft);
        h.setSubtotal(built.stream().map(SalesOrderLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        h.setTaxTotal(built.stream().map(SalesOrderLine::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        h.setTotal(h.getSubtotal().add(h.getTaxTotal()));
        orders.saveAndFlush(h);

        int n = 0;
        for (SalesOrderLine l : built) {
            l.setSalesOrderId(h.getId());
            l.setLineNumber(++n);
        }
        lines.saveAll(built);
        return detail(h.getId());
    }

    @Transactional
    public Map<String, Object> book(long id) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.RETURN, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Draft) throw new DomainException("Only draft returns can be booked.");
        for (SalesOrderLine l : lines.findBySalesOrderIdOrderByLineNumberAsc(id)) {
            l.setStatus(SalesLineStatus.AwaitingReturn);
            lines.save(l);
        }
        o.setStatus(SalesOrderStatus.Booked);
        o.setBookedAt(Instant.now());
        orders.save(o);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> cancel(long id) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.RETURN, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Draft && o.getStatus() != SalesOrderStatus.Booked) {
            throw new DomainException("Return cannot be cancelled.");
        }
        List<SalesOrderLine> rLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        if (rLines.stream().anyMatch(l -> l.getQuantityShipped().compareTo(BigDecimal.ZERO) > 0)) {
            throw new DomainException("Goods were already received on this return.");
        }
        for (SalesOrderLine l : rLines) {
            l.setStatus(SalesLineStatus.Cancelled);
            l.setQuantityCancelled(l.getQuantity());
        }
        lines.saveAll(rLines);
        o.setStatus(SalesOrderStatus.Cancelled);
        orders.save(o);
        return detail(id);
    }

    public ReceiveResult receive(long id, ReceiveInput i) {
        return receive(id, i, LocalDate.now(ZoneOffset.UTC));
    }

    public ReceiveResult receive(long id, ReceiveInput i, LocalDate date) {
        LocalDate eff = date != null ? date : LocalDate.now(ZoneOffset.UTC);
        Delivery delivery = receiveInventory(id, i, eff);
        List<Long> memos = List.of();
        String err = null;
        try {
            memos = credit(id, eff);
        } catch (Exception ex) {
            err = ex.getMessage();
        }
        return new ReceiveResult(delivery.getId(), delivery.getNumber(), memos, err);
    }

    @Transactional
    protected Delivery receiveInventory(long id, ReceiveInput i, LocalDate date) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.RETURN, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Booked) throw new DomainException("Return must be Booked before receiving.");
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("Choose lines to receive.");
        Map<Long, SalesOrderLine> lineMap = new HashMap<>();
        lines.findBySalesOrderIdOrderByLineNumberAsc(id).forEach(l -> lineMap.put(l.getId(), l));
        LocalDate today = date != null ? date : LocalDate.now(ZoneOffset.UTC);

        Delivery d = new Delivery();
        d.setNumber(nextSeq(FulfilService.DELIVERY_DOC, "DLV", o.getOperatingUnitId(), today));
        d.setSalesOrderId(o.getId());
        d.setWarehouseId(o.getWarehouseId());
        d.setShipToSiteId(o.getShipToSiteId());
        d.setStatus(DeliveryStatus.Shipped);
        d.setShipDate(today);
        d.setReturn(true);
        deliveries.saveAndFlush(d);

        for (ReceiveLineInput li : i.lines()) {
            SalesOrderLine line = lineMap.get(li.lineId());
            if (line == null) throw new DomainException("Line does not belong to this return.");
            if (line.getStatus() != SalesLineStatus.AwaitingReturn) throw new DomainException("Line is not awaiting return.");
            BigDecimal rem = line.getQuantity().subtract(line.getQuantityShipped());
            if (li.quantity().compareTo(BigDecimal.ZERO) <= 0 || li.quantity().compareTo(rem) > 0) {
                throw new DomainException("Line " + line.getLineNumber() + ": invalid receive quantity.");
            }
            Item item = items.findById(line.getItemId()).orElseThrow();
            SalesOrderLine origLine = line.getReturnOfLineId() == null ? null : lines.findById(line.getReturnOfLineId()).orElse(null);
            Long sub = li.subInventoryId() != null ? li.subInventoryId() : line.getSubInventoryId();
            Long matId = null;
            if (item.isStockable()) {
                if (sub == null) throw new DomainException("Line " + line.getLineNumber() + ": a sub-inventory is required.");
                BigDecimal cost = origLine == null ? null : originalIssueCost(origLine.getId());
                List<InventoryEngine.TxnLotInput> lots = li.lot() == null || li.lot().isBlank() ? null
                        : List.of(new InventoryEngine.TxnLotInput(li.lot().trim(), li.lotExpiry(), li.quantity()));
                List<String> serials = li.serials() == null ? null
                        : li.serials().stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
                List<MaterialTransaction> mrows = engine.process(new InventoryEngine.TxnRequest(
                        o.getWarehouseId(), "RMA_RECEIPT", today, line.getItemId(), li.quantity(), line.getUomId(),
                        sub, li.locatorId(), lots, serials, null, null, null, cost, null, null,
                        "RMA " + o.getNumber(), "SO", o.getId(), line.getId(), null
                ));
                if (!mrows.isEmpty()) matId = mrows.get(0).getId();
            }
            DeliveryLine dl = new DeliveryLine();
            dl.setDeliveryId(d.getId());
            dl.setSalesOrderLineId(line.getId());
            dl.setItemId(line.getItemId());
            dl.setRequestedQuantity(line.getQuantity());
            dl.setPickedQuantity(li.quantity());
            dl.setShippedQuantity(li.quantity());
            dl.setSubInventoryId(sub);
            dl.setLocatorId(li.locatorId());
            dl.setLotNumber(li.lot() == null || li.lot().isBlank() ? null : li.lot().trim());
            dl.setSerialNumbers(li.serials() != null && !li.serials().isEmpty() ? String.join(",", li.serials()) : null);
            dl.setMaterialTransactionId(matId);
            delivLines.save(dl);

            line.setQuantityShipped(line.getQuantityShipped().add(li.quantity()));
            if (line.getQuantityShipped().compareTo(line.getQuantity()) >= 0) line.setStatus(SalesLineStatus.Returned);
            lines.save(line);
            if (origLine != null) {
                origLine.setQuantityReturned(origLine.getQuantityReturned().add(li.quantity()));
                lines.save(origLine);
            }
        }
        return d;
    }

    private BigDecimal originalIssueCost(long origLineId) {
        return matTxns.findBySourceTypeAndSourceId("SO", lines.findById(origLineId).map(SalesOrderLine::getSalesOrderId).orElse(0L)).stream()
                .filter(t -> t.getAction() == TxnAction.Issue && Objects.equals(t.getSourceLineId(), origLineId))
                .max(Comparator.comparingLong(MaterialTransaction::getId))
                .map(MaterialTransaction::getUnitCost)
                .orElse(null);
    }

    @Transactional
    public List<Long> credit(long id) {
        return credit(id, LocalDate.now(ZoneOffset.UTC));
    }

    @Transactional
    public List<Long> credit(long id, LocalDate date) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.RETURN, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Booked) throw new DomainException("Return must be Booked.");
        List<SalesOrderLine> allLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        List<SalesOrderLine> todo = allLines.stream().filter(l -> l.getStatus() == SalesLineStatus.Returned).toList();
        if (todo.isEmpty()) throw new DomainException("Nothing to credit: receive the returned goods first.");

        Map<Long, Long> invoices = invoicesByOrigLine(
                todo.stream().map(SalesOrderLine::getReturnOfLineId).filter(Objects::nonNull).toList());
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        LocalDate today = date != null ? date : LocalDate.now(ZoneOffset.UTC);

        Map<Long, List<SalesOrderLine>> byInv = new LinkedHashMap<>();
        for (SalesOrderLine l : todo) {
            Long invId = l.getReturnOfLineId() != null ? invoices.get(l.getReturnOfLineId()) : null;
            byInv.computeIfAbsent(invId == null ? -1L : invId, k -> new ArrayList<>()).add(l);
        }

        List<Long> created = new ArrayList<>();
        for (Map.Entry<Long, List<SalesOrderLine>> g : byInv.entrySet()) {
            Long refInvId = g.getKey() == -1L ? null : g.getKey();
            String reason = String.join("; ", g.getValue().stream().map(SalesOrderLine::getReturnReason).distinct().toList());
            if (reason.length() > 500) reason = reason.substring(0, 500);
            List<OmArBridge.InvoiceLineSpec> memoLines = g.getValue().stream().map(l -> new OmArBridge.InvoiceLineSpec(
                    "Item", l.getItemId(), l.getDescription(), l.getQuantityShipped(),
                    uomCodes.get(l.getUomId()), l.getUnitPrice(), l.getTaxCode(), null, BigDecimal.ZERO, l.getId()
            )).toList();
            OmArBridge.InvoiceSummary memo = arBridge.createAndCompleteInvoice(new OmArBridge.InvoiceRequest(
                    "CreditMemo", o.getOperatingUnitId(), o.getCustomerId(), o.getBillToSiteId(), o.getShipToSiteId(),
                    today, null, null, o.getCurrency(), null, null, refInvId, reason, o.getCustomerPo(),
                    "Return " + o.getNumber(), memoLines, "RMA", o.getId()
            ));
            created.add(memo.id());
            for (SalesOrderLine l : g.getValue()) {
                l.setStatus(SalesLineStatus.Invoiced);
                l.setQuantityInvoiced(l.getQuantityShipped());
                lines.save(l);
            }
        }
        if (allLines.stream().allMatch(l -> l.getStatus() == SalesLineStatus.Invoiced || l.getStatus() == SalesLineStatus.Cancelled)) {
            o.setStatus(SalesOrderStatus.Closed);
            orders.save(o);
        }
        return created;
    }

    public List<Map<String, Object>> returnableLines(long orderId) {
        SalesOrder o = orders.findById(orderId).orElseThrow(() -> new DomainException("Order not found."));
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(orderId).stream()
                .filter(l -> l.getQuantityShipped().compareTo(BigDecimal.ZERO) > 0).toList();
        List<Long> ids = oLines.stream().map(SalesOrderLine::getId).toList();
        Map<Long, BigDecimal> open = openRmaQty(ids);
        Map<Long, Long> inv = invoicesByOrigLine(ids);
        Map<Long, OmArBridge.InvoiceSummary> invMap = arBridge.invoicesByIds(inv.values());
        Map<Long, String> itemCodes = new HashMap<>();
        items.findAll().forEach(it -> itemCodes.put(it.getId(), it.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        return oLines.stream().map(l -> {
            BigDecimal openQty = open.getOrDefault(l.getId(), BigDecimal.ZERO);
            BigDecimal ret = l.getQuantityShipped().subtract(l.getQuantityReturned()).subtract(openQty).max(BigDecimal.ZERO);
            Long iv = inv.get(l.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", itemCodes.getOrDefault(l.getItemId(), ""));
            m.put("description", l.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("shipped", l.getQuantityShipped());
            m.put("returned", l.getQuantityReturned());
            m.put("openReturns", openQty);
            m.put("returnable", ret);
            m.put("unitPrice", l.getUnitPrice());
            m.put("taxCode", l.getTaxCode());
            m.put("invoiceId", iv);
            m.put("invoiceNumber", iv == null ? null : Optional.ofNullable(invMap.get(iv)).map(OmArBridge.InvoiceSummary::number).orElse(null));
            return m;
        }).toList();
    }

    public Map<String, Object> list(SalesOrderStatus status, Long customerId, String q, int page, int pageSize) {
        List<Long> allowed = access.visibleOus(OmPerm.VIEW);
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<SalesOrder> filtered = orders.findAll().stream()
                .filter(o -> o.getCategory() == OrderCategory.Return && (allowed == null || allowed.contains(o.getOperatingUnitId())))
                .filter(o -> status == null || o.getStatus() == status)
                .filter(o -> customerId == null || o.getCustomerId() == customerId)
                .filter(o -> search.isEmpty() || o.getNumber().toLowerCase(Locale.ROOT).contains(search))
                .sorted(Comparator.comparingLong(SalesOrder::getId).reversed())
                .toList();
        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * sz, filtered.size());
        int to = Math.min(from + sz, filtered.size());
        List<SalesOrder> slice = filtered.subList(from, to);

        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(slice.stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        Map<Long, String> origNums = new HashMap<>();
        Set<Long> origIds = slice.stream().map(SalesOrder::getReturnOfOrderId).filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        if (!origIds.isEmpty()) orders.findAllById(origIds).forEach(x -> origNums.put(x.getId(), x.getNumber()));

        List<Map<String, Object>> rows = slice.stream().map(o -> {
            OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("number", o.getNumber());
            m.put("status", o.getStatus().name());
            m.put("customerId", o.getCustomerId());
            m.put("customerNumber", c == null ? "" : c.number());
            m.put("customer", c == null ? "" : c.name());
            m.put("orderDate", o.getOrderDate());
            m.put("currency", o.getCurrency());
            m.put("subtotal", o.getSubtotal());
            m.put("taxTotal", o.getTaxTotal());
            m.put("total", o.getTotal());
            m.put("returnOfOrderId", o.getReturnOfOrderId());
            m.put("originalOrder", o.getReturnOfOrderId() == null ? null : origNums.get(o.getReturnOfOrderId()));
            m.put("noReference", o.getReturnOfOrderId() == null);
            m.put("lines", lines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()).size());
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        OmArBridge.CustomerInfo cust = arBridge.findCustomer(o.getCustomerId())
                .orElse(new OmArBridge.CustomerInfo(o.getCustomerId(), "", "Customer #" + o.getCustomerId(), null, o.getCurrency(), null, null, null, false, null, null, true, null));
        OrderType type = types.findById(o.getOrderTypeId()).orElseThrow();
        InventoryOrg wh = orgs.findById(o.getWarehouseId()).orElseThrow();
        SalesOrder orig = o.getReturnOfOrderId() == null ? null : orders.findById(o.getReturnOfOrderId()).orElse(null);

        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        Map<Long, Item> itemMap = new HashMap<>();
        items.findAll().forEach(it -> itemMap.put(it.getId(), it));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        Map<Long, ItemOrg> ioMap = new HashMap<>();
        for (SalesOrderLine l : oLines) {
            itemOrgs.findByItemIdAndOrgId(l.getItemId(), o.getWarehouseId()).ifPresent(io -> ioMap.put(l.getItemId(), io));
        }

        List<Map<String, Object>> lineDtos = oLines.stream().map(l -> {
            Item it = itemMap.get(l.getItemId());
            ItemOrg io = ioMap.get(l.getItemId());
            Integer origLn = l.getReturnOfLineId() == null ? null : lines.findById(l.getReturnOfLineId()).map(SalesOrderLine::getLineNumber).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", it == null ? "" : it.getCode());
            m.put("description", it == null ? l.getDescription() : it.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("quantity", l.getQuantity());
            m.put("unitPrice", l.getUnitPrice());
            m.put("amount", l.getAmount());
            m.put("taxCode", l.getTaxCode());
            m.put("taxAmount", l.getTaxAmount());
            m.put("subInventoryId", l.getSubInventoryId());
            m.put("status", l.getStatus().name());
            m.put("received", l.getQuantityShipped());
            m.put("quantityInvoiced", l.getQuantityInvoiced());
            m.put("returnOfLineId", l.getReturnOfLineId());
            m.put("originalLineNumber", origLn);
            m.put("reason", l.getReturnReason());
            m.put("lotControlled", io != null && io.isLotControlled());
            m.put("serialControlled", io != null && io.getSerialControl() == SerialControl.AtReceipt);
            return m;
        }).toList();

        List<Map<String, Object>> receipts = deliveries.findBySalesOrderIdAndIsReturnTrueOrderByIdAsc(id).stream()
                .map(d -> Map.<String, Object>of("id", d.getId(), "number", d.getNumber(), "shipDate", d.getShipDate(),
                        "arTransactionId", Objects.requireNonNullElse(d.getArTransactionId(), 0L)))
                .toList();
        List<OmArBridge.InvoiceSummary> memos = arBridge.rmaCreditMemos(id);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", o.getId());
        out.put("number", o.getNumber());
        out.put("orderTypeId", o.getOrderTypeId());
        out.put("orderType", type.getCode());
        out.put("operatingUnitId", o.getOperatingUnitId());
        out.put("customerId", o.getCustomerId());
        out.put("customerNumber", cust.number());
        out.put("customer", cust.name());
        out.put("warehouseId", o.getWarehouseId());
        out.put("warehouse", wh.getName());
        out.put("currency", o.getCurrency());
        out.put("orderDate", o.getOrderDate());
        out.put("description", o.getDescription());
        out.put("subtotal", o.getSubtotal());
        out.put("taxTotal", o.getTaxTotal());
        out.put("total", o.getTotal());
        out.put("status", o.getStatus().name());
        out.put("bookedAt", o.getBookedAt());
        out.put("originalOrderId", orig == null ? null : orig.getId());
        out.put("originalOrder", orig == null ? null : orig.getNumber());
        out.put("noReference", orig == null);
        out.put("lines", lineDtos);
        out.put("receipts", receipts);
        out.put("creditMemos", memos);
        out.put("canCredit", o.getStatus() == SalesOrderStatus.Booked && oLines.stream().anyMatch(l -> l.getStatus() == SalesLineStatus.Returned));
        return out;
    }
}
