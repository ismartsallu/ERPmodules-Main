package com.erp.api.modules.gl;

import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.org.*;
import com.erp.api.modules.workflow.WorkflowService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class JournalService {
    public static final String DOC_TYPE = "GL_JOURNAL";

    private final JournalRepository journals;
    private final JournalLineRepository linesRepo;
    private final RecurringJournalRepository recurringRepo;
    private final RecurringJournalLineRepository recurringLinesRepo;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periodsRepo;
    private final ExchangeRateRepository ratesRepo;
    private final CodeCombinationRepository combosRepo;
    private final PeriodGate gate;
    private final NumberingService numbering;
    private final GlBalanceService balanceService;
    private final CurrentUser currentUser;
    private final WorkflowService wf;
    private final EntityManager em;
    private final boolean requireApproval;

    public JournalService(
            JournalRepository journals,
            JournalLineRepository linesRepo,
            RecurringJournalRepository recurringRepo,
            RecurringJournalLineRepository recurringLinesRepo,
            LedgerRepository ledgers,
            AccountingPeriodRepository periodsRepo,
            ExchangeRateRepository ratesRepo,
            CodeCombinationRepository combosRepo,
            PeriodGate gate,
            NumberingService numbering,
            GlBalanceService balanceService,
            CurrentUser currentUser,
            WorkflowService wf,
            EntityManager em,
            @Value("${erp.gl.require-journal-approval:false}") boolean requireApproval
    ) {
        this.journals = journals;
        this.linesRepo = linesRepo;
        this.recurringRepo = recurringRepo;
        this.recurringLinesRepo = recurringLinesRepo;
        this.ledgers = ledgers;
        this.periodsRepo = periodsRepo;
        this.ratesRepo = ratesRepo;
        this.combosRepo = combosRepo;
        this.gate = gate;
        this.numbering = numbering;
        this.balanceService = balanceService;
        this.currentUser = currentUser;
        this.wf = wf;
        this.em = em;
        this.requireApproval = requireApproval;
    }

    public record JournalLineInput(long codeCombinationId, BigDecimal enteredDr, BigDecimal enteredCr, String description, String reference) {
        public JournalLineInput(long codeCombinationId, BigDecimal enteredDr, BigDecimal enteredCr) {
            this(codeCombinationId, enteredDr, enteredCr, null, null);
        }
        public JournalLineInput(long codeCombinationId, BigDecimal enteredDr, BigDecimal enteredCr, String description) {
            this(codeCombinationId, enteredDr, enteredCr, description, null);
        }
    }

    public record JournalInput(
            long ledgerId,
            String name,
            String description,
            String sourceCode,
            String categoryCode,
            long periodId,
            LocalDate accountingDate,
            String currency,
            String rateType,
            BigDecimal rate,
            boolean autoReverse,
            List<JournalLineInput> lines,
            String sourceModule,
            String sourceReference
    ) {
        public JournalInput(
                long ledgerId, String name, String description, String sourceCode, String categoryCode,
                long periodId, LocalDate accountingDate, String currency, String rateType, BigDecimal rate,
                boolean autoReverse, List<JournalLineInput> lines
        ) {
            this(ledgerId, name, description, sourceCode, categoryCode, periodId, accountingDate, currency, rateType, rate, autoReverse, lines, null, null);
        }
    }

    public record PreparedJournal(Journal journal, List<JournalLine> lines) {}

    public PreparedJournal prepare(JournalInput i) {
        Ledger ledger = ledgers.findById(i.ledgerId()).orElseThrow(() -> new DomainException("Ledger not found."));
        Long coaId = ledger.getCoaId();
        if (coaId == null) throw new DomainException("The ledger has no chart of accounts.");
        LocalDate date = i.accountingDate();
        ensurePeriod(ledger, i.periodId(), date);

        String cur = i.currency().toUpperCase(Locale.ROOT);
        BigDecimal rate = BigDecimal.ONE;
        String rateType = null;
        if (!cur.equals(ledger.getCurrency())) {
            rateType = (i.rateType() == null || i.rateType().isBlank() ? "CORPORATE" : i.rateType()).toUpperCase(Locale.ROOT);
            if (i.rate() != null) {
                rate = i.rate();
            } else {
                String rt = rateType;
                rate = ratesRepo.findAll().stream()
                        .filter(r -> r.getFromCurrency().equals(cur) && r.getToCurrency().equals(ledger.getCurrency())
                                && r.getRateType().equals(rt) && !r.getRateDate().isAfter(date))
                        .max(Comparator.comparing(ExchangeRate::getRateDate))
                        .map(ExchangeRate::getRate)
                        .orElseThrow(() -> new DomainException("No " + rt + " exchange rate " + cur + "->" + ledger.getCurrency() + " on or before " + date + "."));
            }
        }

        List<JournalLineInput> inLines = i.lines() == null ? List.of() : i.lines();
        if (inLines.size() < 2) throw new DomainException("A journal needs at least two lines.");
        BigDecimal totalDr = BigDecimal.ZERO;
        BigDecimal totalCr = BigDecimal.ZERO;
        Set<Long> ccIds = new LinkedHashSet<>();
        for (JournalLineInput l : inLines) {
            BigDecimal dr = l.enteredDr() == null ? BigDecimal.ZERO : l.enteredDr();
            BigDecimal cr = l.enteredCr() == null ? BigDecimal.ZERO : l.enteredCr();
            if ((dr.compareTo(BigDecimal.ZERO) > 0) == (cr.compareTo(BigDecimal.ZERO) > 0)) {
                throw new DomainException("Each line must have exactly one of debit or credit greater than zero.");
            }
            totalDr = totalDr.add(dr);
            totalCr = totalCr.add(cr);
            ccIds.add(l.codeCombinationId());
        }
        if (totalDr.compareTo(totalCr) != 0) {
            throw new DomainException("Journal is not balanced: entered debits must equal entered credits.");
        }

        Map<Long, CodeCombination> accounts = new HashMap<>();
        combosRepo.findByIdIn(ccIds).forEach(c -> accounts.put(c.getId(), c));
        for (Long id : ccIds) {
            CodeCombination c = accounts.get(id);
            if (c == null || !Objects.equals(c.getCoaId(), coaId)) {
                throw new DomainException("Account " + id + " does not exist in the ledger's chart of accounts.");
            }
            if (!c.isEnabled() || !c.isAllowPosting()) {
                throw new DomainException("Account " + c.getCode() + " is disabled or does not allow posting.");
            }
        }

        List<JournalLine> built = new ArrayList<>();
        BigDecimal accDrSum = BigDecimal.ZERO;
        BigDecimal accCrSum = BigDecimal.ZERO;
        for (int n = 0; n < inLines.size(); n++) {
            JournalLineInput l = inLines.get(n);
            BigDecimal dr = l.enteredDr() == null ? BigDecimal.ZERO : l.enteredDr();
            BigDecimal cr = l.enteredCr() == null ? BigDecimal.ZERO : l.enteredCr();
            BigDecimal aDr = dr.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal aCr = cr.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            JournalLine jl = new JournalLine();
            jl.setLineNum(n + 1);
            jl.setCodeCombinationId(l.codeCombinationId());
            jl.setEnteredDr(dr);
            jl.setEnteredCr(cr);
            jl.setAccountedDr(aDr);
            jl.setAccountedCr(aCr);
            jl.setDescription(l.description());
            jl.setReference(l.reference());
            built.add(jl);
            accDrSum = accDrSum.add(aDr);
            accCrSum = accCrSum.add(aCr);
        }

        BigDecimal diff = accDrSum.subtract(accCrSum);
        if (diff.compareTo(BigDecimal.ZERO) != 0) {
            JournalLine big = built.stream()
                    .max(Comparator.comparing(x -> x.getAccountedDr().max(x.getAccountedCr())))
                    .orElseThrow();
            if (big.getAccountedDr().compareTo(BigDecimal.ZERO) > 0) big.setAccountedDr(big.getAccountedDr().subtract(diff));
            else big.setAccountedCr(big.getAccountedCr().add(diff));
        }

        Journal j = new Journal();
        j.setLedgerId(i.ledgerId());
        j.setName(i.name());
        j.setDescription(i.description());
        j.setSourceCode((i.sourceCode() == null || i.sourceCode().isBlank() ? JournalSources.MANUAL : i.sourceCode()).toUpperCase(Locale.ROOT));
        j.setCategoryCode(i.categoryCode());
        j.setPeriodId(i.periodId());
        j.setAccountingDate(date);
        j.setCurrency(cur);
        j.setRateType(rateType);
        j.setRate(rate);
        j.setAutoReverse(i.autoReverse());
        j.setSourceModule(i.sourceModule());
        j.setSourceReference(i.sourceReference());
        return new PreparedJournal(j, built);
    }

    private void ensurePeriod(Ledger ledger, long periodId, LocalDate date) {
        AccountingPeriod p = periodsRepo.findById(periodId).orElse(null);
        if (p == null || p.getCalendarId() != ledger.getCalendarId()) {
            throw new DomainException("Period does not belong to the ledger's calendar.");
        }
        if (date.isBefore(p.getStartDate()) || date.isAfter(p.getEndDate())) {
            throw new DomainException("Accounting date must fall within period " + p.getName() + ".");
        }
    }

    private Journal saveNew(Journal j, List<JournalLine> lines) {
        boolean fallbackIdNum = false;
        try {
            j.setNumber(numbering.next(DOC_TYPE, null, j.getAccountingDate()));
        } catch (DomainException ex) {
            if (ex.getMessage() != null && ex.getMessage().startsWith("No numbering sequence")) {
                j.setNumber("TMP-" + UUID.randomUUID().toString().substring(0, 8));
                fallbackIdNum = true;
            } else {
                throw ex;
            }
        }
        journals.saveAndFlush(j);
        if (fallbackIdNum) {
            j.setNumber("JV-" + j.getId());
            journals.saveAndFlush(j);
        }
        for (JournalLine l : lines) l.setJournalId(j.getId());
        linesRepo.saveAll(lines);
        return j;
    }

    @Transactional
    public Journal create(JournalInput i) {
        PreparedJournal p = prepare(i);
        return saveNew(p.journal(), p.lines());
    }

    @Transactional
    public void saveAll(List<PreparedJournal> items) {
        for (PreparedJournal p : items) saveNew(p.journal(), p.lines());
    }

    @Transactional
    public Journal update(long id, JournalInput i) {
        Journal j = journals.findById(id).orElseThrow(() -> new DomainException("Journal not found."));
        if (j.getStatus() != JournalStatus.Draft && j.getStatus() != JournalStatus.Rejected) {
            throw new DomainException("Only draft or rejected journals can be edited.");
        }
        PreparedJournal p = prepare(i);
        Journal n = p.journal();
        j.setLedgerId(n.getLedgerId());
        j.setName(n.getName());
        j.setDescription(n.getDescription());
        j.setSourceCode(n.getSourceCode());
        j.setCategoryCode(n.getCategoryCode());
        j.setPeriodId(n.getPeriodId());
        j.setAccountingDate(n.getAccountingDate());
        j.setCurrency(n.getCurrency());
        j.setRateType(n.getRateType());
        j.setRate(n.getRate());
        j.setAutoReverse(n.isAutoReverse());
        j.setSourceModule(n.getSourceModule());
        j.setSourceReference(n.getSourceReference());
        j.setStatus(JournalStatus.Draft);

        linesRepo.deleteByJournalId(id);
        linesRepo.flush();
        for (JournalLine l : p.lines()) l.setJournalId(id);
        linesRepo.saveAll(p.lines());
        return journals.save(j);
    }

    @Transactional
    public Journal submit(long id) {
        Journal j = journals.findById(id).orElseThrow(() -> new DomainException("Journal not found."));
        if (j.getStatus() != JournalStatus.Draft) throw new DomainException("Only draft journals can be submitted.");
        if (!requireApproval) {
            j.setStatus(JournalStatus.Approved);
        } else {
            BigDecimal total = linesRepo.findByJournalIdOrderByLineNumAsc(id).stream()
                    .map(JournalLine::getAccountedDr)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            wf.submit(DOC_TYPE, id, total, null, false, null);
            em.refresh(j);
            if (j.getStatus() == JournalStatus.Draft) j.setStatus(JournalStatus.PendingApproval);
        }
        return journals.save(j);
    }

    @Transactional
    public Journal post(long id) {
        Journal j = journals.findLockedById(id).orElseThrow(() -> new DomainException("Journal not found."));
        em.refresh(j);
        if (j.getStatus() != JournalStatus.Approved) throw new DomainException("Only approved journals can be posted.");
        applyPost(j);
        return journals.save(j);
    }

    @Transactional
    public Journal createAndPost(JournalInput i) {
        PreparedJournal p = prepare(i);
        Journal j = saveNew(p.journal(), p.lines());
        applyPost(j);
        return journals.save(j);
    }

    private void applyPost(Journal j) {
        Ledger ledger = ledgers.findById(j.getLedgerId()).orElseThrow(() -> new DomainException("Ledger not found."));
        gate.ensureOpen(ledger.getId(), j.getPeriodId());

        Map<Long, BigDecimal[]> sums = new TreeMap<>();
        for (JournalLine l : linesRepo.findByJournalIdOrderByLineNumAsc(j.getId())) {
            BigDecimal[] a = sums.computeIfAbsent(l.getCodeCombinationId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            a[0] = a[0].add(l.getAccountedDr());
            a[1] = a[1].add(l.getAccountedCr());
        }
        for (Map.Entry<Long, BigDecimal[]> e : sums.entrySet()) {
            balanceService.add(j.getLedgerId(), e.getKey(), j.getPeriodId(), BalanceType.Actual, 0L, e.getValue()[0], e.getValue()[1]);
        }
        j.setStatus(JournalStatus.Posted);
        j.setPostedAt(Instant.now());
        j.setPostedBy(currentUser.getId());
    }

    @Transactional
    public Journal reverse(long id, long periodId, LocalDate date, boolean post) {
        Journal o = journals.findLockedById(id).orElseThrow(() -> new DomainException("Journal not found."));
        em.refresh(o);
        if (o.getStatus() != JournalStatus.Posted) throw new DomainException("Only posted journals can be reversed.");
        if (o.getReversedJournalId() != null) throw new DomainException("This journal has already been reversed.");
        Ledger ledger = ledgers.findById(o.getLedgerId()).orElseThrow();
        ensurePeriod(ledger, periodId, date);

        Journal r = new Journal();
        r.setLedgerId(o.getLedgerId());
        r.setName("Reversal of " + o.getNumber());
        r.setDescription(o.getDescription());
        r.setSourceCode(JournalSources.REVERSAL);
        r.setCategoryCode(o.getCategoryCode());
        r.setPeriodId(periodId);
        r.setAccountingDate(date);
        r.setCurrency(o.getCurrency());
        r.setRateType(o.getRateType());
        r.setRate(o.getRate());
        r.setReversalOfId(o.getId());

        List<JournalLine> revLines = linesRepo.findByJournalIdOrderByLineNumAsc(id).stream().map(l -> {
            JournalLine nl = new JournalLine();
            nl.setLineNum(l.getLineNum());
            nl.setCodeCombinationId(l.getCodeCombinationId());
            nl.setDescription(l.getDescription());
            nl.setReference(l.getReference());
            nl.setEnteredDr(l.getEnteredCr());
            nl.setEnteredCr(l.getEnteredDr());
            nl.setAccountedDr(l.getAccountedCr());
            nl.setAccountedCr(l.getAccountedDr());
            return nl;
        }).toList();

        saveNew(r, revLines);
        o.setReversedJournalId(r.getId());
        if (post) applyPost(r);
        journals.save(o);
        journals.save(r);
        return r;
    }

    @Transactional
    public List<Long> autoReverse(long periodId, boolean post) {
        AccountingPeriod p = periodsRepo.findById(periodId).orElseThrow(() -> new DomainException("Period not found."));
        AccountingPeriod prior = periodsRepo.findByCalendar(p.getCalendarId(), null).stream()
                .filter(x -> !x.isAdjustment() && x.getStartDate().isBefore(p.getStartDate()))
                .max(Comparator.comparing(AccountingPeriod::getStartDate))
                .orElse(null);
        if (prior == null) return List.of();

        Set<Long> calLedgerIds = new HashSet<>();
        ledgers.findAllByOrderByIdAsc().stream()
                .filter(l -> l.getCalendarId() == p.getCalendarId())
                .forEach(l -> calLedgerIds.add(l.getId()));

        List<Long> created = new ArrayList<>();
        for (Journal j : journals.findByPeriodIdAndAutoReverseTrueAndStatusAndReversedJournalIdIsNullOrderByIdAsc(prior.getId(), JournalStatus.Posted)) {
            if (calLedgerIds.contains(j.getLedgerId())) {
                created.add(reverse(j.getId(), periodId, p.getStartDate(), post).getId());
            }
        }
        return created;
    }

    @Transactional
    public Journal generateRecurring(long recurringId, long periodId, LocalDate date) {
        RecurringJournal r = recurringRepo.findLockedById(recurringId).orElseThrow(() -> new DomainException("Recurring journal not found."));
        em.refresh(r);
        if (!r.isActive()) throw new DomainException("The recurring journal is inactive.");
        String key = r.getId() + ":" + periodId;
        if (Objects.equals(r.getLastGeneratedPeriodId(), periodId)
                || journals.existsBySourceModuleAndSourceReference(JournalSources.RECURRING, key)) {
            throw new DomainException("This recurring journal was already generated for the period.");
        }
        List<JournalLineInput> lines = recurringLinesRepo.findByRecurringJournalIdOrderByLineNumAsc(r.getId()).stream()
                .map(l -> new JournalLineInput(l.getCodeCombinationId(), l.getEnteredDr(), l.getEnteredCr(), l.getDescription(), null))
                .toList();
        Journal j = create(new JournalInput(
                r.getLedgerId(), r.getName(), r.getDescription(), JournalSources.RECURRING,
                r.getCategoryCode(), periodId, date, r.getCurrency(), null, null,
                r.isAutoReverse(), lines, JournalSources.RECURRING, key));
        r.setLastGeneratedPeriodId(periodId);
        recurringRepo.save(r);
        return j;
    }
}
