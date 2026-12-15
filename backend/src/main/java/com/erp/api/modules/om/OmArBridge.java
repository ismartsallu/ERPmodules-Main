package com.erp.api.modules.om;

import com.erp.api.shared.DomainException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface OmArBridge {
    record CustomerInfo(
            long id, String number, String name, String nameAr, String currency,
            Long defaultPriceListId, Long paymentTermId, String defaultTaxCode,
            boolean creditHold, String creditHoldReason, BigDecimal creditLimit,
            boolean isActive, String vatNumber
    ) {}

    record CustomerSiteInfo(
            long id, long customerId, String code, String name, long operatingUnitId,
            String addressLine1, String district, String city, String postalCode,
            String countryCode, boolean isBillTo, boolean isShipTo, boolean isPrimary, boolean isActive
    ) {}

    record InvoiceLineSpec(
            String lineType, Long itemId, String description, BigDecimal quantity,
            String uomCode, BigDecimal unitPrice, String taxCode, Long revenueAccountId,
            BigDecimal discountPercent, Long sourceLineId
    ) {}

    record InvoiceRequest(
            String transactionClass, long operatingUnitId, long customerId,
            long billToSiteId, Long shipToSiteId, LocalDate transactionDate,
            LocalDate dueDate, LocalDate supplyDate, String currency, BigDecimal rate,
            Long paymentTermId, Long referenceTransactionId, String reason,
            String customerPo, String description, List<InvoiceLineSpec> lines,
            String source, Long sourceId
    ) {}

    record InvoiceSummary(long id, String number, String status, BigDecimal amount, Long referenceTransactionId) {}

    Optional<CustomerInfo> findCustomer(long id);
    List<CustomerInfo> searchCustomers(String q);
    Map<Long, CustomerInfo> customerMap(Collection<Long> ids);
    List<CustomerSiteInfo> customerSites(long customerId);
    Map<Long, CustomerSiteInfo> siteMap(Collection<Long> ids);
    boolean creditCheckEnabled(long operatingUnitId);
    BigDecimal openArBalance(long customerId);
    InvoiceSummary createAndCompleteInvoice(InvoiceRequest req);
    Map<Long, InvoiceSummary> invoicesByIds(Collection<Long> ids);
    List<InvoiceSummary> rmaCreditMemos(long rmaOrderId);

    default OmArBridge fallback() { return this; }
}
