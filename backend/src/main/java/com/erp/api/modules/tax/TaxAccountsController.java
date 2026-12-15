package com.erp.api.modules.tax;

import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/tax/codes/{id}/ledger-accounts")
public class TaxAccountsController {
    private final TaxCodeRepository codes;
    private final TaxCodeAccountRepository repo;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;

    public TaxAccountsController(
            TaxCodeRepository codes,
            TaxCodeAccountRepository repo,
            LedgerRepository ledgers,
            CodeCombinationRepository combos
    ) {
        this.codes = codes;
        this.repo = repo;
        this.ledgers = ledgers;
        this.combos = combos;
    }

    public record TaxLedgerAccountInput(Long inputAccountId, Long outputAccountId, Long whtPayableAccountId) {}
    public record TaxLedgerAccountDto(long ledgerId, String ledgerName, Long coaId, Long inputAccountId, Long outputAccountId, Long whtPayableAccountId) {}

    @GetMapping({"", "/"})
    @RequirePermission(TaxPerm.VIEW)
    public List<TaxLedgerAccountDto> list(@PathVariable long id) {
        if (!codes.existsById(id)) throw new NotFoundException();
        Map<Long, TaxCodeAccount> byLedger = new HashMap<>();
        repo.findByTaxCodeId(id).forEach(a -> byLedger.put(a.getLedgerId(), a));
        return ledgers.findAllByOrderByIdAsc().stream()
                .sorted(Comparator.comparing(Ledger::getName))
                .map(l -> {
                    TaxCodeAccount a = byLedger.get(l.getId());
                    return new TaxLedgerAccountDto(l.getId(), l.getName(), l.getCoaId(),
                            a == null ? null : a.getInputAccountId(),
                            a == null ? null : a.getOutputAccountId(),
                            a == null ? null : a.getWhtPayableAccountId());
                })
                .toList();
    }

    @PutMapping("/{ledgerId}")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<Void> save(@PathVariable long id, @PathVariable long ledgerId, @RequestBody TaxLedgerAccountInput i) {
        if (!codes.existsById(id)) throw new NotFoundException();
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        Set<Long> ids = new HashSet<>();
        if (i.inputAccountId() != null) ids.add(i.inputAccountId());
        if (i.outputAccountId() != null) ids.add(i.outputAccountId());
        if (i.whtPayableAccountId() != null) ids.add(i.whtPayableAccountId());

        if (!ids.isEmpty()) {
            long validCount = combos.findByIdIn(ids).stream()
                    .filter(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()) && c.isEnabled())
                    .count();
            if (validCount != ids.size()) {
                throw new DomainException("Each account must be an enabled account of ledger " + ledger.getName() + "'s chart of accounts.");
            }
        }

        TaxCodeAccount row = repo.findByTaxCodeIdAndLedgerId(id, ledgerId).orElse(null);
        if (ids.isEmpty()) {
            if (row != null) repo.delete(row);
        } else {
            if (row == null) {
                row = new TaxCodeAccount();
                row.setTaxCodeId(id);
                row.setLedgerId(ledgerId);
            }
            row.setInputAccountId(i.inputAccountId());
            row.setOutputAccountId(i.outputAccountId());
            row.setWhtPayableAccountId(i.whtPayableAccountId());
            repo.save(row);
        }
        return ResponseEntity.noContent().build();
    }
}
