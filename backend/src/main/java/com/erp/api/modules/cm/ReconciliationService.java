package com.erp.api.modules.cm;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.AccountingPeriod;
import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ReconciliationService {
    private static final int WINDOW_DAYS = 7;

    private final BankRepository banks;
    private final BankAccountRepository bankAccts;
    private final BankStatementRepository statements;
    private final BankStatementLineRepository stmtLines;
    private final CodeCombinationRepository combos;
    private final LedgerRepository ledgers;
    private final JournalRepository journals;
    private final CmService cmSvc;
    private final JournalService journalSvc;
    private final AccessService access;
    private final CmSubledgerBridge bridge;
    private final EntityManager em;

    public ReconciliationService(
            BankRepository banks,
            BankAccountRepository bankAccts,
            BankStatementRepository statements,
            BankStatementLineRepository stmtLines,
            CodeCombinationRepository combos,
            LedgerRepository ledgers,
            JournalRepository journals,
            CmService cmSvc,
            JournalService journalSvc,
            AccessService access,
            CmSubledgerBridge bridge,
            EntityManager em
    ) {
        this.banks = banks;
        this.bankAccts = bankAccts;
        this.statements = statements;
        this.stmtLines = stmtLines;
        this.combos = combos;
        this.ledgers = ledgers;
        this.journals = journals;
        this.cmSvc = cmSvc;
        this.journalSvc = journalSvc;
        this.access = access;
        this.bridge = bridge;
        this.em = em;
    }

    public record PaymentCandidate(long id, String number, LocalDate paymentDate, BigDecimal amount,
                                   String chequeNumber, String method, int daysApart, boolean referenceMatch) {}

    public record ReceiptCandidate(long id, String number, LocalDate receiptDate, BigDecimal amount,
                                   String reference, String method, int daysApart, boolean referenceMatch) {}

    public record JournalCandidate(long id, String number, String source, LocalDate accountingDate,
                                   String description, BigDecimal amount, int daysApart, boolean referenceMatch) {}

    public List<PaymentCandidate> paymentCandidates(long statementId, long lineId) {
        BankStatement st = statements.findById(statementId).orElseThrow(() -> new DomainException("Statement not found."));
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, acct.getLegalEntityId());
        BankStatementLine line = stmtLines.findById(lineId)
                .filter(l -> l.getStatementId() == statementId)
                .orElseThrow(() -> new DomainException("Statement line not found."));

        if (line.getAmount().compareTo(BigDecimal.ZERO) >= 0) return List.of();
        BigDecimal needed = line.getAmount().abs();
        String hay = ((line.getReference() == null ? "" : line.getReference()) + " " + (line.getDescription() == null ? "" : line.getDescription()))
                .toUpperCase(Locale.ROOT);

        List<CmSubledgerBridge.UnreconciledPayment> pays = bridge.createdPayments(acct.getId());
        List<PaymentCandidate> out = new ArrayList<>();
        for (CmSubledgerBridge.UnreconciledPayment p : pays) {
            if (p.cleared() || p.amount().compareTo(needed) != 0) continue;
            int days = (int) Math.abs(ChronoUnit.DAYS.between(p.paymentDate(), line.getTransactionDate()));
            if (days > WINDOW_DAYS) continue;
            if (stmtLines.existsBySourceTypeAndSourceId("AP_PAYMENT", p.id())) continue;
            boolean refMatch = containsToken(hay, p.number()) || containsToken(hay, p.chequeNumber());
            out.add(new PaymentCandidate(p.id(), p.number(), p.paymentDate(), p.amount(), p.chequeNumber(), p.method(), days, refMatch));
        }
        out.sort(Comparator.comparing(PaymentCandidate::referenceMatch).reversed()
                .thenComparingInt(PaymentCandidate::daysApart)
                .thenComparingLong(PaymentCandidate::id));
        return out;
    }

    public List<ReceiptCandidate> receiptCandidates(long statementId, long lineId) {
        BankStatement st = statements.findById(statementId).orElseThrow(() -> new DomainException("Statement not found."));
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, acct.getLegalEntityId());
        BankStatementLine line = stmtLines.findById(lineId)
                .filter(l -> l.getStatementId() == statementId)
                .orElseThrow(() -> new DomainException("Statement line not found."));

        if (line.getAmount().compareTo(BigDecimal.ZERO) <= 0) return List.of();
        BigDecimal needed = line.getAmount();
        LocalDate from = line.getTransactionDate().minusDays(WINDOW_DAYS);
        LocalDate to = line.getTransactionDate().plusDays(WINDOW_DAYS);
        String hay = ((line.getReference() == null ? "" : line.getReference()) + " " + (line.getDescription() == null ? "" : line.getDescription()))
                .toUpperCase(Locale.ROOT);

        List<CmSubledgerBridge.ConfirmedReceipt> recs = bridge.confirmedReceipts(acct.getId(), from, to);
        List<ReceiptCandidate> out = new ArrayList<>();
        for (CmSubledgerBridge.ConfirmedReceipt r : recs) {
            if (r.amount().compareTo(needed) != 0) continue;
            if (stmtLines.existsBySourceTypeAndSourceId("AR_RECEIPT", r.id())) continue;
            int days = (int) Math.abs(ChronoUnit.DAYS.between(r.receiptDate(), line.getTransactionDate()));
            boolean refMatch = containsToken(hay, r.number()) || containsToken(hay, r.reference());
            out.add(new ReceiptCandidate(r.id(), r.number(), r.receiptDate(), r.amount(), r.reference(), r.method(), days, refMatch));
        }
        out.sort(Comparator.comparing(ReceiptCandidate::referenceMatch).reversed()
                .thenComparingInt(ReceiptCandidate::daysApart)
                .thenComparingLong(ReceiptCandidate::id));
        return out;
    }

    @SuppressWarnings("unchecked")
    public List<JournalCandidate> journalCandidates(long statementId, long lineId) {
        BankStatement st = statements.findById(statementId).orElseThrow(() -> new DomainException("Statement not found."));
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, acct.getLegalEntityId());
        BankStatementLine line = stmtLines.findById(lineId)
                .filter(l -> l.getStatementId() == statementId)
                .orElseThrow(() -> new DomainException("Statement line not found."));

        LocalDate from = line.getTransactionDate().minusDays(WINDOW_DAYS);
        LocalDate to = line.getTransactionDate().plusDays(WINDOW_DAYS);
        List<Object[]> rows = em.createQuery(
                "SELECT j, l FROM Journal j JOIN JournalLine l ON l.journalId = j.id " +
                "WHERE j.status = :posted AND l.codeCombinationId = :cashId " +
                "AND j.accountingDate BETWEEN :from AND :to")
                .setParameter("posted", JournalStatus.Posted)
                .setParameter("cashId", acct.getCashAccountId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();

        // Group net movement per journal on the bank's cash account
        Map<Long, Journal> jMap = new LinkedHashMap<>();
        Map<Long, BigDecimal> jNet = new LinkedHashMap<>();
        for (Object[] r : rows) {
            Journal j = (Journal) r[0];
            JournalLine jl = (JournalLine) r[1];
            jMap.put(j.getId(), j);
            BigDecimal net = jl.getAccountedDr().subtract(jl.getAccountedCr());
            jNet.merge(j.getId(), net, BigDecimal::add);
        }

        Set<Long> arJournalIds = bridge.receiptJournalIds();
        String hay = ((line.getReference() == null ? "" : line.getReference()) + " " + (line.getDescription() == null ? "" : line.getDescription()))
                .toUpperCase(Locale.ROOT);

        List<JournalCandidate> out = new ArrayList<>();
        for (Map.Entry<Long, Journal> e : jMap.entrySet()) {
            long jid = e.getKey();
            Journal j = e.getValue();
            if ("AP".equals(j.getSourceModule()) || CmService.SOURCE_MODULE.equals(j.getSourceModule()) && line.getGlJournalId() != null && line.getGlJournalId() == jid) {
                continue;
            }
            if (arJournalIds.contains(jid)) continue;
            BigDecimal net = jNet.get(jid);
            if (net.compareTo(line.getAmount()) != 0) continue;
            if (stmtLines.existsBySourceTypeAndSourceId("GL_JOURNAL", jid)) continue;

            int days = (int) Math.abs(ChronoUnit.DAYS.between(j.getAccountingDate(), line.getTransactionDate()));
            boolean refMatch = containsToken(hay, j.getNumber()) || containsToken(hay, j.getSourceReference());
            out.add(new JournalCandidate(jid, j.getNumber(), j.getSourceCode(), j.getAccountingDate(),
                    j.getDescription(), net, days, refMatch));
        }
        out.sort(Comparator.comparing(JournalCandidate::referenceMatch).reversed()
                .thenComparingInt(JournalCandidate::daysApart)
                .thenComparingLong(JournalCandidate::id));
        return out;
    }

    @Transactional
    public BankStatementLine reconcile(long lineId, String sourceType, long sourceId) {
        BankStatementLine line = stmtLines.findById(lineId).orElseThrow(() -> new DomainException("Statement line not found."));
        BankStatement st = statements.findById(line.getStatementId()).orElseThrow();
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.RECONCILE, ScopeType.LegalEntity, acct.getLegalEntityId());

        if (line.getStatus() != StatementLineStatus.Unreconciled) {
            throw new DomainException("Only unreconciled lines can be matched.");
        }
        String type = sourceType == null ? "" : sourceType.trim().toUpperCase(Locale.ROOT);
        if (stmtLines.existsBySourceTypeAndSourceId(type, sourceId)) {
            throw new DomainException("This " + type + " has already been reconciled to another statement line.");
        }

        if ("AP_PAYMENT".equals(type)) {
            CmSubledgerBridge.UnreconciledPayment pay = bridge.findPayment(sourceId)
                    .orElseThrow(() -> new DomainException("Payment not found."));
            if (pay.bankAccountId() != acct.getId()) throw new DomainException("Payment belongs to a different bank account.");
            if (pay.cleared()) throw new DomainException("Payment is already cleared.");
            if (line.getAmount().negate().compareTo(pay.amount()) != 0) {
                throw new DomainException("Payment amount does not match statement line.");
            }
            bridge.markPaymentCleared(sourceId, line.getTransactionDate());
        } else if ("AR_RECEIPT".equals(type)) {
            CmSubledgerBridge.ConfirmedReceipt rec = bridge.findConfirmedReceipt(sourceId)
                    .orElseThrow(() -> new DomainException("Receipt not found."));
            if (rec.bankAccountId() != acct.getId()) throw new DomainException("Receipt belongs to a different bank account.");
            if (line.getAmount().compareTo(rec.amount()) != 0) {
                throw new DomainException("Receipt amount does not match statement line.");
            }
        } else if ("GL_JOURNAL".equals(type)) {
            Journal j = journals.findById(sourceId).orElseThrow(() -> new DomainException("Journal not found."));
            if (j.getStatus() != JournalStatus.Posted) throw new DomainException("Journal is not posted.");
            BigDecimal net = cashMovementForJournal(j.getId(), acct.getCashAccountId());
            if (net.compareTo(line.getAmount()) != 0) {
                throw new DomainException("Journal cash movement (" + net + ") does not match statement line (" + line.getAmount() + ").");
            }
        } else {
            throw new DomainException("Unsupported sourceType: " + sourceType);
        }

        line.setStatus(StatementLineStatus.Reconciled);
        line.setSourceType(type);
        line.setSourceId(sourceId);
        stmtLines.save(line);
        refreshStatementStatus(st);
        return line;
    }

    @Transactional
    public BankStatementLine unreconcile(long lineId) {
        BankStatementLine line = stmtLines.findById(lineId).orElseThrow(() -> new DomainException("Statement line not found."));
        BankStatement st = statements.findById(line.getStatementId()).orElseThrow();
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.RECONCILE, ScopeType.LegalEntity, acct.getLegalEntityId());

        if (line.getStatus() == StatementLineStatus.Unreconciled) {
            throw new DomainException("Statement line is already unreconciled.");
        }
        if ("AP_PAYMENT".equals(line.getSourceType()) && line.getSourceId() != null) {
            bridge.markPaymentUncleared(line.getSourceId());
        } else if (line.getStatus() == StatementLineStatus.External && line.getGlJournalId() != null) {
            Journal j = journals.findById(line.getGlJournalId()).orElse(null);
            if (j != null && j.getReversedJournalId() == null) {
                Ledger ledger = cmSvc.ledgerFor(acct.getLegalEntityId(), acct.getCashAccountId());
                LocalDate revDate = line.getTransactionDate();
                AccountingPeriod period = cmSvc.periodFor(ledger, revDate);
                journalSvc.reverse(j.getId(), period.getId(), revDate, true);
            }
        }

        line.setStatus(StatementLineStatus.Unreconciled);
        line.setSourceType(null);
        line.setSourceId(null);
        line.setGlJournalId(null);
        stmtLines.save(line);
        refreshStatementStatus(st);
        return line;
    }

    @Transactional
    public BankStatementLine external(long lineId, long offsetAccountId, String description) {
        BankStatementLine line = stmtLines.findById(lineId).orElseThrow(() -> new DomainException("Statement line not found."));
        BankStatement st = statements.findById(line.getStatementId()).orElseThrow();
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.RECONCILE, ScopeType.LegalEntity, acct.getLegalEntityId());

        if (line.getStatus() != StatementLineStatus.Unreconciled) {
            throw new DomainException("Only unreconciled lines can be posted as external.");
        }
        String desc = description == null ? "" : description.trim();
        if (desc.isEmpty()) throw new DomainException("Description is required.");

        Ledger ledger = cmSvc.ledgerFor(acct.getLegalEntityId(), acct.getCashAccountId());
        CodeCombination offset = combos.findById(offsetAccountId)
                .filter(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()) && c.isEnabled() && c.isAllowPosting())
                .orElseThrow(() -> new DomainException("Offset account is not a postable account in this ledger."));
        AccountingPeriod period = cmSvc.periodFor(ledger, line.getTransactionDate());

        BigDecimal abs = line.getAmount().abs();
        boolean deposit = line.getAmount().compareTo(BigDecimal.ZERO) > 0;
        long drAcct = deposit ? acct.getCashAccountId() : offset.getId();
        long crAcct = deposit ? offset.getId() : acct.getCashAccountId();
        String ref = st.getStatementNumber() + "#" + line.getLineNumber();

        Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                ledger.getId(), "Bank statement external: " + ref, desc,
                JournalSources.MANUAL, null, period.getId(), line.getTransactionDate(), ledger.getCurrency(), null, null, false,
                List.of(
                        new JournalService.JournalLineInput(drAcct, abs, BigDecimal.ZERO, desc, ref),
                        new JournalService.JournalLineInput(crAcct, BigDecimal.ZERO, abs, desc, ref)
                ),
                CmService.SOURCE_MODULE, ref
        ));

        line.setStatus(StatementLineStatus.External);
        line.setGlJournalId(j.getId());
        stmtLines.save(line);
        refreshStatementStatus(st);
        return line;
    }

    @Transactional
    public Map<String, Integer> autoReconcile(long statementId) {
        BankStatement st = statements.findById(statementId).orElseThrow(() -> new DomainException("Statement not found."));
        BankAccount acct = bankAccts.findById(st.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.RECONCILE, ScopeType.LegalEntity, acct.getLegalEntityId());

        List<BankStatementLine> lines = stmtLines.findByStatementIdOrderByLineNumberAsc(statementId);
        int matched = 0;
        for (BankStatementLine l : lines) {
            if (l.getStatus() != StatementLineStatus.Unreconciled) continue;
            if (l.getAmount().compareTo(BigDecimal.ZERO) < 0) {
                List<PaymentCandidate> cands = paymentCandidates(statementId, l.getId());
                List<PaymentCandidate> refMatches = cands.stream().filter(PaymentCandidate::referenceMatch).toList();
                if (refMatches.size() == 1) {
                    reconcile(l.getId(), "AP_PAYMENT", refMatches.get(0).id());
                    matched++;
                    continue;
                }
                if (cands.size() == 1) {
                    reconcile(l.getId(), "AP_PAYMENT", cands.get(0).id());
                    matched++;
                    continue;
                }
            } else if (l.getAmount().compareTo(BigDecimal.ZERO) > 0) {
                List<ReceiptCandidate> rcands = receiptCandidates(statementId, l.getId());
                List<ReceiptCandidate> refMatches = rcands.stream().filter(ReceiptCandidate::referenceMatch).toList();
                if (refMatches.size() == 1) {
                    reconcile(l.getId(), "AR_RECEIPT", refMatches.get(0).id());
                    matched++;
                    continue;
                }
                if (rcands.size() == 1) {
                    reconcile(l.getId(), "AR_RECEIPT", rcands.get(0).id());
                    matched++;
                    continue;
                }
            }
            List<JournalCandidate> jcands = journalCandidates(statementId, l.getId());
            List<JournalCandidate> jRefs = jcands.stream().filter(JournalCandidate::referenceMatch).toList();
            if (jRefs.size() == 1) {
                reconcile(l.getId(), "GL_JOURNAL", jRefs.get(0).id());
                matched++;
            } else if (jcands.size() == 1) {
                reconcile(l.getId(), "GL_JOURNAL", jcands.get(0).id());
                matched++;
            }
        }
        int remaining = (int) stmtLines.findByStatementIdOrderByLineNumberAsc(statementId).stream()
                .filter(l -> l.getStatus() == StatementLineStatus.Unreconciled).count();
        return Map.of("matched", matched, "unmatched", remaining);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> cashPosition(long legalEntityId, LocalDate asOfDate) {
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, legalEntityId);
        LocalDate asOf = asOfDate == null ? LocalDate.now() : asOfDate;

        List<BankAccount> accts = bankAccts.findByLegalEntityIdOrderByNameAsc(legalEntityId);
        if (accts.isEmpty()) {
            return Map.of("legalEntityId", legalEntityId, "asOf", asOf, "accounts", List.of());
        }

        Map<Long, String> bNames = new HashMap<>();
        banks.findAll().forEach(b -> bNames.put(b.getId(), b.getName()));

        Set<Long> cashCcIds = new HashSet<>();
        List<Long> acctIds = new ArrayList<>();
        for (BankAccount a : accts) {
            cashCcIds.add(a.getCashAccountId());
            acctIds.add(a.getId());
        }
        Map<Long, String> ccCodes = new HashMap<>();
        combos.findByIdIn(cashCcIds).forEach(c -> ccCodes.put(c.getId(), c.getCode()));

        Map<Long, BigDecimal> glBalances = new HashMap<>();
        List<Object[]> balRows = em.createQuery(
                "SELECT l.codeCombinationId, COALESCE(SUM(l.accountedDr - l.accountedCr), 0) " +
                "FROM JournalLine l JOIN Journal j ON j.id = l.journalId " +
                "WHERE l.codeCombinationId IN :ccIds AND j.status = :posted AND j.accountingDate <= :asOf " +
                "GROUP BY l.codeCombinationId")
                .setParameter("ccIds", cashCcIds)
                .setParameter("posted", JournalStatus.Posted)
                .setParameter("asOf", asOf)
                .getResultList();
        for (Object[] r : balRows) {
            glBalances.put(((Number) r[0]).longValue(), (BigDecimal) r[1]);
        }

        Map<Long, BigDecimal[]> unrec = bridge.unreconciledPaymentStats(acctIds, asOf);

        List<Map<String, Object>> out = new ArrayList<>();
        for (BankAccount a : accts) {
            BigDecimal glBal = glBalances.getOrDefault(a.getCashAccountId(), BigDecimal.ZERO);
            BigDecimal[] payStats = unrec.get(a.getId());
            int payCount = payStats == null ? 0 : payStats[0].intValue();
            BigDecimal payAmt = payStats == null ? BigDecimal.ZERO : payStats[1];

            BankStatement last = statements.findByBankAccountIdOrderByStatementDateDescIdDesc(a.getId()).stream()
                    .filter(s -> !s.getStatementDate().isAfter(asOf))
                    .findFirst().orElse(null);

            BigDecimal lastClosing = last == null ? null : last.getClosingBalance();
            BigDecimal diff = lastClosing == null ? null : lastClosing.subtract(glBal);

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bankAccountId", a.getId());
            m.put("accountName", a.getName());
            m.put("bankName", bNames.getOrDefault(a.getBankId(), ""));
            m.put("currency", a.getCurrency());
            m.put("cashAccountCode", ccCodes.getOrDefault(a.getCashAccountId(), ""));
            m.put("glBalance", glBal);
            m.put("unreconciledPaymentCount", payCount);
            m.put("unreconciledPaymentAmount", payAmt);
            m.put("lastStatementDate", last == null ? null : last.getStatementDate());
            m.put("lastStatementClosing", lastClosing);
            m.put("difference", diff);
            out.add(m);
        }
        return Map.of("legalEntityId", legalEntityId, "asOf", asOf, "accounts", out);
    }

    private BigDecimal cashMovementForJournal(long journalId, long cashAccountId) {
        Object res = em.createQuery(
                "SELECT COALESCE(SUM(l.accountedDr - l.accountedCr), 0) " +
                "FROM JournalLine l WHERE l.journalId = :jid AND l.codeCombinationId = :ccId")
                .setParameter("jid", journalId)
                .setParameter("ccId", cashAccountId)
                .getSingleResult();
        return res == null ? BigDecimal.ZERO : (BigDecimal) res;
    }

    private void refreshStatementStatus(BankStatement st) {
        boolean anyOpen = stmtLines.findByStatementIdOrderByLineNumberAsc(st.getId()).stream()
                .anyMatch(l -> l.getStatus() == StatementLineStatus.Unreconciled);
        st.setStatus(anyOpen ? StatementStatus.Open : StatementStatus.Reconciled);
        statements.save(st);
    }

    private static boolean containsToken(String hay, String token) {
        if (token == null || token.isBlank()) return false;
        return hay.contains(token.trim().toUpperCase(Locale.ROOT));
    }
}
