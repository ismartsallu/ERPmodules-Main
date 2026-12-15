package com.erp.api.modules.inv;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Component
public class NullInvPoBridge implements InvPoBridge {
    @Override public boolean supplierExists(long supplierId) { return false; }
    @Override public List<OpenPoRow> openPoDeliveries(Collection<Long> orgIds) { return List.of(); }
    @Override public List<OpenReqRow> openReqDeliveries(long orgId, Long subInventoryId, Collection<Long> itemIds) { return List.of(); }
    @Override public List<OpenReqRow> openApprovedRequisitions(Collection<Long> orgIds) { return List.of(); }
    @Override public Optional<BigDecimal> latestPoUnitPrice(long itemId) { return Optional.empty(); }
    @Override public List<PoOrderedLine> orderedPoLines(Collection<Long> orgIds, Instant from, Instant to) { return List.of(); }
    @Override public Map<Long, BigDecimal> latestPoPrices(Collection<Long> itemIds) { return Map.of(); }
    @Override public SupplyDoc createRequisition(long operatingUnitId, String type, String description, List<ReqLineSpec> lines) {
        throw new DomainException("Purchasing module is not available.");
    }
    @Override public Map<Long, String> requisitionNumbers(Collection<Long> ids) { return Map.of(); }
}
