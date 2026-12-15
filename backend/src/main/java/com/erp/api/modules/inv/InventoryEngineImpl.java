package com.erp.api.modules.inv;

import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.Journal;
import com.erp.api.modules.gl.JournalService;
import com.erp.api.modules.gl.JournalSources;
import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class InventoryEngineImpl implements InventoryEngine {
    private record ItemCtx(Item item, ItemOrg io) {}
    private record LotQty(String lot, LocalDate expiry, BigDecimal primary, BigDecimal entered) {}

    private static final class Run {
        final TxnRequest q;
        final TransactionType type;
        final List<MaterialTransaction> rows = new ArrayList<>();
        final Map<Long, InventoryOrg> orgs = new HashMap<>();
        final Map<Long, Long> periods = new HashMap<>();
        final Map<Long, Map<Long, BigDecimal>> post = new LinkedHashMap<>();

        Run(TxnRequest q, TransactionType type) {
            this.q = q;
            this.type = type;
        }

        LocalDate date() { return q.transactionDate(); }
    }

    private final TransactionTypeRepository txnTypeRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ShippingNetworkRepository networkRepo;
    private final ItemRepository itemRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final ItemStatusRepository statusRepo;
    private final LotRepository lotRepo;
    private final SerialNumberRepository serialRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final MaterialTransactionRepository matTxnRepo;
    private final MaterialTransactionSerialRepository matSerRepo;
    private final PhysicalInventoryRepository physRepo;
    private final PhysicalInventorySubInventoryRepository physSubRepo;
    private final InvPeriodRepository invPeriodRepo;
    private final LedgerRepository ledgerRepo;
    private final AccountingPeriodRepository accPeriodRepo;
    private final UomService uoms;
    private final CostingHelper costing;
    private final JournalService journals;
    private final NumberingService numbering;

    public InventoryEngineImpl(
            TransactionTypeRepository txnTypeRepo, InventoryOrgRepository orgRepo,
            SubInventoryRepository subRepo, LocatorRepository locatorRepo,
            ShippingNetworkRepository networkRepo, ItemRepository itemRepo,
            ItemOrgRepository itemOrgRepo, ItemStatusRepository statusRepo,
            LotRepository lotRepo, SerialNumberRepository serialRepo,
            OnHandBalanceRepository onHandRepo, MaterialTransactionRepository matTxnRepo,
            MaterialTransactionSerialRepository matSerRepo, PhysicalInventoryRepository physRepo,
            PhysicalInventorySubInventoryRepository physSubRepo, InvPeriodRepository invPeriodRepo,
            LedgerRepository ledgerRepo, AccountingPeriodRepository accPeriodRepo,
            UomService uoms, CostingHelper costing, JournalService journals, NumberingService numbering) {
        this.txnTypeRepo = txnTypeRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.networkRepo = networkRepo;
        this.itemRepo = itemRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.statusRepo = statusRepo;
        this.lotRepo = lotRepo;
        this.serialRepo = serialRepo;
        this.onHandRepo = onHandRepo;
        this.matTxnRepo = matTxnRepo;
        this.matSerRepo = matSerRepo;
        this.physRepo = physRepo;
        this.physSubRepo = physSubRepo;
        this.invPeriodRepo = invPeriodRepo;
        this.ledgerRepo = ledgerRepo;
        this.accPeriodRepo = accPeriodRepo;
        this.uoms = uoms;
        this.costing = costing;
        this.journals = journals;
        this.numbering = numbering;
    }

    @Override
    @Transactional
    public List<MaterialTransaction> process(TxnRequest q) {
        TransactionType type = txnTypeRepo.findByCodeAndIsActiveTrue(q.transactionTypeCode())
                .orElseThrow(() -> new DomainException("Transaction type " + q.transactionTypeCode() + " not found or inactive."));
        Run r = new Run(q, type);
        itemRepo.lockById(q.itemId()).orElseThrow(() -> new DomainException("Item not found."));
        InventoryOrg org = org(r, q.orgId());
        if (!"PHYSICAL".equals(type.getSourceType())) {
            Long sameOrgTransferSub = (q.transferOrgId() == null || q.transferOrgId() == 0 || q.transferOrgId() == org.getId())
                    ? q.transferSubInventoryId() : null;
            ensureNotFrozen(org.getId(), q.subInventoryId(), sameOrgTransferSub);
            if (q.transferOrgId() != null && q.transferOrgId() > 0 && q.transferOrgId() != org.getId()) {
                ensureNotFrozen(q.transferOrgId(), q.transferSubInventoryId());
            }
        }
        switch (type.getAction()) {
            case Receipt, Issue, Adjustment -> processSimple(r, org);
            case SubInventoryTransfer -> processSubTransfer(r, org);
            case DirectOrgTransfer -> processDirect(r, org);
            case OrgTransferShip -> processShip(r, org);
            case OrgTransferReceive -> processReceive(r, org);
            case CostUpdate -> processCostUpdate(r, org);
        }
        postJournals(r);
        matTxnRepo.saveAll(r.rows);
        return r.rows;
    }

    private void ensureNotFrozen(long orgId, Long... subInventoryIds) {
        Set<Long> subs = new HashSet<>();
        for (Long s : subInventoryIds) if (s != null && s > 0) subs.add(s);
        if (subs.isEmpty()) return;
        for (PhysicalInventory p : physRepo.findByOrgIdAndStatus(orgId, PhysicalInventoryStatus.Frozen)) {
            if (!p.isFreezeTransactions()) continue;
            if (p.isAllSubInventories() || physSubRepo.findByPhysicalInventoryId(p.getId()).stream()
                    .anyMatch(s -> subs.contains(s.getSubInventoryId()))) {
                throw new DomainException("Stock is frozen for physical inventory " + p.getNumber() + ".");
            }
        }
    }

    private void processSimple(Run r, InventoryOrg org) {
        TxnRequest q = r.q;
        TxnAction act = r.type.getAction();
        if (q.quantity() == null || q.quantity().compareTo(BigDecimal.ZERO) == 0
                || (act != TxnAction.Adjustment && q.quantity().compareTo(BigDecimal.ZERO) < 0)) {
            throw new DomainException("Quantity must be greater than zero.");
        }
        int sign = switch (act) {
            case Receipt -> 1;
            case Issue -> -1;
            default -> q.quantity().signum();
        };
        BigDecimal qty = q.quantity().abs();
        SubInventory sub = sub(org, q.subInventoryId());
        if (sign < 0 && !sub.isQuantityTracked()) {
            throw new DomainException("Cannot issue from " + sub.getCode() + ": it is not quantity-tracked.");
        }
        Long loc = locator(sub, q.locatorId());
        ItemCtx ic = itemCtx(org, q.itemId(), sub.isQuantityTracked());
        Converted conv = toPrimary(ic, qty, q.uomId());
        List<LotQty> lots = lotsFor(ic, q.lots(), qty, conv.primary(), conv.rate());
        List<String> sers = serialList(ic, q.serials(), qty, sign < 0);

        boolean valued = CostingHelper.valued(sub);
        String pool = CostingHelper.pool(org);
        BigDecimal oldAvg = costing.avg(pool, q.itemId());
        BigDecimal unit;
        BigDecimal newAvg = oldAvg;
        if (sign > 0) {
            boolean misc = r.type.getCode().startsWith("MISC_");
            if (misc && q.unitCost() == null) throw new DomainException("Unit cost is required for a miscellaneous receipt.");
            unit = q.unitCost() != null ? q.unitCost() : oldAvg;
            if (unit.compareTo(BigDecimal.ZERO) < 0) throw new DomainException("Unit cost cannot be negative.");
            if (valued) {
                newAvg = CostingHelper.newAverage(costing.poolQty(pool, q.itemId()), oldAvg, conv.primary(), unit);
                costing.setAvg(pool, q.itemId(), newAvg);
            }
        } else {
            unit = oldAvg;
        }

        boolean first = true;
        for (LotQty l : lots) {
            BigDecimal signedPrim = sign > 0 ? l.primary() : l.primary().negate();
            BigDecimal signedEnt = sign > 0 ? l.entered() : l.entered().negate();
            MaterialTransaction row = row(r, org, ic, sub, loc, l.lot(), signedPrim, signedEnt, unit, newAvg);
            if (sign > 0) lotIn(r, org, ic, l, null);
            else lotOut(r, org, ic, l.lot());
            stock(org, sub, loc, ic, l.lot(), signedPrim);
            if (first && !sers.isEmpty()) serials(r, ic, sers, sign > 0 ? "in" : "out", org, sub, loc, null, null, null, null, row);
            first = false;
        }

        BigDecimal amt = conv.primary().multiply(unit).setScale(2, RoundingMode.HALF_UP);
        if (amt.compareTo(BigDecimal.ZERO) != 0) {
            long inv = invAccount(org, sub);
            long off = offsetAccount(r, org);
            if (sign > 0) {
                entry(r, org.getLedgerId(), inv, off, amt);
            } else if (q.unitCost() != null && "PO".equals(r.type.getSourceType())) {
                BigDecimal accrual = conv.primary().multiply(q.unitCost()).setScale(2, RoundingMode.HALF_UP);
                line(r, org.getLedgerId(), off, accrual);
                line(r, org.getLedgerId(), inv, amt.negate());
                long adj = Optional.ofNullable(org.getAdjustmentAccountId())
                        .orElseThrow(() -> new DomainException("No adjustment account is configured for the cost variance."));
                line(r, org.getLedgerId(), adj, amt.subtract(accrual));
            } else {
                entry(r, org.getLedgerId(), off, inv, amt);
            }
        }
    }

    private void processSubTransfer(Run r, InventoryOrg org) {
        TxnRequest q = r.q;
        SubInventory from = sub(org, q.subInventoryId());
        SubInventory to = sub(org, q.transferSubInventoryId() == null ? 0L : q.transferSubInventoryId());
        if (!from.isQuantityTracked() || !to.isQuantityTracked()) {
            throw new DomainException("Transfers need quantity-tracked sub-inventories.");
        }
        Long fl = locator(from, q.locatorId());
        Long tl = locator(to, q.transferLocatorId());
        if (from.getId() == to.getId() && Objects.equals(fl, tl)) {
            throw new DomainException("Source and destination are the same.");
        }
        ItemCtx ic = itemCtx(org, q.itemId(), true);
        positiveQty(q.quantity());
        Converted conv = toPrimary(ic, q.quantity(), q.uomId());
        List<LotQty> lots = lotsFor(ic, q.lots(), q.quantity(), conv.primary(), conv.rate());
        List<String> sers = serialList(ic, q.serials(), q.quantity(), false);
        BigDecimal avg = costing.avg(CostingHelper.pool(org), q.itemId());

        boolean first = true;
        for (LotQty l : lots) {
            lotOut(r, org, ic, l.lot());
            MaterialTransaction o = row(r, org, ic, from, fl, l.lot(), l.primary().negate(), l.entered().negate(), avg, avg);
            MaterialTransaction i = row(r, org, ic, to, tl, l.lot(), l.primary(), l.entered(), avg, avg);
            o.setTransferTransactionId(i.getId());
            i.setTransferTransactionId(o.getId());
            o.setTransferSubInventoryId(to.getId());
            o.setTransferLocatorId(tl);
            i.setTransferSubInventoryId(from.getId());
            i.setTransferLocatorId(fl);
            stock(org, from, fl, ic, l.lot(), l.primary().negate());
            stock(org, to, tl, ic, l.lot(), l.primary());
            if (first && !sers.isEmpty()) serials(r, ic, sers, "move", org, from, fl, org, to, tl, null, o, i);
            first = false;
        }
        BigDecimal amt = conv.primary().multiply(avg).setScale(2, RoundingMode.HALF_UP);
        if (amt.compareTo(BigDecimal.ZERO) != 0) {
            long fa = invAccount(org, from);
            long ta = invAccount(org, to);
            if (fa != ta) entry(r, org.getLedgerId(), ta, fa, amt);
        }
    }

    private void processDirect(Run r, InventoryOrg src) {
        TxnRequest q = r.q;
        InventoryOrg dest = org(r, Optional.ofNullable(q.transferOrgId())
                .orElseThrow(() -> new DomainException("Destination organisation is required.")));
        ShippingNetwork net = networkRepo.findByFromOrgIdAndToOrgIdAndIsActiveTrueAndTransferType(src.getId(), dest.getId(), ShippingTransferType.Direct)
                .orElseThrow(() -> new DomainException("No active direct shipping network between these organisations."));
        if (src.getLedgerId() != dest.getLedgerId()) {
            throw new DomainException("Direct transfers between organisations of different ledgers are not supported; use an in-transit transfer.");
        }
        SubInventory from = sub(src, q.subInventoryId());
        SubInventory to = sub(dest, q.transferSubInventoryId() == null ? 0L : q.transferSubInventoryId());
        if (!from.isQuantityTracked() || !to.isQuantityTracked()) throw new DomainException("Transfers need quantity-tracked sub-inventories.");
        Long fl = locator(from, q.locatorId());
        Long tl = locator(to, q.transferLocatorId());
        ItemCtx ic = itemCtx(src, q.itemId(), true);
        ItemCtx dic = itemCtx(dest, q.itemId(), true);
        positiveQty(q.quantity());
        Converted conv = toPrimary(ic, q.quantity(), q.uomId());
        List<LotQty> lots = lotsFor(ic, q.lots(), q.quantity(), conv.primary(), conv.rate());
        List<String> sers = serialList(ic, q.serials(), q.quantity(), false);
        String sp = CostingHelper.pool(src);
        String dp = CostingHelper.pool(dest);
        BigDecimal avg = costing.avg(sp, q.itemId());
        BigDecimal unit = avg.multiply(BigDecimal.ONE.add(net.getTransferChargePercent().divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP)))
                .setScale(6, RoundingMode.HALF_UP);
        BigDecimal newAvg = costing.avg(dp, q.itemId());
        if (!dp.equals(sp) && CostingHelper.valued(to)) {
            newAvg = CostingHelper.newAverage(costing.poolQty(dp, q.itemId()), newAvg, conv.primary(), unit);
            costing.setAvg(dp, q.itemId(), newAvg);
        }

        boolean first = true;
        for (LotQty l : lots) {
            lotOut(r, src, ic, l.lot());
            MaterialTransaction o = row(r, src, ic, from, fl, l.lot(), l.primary().negate(), l.entered().negate(), avg, avg);
            MaterialTransaction i = row(r, dest, dic, to, tl, l.lot(), l.primary(), l.entered(), unit, newAvg);
            o.setTransferTransactionId(i.getId());
            i.setTransferTransactionId(o.getId());
            o.setTransferOrgId(dest.getId());
            o.setTransferSubInventoryId(to.getId());
            o.setTransferLocatorId(tl);
            i.setTransferOrgId(src.getId());
            i.setTransferSubInventoryId(from.getId());
            i.setTransferLocatorId(fl);
            lotIn(r, dest, dic, l, lotExpiry(src.getId(), q.itemId(), l.lot()));
            stock(src, from, fl, ic, l.lot(), l.primary().negate());
            stock(dest, to, tl, dic, l.lot(), l.primary());
            if (first && !sers.isEmpty()) serials(r, ic, sers, "move", src, from, fl, dest, to, tl, null, o, i);
            first = false;
        }
        BigDecimal outAmt = conv.primary().multiply(avg).setScale(2, RoundingMode.HALF_UP);
        BigDecimal inAmt = conv.primary().multiply(unit).setScale(2, RoundingMode.HALF_UP);
        if (inAmt.compareTo(BigDecimal.ZERO) != 0 || outAmt.compareTo(BigDecimal.ZERO) != 0) {
            line(r, src.getLedgerId(), invAccount(dest, to), inAmt);
            line(r, src.getLedgerId(), invAccount(src, from), outAmt.negate());
            if (inAmt.compareTo(outAmt) != 0) {
                long adj = Optional.ofNullable(src.getAdjustmentAccountId())
                        .orElseThrow(() -> new DomainException("The source organisation has no adjustment account for the transfer charge."));
                line(r, src.getLedgerId(), adj, outAmt.subtract(inAmt));
            }
        }
    }

    private void processShip(Run r, InventoryOrg src) {
        TxnRequest q = r.q;
        InventoryOrg dest = org(r, Optional.ofNullable(q.transferOrgId())
                .orElseThrow(() -> new DomainException("Destination organisation is required.")));
        if (dest.getId() == src.getId()) throw new DomainException("Destination must be a different organisation.");
        ShippingNetwork net = networkRepo.findByFromOrgIdAndToOrgIdAndIsActiveTrueAndTransferType(src.getId(), dest.getId(), ShippingTransferType.InTransit)
                .orElseThrow(() -> new DomainException("No active in-transit shipping network between these organisations."));
        SubInventory sub = sub(src, q.subInventoryId());
        if (!sub.isQuantityTracked()) throw new DomainException("Cannot ship from " + sub.getCode() + ": it is not quantity-tracked.");
        Long loc = locator(sub, q.locatorId());
        ItemCtx ic = itemCtx(src, q.itemId(), true);
        itemCtx(dest, q.itemId(), false);
        positiveQty(q.quantity());
        Converted conv = toPrimary(ic, q.quantity(), q.uomId());
        List<LotQty> lots = lotsFor(ic, q.lots(), q.quantity(), conv.primary(), conv.rate());
        List<String> sers = serialList(ic, q.serials(), q.quantity(), false);
        BigDecimal avg = costing.avg(CostingHelper.pool(src), q.itemId());
        BigDecimal unit = avg.multiply(BigDecimal.ONE.add(net.getTransferChargePercent().divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP)))
                .setScale(6, RoundingMode.HALF_UP);

        boolean first = true;
        for (LotQty l : lots) {
            lotOut(r, src, ic, l.lot());
            MaterialTransaction o = row(r, src, ic, sub, loc, l.lot(), l.primary().negate(), l.entered().negate(), unit, avg);
            o.setTransferOrgId(dest.getId());
            stock(src, sub, loc, ic, l.lot(), l.primary().negate());
            if (first) {
                if (q.shipmentNumber() != null && !q.shipmentNumber().isBlank()) {
                    o.setShipmentNumber(q.shipmentNumber().trim());
                } else {
                    try {
                        o.setShipmentNumber(numbering.next("INV_SHIPMENT", src.getOperatingUnitId(), r.date()));
                    } catch (DomainException e) {
                        if (e.getMessage() != null && e.getMessage().startsWith("No numbering sequence")) {
                            o.setShipmentNumber("SHP-" + o.getId());
                        } else throw e;
                    }
                }
                matTxnRepo.save(o);
                if (!sers.isEmpty()) serials(r, ic, sers, "ship", src, sub, loc, null, null, null, null, o);
            } else {
                o.setShipmentNumber(r.rows.getFirst().getShipmentNumber());
                matTxnRepo.save(o);
            }
            first = false;
        }
        BigDecimal invAmt = conv.primary().multiply(avg).setScale(2, RoundingMode.HALF_UP);
        BigDecimal transitAmt = conv.primary().multiply(unit).setScale(2, RoundingMode.HALF_UP);
        if (invAmt.compareTo(BigDecimal.ZERO) != 0 || transitAmt.compareTo(BigDecimal.ZERO) != 0) {
            long transit = Optional.ofNullable(net.getInTransitAccountId()).or(() -> Optional.ofNullable(src.getInTransitAccountId()))
                    .orElseThrow(() -> new DomainException("No in-transit account is configured."));
            line(r, src.getLedgerId(), transit, transitAmt);
            line(r, src.getLedgerId(), invAccount(src, sub), invAmt.negate());
            if (transitAmt.compareTo(invAmt) != 0) {
                long adj = Optional.ofNullable(src.getAdjustmentAccountId())
                        .orElseThrow(() -> new DomainException("The source organisation has no adjustment account for the transfer charge."));
                line(r, src.getLedgerId(), adj, invAmt.subtract(transitAmt));
            }
        }
    }

    private void processReceive(Run r, InventoryOrg dest) {
        TxnRequest q = r.q;
        String shp = Optional.ofNullable(q.shipmentNumber()).orElseThrow(() -> new DomainException("Shipment number is required."));
        List<MaterialTransaction> shipped = matTxnRepo.findByShipmentNumberAndActionAndItemIdAndTransferOrgId(
                shp, TxnAction.OrgTransferShip, q.itemId(), dest.getId());
        if (shipped.isEmpty()) throw new DomainException("Shipment not found for this organisation and item.");
        InventoryOrg src = org(r, shipped.getFirst().getOrgId());
        List<MaterialTransaction> got = matTxnRepo.findByShipmentNumberAndActionAndItemIdAndOrgId(
                shp, TxnAction.OrgTransferReceive, q.itemId(), dest.getId());
        BigDecimal remaining = shipped.stream().map(t -> t.getQuantity().negate()).reduce(BigDecimal.ZERO, BigDecimal::add)
                .subtract(got.stream().map(MaterialTransaction::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add));

        Map<String, BigDecimal> remByLot = new HashMap<>();
        for (MaterialTransaction t : shipped) {
            String key = t.getLotNumber() == null ? "" : t.getLotNumber();
            remByLot.merge(key, t.getQuantity().negate(), BigDecimal::add);
        }
        for (MaterialTransaction x : got) {
            String key = x.getLotNumber() == null ? "" : x.getLotNumber();
            remByLot.merge(key, x.getQuantity().negate(), BigDecimal::add);
        }

        SubInventory sub = sub(dest, q.subInventoryId());
        Long loc = locator(sub, q.locatorId());
        ItemCtx ic = itemCtx(dest, q.itemId(), sub.isQuantityTracked());
        positiveQty(q.quantity());
        Converted conv = toPrimary(ic, q.quantity(), q.uomId());
        if (conv.primary().compareTo(remaining) > 0) {
            throw new DomainException("Only " + remaining.stripTrailingZeros().toPlainString() + " remain to be received on shipment " + shp + ".");
        }
        List<LotQty> lots = lotsFor(ic, q.lots(), q.quantity(), conv.primary(), conv.rate());
        for (LotQty l : lots) {
            BigDecimal rem = remByLot.getOrDefault(l.lot(), BigDecimal.ZERO);
            if (!remByLot.containsKey(l.lot()) || l.primary().compareTo(rem) > 0) {
                throw new DomainException("Lot " + l.lot() + " exceeds what remains on shipment " + shp + ".");
            }
        }
        List<String> sers = serialList(ic, q.serials(), q.quantity(), false);

        BigDecimal unit = shipped.getFirst().getUnitCost();
        String sp = CostingHelper.pool(src);
        String dp = CostingHelper.pool(dest);
        BigDecimal newAvg = costing.avg(dp, q.itemId());
        if (!dp.equals(sp) && CostingHelper.valued(sub)) {
            newAvg = CostingHelper.newAverage(costing.poolQty(dp, q.itemId()), newAvg, conv.primary(), unit);
            costing.setAvg(dp, q.itemId(), newAvg);
        }

        boolean first = true;
        for (LotQty l : lots) {
            MaterialTransaction row = row(r, dest, ic, sub, loc, l.lot(), l.primary(), l.entered(), unit, newAvg);
            row.setTransferOrgId(src.getId());
            row.setShipmentNumber(shp);
            matTxnRepo.save(row);
            lotIn(r, dest, ic, l, lotExpiry(src.getId(), q.itemId(), l.lot()));
            stock(dest, sub, loc, ic, l.lot(), l.primary());
            if (first && !sers.isEmpty()) {
                List<Long> ids = shipped.stream().map(MaterialTransaction::getId).toList();
                Set<String> allowed = matSerRepo.findByTransactionIdIn(ids).stream()
                        .map(MaterialTransactionSerial::getSerial).collect(Collectors.toSet());
                serials(r, ic, sers, "recv", dest, sub, loc, null, null, null, allowed, row);
            }
            first = false;
        }
        BigDecimal amt = conv.primary().multiply(unit).setScale(2, RoundingMode.HALF_UP);
        if (amt.compareTo(BigDecimal.ZERO) != 0) {
            ShippingNetwork net = networkRepo.findByFromOrgIdAndToOrgId(src.getId(), dest.getId()).orElse(null);
            long transit = Optional.ofNullable(net == null ? null : net.getInTransitAccountId())
                    .or(() -> Optional.ofNullable(src.getInTransitAccountId()))
                    .orElseThrow(() -> new DomainException("No in-transit account is configured."));
            entry(r, dest.getLedgerId(), invAccount(dest, sub), transit, amt);
        }
    }

    private void processCostUpdate(Run r, InventoryOrg org) {
        TxnRequest q = r.q;
        BigDecimal newCost = Optional.ofNullable(q.unitCost()).orElseThrow(() -> new DomainException("New unit cost is required."));
        if (newCost.compareTo(BigDecimal.ZERO) < 0) throw new DomainException("Unit cost cannot be negative.");
        ItemCtx ic = itemCtx(org, q.itemId(), false);
        String pool = CostingHelper.pool(org);
        BigDecimal old = costing.avg(pool, q.itemId());
        List<Long> poolOrgs = costing.poolOrgIds(pool);

        Map<Long, SubInventory> subMap = new HashMap<>();
        subRepo.findByOrgIdIn(poolOrgs).forEach(s -> subMap.put(s.getId(), s));

        record StockBucket(long orgId, long subId, BigDecimal qty) {}
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        for (OnHandBalance h : onHandRepo.findByItemIdAndOrgIdIn(q.itemId(), poolOrgs)) {
            SubInventory s = subMap.get(h.getSubInventoryId());
            if (s != null && CostingHelper.valued(s) && h.getQuantity().compareTo(BigDecimal.ZERO) != 0) {
                String key = h.getOrgId() + ":" + h.getSubInventoryId();
                sums.merge(key, h.getQuantity(), BigDecimal::add);
            }
        }
        List<StockBucket> stock = new ArrayList<>();
        sums.forEach((k, qty) -> {
            String[] parts = k.split(":");
            stock.add(new StockBucket(Long.parseLong(parts[0]), Long.parseLong(parts[1]), qty));
        });
        if (stock.isEmpty()) {
            long any = subRepo.findByOrgIdAndIsActiveTrueOrderByIdAsc(org.getId()).stream()
                    .map(SubInventory::getId).findFirst()
                    .orElseThrow(() -> new DomainException("The organisation has no sub-inventory."));
            stock.add(new StockBucket(org.getId(), any, BigDecimal.ZERO));
        }
        for (StockBucket sb : stock) {
            InventoryOrg o = org(r, sb.orgId());
            SubInventory sub = subRepo.findById(sb.subId()).orElseThrow();
            row(r, o, ic, sub, null, "", BigDecimal.ZERO, sb.qty(), old, newCost);
            BigDecimal change = sb.qty().multiply(newCost.subtract(old)).setScale(2, RoundingMode.HALF_UP);
            if (change.compareTo(BigDecimal.ZERO) == 0) continue;
            long adj = Optional.ofNullable(q.distributionAccountId()).or(() -> Optional.ofNullable(o.getAdjustmentAccountId()))
                    .orElseThrow(() -> new DomainException("No adjustment account is configured."));
            entry(r, o.getLedgerId(), invAccount(o, sub), adj, change);
        }
        costing.setAvg(pool, q.itemId(), newCost);
    }

    private static void positiveQty(BigDecimal q) {
        if (q == null || q.compareTo(BigDecimal.ZERO) <= 0) throw new DomainException("Quantity must be greater than zero.");
    }

    private InventoryOrg org(Run r, long id) {
        InventoryOrg cached = r.orgs.get(id);
        if (cached != null) return cached;
        InventoryOrg o = orgRepo.findById(id).orElseThrow(() -> new DomainException("Inventory organisation not found."));
        if (!o.isActive()) throw new DomainException("Inventory organisation " + o.getCode() + " is inactive.");
        r.orgs.put(id, o);
        return o;
    }

    private SubInventory sub(InventoryOrg org, long id) {
        return subRepo.findByIdAndOrgIdAndIsActiveTrue(id, org.getId())
                .orElseThrow(() -> new DomainException("Sub-inventory not found in organisation " + org.getCode() + "."));
    }

    private Long locator(SubInventory sub, Long id) {
        if (sub.getLocatorControl() == LocatorControl.None) return null;
        if (id == null) throw new DomainException("A locator is required for sub-inventory " + sub.getCode() + ".");
        if (!locatorRepo.existsByIdAndSubInventoryIdAndIsActiveTrue(id, sub.getId())) {
            throw new DomainException("Locator not found in sub-inventory " + sub.getCode() + ".");
        }
        return id;
    }

    private ItemCtx itemCtx(InventoryOrg org, long itemId, boolean stocked) {
        ItemOrg io = itemOrgRepo.findByItemIdAndOrgIdAndIsActiveTrue(itemId, org.getId())
                .orElseThrow(() -> new DomainException("The item is not assigned to organisation " + org.getCode() + "."));
        Item item = itemRepo.findById(itemId).orElseThrow(() -> new DomainException("Item not found."));
        String code = io.getStatusCode() != null ? io.getStatusCode() : item.getStatusCode();
        ItemStatus st = statusRepo.findByCode(code).orElseThrow(() -> new DomainException("Item status " + code + " not found."));
        ItemService.EffectiveFlags f = ItemService.effective(item, st);
        if (!f.transactable()) throw new DomainException("Item " + item.getCode() + " is not transactable.");
        if (stocked && !f.stockable()) throw new DomainException("Item " + item.getCode() + " is not stockable.");
        return new ItemCtx(item, io);
    }

    private record Converted(BigDecimal primary, BigDecimal rate) {}

    private Converted toPrimary(ItemCtx ic, BigDecimal qty, Long uomId) {
        long fromUom = uomId != null ? uomId : ic.item().getPrimaryUomId();
        BigDecimal rate = uoms.convert(BigDecimal.ONE, fromUom, ic.item().getPrimaryUomId(), ic.item().getId());
        BigDecimal prim = qty.multiply(rate).setScale(4, RoundingMode.HALF_UP);
        if (prim.compareTo(BigDecimal.ZERO) <= 0) throw new DomainException("Quantity is too small after unit conversion.");
        return new Converted(prim, rate);
    }

    private static List<LotQty> lotsFor(ItemCtx ic, List<TxnLotInput> lots, BigDecimal entered, BigDecimal primary, BigDecimal rate) {
        if (!ic.io().isLotControlled()) {
            if (lots != null && !lots.isEmpty()) throw new DomainException("Item " + ic.item().getCode() + " is not lot-controlled.");
            return List.of(new LotQty("", null, primary, entered));
        }
        if (lots == null || lots.isEmpty()) throw new DomainException("Item " + ic.item().getCode() + " is lot-controlled: lots are required.");
        Set<String> uniq = new HashSet<>();
        BigDecimal sum = BigDecimal.ZERO;
        for (TxnLotInput l : lots) {
            if (l.lotNumber() == null || l.lotNumber().isBlank() || l.lotNumber().length() > 80
                    || l.quantity() == null || l.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Each lot needs a number (up to 80 characters) and a positive quantity.");
            }
            if (!uniq.add(l.lotNumber().trim())) throw new DomainException("Lot numbers must be unique within the transaction.");
            sum = sum.add(l.quantity());
        }
        if (sum.compareTo(entered) != 0) throw new DomainException("Lot quantities must add up to the transaction quantity.");
        List<LotQty> res = new ArrayList<>();
        BigDecimal primSum = BigDecimal.ZERO;
        for (int idx = 0; idx < lots.size(); idx++) {
            TxnLotInput l = lots.get(idx);
            BigDecimal p = l.quantity().multiply(rate).setScale(4, RoundingMode.HALF_UP);
            if (idx == lots.size() - 1) p = primary.subtract(primSum);
            else primSum = primSum.add(p);
            res.add(new LotQty(l.lotNumber().trim(), l.expiryDate(), p, l.quantity()));
        }
        return res;
    }

    private void lotIn(Run r, InventoryOrg org, ItemCtx ic, LotQty l, LocalDate fallbackExpiry) {
        if (l.lot().isEmpty()) return;
        Lot lot = lotRepo.findByOrgIdAndItemIdAndLotNumber(org.getId(), ic.item().getId(), l.lot()).orElse(null);
        if (lot == null) {
            Lot nl = new Lot();
            nl.setOrgId(org.getId());
            nl.setItemId(ic.item().getId());
            nl.setLotNumber(l.lot());
            nl.setStatus(LotStatus.Active);
            LocalDate exp = l.expiry() != null ? l.expiry()
                    : fallbackExpiry != null ? fallbackExpiry
                    : ic.io().getShelfLifeDays() != null ? r.date().plusDays(ic.io().getShelfLifeDays()) : null;
            nl.setExpiryDate(exp);
            lotRepo.save(nl);
        } else if (lot.getStatus() != LotStatus.Active) {
            throw new DomainException("Lot " + l.lot() + " is " + lot.getStatus() + " and cannot receive stock.");
        }
    }

    private void lotOut(Run r, InventoryOrg org, ItemCtx ic, String lotNo) {
        if (lotNo.isEmpty()) return;
        Lot lot = lotRepo.findByOrgIdAndItemIdAndLotNumber(org.getId(), ic.item().getId(), lotNo)
                .orElseThrow(() -> new DomainException("Lot " + lotNo + " does not exist."));
        if (lot.getStatus() != LotStatus.Active) throw new DomainException("Lot " + lotNo + " is " + lot.getStatus() + ".");
        if (lot.getExpiryDate() != null && lot.getExpiryDate().isBefore(r.date())) {
            throw new DomainException("Lot " + lotNo + " expired on " + lot.getExpiryDate() + ".");
        }
    }

    private LocalDate lotExpiry(long orgId, long itemId, String lotNo) {
        if (lotNo.isEmpty()) return null;
        return lotRepo.findByOrgIdAndItemIdAndLotNumber(orgId, itemId, lotNo).map(Lot::getExpiryDate).orElse(null);
    }

    private void stock(InventoryOrg org, SubInventory sub, Long loc, ItemCtx ic, String lot, BigDecimal qty) {
        if (!sub.isQuantityTracked()) return;
        long locId = loc == null ? 0L : loc;
        OnHandBalance bal = onHandRepo.lockKey(org.getId(), ic.item().getId(), sub.getId(), locId, lot).orElseGet(() -> {
            OnHandBalance nb = new OnHandBalance();
            nb.setOrgId(org.getId());
            nb.setItemId(ic.item().getId());
            nb.setSubInventoryId(sub.getId());
            nb.setLocatorId(locId);
            nb.setLotNumber(lot);
            nb.setQuantity(BigDecimal.ZERO);
            return nb;
        });
        BigDecimal now = bal.getQuantity().add(qty);
        if (now.compareTo(BigDecimal.ZERO) < 0 && !org.isAllowNegativeStock()) {
            throw new DomainException("Insufficient on-hand for " + ic.item().getCode() + " in " + sub.getCode()
                    + (lot.isEmpty() ? "" : " lot " + lot) + ": short by " + now.negate().stripTrailingZeros().toPlainString() + ".");
        }
        bal.setQuantity(now);
        onHandRepo.save(bal);
    }

    private static List<String> serialList(ItemCtx ic, List<String> serials, BigDecimal qty, boolean pureIssue) {
        List<String> list = serials == null ? List.of() : serials.stream().map(s -> s == null ? "" : s.trim()).toList();
        SerialControl control = ic.io().getSerialControl();
        if (!(control == SerialControl.AtReceipt || (control == SerialControl.AtIssue && pureIssue))) {
            if (!list.isEmpty()) throw new DomainException("Serial numbers are not accepted for item " + ic.item().getCode() + " in this transaction.");
            return list;
        }
        if (qty.stripTrailingZeros().scale() > 0) throw new DomainException("Serial-controlled items need a whole quantity.");
        int n = qty.intValue();
        if (list.size() != n) throw new DomainException("Item " + ic.item().getCode() + " needs exactly " + n + " serial number(s); " + list.size() + " given.");
        Set<String> seen = new HashSet<>();
        for (String s : list) {
            if (s.isEmpty() || s.length() > 80 || !seen.add(s)) {
                throw new DomainException("Serial numbers must be unique, non-blank and up to 80 characters.");
            }
        }
        return list;
    }

    private void serials(Run r, ItemCtx ic, List<String> sers, String mode, InventoryOrg org, SubInventory sub, Long loc,
                         InventoryOrg toOrg, SubInventory toSub, Long toLoc, Set<String> allowed, MaterialTransaction... legs) {
        Map<String, SerialNumber> existing = new HashMap<>();
        serialRepo.findByItemIdAndSerialIn(ic.item().getId(), sers).forEach(s -> existing.put(s.getSerial(), s));
        String lot = legs[0].getLotNumber();
        for (String s : sers) {
            SerialNumber e = existing.get(s);
            if ("in".equals(mode)) {
                if (e != null && e.getStatus() != SerialStatus.Issued) throw new DomainException("Serial " + s + " already exists.");
                if (e == null) {
                    e = new SerialNumber();
                    e.setItemId(ic.item().getId());
                    e.setSerial(s);
                }
                e.setStatus(SerialStatus.InStock);
                e.setOrgId(org.getId());
                e.setSubInventoryId(sub.getId());
                e.setLocatorId(loc);
                e.setLotNumber(lot);
            } else if ("recv".equals(mode)) {
                if (e == null || e.getStatus() != SerialStatus.InTransit || allowed == null || !allowed.contains(s)) {
                    throw new DomainException("Serial " + s + " is not in transit on this shipment.");
                }
                e.setStatus(SerialStatus.InStock);
                e.setOrgId(org.getId());
                e.setSubInventoryId(sub.getId());
                e.setLocatorId(loc);
                e.setLotNumber(lot);
            } else if (e == null && ic.io().getSerialControl() == SerialControl.AtIssue && "out".equals(mode)) {
                e = new SerialNumber();
                e.setItemId(ic.item().getId());
                e.setSerial(s);
                e.setStatus(SerialStatus.Issued);
                e.setLotNumber(lot);
            } else {
                if (e == null || e.getStatus() != SerialStatus.InStock || !Objects.equals(e.getOrgId(), org.getId())
                        || !Objects.equals(e.getSubInventoryId(), sub.getId()) || !Objects.equals(e.getLocatorId(), loc)) {
                    throw new DomainException("Serial " + s + " is not in stock at this location.");
                }
                switch (mode) {
                    case "out" -> { e.setStatus(SerialStatus.Issued); e.setOrgId(null); e.setSubInventoryId(null); e.setLocatorId(null); }
                    case "ship" -> { e.setStatus(SerialStatus.InTransit); e.setOrgId(null); e.setSubInventoryId(null); e.setLocatorId(null); }
                    default -> { e.setOrgId(toOrg.getId()); e.setSubInventoryId(toSub.getId()); e.setLocatorId(toLoc); }
                }
            }
            e.setLastTransactionId(legs[legs.length - 1].getId());
            serialRepo.save(e);
            for (MaterialTransaction leg : legs) {
                matSerRepo.save(new MaterialTransactionSerial(leg.getId(), s));
            }
        }
    }

    private MaterialTransaction row(Run r, InventoryOrg org, ItemCtx ic, SubInventory sub, Long loc, String lot,
                                    BigDecimal qty, BigDecimal entered, BigDecimal unit, BigDecimal newAvg) {
        TxnRequest q = r.q;
        MaterialTransaction row = new MaterialTransaction();
        row.setOrgId(org.getId());
        row.setItemId(ic.item().getId());
        row.setTransactionTypeId(r.type.getId());
        row.setAction(r.type.getAction());
        row.setTransactionDate(r.date());
        row.setInvPeriodId(periodId(r, org));
        row.setSubInventoryId(sub.getId());
        row.setLocatorId(loc);
        row.setLotNumber(lot.isEmpty() ? null : lot);
        row.setQuantity(qty);
        row.setTransactionUomId(q.uomId() != null ? q.uomId() : ic.item().getPrimaryUomId());
        row.setTransactionQuantity(entered);
        row.setUnitCost(unit);
        row.setNewAverageCost(newAvg);
        row.setSourceType(q.sourceType() != null ? q.sourceType() : r.type.getSourceType());
        row.setSourceId(q.sourceId());
        row.setSourceLineId(q.sourceLineId());
        row.setReasonId(q.reasonId());
        row.setDistributionAccountId(q.distributionAccountId());
        row.setReference(q.reference());
        matTxnRepo.save(row);
        r.rows.add(row);
        return row;
    }

    private long periodId(Run r, InventoryOrg org) {
        Long cached = r.periods.get(org.getId());
        if (cached != null) return cached;
        long ap = ledgerPeriod(org.getLedgerId(), r.date());
        InvPeriod ip = invPeriodRepo.findByOrgIdAndPeriodId(org.getId(), ap).orElse(null);
        if (ip == null || ip.getStatus() != InvPeriodStatus.Open) {
            throw new DomainException("The inventory period for " + r.date() + " is not open in organisation " + org.getCode() + ".");
        }
        r.periods.put(org.getId(), ip.getId());
        return ip.getId();
    }

    private long ledgerPeriod(long ledgerId, LocalDate date) {
        Ledger ledger = ledgerRepo.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        return accPeriodRepo.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .map(AccountingPeriod::getId)
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
    }

    private static long invAccount(InventoryOrg org, SubInventory sub) {
        Long acc = sub.getInventoryAccountId() != null ? sub.getInventoryAccountId() : org.getInventoryAccountId();
        if (acc == null) throw new DomainException("No inventory account for sub-inventory " + sub.getCode() + " or organisation " + org.getCode() + ".");
        return acc;
    }

    private static long offsetAccount(Run r, InventoryOrg org) {
        if (r.q.distributionAccountId() != null) return r.q.distributionAccountId();
        if (r.type.getCode().startsWith("MISC_")) throw new DomainException("A distribution account is required for miscellaneous transactions.");
        Long acc = switch (r.type.getSourceType()) {
            case "PO" -> org.getReceivingAccountId();
            case "SO" -> org.getCogsAccountId();
            default -> null;
        };
        if (acc == null) acc = org.getAdjustmentAccountId();
        if (acc == null) throw new DomainException("No offset account is configured for organisation " + org.getCode() + ".");
        return acc;
    }

    private static void line(Run r, long ledgerId, long acct, BigDecimal signed) {
        if (signed.compareTo(BigDecimal.ZERO) == 0) return;
        r.post.computeIfAbsent(ledgerId, k -> new LinkedHashMap<>()).merge(acct, signed, BigDecimal::add);
    }

    private static void entry(Run r, long ledgerId, long dr, long cr, BigDecimal amt) {
        if (amt.compareTo(BigDecimal.ZERO) < 0) {
            long tmp = dr; dr = cr; cr = tmp;
            amt = amt.negate();
        }
        line(r, ledgerId, dr, amt);
        line(r, ledgerId, cr, amt.negate());
    }

    private void postJournals(Run r) {
        Map<Long, Long> ledgerOf = new HashMap<>();
        r.rows.forEach(x -> ledgerOf.put(x.getId(), r.orgs.get(x.getOrgId()).getLedgerId()));
        for (var e : r.post.entrySet()) {
            long ledgerId = e.getKey();
            var lines = e.getValue().entrySet().stream()
                    .filter(a -> a.getValue().compareTo(BigDecimal.ZERO) != 0)
                    .toList();
            if (lines.isEmpty()) continue;
            BigDecimal sum = lines.stream().map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.compareTo(BigDecimal.ZERO) != 0) throw new DomainException("The inventory journal does not balance.");
            Ledger ledger = ledgerRepo.findById(ledgerId).orElseThrow();
            long period = ledgerPeriod(ledgerId, r.date());
            List<JournalService.JournalLineInput> jLines = lines.stream().map(a -> {
                BigDecimal v = a.getValue();
                return new JournalService.JournalLineInput(a.getKey(),
                        v.compareTo(BigDecimal.ZERO) > 0 ? v : BigDecimal.ZERO,
                        v.compareTo(BigDecimal.ZERO) < 0 ? v.negate() : BigDecimal.ZERO);
            }).toList();
            JournalService.JournalInput input = new JournalService.JournalInput(
                    ledgerId, "Inventory " + r.type.getCode(), r.q.reference(),
                    JournalSources.INVENTORY, r.type.getAction().name(), period, r.date(),
                    ledger.getCurrency(), null, null, false, jLines,
                    "INV", r.type.getCode() + ":" + r.rows.getFirst().getId());
            Journal j = journals.createAndPost(input);
            for (MaterialTransaction row : r.rows) {
                if (Objects.equals(ledgerOf.get(row.getId()), ledgerId)) row.setGlJournalId(j.getId());
            }
        }
    }
}
