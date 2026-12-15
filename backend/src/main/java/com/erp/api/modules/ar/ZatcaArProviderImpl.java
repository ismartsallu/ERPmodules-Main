package com.erp.api.modules.ar;

import com.erp.api.modules.zatca.ZatcaArProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@Primary
public class ZatcaArProviderImpl implements ZatcaArProvider {
    private final ArTransactionRepository txns;
    private final ArTransactionLineRepository linesRepo;
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;

    public ZatcaArProviderImpl(
            ArTransactionRepository txns,
            ArTransactionLineRepository linesRepo,
            CustomerRepository customers,
            CustomerSiteRepository sites
    ) {
        this.txns = txns;
        this.linesRepo = linesRepo;
        this.customers = customers;
        this.sites = sites;
    }

    @Override
    public Optional<ArTxnInfo> loadTransaction(long transactionId) {
        ArTransaction t = txns.findById(transactionId).orElse(null);
        if (t == null) return Optional.empty();
        Customer cust = customers.findById(t.getCustomerId()).orElse(null);
        CustomerSite site = sites.findById(t.getBillToSiteId()).orElse(null);
        String refNum = t.getReferenceTransactionId() == null ? null
                : txns.findById(t.getReferenceTransactionId()).map(ArTransaction::getNumber).orElse(null);

        List<ArLineInfo> lines = linesRepo.findByTransactionIdOrderByLineNumberAsc(t.getId()).stream()
                .map(l -> new ArLineInfo(
                        l.getLineNumber(), l.getDescription(), l.getQuantity(), l.getUomCode(),
                        l.getUnitPrice(), l.getAmount(), l.getTaxCode(), l.getTaxRate(), l.getTaxAmount()
                )).toList();

        return Optional.of(new ArTxnInfo(
                t.getId(), t.getNumber(), t.getOperatingUnitId(), t.getTransactionDate(),
                t.getCompletedAt(), t.getTxnClass().name(), t.getZatcaKind(), t.getCurrency(),
                t.getRate(), t.getCreditReason(), t.getSupplyDate(), refNum,
                cust == null ? "" : cust.getName(),
                cust == null ? null : cust.getNameAr(),
                cust == null ? null : cust.getVatNumber(),
                cust == null ? null : cust.getCrNumber(),
                cust == null ? null : cust.getNationalId(),
                site == null ? "" : site.getAddressLine1(),
                site == null ? null : site.getBuildingNumber(),
                site == null ? null : site.getAdditionalNumber(),
                site == null ? null : site.getDistrict(),
                site == null ? "" : site.getCity(),
                site == null ? null : site.getPostalCode(),
                site == null ? "SA" : site.getCountryCode(),
                lines
        ));
    }

    @Override
    public Optional<ArTxnSummary> loadSummary(long transactionId) {
        return txns.findById(transactionId).map(ZatcaArProviderImpl::toSummary);
    }

    @Override
    public Map<Long, ArTxnSummary> loadSummaries(List<Long> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) return Map.of();
        Map<Long, ArTxnSummary> out = new HashMap<>();
        txns.findByIdIn(transactionIds).forEach(t -> out.put(t.getId(), toSummary(t)));
        return out;
    }

    private static ArTxnSummary toSummary(ArTransaction t) {
        return new ArTxnSummary(t.getId(), t.getNumber(), t.getOperatingUnitId(),
                t.getTxnClass().name(), t.getTransactionDate(), t.getAmount(), t.getCurrency());
    }
}
