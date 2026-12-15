package com.erp.api.modules.inv;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MinMaxService {
    public static final String DOC_TYPE = "MINMAX";
    private static final Set<MoveOrderStatus> OPEN_MO = Set.of(
            MoveOrderStatus.Draft, MoveOrderStatus.PendingApproval, MoveOrderStatus.Approved, MoveOrderStatus.PartiallyTransacted);
    private static final Set<MoveOrderLineStatus> OPEN_MO_LINE = Set.of(
            MoveOrderLineStatus.Open, MoveOrderLineStatus.Allocated);

    public record SourceInput(long orgId, Long subInventoryId, Long itemId, ReplenishmentSourceType sourceType,
                              Long sourceOrgId, Long sourceSubInventoryId, Long supplierId, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record MinMaxRunInput(long orgId, MinMaxLevel level, Long subInventoryId, boolean netDemand, boolean createSupply) {}

    public record MinMaxRow(long itemId, Long subInventoryId, BigDecimal onHand, BigDecimal onOrder, BigDecimal openDemand,
                            BigDecimal available, BigDecimal minQty, BigDecimal maxQty, BigDecimal orderQty, String message) {}

    public record OrderQtyResult(BigDecimal qty, String note) {}

    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final ItemRepository itemRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final ItemSubInventoryRepository itemSubRepo;
    private final ItemStatusRepository statusRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final ReservationRepository resRepo;
    private final MoveOrderRepository moRepo;
    private final MoveOrderLineRepository moLineRepo;
    private final ReplenishmentSourceRepository srcRepo;
    private final ShippingNetworkRepository netRepo;
    private final MinMaxRunRepository runRepo;
    private final MinMaxRunLineRepository runLineRepo;
    private final DocumentSequenceRepository seqRepo;
    private final NumberingService numbering;
    private final MoveOrderService moveOrders;
    private final InvInquiryHelper inquiry;
    private final CostingHelper costing;
    private final InvPoBridge poBridge;

    public MinMaxService(
            InventoryOrgRepository orgRepo, SubInventoryRepository subRepo, ItemRepository itemRepo,
            ItemOrgRepository itemOrgRepo, ItemSubInventoryRepository itemSubRepo, ItemStatusRepository statusRepo,
            OnHandBalanceRepository onHandRepo, ReservationRepository resRepo, MoveOrderRepository moRepo,
            MoveOrderLineRepository moLineRepo, ReplenishmentSourceRepository srcRepo,
            ShippingNetworkRepository netRepo, MinMaxRunRepository runRepo, MinMaxRunLineRepository runLineRepo,
            DocumentSequenceRepository seqRepo, NumberingService numbering, MoveOrderService moveOrders,
            InvInquiryHelper inquiry, CostingHelper costing, InvPoBridge poBridge) {
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.itemRepo = itemRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.itemSubRepo = itemSubRepo;
        this.statusRepo = statusRepo;
        this.onHandRepo = onHandRepo;
        this.resRepo = resRepo;
        this.moRepo = moRepo;
        this.moLineRepo = moLineRepo;
        this.srcRepo = srcRepo;
        this.netRepo = netRepo;
        this.runRepo = runRepo;
        this.runLineRepo = runLineRepo;
        this.seqRepo = seqRepo;
        this.numbering = numbering;
        this.moveOrders = moveOrders;
        this.inquiry = inquiry;
        this.costing = costing;
        this.poBridge = poBridge;
    }

    public static OrderQtyResult orderQty(BigDecimal available, BigDecimal min, BigDecimal max,
                                          BigDecimal lot, BigDecimal minOrder, BigDecimal maxOrder) {
        if (available.compareTo(min) >= 0) return new OrderQtyResult(BigDecimal.ZERO, null);
        BigDecimal q = max.max(min).subtract(available);
        String note = null;
        if (lot != null && lot.compareTo(BigDecimal.ZERO) > 0) {
            q = BigDecimal.valueOf(Math.ceil(q.divide(lot, 10, RoundingMode.HALF_UP).doubleValue())).multiply(lot);
        }
        if (minOrder != null && minOrder.compareTo(BigDecimal.ZERO) > 0 && q.compareTo(minOrder) < 0) q = minOrder;
        if (maxOrder != null && maxOrder.compareTo(BigDecimal.ZERO) > 0 && q.compareTo(maxOrder) > 0) {
            q = maxOrder;
            note = "Capped at the maximum order quantity " + maxOrder.stripTrailingZeros().toPlainString() + ".";
        }
        return new OrderQtyResult(q, note);
    }

    public static ReplenishmentSource resolve(List<ReplenishmentSource> rules, long itemId, Long sub) {
        List<ReplenishmentSource> active = rules.stream().filter(ReplenishmentSource::isActive).toList();
        if (sub != null) {
            for (var r : active) if (Objects.equals(r.getItemId(), itemId) && Objects.equals(r.getSubInventoryId(), sub)) return r;
            for (var r : active) if (r.getItemId() == null && Objects.equals(r.getSubInventoryId(), sub)) return r;
        }
        for (var r : active) if (Objects.equals(r.getItemId(), itemId) && r.getSubInventoryId() == null) return r;
        for (var r : active) if (r.getItemId() == null && r.getSubInventoryId() == null) return r;
        return null;
    }

    public static BigDecimal[] suggest(BigDecimal issued, int days, int months, int leadDays, int safetyDays, BigDecimal eoq) {
        BigDecimal daily = days > 0 ? issued.divide(BigDecimal.valueOf(days), 10, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal min = BigDecimal.valueOf(Math.ceil(daily.multiply(BigDecimal.valueOf((long) leadDays + safetyDays)).doubleValue()));
        BigDecimal base = (eoq != null && eoq.compareTo(BigDecimal.ZERO) > 0)
                ? eoq : (months > 0 ? issued.divide(BigDecimal.valueOf(months), 10, RoundingMode.HALF_UP) : BigDecimal.ZERO);
        BigDecimal max = min.add(BigDecimal.valueOf(Math.ceil(base.doubleValue())));
        return new BigDecimal[]{min, max};
    }

    public List<MinMaxRow> plan(InventoryOrg org, MinMaxLevel level, Long subId, boolean netDemand, boolean belowMinOnly) {
        Long sub = level == MinMaxLevel.SubInventory ? subId : null;
        Map<Long, ItemOrg> orgItems = new HashMap<>();
        itemOrgRepo.findByOrgIdAndIsActiveTrue(org.getId()).forEach(x -> orgItems.put(x.getItemId(), x));
        record Cand(long item, BigDecimal min, BigDecimal max, BigDecimal lot, BigDecimal minOrd, BigDecimal maxOrd) {}
        List<Cand> cand = new ArrayList<>();
        if (sub == null) {
            for (ItemOrg x : orgItems.values()) {
                if (x.getMinQty() != null) {
                    cand.add(new Cand(x.getItemId(), x.getMinQty(), x.getMaxQty() != null ? x.getMaxQty() : x.getMinQty(),
                            x.getFixedLotMultiple(), x.getMinOrderQty(), x.getMaxOrderQty()));
                }
            }
        } else {
            for (ItemSubInventory l : itemSubRepo.findByOrgIdAndSubInventoryIdAndMinQtyIsNotNull(org.getId(), sub)) {
                ItemOrg o = orgItems.get(l.getItemId());
                cand.add(new Cand(l.getItemId(), l.getMinQty(), l.getMaxQty() != null ? l.getMaxQty() : l.getMinQty(),
                        l.getFixedLotMultiple() != null ? l.getFixedLotMultiple() : (o != null ? o.getFixedLotMultiple() : null),
                        l.getMinOrderQty() != null ? l.getMinOrderQty() : (o != null ? o.getMinOrderQty() : null),
                        l.getMaxOrderQty() != null ? l.getMaxOrderQty() : (o != null ? o.getMaxOrderQty() : null)));
            }
        }
        if (cand.isEmpty()) return List.of();
        Set<Long> ids = cand.stream().map(Cand::item).collect(Collectors.toSet());
        Set<Long> trackedSubs = subRepo.findByOrgIdAndQuantityTrackedTrue(org.getId()).stream()
                .map(SubInventory::getId).collect(Collectors.toSet());

        Map<Long, BigDecimal> onHand = new HashMap<>();
        for (OnHandBalance b : onHandRepo.findByOrgIdAndItemIdIn(org.getId(), ids)) {
            if (sub == null ? trackedSubs.contains(b.getSubInventoryId()) : b.getSubInventoryId() == sub) {
                onHand.merge(b.getItemId(), b.getQuantity(), BigDecimal::add);
            }
        }

        Map<Long, BigDecimal> onOrder = new HashMap<>();
        for (var po : poBridge.openPoDeliveries(List.of(org.getId()))) {
            if ((sub == null || Objects.equals(po.subInventoryId(), sub)) && ids.contains(po.itemId()) && po.qtyRemaining().compareTo(BigDecimal.ZERO) > 0) {
                onOrder.merge(po.itemId(), po.qtyRemaining(), BigDecimal::add);
            }
        }
        for (var rq : poBridge.openReqDeliveries(org.getId(), sub, ids)) {
            if (rq.qtyRemaining().compareTo(BigDecimal.ZERO) > 0) onOrder.merge(rq.itemId(), rq.qtyRemaining(), BigDecimal::add);
        }

        List<MoveOrder> openMos = moRepo.findByOrgIdAndStatusIn(org.getId(), OPEN_MO);
        Set<Long> openMoIds = openMos.stream().map(MoveOrder::getId).collect(Collectors.toSet());
        List<MoveOrderLine> openMoLines = openMoIds.isEmpty() ? List.of() : moLineRepo.findByMoveOrderIdIn(openMoIds).stream()
                .filter(l -> OPEN_MO_LINE.contains(l.getStatus()) && ids.contains(l.getItemId())).toList();

        if (sub == null) {
            for (var s : inquiry.shipmentsForOrg(org.getId())) {
                if (Objects.equals(s.toOrgId(), org.getId()) && ids.contains(s.itemId()) && s.remaining().compareTo(BigDecimal.ZERO) > 0) {
                    onOrder.merge(s.itemId(), s.remaining(), BigDecimal::add);
                }
            }
        } else {
            for (MoveOrderLine l : openMoLines) {
                if (Objects.equals(l.getToSubInventoryId(), sub)) {
                    BigDecimal rem = l.getQuantity().subtract(l.getQuantityTransacted());
                    if (rem.compareTo(BigDecimal.ZERO) > 0) onOrder.merge(l.getItemId(), rem, BigDecimal::add);
                }
            }
        }

        Map<Long, BigDecimal> demand = new HashMap<>();
        if (netDemand) {
            for (Reservation r : resRepo.findByOrgIdAndStatusAndItemIdIn(org.getId(), ReservationStatus.Open, ids)) {
                if (!"MOVE_ORDER".equals(r.getDemandSourceType()) && (sub == null || Objects.equals(r.getSubInventoryId(), sub))) {
                    if (r.getQuantity().compareTo(BigDecimal.ZERO) > 0) demand.merge(r.getItemId(), r.getQuantity(), BigDecimal::add);
                }
            }
            for (MoveOrderLine l : openMoLines) {
                if (sub == null ? l.getToSubInventoryId() == null : Objects.equals(l.getFromSubInventoryId(), sub)) {
                    BigDecimal rem = l.getQuantity().subtract(l.getQuantityTransacted());
                    if (rem.compareTo(BigDecimal.ZERO) > 0) demand.merge(l.getItemId(), rem, BigDecimal::add);
                }
            }
        }

        List<MinMaxRow> rows = new ArrayList<>();
        cand.sort(Comparator.comparingLong(Cand::item));
        for (Cand c : cand) {
            BigDecimal oh = onHand.getOrDefault(c.item(), BigDecimal.ZERO);
            BigDecimal oo = onOrder.getOrDefault(c.item(), BigDecimal.ZERO);
            BigDecimal od = demand.getOrDefault(c.item(), BigDecimal.ZERO);
            BigDecimal avail = oh.add(oo).subtract(od);
            OrderQtyResult res = orderQty(avail, c.min(), c.max(), c.lot(), c.minOrd(), c.maxOrd());
            if (belowMinOnly && res.qty().compareTo(BigDecimal.ZERO) <= 0) continue;
            rows.add(new MinMaxRow(c.item(), sub, oh, oo, od, avail, c.min(), c.max(), res.qty(), res.note()));
        }
        return rows;
    }

    @Transactional
    public ReplenishmentSource saveSource(Long id, SourceInput i) {
        InventoryOrg org = orgRepo.findById(i.orgId()).orElseThrow(() -> new DomainException("Inventory organization not found."));
        if (i.subInventoryId() != null && !subRepo.existsByIdAndOrgId(i.subInventoryId(), org.getId())) {
            throw new DomainException("Sub-inventory does not belong to the organization.");
        }
        if (i.itemId() != null && !itemRepo.existsById(i.itemId())) throw new DomainException("Item not found.");
        Long srcOrg = null, srcSub = null, supplier = null;
        switch (i.sourceType()) {
            case Supplier -> {
                if (i.supplierId() != null && !poBridge.supplierExists(i.supplierId())) throw new DomainException("Supplier not found.");
                supplier = i.supplierId();
            }
            case Organization -> {
                if (i.sourceOrgId() == null) throw new DomainException("An organization source needs a source organization.");
                if (i.sourceOrgId() == org.getId()) throw new DomainException("The source organization must differ from the planned organization.");
                if (!orgRepo.existsById(i.sourceOrgId())) throw new DomainException("Source organization not found.");
                srcOrg = i.sourceOrgId();
            }
            default -> {
                if (i.sourceSubInventoryId() == null) throw new DomainException("A sub-inventory source needs a source sub-inventory.");
                if (!subRepo.existsByIdAndOrgId(i.sourceSubInventoryId(), org.getId())) {
                    throw new DomainException("The source sub-inventory must belong to the same organization.");
                }
                if (Objects.equals(i.sourceSubInventoryId(), i.subInventoryId())) {
                    throw new DomainException("The source sub-inventory must differ from the planned sub-inventory.");
                }
                srcSub = i.sourceSubInventoryId();
            }
        }
        long existingId = id == null ? 0L : id;
        boolean dup = srcRepo.findByOrgIdOrderByIdAsc(org.getId()).stream()
                .anyMatch(x -> x.getId() != existingId
                        && Objects.equals(x.getSubInventoryId(), i.subInventoryId())
                        && Objects.equals(x.getItemId(), i.itemId()));
        if (dup) throw new DomainException("A sourcing rule for this scope already exists.");

        ReplenishmentSource r = id == null ? new ReplenishmentSource()
                : srcRepo.findById(id).orElseThrow(() -> new DomainException("Sourcing rule not found."));
        if (id != null && r.getOrgId() != i.orgId()) throw new DomainException("The organization of a sourcing rule cannot be changed.");
        r.setOrgId(i.orgId());
        r.setSubInventoryId(i.subInventoryId());
        r.setItemId(i.itemId());
        r.setSourceType(i.sourceType());
        r.setSourceOrgId(srcOrg);
        r.setSourceSubInventoryId(srcSub);
        r.setSupplierId(supplier);
        r.setActive(i.active());
        return srcRepo.save(r);
    }

    private String nextNumber(InventoryOrg org) {
        if (seqRepo.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("MM");
            seq.setPadding(6);
            try { seqRepo.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DOC_TYPE, org.getOperatingUnitId(), LocalDate.now());
    }

    @Transactional
    public MinMaxRun run(MinMaxRunInput i) {
        InventoryOrg org = orgRepo.findById(i.orgId()).orElseThrow(() -> new DomainException("Inventory organization not found."));
        if (i.level() == MinMaxLevel.SubInventory) {
            if (i.subInventoryId() == null) throw new DomainException("A sub-inventory is required for a sub-inventory level run.");
            if (!subRepo.existsByIdAndOrgId(i.subInventoryId(), org.getId())) {
                throw new DomainException("Sub-inventory does not belong to the organization.");
            }
        }
        Long sub = i.level() == MinMaxLevel.SubInventory ? i.subInventoryId() : null;
        List<MinMaxRow> rows = plan(org, i.level(), sub, i.netDemand(), true);

        MinMaxRun run = new MinMaxRun();
        run.setNumber(nextNumber(org));
        run.setOrgId(org.getId());
        run.setLevel(i.level());
        run.setSubInventoryId(sub);
        run.setRunDate(InvInquiryHelper.today());
        run.setNetDemand(i.netDemand());
        run.setCreateSupply(i.createSupply());
        run.setLineCount(rows.size());
        runRepo.save(run);

        List<MinMaxRunLine> lines = new ArrayList<>();
        for (MinMaxRow r : rows) {
            MinMaxRunLine l = new MinMaxRunLine();
            l.setRunId(run.getId());
            l.setItemId(r.itemId());
            l.setSubInventoryId(r.subInventoryId());
            l.setOnHand(r.onHand());
            l.setOnOrder(r.onOrder());
            l.setOpenDemand(r.openDemand());
            l.setAvailable(r.available());
            l.setMinQty(r.minQty());
            l.setMaxQty(r.maxQty());
            l.setOrderQty(r.orderQty());
            l.setMessage(r.message());
            lines.add(runLineRepo.save(l));
        }
        if (i.createSupply() && !lines.isEmpty()) {
            createSupply(org, run, lines);
            runLineRepo.saveAll(lines);
        }
        return run;
    }

    private static void appendNote(MinMaxRunLine l, String msg) {
        l.setMessage(l.getMessage() == null || l.getMessage().isEmpty() ? msg : l.getMessage() + " " + msg);
    }

    private void createSupply(InventoryOrg org, MinMaxRun run, List<MinMaxRunLine> lines) {
        List<ReplenishmentSource> rules = srcRepo.findByOrgIdAndIsActiveTrue(org.getId());
        record Pair(MinMaxRunLine line, ReplenishmentSource rule) {}
        List<Pair> buy = new ArrayList<>();
        List<Pair> move = new ArrayList<>();
        List<Pair> transfer = new ArrayList<>();
        for (MinMaxRunLine l : lines) {
            ReplenishmentSource rule = resolve(rules, l.getItemId(), l.getSubInventoryId());
            if (rule == null) { l.setResult(MinMaxResult.None); appendNote(l, "No sourcing rule."); continue; }
            l.setSourceType(rule.getSourceType());
            l.setSourceOrgId(rule.getSourceOrgId());
            l.setSourceSubInventoryId(rule.getSourceSubInventoryId());
            switch (rule.getSourceType()) {
                case Organization -> transfer.add(new Pair(l, rule));
                case SubInventory -> {
                    if (l.getSubInventoryId() == null) { l.setResult(MinMaxResult.None); appendNote(l, "A sub-inventory source needs a sub-inventory level run."); }
                    else if (Objects.equals(rule.getSourceSubInventoryId(), l.getSubInventoryId())) { l.setResult(MinMaxResult.None); appendNote(l, "Source and destination sub-inventory are the same."); }
                    else move.add(new Pair(l, rule));
                }
                default -> buy.add(new Pair(l, rule));
            }
        }
        if (!transfer.isEmpty()) {
            Set<Long> networks = netRepo.findByToOrgIdAndIsActiveTrue(org.getId()).stream()
                    .map(ShippingNetwork::getFromOrgId).collect(Collectors.toSet());
            Map<Long, Item> items = new HashMap<>();
            itemRepo.findAll().forEach(x -> items.put(x.getId(), x));
            List<MinMaxRunLine> ok = new ArrayList<>();
            List<InvPoBridge.ReqLineSpec> specs = new ArrayList<>();
            transfer.sort(Comparator.comparing((Pair t) -> t.rule().getSourceOrgId()).thenComparingLong(t -> t.line().getItemId()));
            for (Pair p : transfer) {
                if (!networks.contains(p.rule().getSourceOrgId())) {
                    p.line().setResult(MinMaxResult.TransferSuggestion);
                    appendNote(p.line(), "Transfer suggested; no shipping network from the source organization, so no internal requisition was created.");
                    continue;
                }
                ok.add(p.line());
                Item it = items.get(p.line().getItemId());
                specs.add(new InvPoBridge.ReqLineSpec(it.getId(), it.getPrimaryUomId(), p.line().getOrderQty(), null,
                        org.getId(), p.line().getSubInventoryId(), null, p.rule().getSourceOrgId()));
            }
            if (!specs.isEmpty()) {
                InvPoBridge.SupplyDoc doc = poBridge.createRequisition(org.getOperatingUnitId(), "Internal", "Min-max run " + run.getNumber(), specs);
                for (MinMaxRunLine l : ok) { l.setResult(MinMaxResult.Requisition); l.setResultDocumentId(doc.id()); }
            }
        }
        if (!buy.isEmpty()) {
            Set<Long> ids = buy.stream().map(b -> b.line().getItemId()).collect(Collectors.toSet());
            Map<Long, Item> items = new HashMap<>();
            itemRepo.findByIdIn(ids).forEach(x -> items.put(x.getId(), x));
            Map<String, ItemStatus> statuses = new HashMap<>();
            statusRepo.findAll().forEach(s -> statuses.put(s.getCode(), s));
            Map<Long, ItemOrg> orgItems = new HashMap<>();
            itemOrgRepo.findByOrgIdAndItemIdIn(org.getId(), ids).forEach(io -> orgItems.put(io.getItemId(), io));
            String pool = CostingHelper.pool(org);
            List<MinMaxRunLine> ok = new ArrayList<>();
            List<InvPoBridge.ReqLineSpec> specs = new ArrayList<>();
            for (Pair p : buy) {
                Item item = items.get(p.line().getItemId());
                ItemOrg io = orgItems.get(item.getId());
                String stCode = io != null && io.getStatusCode() != null ? io.getStatusCode() : item.getStatusCode();
                ItemStatus st = statuses.get(stCode);
                if (!ItemService.effective(item, st).purchasable()) {
                    p.line().setResult(MinMaxResult.None);
                    appendNote(p.line(), "Item is not purchasable.");
                    continue;
                }
                ok.add(p.line());
                BigDecimal price = poBridge.latestPoUnitPrice(item.getId()).orElse(costing.avg(pool, item.getId()));
                specs.add(new InvPoBridge.ReqLineSpec(item.getId(), item.getPrimaryUomId(), p.line().getOrderQty(),
                        price, org.getId(), p.line().getSubInventoryId(), p.rule().getSupplierId(), null));
            }
            if (!specs.isEmpty()) {
                InvPoBridge.SupplyDoc doc = poBridge.createRequisition(org.getOperatingUnitId(), "Item", "Min-max run " + run.getNumber(), specs);
                for (MinMaxRunLine l : ok) { l.setResult(MinMaxResult.Requisition); l.setResultDocumentId(doc.id()); }
            }
        }
        if (!move.isEmpty()) {
            List<MoveOrderService.MoveOrderLineInput> moLines = move.stream()
                    .map(x -> new MoveOrderService.MoveOrderLineInput(x.line().getItemId(), x.line().getOrderQty(), null,
                            x.rule().getSourceSubInventoryId(), x.line().getSubInventoryId(), null, null, null))
                    .toList();
            MoveOrder m = moveOrders.create(new MoveOrderService.MoveOrderInput(org.getId(), MoveOrderType.Replenishment,
                    "Min-max run " + run.getNumber(), null, moLines));
            for (Pair p : move) { p.line().setResult(MinMaxResult.MoveOrder); p.line().setResultDocumentId(m.getId()); }
        }
    }
}
