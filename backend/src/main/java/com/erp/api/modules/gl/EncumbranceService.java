package com.erp.api.modules.gl;

import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class EncumbranceService {
    private final EncumbranceEntryRepository encRepo;
    private final BudgetControlRepository controlsRepo;
    private final FundsCheckService funds;
    private final PeriodGate gate;
    private final GlBalanceService balances;
    private final AccountingPeriodRepository periodsRepo;

    public EncumbranceService(
            EncumbranceEntryRepository encRepo,
            BudgetControlRepository controlsRepo,
            FundsCheckService funds,
            PeriodGate gate,
            GlBalanceService balances,
            AccountingPeriodRepository periodsRepo
    ) {
        this.encRepo = encRepo;
        this.controlsRepo = controlsRepo;
        this.funds = funds;
        this.gate = gate;
        this.balances = balances;
        this.periodsRepo = periodsRepo;
    }

    public record EncLine(String lineRef, long codeCombinationId, BigDecimal amount) {}
    private record Remaining(long ledgerId, String lineRef, long ccid, long periodId, BigDecimal amount) {}

    @Transactional
    public FundsCheckService.FundsResult reserve(long ledgerId, String docType, long docId, LocalDate date, List<EncLine> lines) {
        if (lines == null || lines.isEmpty() || lines.stream().anyMatch(l -> l.amount() == null || l.amount().compareTo(BigDecimal.ZERO) <= 0)) {
            throw new DomainException("Reservation lines need a positive amount.");
        }
        gate.ensureOpen(ledgerId, date);
        AccountingPeriod period = funds.periodFor(ledgerId, date);

        List<Long> lockIds = funds.resolve(ledgerId, lines.stream().map(EncLine::codeCombinationId).toList())
                .values().stream().filter(Objects::nonNull).map(BudgetControl::getId).distinct().sorted().toList();
        if (!lockIds.isEmpty()) controlsRepo.findLockedByIdInOrderByIdAsc(lockIds);

        List<Map.Entry<Long, BigDecimal>> reqLines = lines.stream()
                .map(l -> Map.entry(l.codeCombinationId(), l.amount()))
                .toList();
        FundsCheckService.FundsResult check = funds.check(ledgerId, date, reqLines);
        if ("Fail".equals(check.result())) {
            String msg = String.join("; ", check.lines().stream()
                    .filter(l -> !l.passed() && l.controlType() == BudgetControlType.Absolute)
                    .map(l -> String.format("%s (requested %,.2f, available %,.2f)", l.code(), l.requested(), l.available()))
                    .toList());
            throw new DomainException("Budget exceeded for: " + msg);
        }

        for (EncLine l : lines) {
            post(ledgerId, docType, docId, l.lineRef(), l.codeCombinationId(), period.getId(), l.amount(), EncumbranceType.Reserve);
        }
        return check;
    }

    @Transactional
    public void relieve(String docType, long docId, String lineRef, long ccid, BigDecimal amount, LocalDate date) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("Relief amount must be positive.");
        }
        encRepo.findLockedByDocument(docType, docId);
        List<Remaining> rem = remaining(docType, docId).stream()
                .filter(r -> r.lineRef().equals(lineRef) && r.ccid() == ccid)
                .toList();
        BigDecimal total = rem.stream().map(Remaining::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(total) > 0) {
            throw new DomainException(String.format("Cannot relieve %,.2f: only %,.2f is reserved for %s %d line %s.",
                    amount, total, docType, docId, lineRef));
        }
        for (long lid : rem.stream().map(Remaining::ledgerId).distinct().toList()) {
            gate.ensureOpen(lid, date);
        }
        BigDecimal left = amount;
        for (Remaining r : rem) {
            BigDecimal take = left.min(r.amount());
            post(r.ledgerId(), docType, docId, lineRef, ccid, r.periodId(), take.negate(), EncumbranceType.Relieve);
            left = left.subtract(take);
            if (left.compareTo(BigDecimal.ZERO) == 0) break;
        }
    }

    @Transactional
    public void release(String docType, long docId, LocalDate date) {
        encRepo.findLockedByDocument(docType, docId);
        List<Remaining> rem = remaining(docType, docId);
        for (long lid : rem.stream().map(Remaining::ledgerId).distinct().toList()) {
            gate.ensureOpen(lid, date);
        }
        for (Remaining r : rem) {
            post(r.ledgerId(), docType, docId, r.lineRef(), r.ccid(), r.periodId(), r.amount().negate(), EncumbranceType.Release);
        }
    }

    private List<Remaining> remaining(String docType, long docId) {
        List<EncumbranceEntry> rows = encRepo.findByDocumentTypeAndDocumentIdOrderByIdAsc(docType, docId);
        record Key(long ledgerId, String lineRef, long ccid, long periodId) {}
        Map<Key, BigDecimal> sums = new LinkedHashMap<>();
        Set<Long> pIds = new HashSet<>();
        for (EncumbranceEntry e : rows) {
            sums.merge(new Key(e.getLedgerId(), e.getLineRef(), e.getCodeCombinationId(), e.getPeriodId()), e.getAmount(), BigDecimal::add);
            pIds.add(e.getPeriodId());
        }
        Map<Long, LocalDate> starts = new HashMap<>();
        if (!pIds.isEmpty()) periodsRepo.findAllById(pIds).forEach(p -> starts.put(p.getId(), p.getStartDate()));

        return sums.entrySet().stream()
                .filter(e -> e.getValue().compareTo(BigDecimal.ZERO) > 0)
                .map(e -> new Remaining(e.getKey().ledgerId(), e.getKey().lineRef(), e.getKey().ccid(), e.getKey().periodId(), e.getValue()))
                .sorted(Comparator.comparing(r -> starts.getOrDefault(r.periodId(), LocalDate.MIN)))
                .toList();
    }

    private void post(long ledgerId, String docType, long docId, String lineRef, long ccid, long periodId, BigDecimal signed, EncumbranceType type) {
        EncumbranceEntry entry = new EncumbranceEntry();
        entry.setLedgerId(ledgerId);
        entry.setDocumentType(docType);
        entry.setDocumentId(docId);
        entry.setLineRef(lineRef);
        entry.setCodeCombinationId(ccid);
        entry.setPeriodId(periodId);
        entry.setAmount(signed);
        entry.setEntryType(type);
        encRepo.save(entry);
        balances.add(ledgerId, ccid, periodId, BalanceType.Encumbrance, 0L, signed.max(BigDecimal.ZERO), signed.negate().max(BigDecimal.ZERO));
    }
}
