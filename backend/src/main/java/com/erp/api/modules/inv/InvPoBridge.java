package com.erp.api.modules.inv;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public interface InvPoBridge {
    record OpenPoRow(long orgId, long itemId, long subInventoryId, BigDecimal qtyRemaining) {}
    record OpenReqRow(long orgId, long itemId, long subInventoryId, BigDecimal qtyRemaining) {}
    record PoOrderedLine(long itemId, Instant createdAt, BigDecimal quantity) {}
    record LastPoPrice(long itemId, BigDecimal price) {}
    record ReqLineSpec(long itemId, long uomId, BigDecimal quantity, BigDecimal unitPrice,
                       long destinationOrgId, Long subInventoryId, Long supplierId, Long sourceOrgId) {}
    record SupplyDoc(long id, String number) {}

    boolean supplierExists(long supplierId);
    List<OpenPoRow> openPoDeliveries(Collection<Long> orgIds);
    List<OpenReqRow> openReqDeliveries(long orgId, Long subInventoryId, Collection<Long> itemIds);
    List<OpenReqRow> openApprovedRequisitions(Collection<Long> orgIds);
    Optional<BigDecimal> latestPoUnitPrice(long itemId);
    List<PoOrderedLine> orderedPoLines(Collection<Long> orgIds, Instant from, Instant to);
    Map<Long, BigDecimal> latestPoPrices(Collection<Long> itemIds);
    SupplyDoc createRequisition(long operatingUnitId, String type, String description, List<ReqLineSpec> lines);
    Map<Long, String> requisitionNumbers(Collection<Long> ids);
}
