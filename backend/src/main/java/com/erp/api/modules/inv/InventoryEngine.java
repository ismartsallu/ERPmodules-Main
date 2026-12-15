package com.erp.api.modules.inv;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface InventoryEngine {
    record TxnLotInput(String lotNumber, LocalDate expiryDate, BigDecimal quantity) {}

    record TxnRequest(
            long orgId, String transactionTypeCode, LocalDate transactionDate, long itemId,
            BigDecimal quantity, Long uomId, long subInventoryId, Long locatorId,
            List<TxnLotInput> lots, List<String> serials,
            Long transferOrgId, Long transferSubInventoryId, Long transferLocatorId,
            BigDecimal unitCost, Long distributionAccountId, Long reasonId, String reference,
            String sourceType, Long sourceId, Long sourceLineId, String shipmentNumber) {
        public TxnRequest(long orgId, String transactionTypeCode, LocalDate transactionDate, long itemId,
                          BigDecimal quantity, Long uomId, long subInventoryId, Long locatorId) {
            this(orgId, transactionTypeCode, transactionDate, itemId, quantity, uomId, subInventoryId, locatorId,
                    null, null, null, null, null, null, null, null, null, null, null, null, null);
        }
    }

    List<MaterialTransaction> process(TxnRequest request);
}
