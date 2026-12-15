package com.erp.api.modules.ap;

import com.erp.api.modules.po.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class ApMatchingService {
    private static final Set<String> SYSTEM_CODES = Set.of(
            ApRules.QTY_ORDERED, ApRules.QTY_RECEIVED, ApRules.PRICE, ApRules.AMOUNT, ApRules.SUPPLIER_HOLD, ApRules.TAX);

    private final PurchaseOrderRepository pos;
    private final PoLineRepository poLines;
    private final PoDistributionRepository poDists;
    private final ApInvoiceRepository invoices;
    private final ApInvoiceLineRepository invLines;
    private final ApHoldRepository holds;

    public ApMatchingService(
            PurchaseOrderRepository pos,
            PoLineRepository poLines,
            PoDistributionRepository poDists,
            ApInvoiceRepository invoices,
            ApInvoiceLineRepository invLines,
            ApHoldRepository holds
    ) {
        this.pos = pos;
        this.poLines = poLines;
        this.poDists = poDists;
        this.invoices = invoices;
        this.invLines = invLines;
        this.holds = holds;
    }

    public List<Map<String, Object>> candidates(long supplierId, String poNumber, Collection<Long> visibleOus) {
        if (visibleOus == null || visibleOus.isEmpty()) return List.of();
        Set<Long> ouSet = new HashSet<>(visibleOus);
        String needle = poNumber == null ? "" : poNumber.trim().toUpperCase(Locale.ROOT);

        List<PurchaseOrder> matchedPos = pos.findByStatusIn(List.of(PoStatus.Approved, PoStatus.Closed)).stream()
                .filter(p -> p.getSupplierId() == supplierId
                        && p.getType() == PoType.Standard
                        && ouSet.contains(p.getOperatingUnitId())
                        && (needle.isEmpty() || p.getNumber().toUpperCase(Locale.ROOT).contains(needle)))
                .sorted(Comparator.comparing(PurchaseOrder::getNumber))
                .toList();
        if (matchedPos.isEmpty()) return List.of();

        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        for (PurchaseOrder p : matchedPos) poMap.put(p.getId(), p);
        List<PoLine> lines = poLines.findByPoIdInOrderByPoIdAscLineNumberAsc(poMap.keySet());
        List<Long> plIds = lines.stream().map(PoLine::getId).toList();
        if (plIds.isEmpty()) return List.of();

        Map<Long, List<PoDistribution>> distsByLine = new HashMap<>();
        for (PoDistribution d : poDists.findByPoLineIdInOrderByIdAsc(plIds)) {
            distsByLine.computeIfAbsent(d.getPoLineId(), k -> new ArrayList<>()).add(d);
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (PoLine l : lines) {
            if (l.getStatus() == PoLineStatus.Cancelled) continue;
            PurchaseOrder po = poMap.get(l.getPoId());
            List<PoDistribution> ds = distsByLine.getOrDefault(l.getId(), List.of());
            boolean threeWay = l.getItemId() != null;
            BigDecimal baseQty = threeWay ? l.getQuantityDelivered() : l.getQuantity();
            BigDecimal avail = baseQty.subtract(l.getQuantityBilled());
            if (avail.compareTo(BigDecimal.ZERO) <= 0 && l.getQuantity().subtract(l.getQuantityBilled()).compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (avail.compareTo(BigDecimal.ZERO) < 0) avail = BigDecimal.ZERO;
            PoDistribution firstDist = ds.isEmpty() ? null : ds.get(0);

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("poId", po.getId());
            m.put("poNumber", po.getNumber());
            m.put("poLineId", l.getId());
            m.put("poDistributionId", firstDist == null ? null : firstDist.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("description", l.getDescription());
            m.put("uomId", l.getUomId());
            m.put("unitPrice", l.getUnitPrice());
            m.put("taxCode", l.getTaxCode());
            m.put("orderedQuantity", l.getQuantity());
            m.put("deliveredQuantity", l.getQuantityDelivered());
            m.put("billedQuantity", l.getQuantityBilled());
            m.put("availableQuantity", avail);
            m.put("matchBasis", threeWay ? MatchBasis.ThreeWay.name() : MatchBasis.TwoWay.name());
            m.put("chargeAccountId", firstDist == null ? null : firstDist.getChargeAccountId());
            m.put("operatingUnitId", po.getOperatingUnitId());
            m.put("currency", po.getCurrency());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public void evaluateHolds(ApInvoice inv, List<ApInvoiceLine> lines, Supplier sup, ApSetup setup) {
        List<ApHold> existing = holds.findByInvoiceIdOrderByIdAsc(inv.getId());
        Set<String> releasedKeys = new HashSet<>();
        List<ApHold> openSystem = new ArrayList<>();
        for (ApHold h : existing) {
            if (SYSTEM_CODES.contains(h.getHoldCode())) {
                if (h.getStatus() == HoldStatus.Released) {
                    releasedKeys.add(holdKey(h.getLineId(), h.getHoldCode()));
                } else {
                    openSystem.add(h);
                }
            }
        }

        List<ApHold> desired = new ArrayList<>();
        if (sup.isOnHold()) {
            ApHold h = new ApHold();
            h.setInvoiceId(inv.getId());
            h.setHoldCode(ApRules.SUPPLIER_HOLD);
            h.setReason("Supplier is on hold" + (sup.getHoldReason() == null ? "" : ": " + sup.getHoldReason()));
            desired.add(h);
        }

        List<Long> poLineIds = lines.stream().map(ApInvoiceLine::getPoLineId).filter(Objects::nonNull).distinct().toList();
        if (!poLineIds.isEmpty()) {
            Map<Long, PoLine> plMap = new HashMap<>();
            poLines.findAllById(poLineIds).forEach(pl -> plMap.put(pl.getId(), pl));
            Map<Long, PoDistribution> distMap = new HashMap<>();
            List<Long> distIds = lines.stream().map(ApInvoiceLine::getPoDistributionId).filter(Objects::nonNull).distinct().toList();
            if (!distIds.isEmpty()) poDists.findAllById(distIds).forEach(d -> distMap.put(d.getId(), d));

            BigDecimal qtyTolPct = setup.getQtyTolerancePercent().divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
            BigDecimal priceTolPct = setup.getPriceTolerancePercent().divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);

            for (ApInvoiceLine l : lines) {
                if (l.getPoLineId() == null || l.getQuantity() == null || l.getQuantity().compareTo(BigDecimal.ZERO) <= 0) continue;
                PoLine pl = plMap.get(l.getPoLineId());
                if (pl == null) continue;
                PoDistribution pd = l.getPoDistributionId() == null ? null : distMap.get(l.getPoDistributionId());

                BigDecimal billed = pd != null ? pd.getQuantityBilled() : pl.getQuantityBilled();
                BigDecimal ordered = pd != null ? pd.getQuantity() : pl.getQuantity();
                BigDecimal delivered = pd != null ? pd.getQuantityDelivered() : pl.getQuantityDelivered();
                BigDecimal newBilled = billed.add(l.getQuantity());
                BigDecimal maxOrdered = ordered.multiply(BigDecimal.ONE.add(qtyTolPct));

                if (newBilled.compareTo(maxOrdered) > 0) {
                    desired.add(lineHold(inv.getId(), l.getId(), ApRules.QTY_ORDERED,
                            "Line " + l.getLineNumber() + ": billed quantity " + newBilled + " exceeds ordered " + ordered + "."));
                }

                if (l.getMatchBasis() == MatchBasis.ThreeWay) {
                    BigDecimal maxReceived = delivered.multiply(BigDecimal.ONE.add(qtyTolPct));
                    if (newBilled.compareTo(maxReceived) > 0) {
                        desired.add(lineHold(inv.getId(), l.getId(), ApRules.QTY_RECEIVED,
                                "Line " + l.getLineNumber() + ": billed quantity " + newBilled + " exceeds delivered " + delivered + "."));
                    }
                }

                if (l.getUnitPrice() != null && pl.getUnitPrice().compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal diff = l.getUnitPrice().subtract(pl.getUnitPrice());
                    if (diff.compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal maxUnitPrice = pl.getUnitPrice().multiply(BigDecimal.ONE.add(priceTolPct));
                        if (l.getUnitPrice().compareTo(maxUnitPrice) > 0) {
                            desired.add(lineHold(inv.getId(), l.getId(), ApRules.PRICE,
                                    "Line " + l.getLineNumber() + ": unit price " + l.getUnitPrice() + " exceeds PO price " + pl.getUnitPrice() + "."));
                        }
                        BigDecimal fnVar = ApRules.round2(diff.multiply(l.getQuantity()).multiply(inv.getRate()));
                        if (fnVar.compareTo(setup.getAmountToleranceAbs()) > 0) {
                            desired.add(lineHold(inv.getId(), l.getId(), ApRules.AMOUNT,
                                    "Line " + l.getLineNumber() + ": price variance " + fnVar + " exceeds limit " + setup.getAmountToleranceAbs() + "."));
                        }
                    }
                }
            }
        }

        // Remove open system holds that are no longer applicable
        Set<String> desiredKeys = new HashSet<>();
        for (ApHold d : desired) desiredKeys.add(holdKey(d.getLineId(), d.getHoldCode()));
        for (ApHold oh : openSystem) {
            if (!desiredKeys.contains(holdKey(oh.getLineId(), oh.getHoldCode()))) {
                holds.delete(oh);
            }
        }

        Set<String> alreadyOpen = new HashSet<>();
        for (ApHold oh : openSystem) {
            if (desiredKeys.contains(holdKey(oh.getLineId(), oh.getHoldCode()))) {
                alreadyOpen.add(holdKey(oh.getLineId(), oh.getHoldCode()));
            }
        }

        for (ApHold d : desired) {
            String key = holdKey(d.getLineId(), d.getHoldCode());
            if (!releasedKeys.contains(key) && !alreadyOpen.contains(key)) {
                holds.save(d);
            }
        }

        inv.setHasOpenHolds(holds.existsByInvoiceIdAndStatus(inv.getId(), HoldStatus.Open));
    }

    @Transactional
    public void applyBilled(ApInvoice inv, List<ApInvoiceLine> lines, int sign) {
        if (sign == 0) return;
        for (ApInvoiceLine l : lines) {
            if (l.getPoLineId() == null || l.getQuantity() == null) continue;
            BigDecimal qty = l.getQuantity().multiply(BigDecimal.valueOf(sign));
            if (inv.getType() == ApInvoiceType.CreditMemo || inv.getType() == ApInvoiceType.DebitMemo) {
                qty = qty.negate();
            }
            PoLine pl = poLines.findById(l.getPoLineId()).orElseThrow(() -> new DomainException("PO line not found."));
            pl.setQuantityBilled(pl.getQuantityBilled().add(qty));
            poLines.save(pl);
            if (l.getPoDistributionId() != null) {
                PoDistribution pd = poDists.findById(l.getPoDistributionId()).orElse(null);
                if (pd != null) {
                    pd.setQuantityBilled(pd.getQuantityBilled().add(qty));
                    poDists.save(pd);
                }
            }
        }
    }

    private static ApHold lineHold(long invoiceId, Long lineId, String code, String reason) {
        ApHold h = new ApHold();
        h.setInvoiceId(invoiceId);
        h.setLineId(lineId);
        h.setHoldCode(code);
        h.setReason(reason.length() > 400 ? reason.substring(0, 400) : reason);
        h.setStatus(HoldStatus.Open);
        return h;
    }

    private static String holdKey(Long lineId, String code) {
        return (lineId == null ? "0" : lineId) + ":" + code;
    }
}
