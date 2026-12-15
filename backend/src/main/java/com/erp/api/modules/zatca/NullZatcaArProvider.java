package com.erp.api.modules.zatca;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class NullZatcaArProvider implements ZatcaArProvider {
    @Override
    public Optional<ArTxnInfo> loadTransaction(long transactionId) {
        return Optional.empty();
    }

    @Override
    public Optional<ArTxnSummary> loadSummary(long transactionId) {
        return Optional.empty();
    }

    @Override
    public Map<Long, ArTxnSummary> loadSummaries(List<Long> transactionIds) {
        return Map.of();
    }
}
