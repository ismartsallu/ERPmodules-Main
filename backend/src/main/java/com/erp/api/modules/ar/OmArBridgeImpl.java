package com.erp.api.modules.ar;

import com.erp.api.modules.om.OmArBridge;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@Primary
public class OmArBridgeImpl implements OmArBridge {
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final ArSetupRepository setups;
    private final ArTransactionRepository txns;
    private final ArOpenService openSvc;
    private final ArTransactionService txnSvc;

    public OmArBridgeImpl(
            CustomerRepository customers,
            CustomerSiteRepository sites,
            ArSetupRepository setups,
            ArTransactionRepository txns,
            ArOpenService openSvc,
            ArTransactionService txnSvc
    ) {
        this.customers = customers;
        this.sites = sites;
        this.setups = setups;
        this.txns = txns;
        this.openSvc = openSvc;
        this.txnSvc = txnSvc;
    }

    @Override
    public Optional<CustomerInfo> findCustomer(long id) {
        return customers.findById(id).map(OmArBridgeImpl::toCustomerInfo);
    }

    @Override
    public List<CustomerInfo> searchCustomers(String q) {
        String s = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return customers.findByIsActiveTrueOrderByNameAsc().stream()
                .filter(c -> s.isEmpty() || c.getName().toLowerCase(Locale.ROOT).contains(s)
                        || c.getNumber().toLowerCase(Locale.ROOT).contains(s))
                .limit(50)
                .map(OmArBridgeImpl::toCustomerInfo)
                .toList();
    }

    @Override
    public Map<Long, CustomerInfo> customerMap(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        Map<Long, CustomerInfo> map = new HashMap<>();
        customers.findAllById(ids).forEach(c -> map.put(c.getId(), toCustomerInfo(c)));
        return map;
    }

    @Override
    public List<CustomerSiteInfo> customerSites(long customerId) {
        return sites.findByCustomerIdAndIsActiveTrueOrderByCodeAsc(customerId).stream()
                .map(OmArBridgeImpl::toSiteInfo)
                .toList();
    }

    @Override
    public Map<Long, CustomerSiteInfo> siteMap(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        Map<Long, CustomerSiteInfo> map = new HashMap<>();
        sites.findByIdIn(ids).forEach(s -> map.put(s.getId(), toSiteInfo(s)));
        return map;
    }

    @Override
    public boolean creditCheckEnabled(long operatingUnitId) {
        return setups.findByOperatingUnitId(operatingUnitId)
                .map(ArSetup::isCreditCheckEnabled)
                .orElse(true);
    }

    @Override
    public BigDecimal openArBalance(long customerId) {
        return openSvc.openBalanceAllOus(customerId);
    }

    @Override
    public InvoiceSummary createAndCompleteInvoice(InvoiceRequest req) {
        ArTransactionClass cls = ArTransactionClass.valueOf(req.transactionClass());
        List<ArTransactionService.ArTransactionLineInput> lines = req.lines().stream()
                .map(l -> {
                    BigDecimal discAmt = BigDecimal.ZERO;
                    if (l.discountPercent() != null && l.discountPercent().compareTo(BigDecimal.ZERO) > 0) {
                        discAmt = ArRules.round2(l.quantity().multiply(l.unitPrice())
                                .multiply(l.discountPercent())
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
                    }
                    return new ArTransactionService.ArTransactionLineInput(
                            ArLineType.valueOf(l.lineType()), l.itemId(), l.description(),
                            l.quantity(), l.uomCode(), l.unitPrice(), l.taxCode(),
                            l.revenueAccountId(), discAmt, l.sourceLineId()
                    );
                }).toList();

        ArTransaction t = txnSvc.createAndComplete(new ArTransactionService.ArTransactionInput(
                cls, req.operatingUnitId(), req.customerId(), req.billToSiteId(), req.shipToSiteId(),
                req.transactionDate(), null, req.supplyDate(), req.currency(), req.rate(),
                req.paymentTermId(), null, req.referenceTransactionId(), req.reason(),
                req.customerPo(), req.description(), lines, req.source(), req.sourceId()
        ), true);
        return toInvoiceSummary(t);
    }

    @Override
    public Map<Long, InvoiceSummary> invoicesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        Map<Long, InvoiceSummary> map = new HashMap<>();
        txns.findByIdIn(ids).forEach(t -> map.put(t.getId(), toInvoiceSummary(t)));
        return map;
    }

    @Override
    public List<InvoiceSummary> rmaCreditMemos(long rmaOrderId) {
        return txns.findBySourceAndSourceIdOrderByIdAsc("RMA", rmaOrderId).stream()
                .map(OmArBridgeImpl::toInvoiceSummary)
                .toList();
    }

    private static CustomerInfo toCustomerInfo(Customer c) {
        return new CustomerInfo(
                c.getId(), c.getNumber(), c.getName(), c.getNameAr(), c.getCurrency(),
                c.getDefaultPriceListId(), c.getPaymentTermId(), c.getDefaultTaxCode(),
                c.isCreditHold(), c.getCreditHoldReason(), c.getCreditLimit(),
                c.isActive(), c.getVatNumber()
        );
    }

    private static CustomerSiteInfo toSiteInfo(CustomerSite s) {
        return new CustomerSiteInfo(
                s.getId(), s.getCustomerId(), s.getCode(), s.getName(), s.getOperatingUnitId(),
                s.getAddressLine1(), s.getDistrict(), s.getCity(), s.getPostalCode(),
                s.getCountryCode(), s.isBillTo(), s.isShipTo(), s.isPrimary(), s.isActive()
        );
    }

    private static InvoiceSummary toInvoiceSummary(ArTransaction t) {
        return new InvoiceSummary(t.getId(), t.getNumber(), t.getStatus().name(), t.getAmount(), t.getReferenceTransactionId());
    }
}
