package com.erp.api.modules.zatca;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface ZatcaArProvider {
    record ArLineInfo(
            int lineNumber,
            String description,
            BigDecimal quantity,
            String uomCode,
            BigDecimal unitPrice,
            BigDecimal amount,
            String taxCode,
            BigDecimal taxRate,
            BigDecimal taxAmount
    ) {}

    record ArTxnInfo(
            long id,
            String number,
            long operatingUnitId,
            LocalDate transactionDate,
            Instant completedAt,
            String txnClass,
            ZatcaInvoiceKind zatcaKind,
            String currency,
            BigDecimal rate,
            String creditReason,
            LocalDate supplyDate,
            String referenceNumber,
            String customerName,
            String customerNameAr,
            String customerVatNumber,
            String customerCrNumber,
            String customerNationalId,
            String addressLine1,
            String buildingNumber,
            String additionalNumber,
            String district,
            String city,
            String postalCode,
            String countryCode,
            List<ArLineInfo> lines
    ) {}

    record ArTxnSummary(
            long id,
            String number,
            long operatingUnitId,
            String txnClass,
            LocalDate transactionDate,
            BigDecimal amount,
            String currency
    ) {}

    Optional<ArTxnInfo> loadTransaction(long transactionId);
    Optional<ArTxnSummary> loadSummary(long transactionId);
    Map<Long, ArTxnSummary> loadSummaries(List<Long> transactionIds);
}
