package com.erp.api.modules.gl;

import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class BudgetEntryService {
    private final BudgetVersionRepository versions;
    private final BudgetEntryRepository entries;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final AccountingPeriodRepository periods;
    private final GlBalanceService balances;

    public BudgetEntryService(
            BudgetVersionRepository versions,
            BudgetEntryRepository entries,
            LedgerRepository ledgers,
            CodeCombinationRepository combos,
            AccountingPeriodRepository periods,
            GlBalanceService balances
    ) {
        this.versions = versions;
        this.entries = entries;
        this.ledgers = ledgers;
        this.combos = combos;
        this.periods = periods;
        this.balances = balances;
    }

    public record EntryItem(long codeCombinationId, long periodId, BigDecimal amount, String note) {}

    @Transactional
    public int addEntries(long versionId, List<EntryItem> rawItems) {
        BudgetVersion v = versions.findById(versionId).orElseThrow(() -> new DomainException("Budget version not found."));
        if (v.getStatus() == BudgetStatus.Frozen) throw new DomainException("Budget version is frozen.");
        Ledger ledger = ledgers.findById(v.getLedgerId()).orElseThrow(() -> new DomainException("Ledger not found."));

        List<EntryItem> items = rawItems.stream()
                .filter(i -> i.amount() != null && i.amount().compareTo(BigDecimal.ZERO) != 0)
                .toList();
        if (items.isEmpty()) return 0;

        Set<Long> ccIds = new LinkedHashSet<>();
        Set<Long> pIds = new LinkedHashSet<>();
        for (EntryItem i : items) {
            ccIds.add(i.codeCombinationId());
            pIds.add(i.periodId());
        }

        Map<Long, CodeCombination> ccMap = new HashMap<>();
        combos.findByIdIn(ccIds).forEach(c -> ccMap.put(c.getId(), c));
        for (long id : ccIds) {
            CodeCombination cc = ccMap.get(id);
            if (cc == null || !Objects.equals(cc.getCoaId(), ledger.getCoaId())) {
                throw new DomainException("Account " + id + " does not belong to the ledger's chart of accounts.");
            }
            if (!cc.isAllowBudgeting() || !cc.isEnabled()) {
                throw new DomainException("Account " + cc.getCode() + " does not allow budgeting.");
            }
        }

        Map<Long, AccountingPeriod> pMap = new HashMap<>();
        periods.findAllById(pIds).forEach(p -> pMap.put(p.getId(), p));
        for (long id : pIds) {
            AccountingPeriod p = pMap.get(id);
            if (p == null || p.getCalendarId() != ledger.getCalendarId() || p.getFiscalYear() != v.getFiscalYear()) {
                throw new DomainException("Period " + id + " is not in fiscal year " + v.getFiscalYear() + " of the ledger's calendar.");
            }
        }

        for (EntryItem i : items) {
            BudgetEntry e = new BudgetEntry();
            e.setVersionId(versionId);
            e.setCodeCombinationId(i.codeCombinationId());
            e.setPeriodId(i.periodId());
            e.setAmount(i.amount());
            e.setNote(i.note());
            entries.save(e);

            BigDecimal dr = i.amount().max(BigDecimal.ZERO);
            BigDecimal cr = i.amount().negate().max(BigDecimal.ZERO);
            balances.add(v.getLedgerId(), i.codeCombinationId(), i.periodId(), BalanceType.Budget, versionId, dr, cr);
        }
        return items.size();
    }
}
