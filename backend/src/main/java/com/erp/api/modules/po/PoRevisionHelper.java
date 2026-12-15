package com.erp.api.modules.po;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class PoRevisionHelper {
    private final PurchaseOrderRepository pos;
    private final PoLineRepository lines;
    private final PoDistributionRepository dists;
    private final PoRevisionRepository revs;
    private final ObjectMapper om;

    public PoRevisionHelper(
            PurchaseOrderRepository pos,
            PoLineRepository lines,
            PoDistributionRepository dists,
            PoRevisionRepository revs,
            ObjectMapper om
    ) {
        this.pos = pos;
        this.lines = lines;
        this.dists = dists;
        this.revs = revs;
        this.om = om;
    }

    public String snapshotJson(long poId) {
        PurchaseOrder po = pos.findById(poId).orElseThrow();
        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(poId);
        List<Long> lIds = poLines.stream().map(PoLine::getId).toList();
        Map<Long, List<PoDistribution>> byLine = new HashMap<>();
        if (!lIds.isEmpty()) {
            for (PoDistribution d : dists.findByPoLineIdInOrderByIdAsc(lIds)) {
                byLine.computeIfAbsent(d.getPoLineId(), k -> new ArrayList<>()).add(d);
            }
        }
        List<Map<String, Object>> lineDtos = new ArrayList<>();
        for (PoLine l : poLines) {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("lineNumber", l.getLineNumber());
            lm.put("itemId", l.getItemId());
            lm.put("description", l.getDescription());
            lm.put("uomId", l.getUomId());
            lm.put("quantity", l.getQuantity());
            lm.put("unitPrice", l.getUnitPrice());
            lm.put("amount", l.getAmount());
            lm.put("taxCode", l.getTaxCode());
            lm.put("taxAmount", l.getTaxAmount());
            lm.put("needByDate", l.getNeedByDate());
            lm.put("routing", l.getRouting().name());
            lm.put("status", l.getStatus().name());
            lm.put("distributions", byLine.getOrDefault(l.getId(), List.of()));
            lineDtos.add(lm);
        }

        Map<String, Object> poMap = new LinkedHashMap<>();
        poMap.put("number", po.getNumber());
        poMap.put("revision", po.getRevision());
        poMap.put("supplierId", po.getSupplierId());
        poMap.put("supplierSiteId", po.getSupplierSiteId());
        poMap.put("currency", po.getCurrency());
        poMap.put("rate", po.getRate());
        poMap.put("paymentTermId", po.getPaymentTermId());
        poMap.put("description", po.getDescription());
        poMap.put("terms", po.getTerms());
        poMap.put("subtotal", po.getSubtotal());
        poMap.put("taxTotal", po.getTaxTotal());
        poMap.put("total", po.getTotal());
        poMap.put("amountLimit", po.getAmountLimit());
        poMap.put("agreementEndDate", po.getAgreementEndDate());

        try {
            return om.writeValueAsString(Map.of("po", poMap, "lines", lineDtos));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to snapshot PO", ex);
        }
    }

    public void recordRevision(long poId, int revision, String reason) {
        if (revs.findByPoIdAndRevision(poId, revision).isPresent()) return;
        PoRevision r = new PoRevision();
        r.setPoId(poId);
        r.setRevision(revision);
        r.setSnapshotJson(snapshotJson(poId));
        r.setChangeReason(reason);
        revs.save(r);
    }
}
