package com.erp.api.modules.om;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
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
public class FulfilService {
    public static final String DELIVERY_DOC = "DELIVERY";
    private static final Set<SalesLineStatus> RELEASABLE = Set.of(SalesLineStatus.AwaitingShipping, SalesLineStatus.Backordered);

    private final DeliveryRepository deliveries;
    private final DeliveryLineRepository delivLines;
    private final SalesOrderRepository orders;
    private final SalesOrderLineRepository orderLines;
    private final OnHandBalanceRepository onHand;
    private final SubInventoryRepository subs;
    private final LocatorRepository locs;
    private final LotRepository lots;
    private final ItemRepository items;
    private final ItemOrgRepository itemOrgs;
    private final UomRepository uoms;
    private final UomService uomSvc;
    private final ReservationRepository resRepo;
    private final ReservationService reservations;
    private final InventoryOrgRepository orgs;
    private final InventoryEngine invEngine;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final AccessService access;
    private final OmArBridge arBridge;
    private final SalesOrderService orderSvc;

    public record PickReleaseInput(Long orderId, Long warehouseId, LocalDate upTo, List<Long> lineIds) {}
    public record PickConfirmLineInput(long deliveryLineId, BigDecimal quantity, Long subInventoryId, Long locatorId,
                                       String lotNumber, List<String> serials) {}
    public record PickConfirmInput(List<PickConfirmLineInput> lines) {}
    public record ShipInput(LocalDate shipDate, String carrier, String waybill) {}
    public record ReleasedDelivery(long id, String number, long orderId, String orderNumber, int lines) {}
    public record ReleaseResult(List<ReleasedDelivery> deliveries, int backorderedLines) {}
    public record ShipResult(Delivery delivery, Long invoiceId, String invoiceNumber, String invoiceError) {}

    private record Slice(long sub, Long loc, String lot, BigDecimal primary) {}
    private record AllocKey(long item, long sub, long loc, String lot) {}
    private record OpenInfo(BigDecimal qty, boolean unpicked) {}

    public FulfilService(
            DeliveryRepository deliveries, DeliveryLineRepository delivLines,
            SalesOrderRepository orders, SalesOrderLineRepository orderLines,
            OnHandBalanceRepository onHand, SubInventoryRepository subs, LocatorRepository locs,
            LotRepository lots, ItemRepository items, ItemOrgRepository itemOrgs,
            UomRepository uoms, UomService uomSvc, ReservationRepository resRepo,
            ReservationService reservations, InventoryOrgRepository orgs,
            InventoryEngine invEngine, NumberingService numbering, DocumentSequenceRepository seqs,
            AccessService access, OmArBridge arBridge, SalesOrderService orderSvc
    ) {
        this.deliveries = deliveries;
        this.delivLines = delivLines;
        this.orders = orders;
        this.orderLines = orderLines;
        this.onHand = onHand;
        this.subs = subs;
        this.locs = locs;
        this.lots = lots;
        this.items = items;
        this.itemOrgs = itemOrgs;
        this.uoms = uoms;
        this.uomSvc = uomSvc;
        this.resRepo = resRepo;
        this.reservations = reservations;
        this.orgs = orgs;
        this.invEngine = invEngine;
        this.numbering = numbering;
        this.seqs = seqs;
        this.access = access;
        this.arBridge = arBridge;
        this.orderSvc = orderSvc;
    }

    private Delivery find(long id) {
        return deliveries.findById(id).orElseThrow(() -> new DomainException("Delivery not found."));
    }

    private String nextNumber(long ouId, LocalDate date) {
        if (seqs.findByDocumentType(DELIVERY_DOC).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DELIVERY_DOC);
            seq.setPrefix("DLV");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DELIVERY_DOC, ouId, date);
    }

    private Map<Long, OpenInfo> inOpen(Collection<Long> lineIds) {
        if (lineIds.isEmpty()) return Map.of();
        List<DeliveryLine> dls = delivLines.findBySalesOrderLineIdIn(lineIds);
        if (dls.isEmpty()) return Map.of();
        Map<Long, Delivery> dMap = new HashMap<>();
        deliveries.findAllById(dls.stream().map(DeliveryLine::getDeliveryId).collect(java.util.stream.Collectors.toSet()))
                .forEach(d -> {
                    if (!d.isReturn() && (d.getStatus() == DeliveryStatus.PickReleased || d.getStatus() == DeliveryStatus.Picked)) {
                        dMap.put(d.getId(), d);
                    }
                });
        Map<Long, BigDecimal> sums = new HashMap<>();
        Map<Long, Boolean> unpicked = new HashMap<>();
        for (DeliveryLine dl : dls) {
            Delivery d = dMap.get(dl.getDeliveryId());
            if (d == null) continue;
            boolean p = d.getStatus() == DeliveryStatus.Picked;
            sums.merge(dl.getSalesOrderLineId(), p ? dl.getPickedQuantity() : dl.getRequestedQuantity(), BigDecimal::add);
            if (!p) unpicked.put(dl.getSalesOrderLineId(), true);
        }
        Map<Long, OpenInfo> out = new HashMap<>();
        for (Long lid : lineIds) {
            out.put(lid, new OpenInfo(sums.getOrDefault(lid, BigDecimal.ZERO), unpicked.getOrDefault(lid, false)));
        }
        return out;
    }

    private void refreshLines(Collection<SalesOrderLine> list, boolean attempted) {
        orderLines.saveAll(list);
        orderLines.flush();
        Map<Long, OpenInfo> open = inOpen(list.stream().map(SalesOrderLine::getId).toList());
        for (SalesOrderLine l : list) {
            if (l.getStatus() == SalesLineStatus.Invoiced || l.getStatus() == SalesLineStatus.Closed || l.getStatus() == SalesLineStatus.Cancelled) {
                continue;
            }
            OpenInfo oi = open.getOrDefault(l.getId(), new OpenInfo(BigDecimal.ZERO, false));
            BigDecimal need = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped());
            if (need.compareTo(BigDecimal.ZERO) <= 0) {
                l.setStatus(SalesLineStatus.Shipped);
            } else if (need.subtract(oi.qty()).compareTo(BigDecimal.ZERO) > 0) {
                l.setStatus(attempted || oi.qty().compareTo(BigDecimal.ZERO) > 0 || l.getQuantityShipped().compareTo(BigDecimal.ZERO) > 0
                        ? SalesLineStatus.Backordered : SalesLineStatus.AwaitingShipping);
            } else {
                l.setStatus(oi.unpicked() ? SalesLineStatus.PickReleased : SalesLineStatus.Picked);
            }
        }
        orderLines.saveAll(list);
    }

    @Transactional
    public ReleaseResult pickRelease(PickReleaseInput i) {
        List<SalesOrder> targets = new ArrayList<>();
        if (i.orderId() != null) {
            SalesOrder o = orderSvc.get(i.orderId());
            access.ensure(OmPerm.SHIP, ScopeType.OperatingUnit, o.getOperatingUnitId());
            if (o.getStatus() != SalesOrderStatus.Booked || o.getCategory() != OrderCategory.Order) {
                throw new DomainException("Order " + o.getNumber() + " is not a booked sales order.");
            }
            if (o.isOnHold()) throw new DomainException("Order " + o.getNumber() + " is on hold.");
            targets.add(o);
        } else {
            if (i.warehouseId() == null) throw new DomainException("Choose an order or a warehouse to release.");
            for (SalesOrder o : orders.findByStatusAndCategoryAndWarehouseIdOrderByBookedAtAsc(
                    SalesOrderStatus.Booked, OrderCategory.Order, i.warehouseId())) {
                if (!o.isOnHold() && access.can(OmPerm.SHIP, ScopeType.OperatingUnit, o.getOperatingUnitId())) {
                    targets.add(o);
                }
            }
        }

        List<ReleasedDelivery> res = new ArrayList<>();
        int back = 0;
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (SalesOrder o : targets) {
            List<SalesOrderLine> eligible = orderLines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()).stream()
                    .filter(l -> RELEASABLE.contains(l.getStatus()))
                    .filter(l -> i.lineIds() == null || i.lineIds().contains(l.getId()))
                    .filter(l -> {
                        LocalDate reqDate = l.getRequestDate() != null ? l.getRequestDate() : (o.getRequestDate() != null ? o.getRequestDate() : o.getOrderDate());
                        return i.upTo() == null || !reqDate.isAfter(i.upTo());
                    }).toList();
            if (eligible.isEmpty()) continue;

            List<Long> itemIds = eligible.stream().map(SalesOrderLine::getItemId).distinct().toList();
            Map<Long, Item> itemMap = new HashMap<>();
            items.findAllById(itemIds).forEach(it -> itemMap.put(it.getId(), it));
            Map<Long, OpenInfo> inOpen = inOpen(eligible.stream().map(SalesOrderLine::getId).toList());
            Map<AllocKey, BigDecimal> taken = openAllocations(o.getWarehouseId(), itemMap);

            List<DeliveryLine> pieces = new ArrayList<>();
            for (SalesOrderLine l : eligible) {
                Item item = itemMap.get(l.getItemId());
                BigDecimal openLine = inOpen.getOrDefault(l.getId(), new OpenInfo(BigDecimal.ZERO, false)).qty();
                BigDecimal needLine = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped()).subtract(openLine);
                if (needLine.compareTo(BigDecimal.ZERO) <= 0) continue;
                if (!item.isStockable()) {
                    DeliveryLine dl = new DeliveryLine();
                    dl.setSalesOrderLineId(l.getId());
                    dl.setItemId(l.getItemId());
                    dl.setRequestedQuantity(needLine);
                    pieces.add(dl);
                    continue;
                }

                BigDecimal needPrim = uomSvc.convert(needLine, l.getUomId(), item.getPrimaryUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
                BigDecimal inOpenPrim = uomSvc.convert(openLine, l.getUomId(), item.getPrimaryUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
                BigDecimal ownRes = reservations.open(o.getWarehouseId(), item.getId()).stream()
                        .filter(r -> "SO".equals(r.getDemandSourceType()) && Objects.equals(r.getDemandSourceLineId(), l.getId()))
                        .map(Reservation::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal spare = ownRes.subtract(inOpenPrim).max(BigDecimal.ZERO);
                BigDecimal avail = reservations.available(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null).max(BigDecimal.ZERO);
                BigDecimal take = needPrim.min(spare.add(avail).setScale(4, RoundingMode.FLOOR));
                if (take.compareTo(BigDecimal.ZERO) <= 0) continue;

                List<Slice> slices = sliceStock(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), take, taken, today);
                take = slices.stream().map(Slice::primary).reduce(BigDecimal.ZERO, BigDecimal::add);
                if (take.compareTo(BigDecimal.ZERO) <= 0) continue;

                BigDecimal extra = take.subtract(spare);
                if (extra.compareTo(BigDecimal.ZERO) > 0) {
                    try {
                        reservations.create(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null,
                                extra, "SO", o.getId(), l.getId(), l.getRequestDate() != null ? l.getRequestDate() : o.getRequestDate());
                        l.setQuantityReserved(l.getQuantityReserved().add(
                                uomSvc.convert(extra, item.getPrimaryUomId(), l.getUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP)));
                    } catch (DomainException ex) { continue; }
                }
                for (Slice s : slices) {
                    AllocKey key = new AllocKey(item.getId(), s.sub(), s.loc() == null ? 0L : s.loc(), s.lot());
                    taken.merge(key, s.primary(), BigDecimal::add);
                }
                BigDecimal totalLine = take.compareTo(needPrim) >= 0 ? needLine
                        : uomSvc.convert(take, item.getPrimaryUomId(), l.getUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
                BigDecimal done = BigDecimal.ZERO;
                for (int k = 0; k < slices.size(); k++) {
                    BigDecimal q = k == slices.size() - 1 ? totalLine.subtract(done)
                            : uomSvc.convert(slices.get(k).primary(), item.getPrimaryUomId(), l.getUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
                    done = done.add(q);
                    DeliveryLine dl = new DeliveryLine();
                    dl.setSalesOrderLineId(l.getId());
                    dl.setItemId(l.getItemId());
                    dl.setRequestedQuantity(q);
                    dl.setSubInventoryId(slices.get(k).sub());
                    dl.setLocatorId(slices.get(k).loc());
                    dl.setLotNumber(slices.get(k).lot().isEmpty() ? null : slices.get(k).lot());
                    pieces.add(dl);
                }
            }

            if (!pieces.isEmpty()) {
                Delivery d = new Delivery();
                d.setNumber(nextNumber(o.getOperatingUnitId(), today));
                d.setSalesOrderId(o.getId());
                d.setWarehouseId(o.getWarehouseId());
                d.setShipToSiteId(o.getShipToSiteId());
                d.setStatus(DeliveryStatus.PickReleased);
                deliveries.saveAndFlush(d);
                for (DeliveryLine p : pieces) p.setDeliveryId(d.getId());
                delivLines.saveAll(pieces);
                res.add(new ReleasedDelivery(d.getId(), d.getNumber(), o.getId(), o.getNumber(), pieces.size()));
            }
            refreshLines(eligible, true);
            back += (int) eligible.stream().filter(l -> l.getStatus() == SalesLineStatus.Backordered).count();
        }
        return new ReleaseResult(res, back);
    }

    private Map<AllocKey, BigDecimal> openAllocations(long orgId, Map<Long, Item> itemMap) {
        Map<Long, Delivery> openD = new HashMap<>();
        deliveries.findAll().forEach(d -> {
            if (d.getWarehouseId() == orgId && !d.isReturn()
                    && (d.getStatus() == DeliveryStatus.PickReleased || d.getStatus() == DeliveryStatus.Picked)) {
                openD.put(d.getId(), d);
            }
        });
        Map<AllocKey, BigDecimal> out = new HashMap<>();
        if (openD.isEmpty()) return out;
        List<DeliveryLine> dls = delivLines.findByDeliveryIdIn(openD.keySet());
        Map<Long, SalesOrderLine> solMap = new HashMap<>();
        if (!dls.isEmpty()) {
            orderLines.findAllById(dls.stream().map(DeliveryLine::getSalesOrderLineId).collect(java.util.stream.Collectors.toSet()))
                    .forEach(l -> solMap.put(l.getId(), l));
        }
        for (DeliveryLine dl : dls) {
            if (!itemMap.containsKey(dl.getItemId()) || dl.getSubInventoryId() == null) continue;
            Delivery d = openD.get(dl.getDeliveryId());
            SalesOrderLine sol = solMap.get(dl.getSalesOrderLineId());
            if (sol == null) continue;
            BigDecimal q = d.getStatus() == DeliveryStatus.Picked ? dl.getPickedQuantity() : dl.getRequestedQuantity();
            BigDecimal prim = uomSvc.convert(q, sol.getUomId(), itemMap.get(dl.getItemId()).getPrimaryUomId(), dl.getItemId());
            AllocKey key = new AllocKey(dl.getItemId(), dl.getSubInventoryId(), dl.getLocatorId() == null ? 0L : dl.getLocatorId(),
                    dl.getLotNumber() == null ? "" : dl.getLotNumber());
            out.merge(key, prim, BigDecimal::add);
        }
        return out;
    }

    private List<Slice> sliceStock(long orgId, long itemId, Long subId, BigDecimal want, Map<AllocKey, BigDecimal> taken, LocalDate today) {
        Set<Long> activeSubs = new HashSet<>();
        subs.findByOrgIdOrderByCodeAsc(orgId).forEach(s -> {
            if (s.isQuantityTracked() && s.isActive() && (subId == null || s.getId() == subId)) activeSubs.add(s.getId());
        });
        Map<String, Lot> lotMap = new HashMap<>();
        lots.findByOrgIdAndItemId(orgId, itemId).forEach(l -> lotMap.put(l.getLotNumber(), l));

        List<OnHandBalance> usable = onHand.findByOrgIdAndItemId(orgId, itemId).stream()
                .filter(b -> b.getQuantity().compareTo(BigDecimal.ZERO) > 0 && activeSubs.contains(b.getSubInventoryId()))
                .filter(b -> {
                    String ln = b.getLotNumber();
                    if (ln == null || ln.isEmpty()) return true;
                    Lot lt = lotMap.get(ln);
                    return lt != null && lt.getStatus() == LotStatus.Active
                            && (lt.getExpiryDate() == null || !lt.getExpiryDate().isBefore(today));
                })
                .sorted(Comparator.comparing((OnHandBalance b) -> {
                    String ln = b.getLotNumber();
                    if (ln == null || ln.isEmpty()) return LocalDate.MAX;
                    LocalDate exp = lotMap.get(ln).getExpiryDate();
                    return exp == null ? LocalDate.MAX : exp;
                }).thenComparing(Comparator.comparing(OnHandBalance::getQuantity).reversed()))
                .toList();

        List<Slice> res = new ArrayList<>();
        BigDecimal left = want;
        for (OnHandBalance b : usable) {
            if (left.compareTo(BigDecimal.ZERO) <= 0) break;
            String ln = b.getLotNumber() == null ? "" : b.getLotNumber();
            long loc = b.getLocatorId();
            BigDecimal used = taken.getOrDefault(new AllocKey(itemId, b.getSubInventoryId(), loc, ln), BigDecimal.ZERO);
            BigDecimal free = b.getQuantity().subtract(used);
            if (free.compareTo(BigDecimal.ZERO) <= 0) continue;
            BigDecimal q = free.min(left);
            res.add(new Slice(b.getSubInventoryId(), loc == 0L ? null : loc, ln, q));
            left = left.subtract(q);
        }
        return res;
    }

    @Transactional
    public Map<String, Object> pickConfirm(long id, PickConfirmInput i) {
        Delivery d = find(id);
        SalesOrder o = orderSvc.get(d.getSalesOrderId());
        access.ensure(OmPerm.SHIP, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (d.getStatus() != DeliveryStatus.PickReleased) {
            throw new DomainException("A " + d.getStatus() + " delivery cannot be pick confirmed.");
        }
        if (o.isOnHold()) throw new DomainException("Order " + o.getNumber() + " is on hold.");

        List<DeliveryLine> dls = delivLines.findByDeliveryIdOrderByIdAsc(id);
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findAllById(dls.stream().map(DeliveryLine::getSalesOrderLineId).collect(java.util.stream.Collectors.toSet()))
                .forEach(l -> olMap.put(l.getId(), l));
        Map<Long, Item> itemMap = new HashMap<>();
        items.findAllById(dls.stream().map(DeliveryLine::getItemId).collect(java.util.stream.Collectors.toSet()))
                .forEach(it -> itemMap.put(it.getId(), it));
        Map<Long, ItemOrg> ioMap = new HashMap<>();
        itemMap.keySet().forEach(iid -> itemOrgs.findByItemIdAndOrgId(iid, d.getWarehouseId()).ifPresent(io -> ioMap.put(iid, io)));

        Map<Long, PickConfirmLineInput> given = new HashMap<>();
        if (i != null && i.lines() != null) {
            for (PickConfirmLineInput g : i.lines()) {
                if (dls.stream().noneMatch(x -> x.getId() == g.deliveryLineId())) {
                    throw new DomainException("A line does not belong to this delivery.");
                }
                given.put(g.deliveryLineId(), g);
            }
        }

        for (DeliveryLine dl : dls) {
            PickConfirmLineInput g = given.get(dl.getId());
            BigDecimal qty = g != null && g.quantity() != null ? g.quantity() : (i == null || i.lines() == null ? dl.getRequestedQuantity() : BigDecimal.ZERO);
            if (qty.compareTo(dl.getRequestedQuantity()) > 0) {
                throw new DomainException("Picked quantity exceeds released quantity.");
            }
            dl.setPickedQuantity(qty);
            Item item = itemMap.get(dl.getItemId());
            if (qty.compareTo(BigDecimal.ZERO) == 0 || !item.isStockable()) continue;
            if (g != null && g.subInventoryId() != null) {
                dl.setSubInventoryId(g.subInventoryId());
                dl.setLocatorId(g.locatorId());
                dl.setLotNumber(g.lotNumber() == null || g.lotNumber().isBlank() ? null : g.lotNumber().trim());
            } else if (g != null && g.lotNumber() != null && !g.lotNumber().isBlank()) {
                dl.setLotNumber(g.lotNumber().trim());
            }
            if (dl.getSubInventoryId() == null) throw new DomainException(item.getCode() + ": a sub-inventory is required.");
            ItemOrg io = ioMap.get(dl.getItemId());
            if (io != null && io.isLotControlled() && dl.getLotNumber() == null) {
                throw new DomainException(item.getCode() + " is lot-controlled: enter the lot picked.");
            }
            List<String> serials = g == null || g.serials() == null ? List.of()
                    : g.serials().stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
            if (io != null && io.getSerialControl() != SerialControl.None) {
                if (qty.stripTrailingZeros().scale() > 0 || serials.size() != qty.intValue()) {
                    throw new DomainException(item.getCode() + " is serial-controlled: enter exactly " + qty + " serial number(s).");
                }
                dl.setSerialNumbers(String.join(",", serials));
            } else if (!serials.isEmpty()) {
                throw new DomainException(item.getCode() + " is not serial-controlled.");
            } else {
                dl.setSerialNumbers(null);
            }
        }
        if (dls.stream().allMatch(x -> x.getPickedQuantity().compareTo(BigDecimal.ZERO) == 0)) {
            throw new DomainException("Nothing was picked.");
        }
        delivLines.saveAll(dls);
        d.setStatus(DeliveryStatus.Picked);
        deliveries.save(d);
        for (DeliveryLine dl : dls) {
            SalesOrderLine sol = olMap.get(dl.getSalesOrderLineId());
            sol.setQuantityPicked(sol.getQuantityPicked().add(dl.getPickedQuantity()));
        }
        refreshLines(olMap.values(), true);
        return detail(id);
    }

    public ShipResult ship(long id, ShipInput i) {
        shipInventory(id, i);
        Long invId = null;
        String err = null;
        try {
            invId = tryInvoice(id);
        } catch (Exception ex) {
            err = ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : "Invoicing failed.";
        }
        String invNum = invId == null ? null
                : Optional.ofNullable(arBridge.invoicesByIds(List.of(invId)).get(invId)).map(OmArBridge.InvoiceSummary::number).orElse(null);
        return new ShipResult(find(id), invId, invNum, err);
    }

    @Transactional
    protected void shipInventory(long id, ShipInput i) {
        Delivery d = find(id);
        SalesOrder o = orderSvc.get(d.getSalesOrderId());
        access.ensure(OmPerm.SHIP, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (d.getStatus() != DeliveryStatus.Picked) {
            throw new DomainException(d.getStatus() == DeliveryStatus.PickReleased
                    ? "Pick confirm the delivery before shipping it." : "A " + d.getStatus() + " delivery cannot be shipped.");
        }
        if (o.isOnHold()) throw new DomainException("Order " + o.getNumber() + " is on hold.");
        LocalDate shipDate = i != null && i.shipDate() != null ? i.shipDate() : LocalDate.now(ZoneOffset.UTC);

        List<DeliveryLine> dls = delivLines.findByDeliveryIdOrderByIdAsc(id);
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()).forEach(l -> olMap.put(l.getId(), l));
        Map<Long, Item> itemMap = new HashMap<>();
        items.findAllById(dls.stream().map(DeliveryLine::getItemId).collect(java.util.stream.Collectors.toSet()))
                .forEach(it -> itemMap.put(it.getId(), it));

        for (DeliveryLine dl : dls) {
            if (dl.getPickedQuantity().compareTo(BigDecimal.ZERO) <= 0) continue;
            SalesOrderLine l = olMap.get(dl.getSalesOrderLineId());
            Item item = itemMap.get(dl.getItemId());
            if (item.isStockable()) {
                List<InventoryEngine.TxnLotInput> lots = dl.getLotNumber() == null ? null
                        : List.of(new InventoryEngine.TxnLotInput(dl.getLotNumber(), null, dl.getPickedQuantity()));
                List<String> serials = dl.getSerialNumbers() == null || dl.getSerialNumbers().isEmpty() ? null
                        : Arrays.asList(dl.getSerialNumbers().split(","));
                List<MaterialTransaction> mrows = invEngine.process(new InventoryEngine.TxnRequest(
                        d.getWarehouseId(), "SO_ISSUE", shipDate, dl.getItemId(), dl.getPickedQuantity(), l.getUomId(),
                        dl.getSubInventoryId(), dl.getLocatorId(), lots, serials, null, null, null, null, null, null,
                        d.getNumber() + " / " + o.getNumber(), "SO", o.getId(), l.getId(), null
                ));
                if (!mrows.isEmpty()) dl.setMaterialTransactionId(mrows.get(0).getId());
                BigDecimal primIssued = mrows.stream().map(MaterialTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add).negate();
                BigDecimal left = primIssued;
                for (Reservation r : resRepo.findByOrgIdAndItemIdAndStatus(o.getWarehouseId(), item.getId(), ReservationStatus.Open)) {
                    if (!"SO".equals(r.getDemandSourceType()) || r.getDemandSourceId() != o.getId()
                            || !Objects.equals(r.getDemandSourceLineId(), l.getId())) continue;
                    if (left.compareTo(BigDecimal.ZERO) <= 0) break;
                    BigDecimal q = left.min(r.getQuantity());
                    reservations.consume(r.getId(), q);
                    left = left.subtract(q);
                }
                l.setQuantityReserved(l.getQuantityReserved().subtract(dl.getPickedQuantity()).max(BigDecimal.ZERO));
            }
            dl.setShippedQuantity(dl.getPickedQuantity());
            l.setQuantityShipped(l.getQuantityShipped().add(dl.getPickedQuantity()));
        }
        delivLines.saveAll(dls);
        d.setStatus(DeliveryStatus.Shipped);
        d.setShipDate(shipDate);
        if (i != null) {
            d.setCarrier(i.carrier() == null || i.carrier().isBlank() ? null : i.carrier().trim());
            d.setWaybill(i.waybill() == null || i.waybill().isBlank() ? null : i.waybill().trim());
        }
        deliveries.save(d);
        refreshLines(olMap.values(), true);
    }

    @Transactional
    public Long tryInvoice(long deliveryId) {
        Delivery d = find(deliveryId);
        if (d.getStatus() != DeliveryStatus.Shipped || d.isReturn()) {
            throw new DomainException("Only shipped deliveries can be invoiced.");
        }
        if (d.getArTransactionId() != null) throw new DomainException("Delivery is already invoiced.");
        SalesOrder o = orderSvc.get(d.getSalesOrderId());
        if (o.isOnHold()) throw new DomainException("Order " + o.getNumber() + " is on hold.");

        List<DeliveryLine> dls = delivLines.findByDeliveryIdOrderByIdAsc(deliveryId).stream()
                .filter(dl -> dl.getShippedQuantity().compareTo(BigDecimal.ZERO) > 0).toList();
        if (dls.isEmpty()) throw new DomainException("Nothing was shipped on this delivery.");
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()).forEach(l -> olMap.put(l.getId(), l));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<OmArBridge.InvoiceLineSpec> invLines = dls.stream().map(dl -> {
            SalesOrderLine l = olMap.get(dl.getSalesOrderLineId());
            return new OmArBridge.InvoiceLineSpec(
                    "Item", l.getItemId(), l.getDescription(), dl.getShippedQuantity(),
                    uomCodes.get(l.getUomId()), l.getUnitPrice(), l.getTaxCode(), null, BigDecimal.ZERO, dl.getId()
            );
        }).toList();
        LocalDate date = d.getShipDate() != null ? d.getShipDate() : LocalDate.now(ZoneOffset.UTC);

        OmArBridge.InvoiceSummary inv = arBridge.createAndCompleteInvoice(new OmArBridge.InvoiceRequest(
                "Invoice", o.getOperatingUnitId(), o.getCustomerId(), o.getBillToSiteId(), d.getShipToSiteId(),
                date, null, date, o.getCurrency(), o.getRate(), o.getPaymentTermId(), null, null,
                o.getCustomerPo(), "Delivery " + d.getNumber() + ", order " + o.getNumber(), invLines, "OM", d.getId()
        ));
        d.setArTransactionId(inv.id());
        deliveries.save(d);

        for (DeliveryLine dl : dls) {
            SalesOrderLine l = olMap.get(dl.getSalesOrderLineId());
            l.setQuantityInvoiced(l.getQuantityInvoiced().add(dl.getShippedQuantity()));
        }
        for (SalesOrderLine l : olMap.values()) {
            if (l.getStatus() == SalesLineStatus.Shipped
                    && l.getQuantityInvoiced().compareTo(l.getQuantity().subtract(l.getQuantityCancelled())) >= 0) {
                l.setStatus(SalesLineStatus.Invoiced);
            }
        }
        if (olMap.values().stream().allMatch(l -> l.getStatus() == SalesLineStatus.Invoiced || l.getStatus() == SalesLineStatus.Cancelled)) {
            for (SalesOrderLine l : olMap.values()) {
                if (l.getStatus() == SalesLineStatus.Invoiced) l.setStatus(SalesLineStatus.Closed);
            }
            o.setStatus(SalesOrderStatus.Closed);
            orders.save(o);
        }
        orderLines.saveAll(olMap.values());
        return inv.id();
    }

    public ShipResult invoice(long deliveryId) {
        Delivery d = find(deliveryId);
        SalesOrder o = orderSvc.get(d.getSalesOrderId());
        access.ensure(OmPerm.SHIP, ScopeType.OperatingUnit, o.getOperatingUnitId());
        Long invId = tryInvoice(deliveryId);
        String invNum = Optional.ofNullable(arBridge.invoicesByIds(List.of(invId)).get(invId)).map(OmArBridge.InvoiceSummary::number).orElse(null);
        return new ShipResult(find(deliveryId), invId, invNum, null);
    }

    @Transactional
    public Map<String, Object> cancel(long id) {
        Delivery d = find(id);
        SalesOrder o = orderSvc.get(d.getSalesOrderId());
        access.ensure(OmPerm.SHIP, ScopeType.OperatingUnit, o.getOperatingUnitId());
        if (d.getStatus() != DeliveryStatus.PickReleased && d.getStatus() != DeliveryStatus.Picked) {
            throw new DomainException("A " + d.getStatus() + " delivery cannot be cancelled.");
        }
        List<DeliveryLine> dls = delivLines.findByDeliveryIdOrderByIdAsc(id);
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findAllById(dls.stream().map(DeliveryLine::getSalesOrderLineId).collect(java.util.stream.Collectors.toSet()))
                .forEach(l -> olMap.put(l.getId(), l));
        if (d.getStatus() == DeliveryStatus.Picked) {
            for (DeliveryLine dl : dls) {
                SalesOrderLine l = olMap.get(dl.getSalesOrderLineId());
                l.setQuantityPicked(l.getQuantityPicked().subtract(dl.getPickedQuantity()).max(BigDecimal.ZERO));
            }
        }
        d.setStatus(DeliveryStatus.Cancelled);
        deliveries.save(d);
        refreshLines(olMap.values(), false);
        return detail(id);
    }

    public List<Map<String, Object>> ready(Long warehouseId, Long customerId) {
        List<Long> allowed = orderSvc.allowedOus(null);
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAll().forEach(o -> {
            if (allowed.contains(o.getOperatingUnitId()) && o.getStatus() == SalesOrderStatus.Booked
                    && o.getCategory() == OrderCategory.Order
                    && (warehouseId == null || o.getWarehouseId() == warehouseId)
                    && (customerId == null || o.getCustomerId() == customerId)) {
                oMap.put(o.getId(), o);
            }
        });
        if (oMap.isEmpty()) return List.of();
        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        Map<Long, String> itemCodes = new HashMap<>();
        items.findAll().forEach(it -> itemCodes.put(it.getId(), it.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        return orderLines.findBySalesOrderIdIn(oMap.keySet()).stream()
                .filter(l -> RELEASABLE.contains(l.getStatus()))
                .limit(1000)
                .map(l -> {
                    SalesOrder o = oMap.get(l.getSalesOrderId());
                    OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId());
                    m.put("orderId", o.getId());
                    m.put("orderNumber", o.getNumber());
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
                    m.put("status", l.getStatus().name());
                    m.put("warehouseId", o.getWarehouseId());
                    m.put("requestDate", l.getRequestDate() != null ? l.getRequestDate() : (o.getRequestDate() != null ? o.getRequestDate() : o.getOrderDate()));
                    return m;
                }).toList();
    }

    public List<Map<String, Object>> backorders(Long warehouseId, Long itemId) {
        List<Long> allowed = orderSvc.allowedOus(null);
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAll().forEach(o -> {
            if (allowed.contains(o.getOperatingUnitId()) && o.getStatus() == SalesOrderStatus.Booked
                    && (warehouseId == null || o.getWarehouseId() == warehouseId)) {
                oMap.put(o.getId(), o);
            }
        });
        if (oMap.isEmpty()) return List.of();
        List<SalesOrderLine> bLines = orderLines.findBySalesOrderIdIn(oMap.keySet()).stream()
                .filter(l -> l.getStatus() == SalesLineStatus.Backordered && (itemId == null || l.getItemId() == itemId))
                .limit(1000).toList();
        Map<Long, OpenInfo> open = inOpen(bLines.stream().map(SalesOrderLine::getId).toList());
        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        Map<Long, String> itemCodes = new HashMap<>();
        items.findAll().forEach(it -> itemCodes.put(it.getId(), it.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        return bLines.stream().map(l -> {
            SalesOrder o = oMap.get(l.getSalesOrderId());
            OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
            BigDecimal avail = reservations.available(o.getWarehouseId(), l.getItemId(), null, null, null).max(BigDecimal.ZERO);
            BigDecimal openQty = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped())
                    .subtract(open.getOrDefault(l.getId(), new OpenInfo(BigDecimal.ZERO, false)).qty());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("orderId", o.getId());
            m.put("orderNumber", o.getNumber());
            m.put("onHold", o.isOnHold());
            m.put("customerId", o.getCustomerId());
            m.put("customer", c == null ? "" : c.name());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", itemCodes.getOrDefault(l.getItemId(), ""));
            m.put("description", l.getDescription());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("openQuantity", openQty);
            m.put("quantityReserved", l.getQuantityReserved());
            m.put("availableNow", avail);
            m.put("warehouseId", o.getWarehouseId());
            m.put("requestDate", l.getRequestDate() != null ? l.getRequestDate() : (o.getRequestDate() != null ? o.getRequestDate() : o.getOrderDate()));
            return m;
        }).toList();
    }

    @Transactional
    public Map<String, Object> allocateBackorders(Long warehouseId, Long itemId, boolean systemJob) {
        List<Long> allowed = systemJob ? null : orderSvc.allowedOus(null);
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAll().forEach(o -> {
            if (o.getStatus() == SalesOrderStatus.Booked && !o.isOnHold() && o.getCategory() == OrderCategory.Order
                    && (warehouseId == null || o.getWarehouseId() == warehouseId)
                    && (allowed == null || allowed.contains(o.getOperatingUnitId()))) {
                oMap.put(o.getId(), o);
            }
        });
        if (oMap.isEmpty()) return Map.of("allocatedLines", 0);
        int count = 0;
        for (SalesOrderLine l : orderLines.findBySalesOrderIdIn(oMap.keySet())) {
            if (l.getStatus() != SalesLineStatus.Backordered) continue;
            if (itemId != null && l.getItemId() != itemId) continue;
            SalesOrder o = oMap.get(l.getSalesOrderId());
            Item item = items.findById(l.getItemId()).orElse(null);
            if (item == null || !item.isStockable()) continue;
            BigDecimal remLine = l.getQuantity().subtract(l.getQuantityCancelled()).subtract(l.getQuantityShipped());
            BigDecimal needPrim = uomSvc.convert(remLine, l.getUomId(), item.getPrimaryUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal own = reservations.open(o.getWarehouseId(), item.getId()).stream()
                    .filter(r -> "SO".equals(r.getDemandSourceType()) && Objects.equals(r.getDemandSourceLineId(), l.getId()))
                    .map(Reservation::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal avail = reservations.available(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null).max(BigDecimal.ZERO);
            BigDecimal take = needPrim.subtract(own).min(avail.setScale(4, RoundingMode.FLOOR));
            if (take.compareTo(BigDecimal.ZERO) <= 0) continue;
            try {
                reservations.create(o.getWarehouseId(), item.getId(), l.getSubInventoryId(), null, null,
                        take, "SO", o.getId(), l.getId(), l.getRequestDate() != null ? l.getRequestDate() : o.getRequestDate());
                l.setQuantityReserved(l.getQuantityReserved().add(
                        uomSvc.convert(take, item.getPrimaryUomId(), l.getUomId(), item.getId()).setScale(4, RoundingMode.HALF_UP)));
                orderLines.save(l);
                count++;
            } catch (DomainException ignored) {}
        }
        return Map.of("allocatedLines", count);
    }

    public Map<String, Object> list(DeliveryStatus status, Long warehouseId, Long customerId,
                                    LocalDate from, LocalDate to, String q, int page, int pageSize) {
        List<Long> allowed = orderSvc.allowedOus(null);
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAll().forEach(o -> {
            if (allowed.contains(o.getOperatingUnitId()) && (customerId == null || o.getCustomerId() == customerId)) {
                oMap.put(o.getId(), o);
            }
        });
        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Instant lo = from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant hi = to == null ? null : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<Delivery> filtered = deliveries.findAll().stream()
                .filter(d -> !d.isReturn() && oMap.containsKey(d.getSalesOrderId()))
                .filter(d -> status == null || d.getStatus() == status)
                .filter(d -> warehouseId == null || d.getWarehouseId() == warehouseId)
                .filter(d -> lo == null || !d.getCreatedAt().isBefore(lo))
                .filter(d -> hi == null || d.getCreatedAt().isBefore(hi))
                .filter(d -> {
                    if (search.isEmpty()) return true;
                    SalesOrder o = oMap.get(d.getSalesOrderId());
                    String cName = Optional.ofNullable(custs.get(o.getCustomerId())).map(OmArBridge.CustomerInfo::name).orElse("");
                    return d.getNumber().toLowerCase(Locale.ROOT).contains(search)
                            || o.getNumber().toLowerCase(Locale.ROOT).contains(search)
                            || cName.toLowerCase(Locale.ROOT).contains(search);
                })
                .sorted(Comparator.comparingLong(Delivery::getId).reversed())
                .toList();

        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int fromIdx = Math.min((p - 1) * sz, filtered.size());
        int toIdx = Math.min(fromIdx + sz, filtered.size());
        List<Delivery> slice = filtered.subList(fromIdx, toIdx);
        Map<Long, OmArBridge.InvoiceSummary> invMap = arBridge.invoicesByIds(slice.stream().map(Delivery::getArTransactionId).filter(Objects::nonNull).toList());
        Map<Long, Integer> lineCounts = new HashMap<>();
        if (!slice.isEmpty()) delivLines.findByDeliveryIdIn(slice.stream().map(Delivery::getId).toList())
                .forEach(dl -> lineCounts.merge(dl.getDeliveryId(), 1, Integer::sum));

        List<Map<String, Object>> rows = slice.stream().map(d -> {
            SalesOrder o = oMap.get(d.getSalesOrderId());
            OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("number", d.getNumber());
            m.put("status", d.getStatus().name());
            m.put("orderId", o.getId());
            m.put("orderNumber", o.getNumber());
            m.put("customerId", o.getCustomerId());
            m.put("customer", c == null ? "" : c.name());
            m.put("warehouseId", d.getWarehouseId());
            m.put("shipDate", d.getShipDate());
            m.put("carrier", d.getCarrier());
            m.put("waybill", d.getWaybill());
            m.put("arTransactionId", d.getArTransactionId());
            m.put("invoiceNumber", d.getArTransactionId() == null ? null : Optional.ofNullable(invMap.get(d.getArTransactionId())).map(OmArBridge.InvoiceSummary::number).orElse(null));
            m.put("createdAt", d.getCreatedAt());
            m.put("lines", lineCounts.getOrDefault(d.getId(), 0));
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public List<Map<String, Object>> uninvoiced() {
        List<Long> allowed = orderSvc.allowedOus(null);
        List<Delivery> ds = deliveries.findByStatusAndIsReturnFalseAndArTransactionIdIsNullOrderByIdAsc(DeliveryStatus.Shipped);
        if (ds.isEmpty()) return List.of();
        Map<Long, SalesOrder> oMap = new HashMap<>();
        orders.findAllById(ds.stream().map(Delivery::getSalesOrderId).collect(java.util.stream.Collectors.toSet()))
                .forEach(o -> { if (allowed.contains(o.getOperatingUnitId())) oMap.put(o.getId(), o); });
        Map<Long, OmArBridge.CustomerInfo> custs = arBridge.customerMap(oMap.values().stream().map(SalesOrder::getCustomerId).collect(java.util.stream.Collectors.toSet()));
        Map<Long, List<DeliveryLine>> dlByDel = new HashMap<>();
        delivLines.findByDeliveryIdIn(ds.stream().map(Delivery::getId).toList())
                .forEach(dl -> dlByDel.computeIfAbsent(dl.getDeliveryId(), k -> new ArrayList<>()).add(dl));
        Map<Long, SalesOrderLine> solMap = new HashMap<>();
        if (!oMap.isEmpty()) orderLines.findBySalesOrderIdIn(oMap.keySet()).forEach(l -> solMap.put(l.getId(), l));

        List<Map<String, Object>> out = new ArrayList<>();
        for (Delivery d : ds) {
            SalesOrder o = oMap.get(d.getSalesOrderId());
            if (o == null) continue;
            OmArBridge.CustomerInfo c = custs.get(o.getCustomerId());
            BigDecimal amt = BigDecimal.ZERO;
            for (DeliveryLine dl : dlByDel.getOrDefault(d.getId(), List.of())) {
                SalesOrderLine sol = solMap.get(dl.getSalesOrderLineId());
                if (sol != null) amt = amt.add(dl.getShippedQuantity().multiply(sol.getUnitPrice()));
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("number", d.getNumber());
            m.put("orderId", o.getId());
            m.put("orderNumber", o.getNumber());
            m.put("onHold", o.isOnHold());
            m.put("customerId", o.getCustomerId());
            m.put("customer", c == null ? "" : c.name());
            m.put("shipDate", d.getShipDate());
            m.put("currency", o.getCurrency());
            m.put("amount", amt.setScale(2, RoundingMode.HALF_UP));
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> detail(long id) {
        Delivery d = find(id);
        SalesOrder o = orderSvc.get(d.getSalesOrderId());
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        OmArBridge.CustomerInfo c = arBridge.findCustomer(o.getCustomerId())
                .orElse(new OmArBridge.CustomerInfo(o.getCustomerId(), "", "Customer #" + o.getCustomerId(), null, o.getCurrency(), null, null, null, false, null, null, true, null));
        OmArBridge.CustomerSiteInfo site = arBridge.siteMap(List.of(d.getShipToSiteId())).get(d.getShipToSiteId());
        InventoryOrg wh = orgs.findById(d.getWarehouseId()).orElseThrow();
        OmArBridge.InvoiceSummary inv = d.getArTransactionId() == null ? null : arBridge.invoicesByIds(List.of(d.getArTransactionId())).get(d.getArTransactionId());

        List<DeliveryLine> dls = delivLines.findByDeliveryIdOrderByIdAsc(id);
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()).forEach(l -> olMap.put(l.getId(), l));
        Map<Long, Item> itemMap = new HashMap<>();
        items.findAllById(dls.stream().map(DeliveryLine::getItemId).collect(java.util.stream.Collectors.toSet()))
                .forEach(it -> itemMap.put(it.getId(), it));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        Map<Long, String> subCodes = new HashMap<>();
        subs.findByOrgIdOrderByCodeAsc(d.getWarehouseId()).forEach(s -> subCodes.put(s.getId(), s.getCode()));
        Map<Long, String> locCodes = new HashMap<>();
        locs.findByOrgId(d.getWarehouseId()).forEach(lc -> locCodes.put(lc.getId(), lc.getCode()));

        List<Map<String, Object>> lineDtos = dls.stream().map(dl -> {
            SalesOrderLine sol = olMap.get(dl.getSalesOrderLineId());
            Item it = itemMap.get(dl.getItemId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", dl.getId());
            m.put("salesOrderLineId", dl.getSalesOrderLineId());
            m.put("lineNumber", sol == null ? 0 : sol.getLineNumber());
            m.put("itemId", dl.getItemId());
            m.put("itemCode", it == null ? "" : it.getCode());
            m.put("description", sol == null ? "" : sol.getDescription());
            m.put("uom", sol == null ? "" : uomCodes.getOrDefault(sol.getUomId(), ""));
            m.put("requestedQuantity", dl.getRequestedQuantity());
            m.put("pickedQuantity", dl.getPickedQuantity());
            m.put("shippedQuantity", dl.getShippedQuantity());
            m.put("subInventoryId", dl.getSubInventoryId());
            m.put("subInventory", dl.getSubInventoryId() == null ? null : subCodes.get(dl.getSubInventoryId()));
            m.put("locatorId", dl.getLocatorId());
            m.put("locator", dl.getLocatorId() == null ? null : locCodes.get(dl.getLocatorId()));
            m.put("lotNumber", dl.getLotNumber());
            m.put("serialNumbers", dl.getSerialNumbers());
            m.put("materialTransactionId", dl.getMaterialTransactionId());
            m.put("stockable", it != null && it.isStockable());
            return m;
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", d.getId());
        out.put("number", d.getNumber());
        out.put("status", d.getStatus().name());
        out.put("orderId", o.getId());
        out.put("orderNumber", o.getNumber());
        out.put("operatingUnitId", o.getOperatingUnitId());
        out.put("customerId", o.getCustomerId());
        out.put("customer", c.name());
        out.put("customerNumber", c.number());
        out.put("customerPo", o.getCustomerPo());
        out.put("warehouseId", d.getWarehouseId());
        out.put("warehouse", wh.getName());
        out.put("shipToSiteId", d.getShipToSiteId());
        out.put("shipToSite", site == null ? "" : site.code() + " - " + site.name() + ", " + site.addressLine1() + ", " + site.city());
        out.put("shipDate", d.getShipDate());
        out.put("carrier", d.getCarrier());
        out.put("waybill", d.getWaybill());
        out.put("arTransactionId", d.getArTransactionId());
        out.put("invoice", inv);
        out.put("onHold", o.isOnHold());
        out.put("createdAt", d.getCreatedAt());
        out.put("lines", lineDtos);
        return out;
    }

    public List<Map<String, Object>> forOrder(long orderId) {
        SalesOrder o = orderSvc.get(orderId);
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        List<Delivery> ds = deliveries.findBySalesOrderIdAndIsReturnFalseOrderByIdAsc(orderId);
        if (ds.isEmpty()) return List.of();
        Map<Long, List<DeliveryLine>> dlMap = new HashMap<>();
        delivLines.findByDeliveryIdIn(ds.stream().map(Delivery::getId).toList())
                .forEach(dl -> dlMap.computeIfAbsent(dl.getDeliveryId(), k -> new ArrayList<>()).add(dl));
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findBySalesOrderIdOrderByLineNumberAsc(orderId).forEach(l -> olMap.put(l.getId(), l));
        Map<Long, String> itemCodes = new HashMap<>();
        items.findAll().forEach(it -> itemCodes.put(it.getId(), it.getCode()));
        Map<Long, OmArBridge.InvoiceSummary> invs = arBridge.invoicesByIds(
                ds.stream().map(Delivery::getArTransactionId).filter(Objects::nonNull).toList());

        return ds.stream().map(d -> {
            List<Map<String, Object>> ls = dlMap.getOrDefault(d.getId(), List.of()).stream().map(dl -> {
                SalesOrderLine l = olMap.get(dl.getSalesOrderLineId());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("lineNumber", l == null ? 0 : l.getLineNumber());
                m.put("itemCode", itemCodes.getOrDefault(dl.getItemId(), ""));
                m.put("requestedQuantity", dl.getRequestedQuantity());
                m.put("pickedQuantity", dl.getPickedQuantity());
                m.put("shippedQuantity", dl.getShippedQuantity());
                m.put("lotNumber", dl.getLotNumber());
                m.put("serialNumbers", dl.getSerialNumbers());
                return m;
            }).toList();
            Map<String, Object> dm = new LinkedHashMap<>();
            dm.put("id", d.getId());
            dm.put("number", d.getNumber());
            dm.put("status", d.getStatus().name());
            dm.put("shipDate", d.getShipDate());
            dm.put("carrier", d.getCarrier());
            dm.put("waybill", d.getWaybill());
            dm.put("arTransactionId", d.getArTransactionId());
            dm.put("invoiceNumber", d.getArTransactionId() == null ? null : Optional.ofNullable(invs.get(d.getArTransactionId())).map(OmArBridge.InvoiceSummary::number).orElse(null));
            dm.put("lines", ls);
            return dm;
        }).toList();
    }
}
