package com.erp.api.modules.om;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.PaymentTerm;
import com.erp.api.modules.po.PaymentTermRepository;
import com.erp.api.modules.tax.TaxCode;
import com.erp.api.modules.tax.TaxCodeRepository;
import com.erp.api.modules.tax.TaxKind;
import com.erp.api.modules.tax.TaxService;
import com.erp.api.shared.CurrentUser;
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
public class SalesOrderService {
    public static final String ORDER_DOC = "SALES_ORDER";
    public static final String QUOTE_DOC = "SALES_QUOTE";
    private static final Set<SalesLineStatus> CANCELLABLE_LINE = Set.of(
            SalesLineStatus.Draft, SalesLineStatus.AwaitingShipping, SalesLineStatus.Backordered, SalesLineStatus.AwaitingReturn
    );
    private static final Set<SalesLineStatus> BACKLOG_STATUSES = Set.of(
            SalesLineStatus.AwaitingShipping, SalesLineStatus.PickReleased, SalesLineStatus.Backordered, SalesLineStatus.Picked
    );

    private final SalesOrderRepository orders;
    private final SalesOrderLineRepository lines;
    private final OrderTypeRepository types;
    private final PriceListRepository priceLists;
    private final OrderHoldRepository holds;
    private final ReservationRepository resRepo;
    private final OmArBridge arBridge;
    private final OmPricingService pricing;
    private final TaxService tax;
    private final TaxCodeRepository taxCodes;
    private final ItemRepository items;
    private final ItemStatusRepository itemStatuses;
    private final UomRepository uoms;
    private final UomService uomSvc;
    private final InventoryOrgRepository orgs;
    private final SubInventoryRepository subs;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ExchangeRateRepository rates;
    private final PaymentTermRepository terms;
    private final ReservationService reservations;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final AccessService access;
    private final CurrentUser currentUser;

    public record OrderLineInput(Long id, long itemId, String description, Long uomId, BigDecimal quantity,
                                 BigDecimal unitPrice, String taxCode, LocalDate requestDate, Long subInventoryId) {}
    public record SalesOrderInput(long orderTypeId, long customerId, Long operatingUnitId, Long billToSiteId,
                                  Long shipToSiteId, Long warehouseId, Long priceListId, String currency,
                                  BigDecimal rate, Long paymentTermId, LocalDate orderDate, LocalDate requestDate,
                                  LocalDate quoteExpiryDate, String customerPo, String salesperson,
                                  String description, boolean isQuote, List<OrderLineInput> lines) {}
    public record AvailabilityRow(long lineId, int lineNumber, long itemId, String itemCode, String uom,
                                  BigDecimal requested, BigDecimal available, BigDecimal reserved,
                                  BigDecimal shortage, String status) {}
    public record CreditInfo(boolean checkEnabled, BigDecimal limit, BigDecimal openAr,
                             BigDecimal openOrders, BigDecimal exposure, boolean exceeded) {}

    public SalesOrderService(
            SalesOrderRepository orders, SalesOrderLineRepository lines, OrderTypeRepository types,
            PriceListRepository priceLists, OrderHoldRepository holds, ReservationRepository resRepo,
            OmArBridge arBridge, OmPricingService pricing, TaxService tax, TaxCodeRepository taxCodes,
            ItemRepository items, ItemStatusRepository itemStatuses, UomRepository uoms, UomService uomSvc,
            InventoryOrgRepository orgs, SubInventoryRepository subs, OperatingUnitRepository ous,
            LedgerRepository ledgers, ExchangeRateRepository rates, PaymentTermRepository terms,
            ReservationService reservations, NumberingService numbering, DocumentSequenceRepository seqs,
            AccessService access, CurrentUser currentUser
    ) {
        this.orders = orders;
        this.lines = lines;
        this.types = types;
        this.priceLists = priceLists;
        this.holds = holds;
        this.resRepo = resRepo;
        this.arBridge = arBridge;
        this.pricing = pricing;
        this.tax = tax;
        this.taxCodes = taxCodes;
        this.items = items;
        this.itemStatuses = itemStatuses;
        this.uoms = uoms;
        this.uomSvc = uomSvc;
        this.orgs = orgs;
        this.subs = subs;
        this.ous = ous;
        this.ledgers = ledgers;
        this.rates = rates;
        this.terms = terms;
        this.reservations = reservations;
        this.numbering = numbering;
        this.seqs = seqs;
        this.access = access;
        this.currentUser = currentUser;
    }

    public SalesOrder get(long id) {
        return orders.findById(id).orElseThrow(() -> new DomainException("Order not found."));
    }

    public List<Long> allowedOus(Long ouId) {
        List<Long> visible = access.visibleOus(OmPerm.VIEW);
        if (visible == null) {
            return ouId != null ? List.of(ouId) : ous.findAll().stream().map(OperatingUnit::getId).toList();
        }
        if (ouId == null) return visible;
        if (!visible.contains(ouId)) return List.of();
        return List.of(ouId);
    }

    private String nextNumber(boolean isQuote, long ouId, LocalDate date) {
        String doc = isQuote ? QUOTE_DOC : ORDER_DOC;
        String prefix = isQuote ? "QT" : "SO";
        if (seqs.findByDocumentType(doc).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(doc);
            seq.setPrefix(prefix);
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(doc, ouId, date);
    }

    @Transactional
    public Map<String, Object> create(SalesOrderInput i) {
        return saveCore(null, i);
    }

    @Transactional
    public Map<String, Object> update(long id, SalesOrderInput i) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Draft && o.getStatus() != SalesOrderStatus.Quote) {
            throw new DomainException("A " + o.getStatus() + " order cannot be edited.");
        }
        return saveCore(o, i);
    }

    private Map<String, Object> saveCore(SalesOrder existing, SalesOrderInput i) {
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("At least one line is required.");
        OrderType type = types.findById(i.orderTypeId()).orElseThrow(() -> new DomainException("Order type not found."));
        if (!type.isActive() || type.getCategory() != OrderCategory.Order) {
            throw new DomainException("Choose an active order type of category Order.");
        }
        OmArBridge.CustomerInfo cust = arBridge.findCustomer(i.customerId())
                .orElseThrow(() -> new DomainException("Customer not found."));
        if (!cust.isActive()) throw new DomainException("Customer is inactive.");

        List<OmArBridge.CustomerSiteInfo> custSites = arBridge.customerSites(cust.id());
        OmArBridge.CustomerSiteInfo bill = i.billToSiteId() != null
                ? custSites.stream().filter(s -> s.id() == i.billToSiteId()).findFirst().orElse(null)
                : custSites.stream().filter(s -> s.isActive() && s.isBillTo()).findFirst().orElse(null);
        if (bill == null || !bill.isActive() || !bill.isBillTo()) {
            throw new DomainException("Choose an active bill-to customer site.");
        }
        long ouId = i.operatingUnitId() != null ? i.operatingUnitId() : bill.operatingUnitId();
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, ouId);
        if (bill.operatingUnitId() != ouId) throw new DomainException("Bill-to site belongs to another operating unit.");

        OmArBridge.CustomerSiteInfo ship = i.shipToSiteId() != null
                ? custSites.stream().filter(s -> s.id() == i.shipToSiteId()).findFirst().orElse(null)
                : custSites.stream().filter(s -> s.isActive() && s.isShipTo() && s.operatingUnitId() == ouId).findFirst().orElse(null);
        if (ship == null || !ship.isActive() || !ship.isShipTo() || ship.operatingUnitId() != ouId) {
            throw new DomainException("Choose an active ship-to site in this operating unit.");
        }

        Long whId = i.warehouseId() != null ? i.warehouseId() : type.getDefaultWarehouseId();
        if (whId == null) throw new DomainException("Warehouse is required.");
        InventoryOrg wh = orgs.findById(whId).orElseThrow(() -> new DomainException("Warehouse not found."));
        if (wh.getOperatingUnitId() != ouId) throw new DomainException("Warehouse belongs to another operating unit.");

        LocalDate orderDate = i.orderDate() != null ? i.orderDate() : LocalDate.now(ZoneOffset.UTC);
        OperatingUnit ou = ous.findById(ouId).orElseThrow();
        String ledgerCur = ledgers.findById(ou.getLedgerId()).map(Ledger::getCurrency).orElse("SAR");
        String cur = i.currency() != null && !i.currency().isBlank() ? i.currency().trim().toUpperCase(Locale.ROOT) : cust.currency();
        BigDecimal rate = cur.equals(ledgerCur) ? BigDecimal.ONE : (i.rate() != null && i.rate().compareTo(BigDecimal.ZERO) > 0
                ? i.rate() : rates.findAll().stream()
                .filter(x -> x.getFromCurrency().equals(cur) && x.getToCurrency().equals(ledgerCur)
                        && "CORPORATE".equals(x.getRateType()) && !x.getRateDate().isAfter(orderDate))
                .max(Comparator.comparing(ExchangeRate::getRateDate))
                .map(ExchangeRate::getRate)
                .orElseThrow(() -> new DomainException("No exchange rate " + cur + "->" + ledgerCur + " on or before " + orderDate + ".")));

        String defaultTax = cust.defaultTaxCode() != null ? cust.defaultTaxCode()
                : taxCodes.findAllByOrderByCodeAsc().stream()
                .filter(c -> c.isActive() && c.getTaxType() == TaxKind.Vat)
                .map(TaxCode::getCode).findFirst().orElse("VAT15");
        boolean canOverridePrice = access.can(OmPerm.PRICE_LIST, ScopeType.OperatingUnit, ouId);

        List<SalesOrderLine> built = new ArrayList<>();
        int n = 0;
        for (OrderLineInput li : i.lines()) {
            n++;
            final int lineNum = n;
            if (li.quantity() == null || li.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Line " + lineNum + ": quantity must be positive.");
            }
            Item item = items.findById(li.itemId()).orElseThrow(() -> new DomainException("Line " + lineNum + ": item not found."));
            ItemStatus st = itemStatuses.findByCode(item.getStatusCode()).orElseThrow();
            if (!ItemService.effective(item, st).customerOrderable()) {
                throw new DomainException("Line " + n + ": item " + item.getCode() + " is not customer orderable.");
            }
            Long uomId = li.uomId() != null ? li.uomId() : item.getPrimaryUomId();
            if (!uoms.existsById(uomId)) throw new DomainException("Line " + n + ": UOM not found.");
            if (li.subInventoryId() != null && !subs.existsByIdAndOrgId(li.subInventoryId(), whId)) {
                throw new DomainException("Line " + n + ": sub-inventory does not belong to warehouse.");
            }

            OmPricingService.PriceQuote pq = pricing.quote(cust.id(), item.getId(), uomId, li.quantity(), orderDate, i.priceListId());
            BigDecimal listPrice = pq.listPrice();
            BigDecimal discPct = pq.discountPercent();
            BigDecimal unitPrice = pq.unitPrice();
            if (li.unitPrice() != null) {
                if (li.unitPrice().compareTo(pq.unitPrice()) != 0 && !canOverridePrice) {
                    throw new DomainException("Line " + n + ": overriding unit price requires OM.PRICE_LIST permission.");
                }
                unitPrice = li.unitPrice();
            }

            BigDecimal amount = round2(li.quantity().multiply(unitPrice));
            String tc = li.taxCode() != null && !li.taxCode().isBlank() ? li.taxCode().trim().toUpperCase(Locale.ROOT) : defaultTax;
            BigDecimal taxAmt = tax.calculate(tc, orderDate, amount, false).tax();

            SalesOrderLine sol = new SalesOrderLine();
            sol.setLineNumber(n);
            sol.setItemId(item.getId());
            sol.setDescription(li.description() != null && !li.description().isBlank() ? li.description().trim() : item.getDescription());
            sol.setUomId(uomId);
            sol.setQuantity(li.quantity());
            sol.setListPrice(listPrice);
            sol.setDiscountPercent(discPct);
            sol.setUnitPrice(unitPrice);
            sol.setAmount(amount);
            sol.setTaxCode(tc);
            sol.setTaxAmount(taxAmt);
            sol.setRequestDate(li.requestDate());
            sol.setSubInventoryId(li.subInventoryId());
            sol.setStatus(SalesLineStatus.Draft);
            built.add(sol);
        }

        SalesOrder o = existing != null ? existing : new SalesOrder();
        if (existing == null) {
            o.setNumber(nextNumber(i.isQuote(), ouId, orderDate));
            o.setStatus(i.isQuote() ? SalesOrderStatus.Quote : SalesOrderStatus.Draft);
        }
        o.setOrderTypeId(type.getId());
        o.setCategory(OrderCategory.Order);
        o.setOperatingUnitId(ouId);
        o.setCustomerId(cust.id());
        o.setBillToSiteId(bill.id());
        o.setShipToSiteId(ship.id());
        o.setWarehouseId(whId);
        o.setPriceListId(i.priceListId());
        o.setCurrency(cur);
        o.setRate(rate);
        o.setPaymentTermId(i.paymentTermId() != null ? i.paymentTermId() : cust.paymentTermId());
        o.setOrderDate(orderDate);
        o.setRequestDate(i.requestDate());
        o.setQuoteExpiryDate(i.quoteExpiryDate());
        o.setCustomerPo(i.customerPo() == null || i.customerPo().isBlank() ? null : i.customerPo().trim());
        o.setSalesperson(i.salesperson() == null || i.salesperson().isBlank() ? null : i.salesperson().trim());
        o.setDescription(i.description() == null || i.description().isBlank() ? null : i.description().trim());
        setTotals(o, built);
        orders.saveAndFlush(o);

        if (existing != null) {
            lines.deleteAll(lines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()));
            lines.flush();
        }
        for (SalesOrderLine l : built) l.setSalesOrderId(o.getId());
        lines.saveAll(built);
        return detail(o.getId());
    }

    @Transactional
    public Map<String, Object> book(long id) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Draft || o.getCategory() != OrderCategory.Order) {
            throw new DomainException("Only draft orders can be booked.");
        }
        OmArBridge.CustomerInfo cust = arBridge.findCustomer(o.getCustomerId())
                .orElseThrow(() -> new DomainException("Customer not found."));
        if (!cust.isActive()) throw new DomainException("Customer is inactive.");
        OrderType type = types.findById(o.getOrderTypeId()).orElseThrow();
        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        if (oLines.isEmpty()) throw new DomainException("Add at least one line before booking.");

        o.setStatus(SalesOrderStatus.Booked);
        o.setBookedAt(Instant.now());
        for (SalesOrderLine l : oLines) {
            l.setStatus(SalesLineStatus.AwaitingShipping);
        }
        lines.saveAll(oLines);
        orders.saveAndFlush(o);

        if (type.isReserveOnBooking()) {
            for (SalesOrderLine l : oLines) {
                Item item = items.findById(l.getItemId()).orElseThrow();
                if (!item.isStockable()) continue;
                BigDecimal needPrim = uomSvc.convert(l.getQuantity(), l.getUomId(), item.getPrimaryUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
                BigDecimal avail = reservations.available(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null).max(BigDecimal.ZERO);
                BigDecimal take = needPrim.min(avail.setScale(4, RoundingMode.FLOOR));
                if (take.compareTo(BigDecimal.ZERO) > 0) {
                    try {
                        reservations.create(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null,
                                take, "SO", o.getId(), l.getId(), l.getRequestDate() != null ? l.getRequestDate() : o.getRequestDate());
                        BigDecimal resLineUom = uomSvc.convert(take, item.getPrimaryUomId(), l.getUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
                        l.setQuantityReserved(resLineUom);
                        lines.save(l);
                    } catch (DomainException ignored) {}
                }
            }
        }

        CreditInfo credit = creditCheck(o, cust, type);
        orders.save(o);
        return Map.of("order", detail(id), "availability", availability(id), "credit", credit);
    }

    @Transactional
    public Map<String, Object> convertQuote(long id) {
        SalesOrder q = get(id);
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, q.getOperatingUnitId());
        if (q.getStatus() != SalesOrderStatus.Quote) throw new DomainException("Only quotes can be converted to an order.");
        if (q.getQuoteExpiryDate() != null && q.getQuoteExpiryDate().isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new DomainException("Quote expired on " + q.getQuoteExpiryDate() + ".");
        }
        List<SalesOrderLine> qLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);

        SalesOrder o = new SalesOrder();
        o.setNumber(nextNumber(false, q.getOperatingUnitId(), LocalDate.now(ZoneOffset.UTC)));
        o.setOrderTypeId(q.getOrderTypeId());
        o.setCategory(OrderCategory.Order);
        o.setOperatingUnitId(q.getOperatingUnitId());
        o.setCustomerId(q.getCustomerId());
        o.setBillToSiteId(q.getBillToSiteId());
        o.setShipToSiteId(q.getShipToSiteId());
        o.setWarehouseId(q.getWarehouseId());
        o.setPriceListId(q.getPriceListId());
        o.setCurrency(q.getCurrency());
        o.setRate(q.getRate());
        o.setPaymentTermId(q.getPaymentTermId());
        o.setOrderDate(LocalDate.now(ZoneOffset.UTC));
        o.setRequestDate(q.getRequestDate());
        o.setQuoteId(q.getId());
        o.setCustomerPo(q.getCustomerPo());
        o.setSalesperson(q.getSalesperson());
        o.setDescription(q.getDescription());
        o.setSubtotal(q.getSubtotal());
        o.setTaxTotal(q.getTaxTotal());
        o.setTotal(q.getTotal());
        o.setStatus(SalesOrderStatus.Draft);
        orders.saveAndFlush(o);

        for (SalesOrderLine ql : qLines) {
            SalesOrderLine nl = new SalesOrderLine();
            nl.setSalesOrderId(o.getId());
            nl.setLineNumber(ql.getLineNumber());
            nl.setItemId(ql.getItemId());
            nl.setDescription(ql.getDescription());
            nl.setUomId(ql.getUomId());
            nl.setQuantity(ql.getQuantity());
            nl.setListPrice(ql.getListPrice());
            nl.setDiscountPercent(ql.getDiscountPercent());
            nl.setUnitPrice(ql.getUnitPrice());
            nl.setAmount(ql.getAmount());
            nl.setTaxCode(ql.getTaxCode());
            nl.setTaxAmount(ql.getTaxAmount());
            nl.setRequestDate(ql.getRequestDate());
            nl.setSubInventoryId(ql.getSubInventoryId());
            nl.setStatus(SalesLineStatus.Draft);
            lines.save(nl);
        }
        q.setStatus(SalesOrderStatus.Closed);
        orders.save(q);
        return detail(o.getId());
    }

    public List<AvailabilityRow> availability(long id) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        Map<Long, Item> itemMap = new HashMap<>();
        items.findAllById(oLines.stream().map(SalesOrderLine::getItemId).distinct().toList()).forEach(x -> itemMap.put(x.getId(), x));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<AvailabilityRow> rows = new ArrayList<>();
        for (SalesOrderLine l : oLines) {
            Item item = itemMap.get(l.getItemId());
            if (item == null || !item.isStockable()) continue;
            BigDecimal open = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped()).max(BigDecimal.ZERO);
            BigDecimal res = uomSvc.convert(l.getQuantityReserved(), l.getUomId(), item.getPrimaryUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal req = uomSvc.convert(open, l.getUomId(), item.getPrimaryUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal avail = reservations.available(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null).max(BigDecimal.ZERO);
            BigDecimal shortage = req.subtract(res).subtract(avail).max(BigDecimal.ZERO);
            String st = shortage.compareTo(BigDecimal.ZERO) > 0 ? "Short" : res.compareTo(req) >= 0 ? "Reserved" : "Available";
            rows.add(new AvailabilityRow(l.getId(), l.getLineNumber(), item.getId(), item.getCode(),
                    uomCodes.getOrDefault(item.getPrimaryUomId(), ""), req, avail, res, shortage, st));
        }
        return rows;
    }

    private CreditInfo creditCheck(SalesOrder o, OmArBridge.CustomerInfo cust, OrderType type) {
        boolean enabled = type.isCreditCheck() && arBridge.creditCheckEnabled(o.getOperatingUnitId());
        BigDecimal openAr = BigDecimal.ZERO;
        BigDecimal openOrders = BigDecimal.ZERO;
        boolean exceeded = false;
        if (enabled) {
            openAr = arBridge.openArBalance(cust.id());
            List<SalesOrder> custOrders = orders.findByCustomerIdOrderByIdDesc(cust.id()).stream()
                    .filter(h -> h.getStatus() == SalesOrderStatus.Booked && h.getCategory() == OrderCategory.Order)
                    .toList();
            Map<Long, SalesOrder> ho = new HashMap<>();
            custOrders.forEach(h -> ho.put(h.getId(), h));
            if (!ho.isEmpty()) {
                for (SalesOrderLine l : lines.findBySalesOrderIdIn(ho.keySet())) {
                    if (l.getQuantity().compareTo(BigDecimal.ZERO) <= 0) continue;
                    BigDecimal rem = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityInvoiced()).max(BigDecimal.ZERO);
                    BigDecimal share = rem.divide(l.getQuantity(), 6, RoundingMode.HALF_UP)
                            .multiply(l.getAmount().add(l.getTaxAmount()))
                            .multiply(ho.get(l.getSalesOrderId()).getRate());
                    openOrders = openOrders.add(share);
                }
            }
            if (cust.creditLimit() != null && openAr.add(openOrders).compareTo(cust.creditLimit()) > 0) {
                exceeded = true;
                addHold(o, "CREDIT_LIMIT", String.format("Credit exposure %,.2f exceeds limit %,.2f.", openAr.add(openOrders), cust.creditLimit()), null);
            }
        }
        if (cust.creditHold()) {
            addHold(o, "CREDIT_HOLD", cust.creditHoldReason() == null || cust.creditHoldReason().isBlank()
                    ? "Customer is on credit hold." : "Customer is on credit hold: " + cust.creditHoldReason(), null);
        }
        return new CreditInfo(enabled, cust.creditLimit(), openAr, openOrders.setScale(2, RoundingMode.HALF_UP),
                openAr.add(openOrders).setScale(2, RoundingMode.HALF_UP), exceeded);
    }

    private void addHold(SalesOrder o, String code, String reason, Long lineId) {
        boolean exists = holds.findBySalesOrderIdAndStatus(o.getId(), OrderHoldStatus.Open).stream()
                .anyMatch(h -> code.equals(h.getHoldCode()));
        if (exists) return;
        OrderHold h = new OrderHold();
        h.setSalesOrderId(o.getId());
        h.setLineId(lineId);
        h.setHoldCode(code);
        h.setReason(reason);
        h.setStatus(OrderHoldStatus.Open);
        holds.save(h);
        o.setOnHold(true);
    }

    @Transactional
    public Map<String, Object> applyHold(long id, String reason) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() != SalesOrderStatus.Draft && o.getStatus() != SalesOrderStatus.Booked) {
            throw new DomainException("Holds can only be applied to Draft or Booked orders.");
        }
        OrderHold h = new OrderHold();
        h.setSalesOrderId(id);
        h.setHoldCode("MANUAL");
        h.setReason(reason.trim());
        h.setStatus(OrderHoldStatus.Open);
        holds.save(h);
        o.setOnHold(true);
        orders.save(o);
        return detail(id);
    }

    @Transactional
    public OrderHold releaseHold(long holdId, String reason) {
        OrderHold h = holds.findById(holdId).orElseThrow(() -> new DomainException("Hold not found."));
        SalesOrder o = get(h.getSalesOrderId());
        access.ensure(OmPerm.HOLD_RELEASE, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (h.getStatus() != OrderHoldStatus.Open) throw new DomainException("Hold is already released.");
        h.setStatus(OrderHoldStatus.Released);
        h.setReleasedBy(currentUser.getId());
        h.setReleasedAt(Instant.now());
        h.setReleaseReason(reason.trim());
        holds.saveAndFlush(h);
        o.setOnHold(holds.existsBySalesOrderIdAndStatus(o.getId(), OrderHoldStatus.Open));
        orders.save(o);
        return h;
    }

    public List<Map<String, Object>> listHolds(OrderHoldStatus status, Long orderId, String code, Long ouId) {
        List<Long> allowed = allowedOus(ouId);
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAll().forEach(o -> {
            if (allowed.contains(o.getOperatingUnitId())) oMap.put(o.getId(), o);
        });
        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(
                oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));

        return holds.findAll().stream()
                .filter(h -> oMap.containsKey(h.getSalesOrderId()))
                .filter(h -> status == null || h.getStatus() == status)
                .filter(h -> orderId == null || h.getSalesOrderId() == orderId)
                .filter(h -> code == null || code.isBlank() || h.getHoldCode().equalsIgnoreCase(code))
                .sorted(Comparator.comparingLong(OrderHold::getId).reversed())
                .limit(500)
                .map(h -> {
                    SalesOrder o = oMap.get(h.getSalesOrderId());
                    OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", h.getId());
                    m.put("salesOrderId", h.getSalesOrderId());
                    m.put("orderNumber", o.getNumber());
                    m.put("orderStatus", o.getStatus().name());
                    m.put("customerId", o.getCustomerId());
                    m.put("customer", c == null ? "" : c.name());
                    m.put("currency", o.getCurrency());
                    m.put("total", o.getTotal());
                    m.put("lineId", h.getLineId());
                    m.put("holdCode", h.getHoldCode());
                    m.put("reason", h.getReason());
                    m.put("status", h.getStatus().name());
                    m.put("createdAt", h.getCreatedAt());
                    m.put("releasedBy", h.getReleasedBy());
                    m.put("releasedAt", h.getReleasedAt());
                    m.put("releaseReason", h.getReleaseReason());
                    return m;
                }).toList();
    }

    @Transactional
    public Map<String, Object> cancel(long id, String reason) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (o.getStatus() == SalesOrderStatus.Closed || o.getStatus() == SalesOrderStatus.Cancelled) {
            throw new DomainException("Order cannot be cancelled.");
        }
        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        for (SalesOrderLine l : oLines) {
            if (l.getStatus() != SalesLineStatus.Cancelled) cancelLineCore(o, l);
        }
        finishCancel(o, oLines, reason);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> cancelLine(long id, long lineId, String reason) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.ORDER_ENTER, ScopeType.OperatingUnit, o.getOperatingUnitId());
        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        SalesOrderLine target = oLines.stream().filter(l -> l.getId() == lineId).findFirst()
                .orElseThrow(() -> new DomainException("Line not found."));
        if (target.getStatus() == SalesLineStatus.Cancelled) throw new DomainException("Line is already cancelled.");
        cancelLineCore(o, target);
        finishCancel(o, oLines, reason);
        return detail(id);
    }

    private void cancelLineCore(SalesOrder o, SalesOrderLine l) {
        if (!CANCELLABLE_LINE.contains(l.getStatus()) || l.getQuantityPicked().compareTo(BigDecimal.ZERO) > 0) {
            throw new DomainException("Line " + l.getLineNumber() + " is already " + l.getStatus() + " and cannot be cancelled.");
        }
        List<Reservation> openRes = resRepo.findByOrgIdAndItemIdAndStatus(o.getWarehouseId(), l.getItemId(), ReservationStatus.Open).stream()
                .filter(r -> "SO".equals(r.getDemandSourceType()) && r.getDemandSourceId() == o.getId()
                        && Objects.equals(r.getDemandSourceLineId(), l.getId()))
                .toList();
        for (Reservation r : openRes) reservations.cancel(r.getId());
        l.setQuantityCancelled(l.getQuantity());
        l.setQuantityReserved(BigDecimal.ZERO);
        l.setStatus(SalesLineStatus.Cancelled);
        lines.save(l);
    }

    private void finishCancel(SalesOrder o, List<SalesOrderLine> oLines, String reason) {
        setTotals(o, oLines);
        if (oLines.stream().allMatch(l -> l.getStatus() == SalesLineStatus.Cancelled)) {
            o.setStatus(SalesOrderStatus.Cancelled);
            o.setOnHold(false);
            String rsn = reason == null || reason.isBlank() ? "Order cancelled" : "Order cancelled: " + reason.trim();
            for (OrderHold h : holds.findBySalesOrderIdAndStatus(o.getId(), OrderHoldStatus.Open)) {
                h.setStatus(OrderHoldStatus.Released);
                h.setReleasedBy(currentUser.getId());
                h.setReleasedAt(Instant.now());
                h.setReleaseReason(rsn);
                holds.save(h);
            }
        }
        orders.save(o);
    }

    private static void setTotals(SalesOrder o, List<SalesOrderLine> lines) {
        List<SalesOrderLine> active = lines.stream().filter(l -> l.getStatus() != SalesLineStatus.Cancelled).toList();
        BigDecimal sub = active.stream().map(SalesOrderLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal taxSum = active.stream().map(SalesOrderLine::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        o.setSubtotal(sub);
        o.setTaxTotal(taxSum);
        o.setTotal(sub.add(taxSum));
    }

    private static BigDecimal round2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    public Map<String, Object> detail(long id) {
        SalesOrder o = get(id);
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        OmArBridge.CustomerInfo cust = arBridge.findCustomer(o.getCustomerId())
                .orElse(new OmArBridge.CustomerInfo(o.getCustomerId(), "", "Customer #" + o.getCustomerId(), null, o.getCurrency(), null, null, null, false, null, null, true, null));
        Map<Long, OmArBridge.CustomerSiteInfo> siteMap = arBridge.siteMap(List.of(o.getBillToSiteId(), o.getShipToSiteId()));
        OrderType type = types.findById(o.getOrderTypeId()).orElseThrow();
        InventoryOrg wh = orgs.findById(o.getWarehouseId()).orElseThrow();
        String plCode = o.getPriceListId() == null ? null : priceLists.findById(o.getPriceListId()).map(PriceList::getCode).orElse(null);
        String termName = o.getPaymentTermId() == null ? null : terms.findById(o.getPaymentTermId()).map(PaymentTerm::getName).orElse(null);
        String quoteNum = o.getQuoteId() == null ? null : orders.findById(o.getQuoteId()).map(SalesOrder::getNumber).orElse(null);
        Map<String, Object> converted = o.getStatus() == SalesOrderStatus.Closed
                ? orders.findByQuoteId(o.getId()).map(x -> Map.<String, Object>of("id", x.getId(), "number", x.getNumber())).orElse(null)
                : null;

        List<SalesOrderLine> oLines = lines.findBySalesOrderIdOrderByLineNumberAsc(id);
        Map<Long, String> itemCodes = new HashMap<>();
        items.findAllById(oLines.stream().map(SalesOrderLine::getItemId).distinct().toList()).forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<Map<String, Object>> lDtos = new ArrayList<>();
        for (SalesOrderLine l : oLines) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", itemCodes.getOrDefault(l.getItemId(), ""));
            m.put("description", l.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("quantity", l.getQuantity());
            m.put("listPrice", l.getListPrice());
            m.put("discountPercent", l.getDiscountPercent());
            m.put("unitPrice", l.getUnitPrice());
            m.put("amount", l.getAmount());
            m.put("taxCode", l.getTaxCode());
            m.put("taxAmount", l.getTaxAmount());
            m.put("requestDate", l.getRequestDate());
            m.put("subInventoryId", l.getSubInventoryId());
            m.put("status", l.getStatus().name());
            m.put("quantityReserved", l.getQuantityReserved());
            m.put("quantityPicked", l.getQuantityPicked());
            m.put("quantityShipped", l.getQuantityShipped());
            m.put("quantityInvoiced", l.getQuantityInvoiced());
            m.put("quantityCancelled", l.getQuantityCancelled());
            lDtos.add(m);
        }

        List<Map<String, Object>> holdDtos = holds.findBySalesOrderIdOrderByIdAsc(id).stream().map(h -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.getId());
            m.put("lineId", h.getLineId());
            m.put("holdCode", h.getHoldCode());
            m.put("reason", h.getReason());
            m.put("status", h.getStatus().name());
            m.put("createdAt", h.getCreatedAt());
            m.put("releasedBy", h.getReleasedBy());
            m.put("releasedAt", h.getReleasedAt());
            m.put("releaseReason", h.getReleaseReason());
            return m;
        }).toList();

        OmArBridge.CustomerSiteInfo bs = siteMap.get(o.getBillToSiteId());
        OmArBridge.CustomerSiteInfo ss = siteMap.get(o.getShipToSiteId());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", o.getId());
        out.put("number", o.getNumber());
        out.put("orderTypeId", o.getOrderTypeId());
        out.put("orderType", type.getCode());
        out.put("orderTypeName", type.getName());
        out.put("category", o.getCategory().name());
        out.put("operatingUnitId", o.getOperatingUnitId());
        out.put("customerId", o.getCustomerId());
        out.put("customerNumber", cust.number());
        out.put("customer", cust.name());
        out.put("billToSiteId", o.getBillToSiteId());
        out.put("billToSite", bs == null ? null : bs.code() + " - " + bs.name() + ", " + bs.city());
        out.put("shipToSiteId", o.getShipToSiteId());
        out.put("shipToSite", ss == null ? null : ss.code() + " - " + ss.name() + ", " + ss.city());
        out.put("warehouseId", o.getWarehouseId());
        out.put("warehouse", wh.getName());
        out.put("priceListId", o.getPriceListId());
        out.put("priceList", plCode);
        out.put("currency", o.getCurrency());
        out.put("rate", o.getRate());
        out.put("paymentTermId", o.getPaymentTermId());
        out.put("paymentTerm", termName);
        out.put("orderDate", o.getOrderDate());
        out.put("requestDate", o.getRequestDate());
        out.put("quoteExpiryDate", o.getQuoteExpiryDate());
        out.put("quoteId", o.getQuoteId());
        out.put("quoteNumber", quoteNum);
        out.put("convertedTo", converted);
        out.put("customerPo", o.getCustomerPo());
        out.put("salesperson", o.getSalesperson());
        out.put("description", o.getDescription());
        out.put("subtotal", o.getSubtotal());
        out.put("taxTotal", o.getTaxTotal());
        out.put("total", o.getTotal());
        out.put("status", o.getStatus().name());
        out.put("onHold", o.isOnHold());
        out.put("bookedAt", o.getBookedAt());
        out.put("reserveOnBooking", type.isReserveOnBooking());
        out.put("creditCheck", type.isCreditCheck());
        out.put("lines", lDtos);
        out.put("holds", holdDtos);
        return out;
    }

    public Map<String, Object> list(SalesOrderStatus status, OrderCategory category, Long customerId, Long warehouseId,
                                    LocalDate fromDate, LocalDate toDate, String q, Boolean onHold, int page, int pageSize) {
        List<Long> allowed = allowedOus(null);
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<SalesOrder> filtered = orders.findAll().stream()
                .filter(o -> allowed.contains(o.getOperatingUnitId()))
                .filter(o -> status == null || o.getStatus() == status)
                .filter(o -> category == null || o.getCategory() == category)
                .filter(o -> customerId == null || o.getCustomerId() == customerId)
                .filter(o -> warehouseId == null || o.getWarehouseId() == warehouseId)
                .filter(o -> fromDate == null || !o.getOrderDate().isBefore(fromDate))
                .filter(o -> toDate == null || !o.getOrderDate().isAfter(toDate))
                .filter(o -> onHold == null || o.isOnHold() == onHold)
                .filter(o -> search.isEmpty() || o.getNumber().toLowerCase(Locale.ROOT).contains(search)
                        || (o.getCustomerPo() != null && o.getCustomerPo().toLowerCase(Locale.ROOT).contains(search)))
                .sorted(Comparator.comparingLong(SalesOrder::getId).reversed())
                .toList();

        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * sz, filtered.size());
        int to = Math.min(from + sz, filtered.size());
        List<SalesOrder> slice = filtered.subList(from, to);

        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(
                slice.stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        Map<Long, String> typeCodes = new HashMap<>();
        types.findAll().forEach(t -> typeCodes.put(t.getId(), t.getCode()));
        Map<Long, Integer> lineCounts = new HashMap<>();
        if (!slice.isEmpty()) {
            lines.findBySalesOrderIdIn(slice.stream().map(SalesOrder::getId).toList())
                    .forEach(l -> lineCounts.merge(l.getSalesOrderId(), 1, Integer::sum));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (SalesOrder o : slice) {
            OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("number", o.getNumber());
            m.put("orderType", typeCodes.getOrDefault(o.getOrderTypeId(), ""));
            m.put("category", o.getCategory().name());
            m.put("status", o.getStatus().name());
            m.put("customerId", o.getCustomerId());
            m.put("customerNumber", c == null ? "" : c.number());
            m.put("customer", c == null ? "" : c.name());
            m.put("operatingUnitId", o.getOperatingUnitId());
            m.put("warehouseId", o.getWarehouseId());
            m.put("orderDate", o.getOrderDate());
            m.put("requestDate", o.getRequestDate());
            m.put("quoteExpiryDate", o.getQuoteExpiryDate());
            m.put("customerPo", o.getCustomerPo());
            m.put("currency", o.getCurrency());
            m.put("subtotal", o.getSubtotal());
            m.put("taxTotal", o.getTaxTotal());
            m.put("total", o.getTotal());
            m.put("onHold", o.isOnHold());
            m.put("lines", lineCounts.getOrDefault(o.getId(), 0));
            rows.add(m);
        }
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> listLines(Long itemId, SalesLineStatus status, Long warehouseId, Long customerId,
                                         LocalDate fromDate, LocalDate toDate, Boolean open, int page, int pageSize) {
        List<Long> allowed = allowedOus(null);
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAll().forEach(o -> {
            if (allowed.contains(o.getOperatingUnitId())
                    && (warehouseId == null || o.getWarehouseId() == warehouseId)
                    && (customerId == null || o.getCustomerId() == customerId)) {
                oMap.put(o.getId(), o);
            }
        });
        List<SalesOrderLine> filtered = oMap.isEmpty() ? List.of()
                : lines.findBySalesOrderIdIn(oMap.keySet()).stream()
                .filter(l -> itemId == null || l.getItemId() == itemId)
                .filter(l -> status == null || l.getStatus() == status)
                .filter(l -> !Boolean.TRUE.equals(open) || BACKLOG_STATUSES.contains(l.getStatus()))
                .filter(l -> {
                    LocalDate d = l.getRequestDate() != null ? l.getRequestDate() : oMap.get(l.getSalesOrderId()).getOrderDate();
                    return (fromDate == null || !d.isBefore(fromDate)) && (toDate == null || !d.isAfter(toDate));
                })
                .sorted(Comparator.comparing((SalesOrderLine l) -> l.getRequestDate() != null ? l.getRequestDate() : oMap.get(l.getSalesOrderId()).getOrderDate())
                        .thenComparingLong(SalesOrderLine::getSalesOrderId).thenComparingInt(SalesOrderLine::getLineNumber))
                .toList();

        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * sz, filtered.size());
        int to = Math.min(from + sz, filtered.size());
        List<SalesOrderLine> slice = filtered.subList(from, to);

        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(
                oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        Map<Long, String> itemCodes = new HashMap<>();
        items.findAll().forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (SalesOrderLine l : slice) {
            SalesOrder o = oMap.get(l.getSalesOrderId());
            OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("salesOrderId", l.getSalesOrderId());
            m.put("orderNumber", o.getNumber());
            m.put("orderStatus", o.getStatus().name());
            m.put("onHold", o.isOnHold());
            m.put("customerId", o.getCustomerId());
            m.put("customer", c == null ? "" : c.name());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", itemCodes.getOrDefault(l.getItemId(), ""));
            m.put("description", l.getDescription());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("quantity", l.getQuantity());
            m.put("openQuantity", l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped()));
            m.put("quantityReserved", l.getQuantityReserved());
            m.put("quantityShipped", l.getQuantityShipped());
            m.put("unitPrice", l.getUnitPrice());
            m.put("amount", l.getAmount());
            m.put("status", l.getStatus().name());
            m.put("warehouseId", o.getWarehouseId());
            m.put("orderDate", o.getOrderDate());
            m.put("requestDate", l.getRequestDate() != null ? l.getRequestDate() : o.getRequestDate());
            m.put("currency", o.getCurrency());
            rows.add(m);
        }
        return Map.of("total", filtered.size(), "rows", rows);
    }
}
