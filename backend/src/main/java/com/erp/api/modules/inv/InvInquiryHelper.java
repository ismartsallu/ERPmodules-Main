package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class InvInquiryHelper {
    public record OnHandRow(
            Long itemId, String itemCode, String description, String uom,
            Long subInventoryId, String subInventory, String locator, String lot,
            LocalDate expiryDate, String lotStatus, BigDecimal quantity,
            BigDecimal reserved, BigDecimal available, BigDecimal unitCost, BigDecimal value) {}

    public record TxnRow(
            long id, LocalDate transactionDate, String transactionType, TxnAction action,
            String itemCode, String subInventory, String locator, String lotNumber,
            BigDecimal quantity, String uom, BigDecimal transactionQuantity,
            BigDecimal unitCost, BigDecimal value, String reference,
            Long glJournalId, String shipmentNumber, String sourceType) {}

    public record ShipmentLine(String shipmentNumber, long itemId, long fromOrgId, Long toOrgId,
                               LocalDate shipDate, BigDecimal shipped, BigDecimal received) {
        public BigDecimal remaining() { return shipped.subtract(received); }
    }

    public record ItemInfo(long id, String code, String description, String uom) {}

    private final InventoryOrgRepository orgRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final ItemRepository itemRepo;
    private final UomRepository uomRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final LotRepository lotRepo;
    private final ItemCategoryRepository itemCatRepo;
    private final ItemCostRepository costRepo;
    private final ReservationRepository resRepo;
    private final MaterialTransactionRepository matTxnRepo;
    private final TransactionTypeRepository typeRepo;
    private final AccessService access;

    public InvInquiryHelper(
            InventoryOrgRepository orgRepo, OnHandBalanceRepository onHandRepo,
            ItemRepository itemRepo, UomRepository uomRepo, SubInventoryRepository subRepo,
            LocatorRepository locatorRepo, LotRepository lotRepo, ItemCategoryRepository itemCatRepo,
            ItemCostRepository costRepo, ReservationRepository resRepo,
            MaterialTransactionRepository matTxnRepo, TransactionTypeRepository typeRepo, AccessService access) {
        this.orgRepo = orgRepo;
        this.onHandRepo = onHandRepo;
        this.itemRepo = itemRepo;
        this.uomRepo = uomRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.lotRepo = lotRepo;
        this.itemCatRepo = itemCatRepo;
        this.costRepo = costRepo;
        this.resRepo = resRepo;
        this.matTxnRepo = matTxnRepo;
        this.typeRepo = typeRepo;
        this.access = access;
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    public InventoryOrg org(long orgId, String perm) {
        access.ensure(perm, ScopeType.InventoryOrg, orgId);
        return orgRepo.findById(orgId).orElseThrow(() -> new DomainException("Inventory org not found."));
    }

    public List<Long> accessibleOrgIds() {
        List<Long> ids = new ArrayList<>();
        for (InventoryOrg o : orgRepo.findAll()) {
            if (access.can(InvPerm.VIEW, ScopeType.InventoryOrg, o.getId())) ids.add(o.getId());
        }
        return ids;
    }

    public Map<Long, ItemInfo> items(Collection<Long> ids) {
        Set<Long> set = new HashSet<>(ids);
        if (set.isEmpty()) return Map.of();
        Map<Long, String> uomCodes = new HashMap<>();
        uomRepo.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        Map<Long, ItemInfo> map = new HashMap<>();
        for (Item i : itemRepo.findByIdIn(set)) {
            map.put(i.getId(), new ItemInfo(i.getId(), i.getCode(), i.getDescription(), uomCodes.get(i.getPrimaryUomId())));
        }
        return map;
    }

    private record Line(long itemId, String itemCode, String description, String uom, long subId, String subCode,
                        long locatorId, String locatorCode, String lotNumber, LocalDate expiry, LotStatus lotStatus,
                        BigDecimal quantity) {}

    public List<OnHandRow> onHand(InventoryOrg org, Long itemId, Long subId, Long locatorId, String lot,
                                  Long categoryId, String q, boolean lotsOnly) {
        List<OnHandBalance> raw = itemId != null ? onHandRepo.findByOrgIdAndItemId(org.getId(), itemId) : onHandRepo.findByOrgId(org.getId());
        Set<Long> inCat = categoryId == null ? null : itemCatRepo.findByCategoryId(categoryId).stream().map(ItemCategory::getItemId).collect(Collectors.toSet());
        Map<Long, Item> itemMap = new HashMap<>();
        itemRepo.findAll().forEach(i -> itemMap.put(i.getId(), i));
        Map<Long, String> uoms = new HashMap<>();
        uomRepo.findAll().forEach(u -> uoms.put(u.getId(), u.getCode()));
        Map<Long, SubInventory> subs = new HashMap<>();
        subRepo.findByOrgId(org.getId()).forEach(s -> subs.put(s.getId(), s));
        Map<Long, String> locs = new HashMap<>();
        locatorRepo.findByOrgId(org.getId()).forEach(l -> locs.put(l.getId(), l.getCode()));
        Map<String, Lot> lots = new HashMap<>();
        lotRepo.findByOrgId(org.getId()).forEach(lt -> lots.put(lt.getItemId() + ":" + lt.getLotNumber(), lt));

        String qLower = q == null ? null : q.trim().toLowerCase(Locale.ROOT);
        List<Line> lines = new ArrayList<>();
        for (OnHandBalance oh : raw) {
            if (oh.getQuantity().compareTo(BigDecimal.ZERO) <= 0) continue;
            if (subId != null && oh.getSubInventoryId() != subId) continue;
            if (locatorId != null && oh.getLocatorId() != locatorId) continue;
            if (lot != null && !Objects.equals(oh.getLotNumber(), lot)) continue;
            if (lotsOnly && (oh.getLotNumber() == null || oh.getLotNumber().isEmpty())) continue;
            if (inCat != null && !inCat.contains(oh.getItemId())) continue;
            Item it = itemMap.get(oh.getItemId());
            SubInventory sb = subs.get(oh.getSubInventoryId());
            if (it == null || sb == null) continue;
            if (qLower != null && !qLower.isEmpty()
                    && !it.getCode().toLowerCase(Locale.ROOT).contains(qLower)
                    && !it.getDescription().toLowerCase(Locale.ROOT).contains(qLower)) continue;
            Lot lt = lots.get(oh.getItemId() + ":" + oh.getLotNumber());
            lines.add(new Line(oh.getItemId(), it.getCode(), it.getDescription(), uoms.get(it.getPrimaryUomId()),
                    oh.getSubInventoryId(), sb.getCode(), oh.getLocatorId(), locs.get(oh.getLocatorId()),
                    oh.getLotNumber(), lt != null ? lt.getExpiryDate() : null, lt != null ? lt.getStatus() : null, oh.getQuantity()));
        }
        lines.sort(Comparator.comparing(Line::itemCode).thenComparing(Line::subCode)
                .thenComparingLong(Line::locatorId).thenComparing(Line::lotNumber));

        String pool = CostingHelper.pool(org);
        Map<Long, BigDecimal> costs = new HashMap<>();
        costRepo.findByCostPool(pool).forEach(c -> costs.put(c.getItemId(), c.getUnitCost()));

        Set<Long> itemIds = lines.stream().map(Line::itemId).collect(Collectors.toSet());
        List<Reservation> open = itemIds.isEmpty() ? List.of() : resRepo.findByOrgIdAndStatusAndItemIdIn(org.getId(), ReservationStatus.Open, itemIds).stream()
                .sorted(Comparator.<Reservation, Boolean>comparing(r -> r.getSubInventoryId() == null)
                        .thenComparing(r -> r.getLocatorId() == null)
                        .thenComparing(r -> r.getLotNumber() == null))
                .toList();
        BigDecimal[] reserved = new BigDecimal[lines.size()];
        Arrays.fill(reserved, BigDecimal.ZERO);
        for (Reservation r : open) {
            BigDecimal left = r.getQuantity();
            for (int n = 0; n < lines.size() && left.compareTo(BigDecimal.ZERO) > 0; n++) {
                Line l = lines.get(n);
                if (l.itemId() != r.getItemId()
                        || (r.getSubInventoryId() != null && r.getSubInventoryId() != l.subId())
                        || (r.getLocatorId() != null && r.getLocatorId() != l.locatorId())
                        || (r.getLotNumber() != null && !Objects.equals(r.getLotNumber(), l.lotNumber()))) {
                    continue;
                }
                BigDecimal availLine = l.quantity().subtract(reserved[n]).max(BigDecimal.ZERO);
                BigDecimal take = left.min(availLine);
                reserved[n] = reserved[n].add(take);
                left = left.subtract(take);
            }
        }
        List<OnHandRow> result = new ArrayList<>(lines.size());
        for (int n = 0; n < lines.size(); n++) {
            Line l = lines.get(n);
            BigDecimal cost = costs.get(l.itemId());
            BigDecimal val = l.quantity().multiply(cost != null ? cost : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            result.add(new OnHandRow(l.itemId(), l.itemCode(), l.description(), l.uom(), l.subId(), l.subCode(), l.locatorCode(),
                    l.lotNumber().isEmpty() ? null : l.lotNumber(), l.expiry(),
                    l.lotStatus() != null ? l.lotStatus().name() : null,
                    l.quantity(), reserved[n], l.quantity().subtract(reserved[n]), cost, val));
        }
        return result;
    }

    public static List<OnHandRow> group(List<OnHandRow> rows, String groupBy) {
        if (groupBy == null || groupBy.isEmpty()) return rows;
        if ("item".equals(groupBy)) {
            Map<Long, List<OnHandRow>> g = new LinkedHashMap<>();
            rows.forEach(r -> g.computeIfAbsent(r.itemId(), k -> new ArrayList<>()).add(r));
            return g.values().stream().map(list -> {
                OnHandRow f = list.getFirst();
                return new OnHandRow(f.itemId(), f.itemCode(), f.description(), f.uom(),
                        null, null, null, null, null, null,
                        list.stream().map(OnHandRow::quantity).reduce(BigDecimal.ZERO, BigDecimal::add),
                        list.stream().map(OnHandRow::reserved).reduce(BigDecimal.ZERO, BigDecimal::add),
                        list.stream().map(OnHandRow::available).reduce(BigDecimal.ZERO, BigDecimal::add),
                        f.unitCost(),
                        list.stream().map(OnHandRow::value).reduce(BigDecimal.ZERO, BigDecimal::add));
            }).toList();
        }
        if ("subinventory".equals(groupBy)) {
            Map<Long, List<OnHandRow>> g = new LinkedHashMap<>();
            rows.forEach(r -> g.computeIfAbsent(r.subInventoryId(), k -> new ArrayList<>()).add(r));
            return g.values().stream().map(list -> {
                OnHandRow f = list.getFirst();
                return new OnHandRow(null, null, null, null,
                        f.subInventoryId(), f.subInventory(), null, null, null, null,
                        list.stream().map(OnHandRow::quantity).reduce(BigDecimal.ZERO, BigDecimal::add),
                        list.stream().map(OnHandRow::reserved).reduce(BigDecimal.ZERO, BigDecimal::add),
                        list.stream().map(OnHandRow::available).reduce(BigDecimal.ZERO, BigDecimal::add),
                        null,
                        list.stream().map(OnHandRow::value).reduce(BigDecimal.ZERO, BigDecimal::add));
            }).toList();
        }
        throw new DomainException("groupBy must be item or subinventory.");
    }

    public List<TxnRow> transactions(long orgId, LocalDate fromDate, LocalDate toDate,
                                     Long itemId, Long typeId, Long subId, String sourceType) {
        Map<Long, TransactionType> types = new HashMap<>();
        typeRepo.findAll().forEach(t -> types.put(t.getId(), t));
        Map<Long, Item> itemMap = new HashMap<>();
        itemRepo.findAll().forEach(i -> itemMap.put(i.getId(), i));
        Map<Long, String> subs = new HashMap<>();
        subRepo.findByOrgId(orgId).forEach(s -> subs.put(s.getId(), s.getCode()));
        Map<Long, String> locs = new HashMap<>();
        locatorRepo.findByOrgId(orgId).forEach(l -> locs.put(l.getId(), l.getCode()));
        Map<Long, String> uoms = new HashMap<>();
        uomRepo.findAll().forEach(u -> uoms.put(u.getId(), u.getCode()));

        return matTxnRepo.findByOrgIdAndTransactionDateGreaterThanEqualAndTransactionDateLessThanEqualOrderByTransactionDateDescIdDesc(orgId, fromDate, toDate)
                .stream()
                .filter(t -> itemId == null || t.getItemId() == itemId)
                .filter(t -> typeId == null || t.getTransactionTypeId() == typeId)
                .filter(t -> subId == null || t.getSubInventoryId() == subId)
                .filter(t -> sourceType == null || Objects.equals(t.getSourceType(), sourceType))
                .map(t -> new TxnRow(
                        t.getId(), t.getTransactionDate(),
                        types.get(t.getTransactionTypeId()).getName(), t.getAction(),
                        itemMap.get(t.getItemId()).getCode(), subs.get(t.getSubInventoryId()),
                        t.getLocatorId() != null ? locs.get(t.getLocatorId()) : null, t.getLotNumber(),
                        t.getQuantity(), uoms.get(t.getTransactionUomId()), t.getTransactionQuantity(),
                        t.getUnitCost(), t.getQuantity().multiply(t.getUnitCost()), t.getReference(),
                        t.getGlJournalId(), t.getShipmentNumber(), t.getSourceType()))
                .toList();
    }

    public List<ShipmentLine> shipmentsForOrg(long orgId) {
        List<MaterialTransaction> ships = matTxnRepo
                .findByShipmentNumberIsNotNullAndActionAndOrgIdOrShipmentNumberIsNotNullAndActionAndTransferOrgId(
                        TxnAction.OrgTransferShip, orgId, TxnAction.OrgTransferShip, orgId);
        Set<String> nums = ships.stream().map(MaterialTransaction::getShipmentNumber).collect(Collectors.toSet());
        Map<String, BigDecimal> recMap = new HashMap<>();
        if (!nums.isEmpty()) {
            for (MaterialTransaction t : matTxnRepo.findByShipmentNumberInAndAction(nums, TxnAction.OrgTransferReceive)) {
                recMap.merge(t.getShipmentNumber() + ":" + t.getItemId(), t.getQuantity().abs(), BigDecimal::add);
            }
        }
        Map<String, List<MaterialTransaction>> grouped = new LinkedHashMap<>();
        for (MaterialTransaction s : ships) {
            grouped.computeIfAbsent(s.getShipmentNumber() + ":" + s.getItemId(), k -> new ArrayList<>()).add(s);
        }
        return grouped.values().stream().map(g -> {
            MaterialTransaction f = g.getFirst();
            LocalDate minDate = g.stream().map(MaterialTransaction::getTransactionDate).min(LocalDate::compareTo).orElse(null);
            BigDecimal shipQty = g.stream().map(x -> x.getQuantity().abs()).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal recQty = recMap.getOrDefault(f.getShipmentNumber() + ":" + f.getItemId(), BigDecimal.ZERO);
            return new ShipmentLine(f.getShipmentNumber(), f.getItemId(), f.getOrgId(), f.getTransferOrgId(), minDate, shipQty, recQty);
        }).sorted(Comparator.comparing(ShipmentLine::shipmentNumber).thenComparingLong(ShipmentLine::itemId)).toList();
    }
}
