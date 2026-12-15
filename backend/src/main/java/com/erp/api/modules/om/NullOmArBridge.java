package com.erp.api.modules.om;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

@Component
public class NullOmArBridge implements OmArBridge {
    @Override public Optional<CustomerInfo> findCustomer(long id) { return Optional.empty(); }
    @Override public List<CustomerInfo> searchCustomers(String q) { return List.of(); }
    @Override public Map<Long, CustomerInfo> customerMap(Collection<Long> ids) { return Map.of(); }
    @Override public List<CustomerSiteInfo> customerSites(long customerId) { return List.of(); }
    @Override public Map<Long, CustomerSiteInfo> siteMap(Collection<Long> ids) { return Map.of(); }
    @Override public boolean creditCheckEnabled(long operatingUnitId) { return true; }
    @Override public BigDecimal openArBalance(long customerId) { return BigDecimal.ZERO; }
    @Override public InvoiceSummary createAndCompleteInvoice(InvoiceRequest req) {
        throw new DomainException("AR module is not available for invoicing.");
    }
    @Override public Map<Long, InvoiceSummary> invoicesByIds(Collection<Long> ids) { return Map.of(); }
    @Override public List<InvoiceSummary> rmaCreditMemos(long rmaOrderId) { return List.of(); }
}
