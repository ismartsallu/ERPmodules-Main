package com.erp.api.modules.tax;

import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.Ledger;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class TaxAccounts {
    private static final String WHERE = "Tax > Tax accounts by ledger";

    private final TaxCodeAccountRepository repo;
    private final CodeCombinationRepository combos;

    public TaxAccounts(TaxCodeAccountRepository repo, CodeCombinationRepository combos) {
        this.repo = repo;
        this.combos = combos;
    }

    public long resolve(TaxCode tc, Ledger ledger, TaxAccountKind kind) {
        TaxCodeAccount own = repo.findByTaxCodeIdAndLedgerId(tc.getId(), ledger.getId()).orElse(null);
        String name = switch (kind) {
            case Input -> "input VAT";
            case Output -> "output VAT";
            case WhtPayable -> "WHT payable";
        };
        Long mine = pick(own, kind);
        if (mine != null) return mine;
        Long dflt = switch (kind) {
            case Input -> tc.getInputAccountId();
            case Output -> tc.getOutputAccountId();
            case WhtPayable -> tc.getWhtPayableAccountId();
        };
        if (dflt == null) {
            throw new DomainException("Tax code " + tc.getCode() + " has no " + name + " account for ledger " + ledger.getName() + ". Set it in " + WHERE + ".");
        }
        boolean matchesChart = combos.findById(dflt)
                .map(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()))
                .orElse(false);
        if (!matchesChart) {
            throw new DomainException("The " + name + " account of tax code " + tc.getCode()
                    + " belongs to another chart of accounts than ledger " + ledger.getName()
                    + ". Set the " + name + " account for this ledger in " + WHERE + ".");
        }
        return dflt;
    }

    private static Long pick(TaxCodeAccount a, TaxAccountKind k) {
        if (a == null) return null;
        return switch (k) {
            case Input -> a.getInputAccountId();
            case Output -> a.getOutputAccountId();
            case WhtPayable -> a.getWhtPayableAccountId();
        };
    }
}
