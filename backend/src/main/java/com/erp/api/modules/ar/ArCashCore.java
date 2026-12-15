package com.erp.api.modules.ar;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.Journal;
import com.erp.api.modules.gl.JournalService;
import com.erp.api.modules.gl.JournalSources;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class ArCashCore {
    public static final String RECEIPT_DOC = "AR_RECEIPT";
    public static final String ADJUSTMENT_DOC = "AR_ADJUSTMENT";
    public static final String RECEIPT_SOURCE = "AR_RECEIPT";

    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ArSetupRepository setups;
    private final ExchangeRateRepository rates;
    private final ArReceiptRepository receipts;
    private final ArTransactionRepository transactions;
    private final ArPeriodService arPeriods;
    private final JournalService journalSvc;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final AccessService access;
    private final EntityManager em;

    public ArCashCore(
            OperatingUnitRepository ous,
            LedgerRepository ledgers,
            ArSetupRepository setups,
            ExchangeRateRepository rates,
            ArReceiptRepository receipts,
            ArTransactionRepository transactions,
            ArPeriodService arPeriods,
            JournalService journalSvc,
            NumberingService numbering,
            DocumentSequenceRepository seqs,
            AccessService access,
            EntityManager em
    ) {
        this.ous = ous;
        this.ledgers = ledgers;
        this.setups = setups;
        this.rates = rates;
        this.receipts = receipts;
        this.transactions = transactions;
        this.arPeriods = arPeriods;
        this.journalSvc = journalSvc;
        this.numbering = numbering;
        this.seqs = seqs;
        this.access = access;
        this.em = em;
    }

    public record Ctx(OperatingUnit ou, Ledger ledger, ArSetup setup) {}
    public record NetLine(long accountId, BigDecimal amount) {}

    public Ctx ctx(long ouId) {
        OperatingUnit ou = ous.findById(ouId).filter(OperatingUnit::isActive)
                .orElseThrow(() -> new DomainException("Operating unit not found or inactive."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        ArSetup setup = setups.findByOperatingUnitId(ouId)
                .orElseThrow(() -> new DomainException("Receivables setup is missing for this operating unit."));
        return new Ctx(ou, ledger, setup);
    }

    public void ensurePerm(String perm, long ouId) {
        access.ensure(perm, ScopeType.OperatingUnit, ouId);
    }

    public List<Long> visibleOus(String perm, Long ouId) {
        if (ouId != null) {
            access.ensure(perm, ScopeType.OperatingUnit, ouId);
            return List.of(ouId);
        }
        List<Long> vis = access.visibleOus(perm);
        List<Long> out = vis == null ? ous.findAll().stream().map(OperatingUnit::getId).toList() : vis;
        if (out.isEmpty()) throw new ForbiddenException();
        return out;
    }

    public long periodId(Ledger ledger, LocalDate date) {
        return arPeriods.resolveOpenPeriodId(ledger, date);
    }

    public BigDecimal rate(String currency, String functional, LocalDate date, BigDecimal given) {
        if (currency.equalsIgnoreCase(functional)) return BigDecimal.ONE;
        if (given != null && given.compareTo(BigDecimal.ZERO) > 0) return given;
        return rates.findAll().stream()
                .filter(r -> r.getFromCurrency().equalsIgnoreCase(currency)
                        && r.getToCurrency().equalsIgnoreCase(functional)
                        && "CORPORATE".equalsIgnoreCase(r.getRateType())
                        && !r.getRateDate().isAfter(date))
                .max(Comparator.comparing(ExchangeRate::getRateDate))
                .map(ExchangeRate::getRate)
                .orElseThrow(() -> new DomainException("No CORPORATE exchange rate " + currency + "->" + functional + " on or before " + date + "."));
    }

    public String nextNumber(String docType, String prefix, long ouId, LocalDate date) {
        if (seqs.findByDocumentType(docType).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(docType);
            seq.setPrefix(prefix);
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(docType, ouId, date);
    }

    public Long post(Ctx c, long periodId, String name, String description, LocalDate date, String reference, List<NetLine> net) {
        Map<Long, BigDecimal> sum = new LinkedHashMap<>();
        for (NetLine n : net) {
            if (n.amount() != null && n.amount().compareTo(BigDecimal.ZERO) != 0) {
                sum.merge(n.accountId(), n.amount(), BigDecimal::add);
            }
        }
        List<JournalService.JournalLineInput> lines = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : sum.entrySet()) {
            BigDecimal v = e.getValue();
            if (v.compareTo(BigDecimal.ZERO) > 0) {
                lines.add(new JournalService.JournalLineInput(e.getKey(), v, BigDecimal.ZERO, name, reference));
            } else if (v.compareTo(BigDecimal.ZERO) < 0) {
                lines.add(new JournalService.JournalLineInput(e.getKey(), BigDecimal.ZERO, v.negate(), name, reference));
            }
        }
        if (lines.isEmpty()) return null;
        Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                c.ledger().getId(), name, description, JournalSources.RECEIVABLES, "Receipts",
                periodId, date, c.ledger().getCurrency(), null, null, false,
                lines, ArRules.SOURCE_MODULE, reference
        ));
        return j.getId();
    }

    public long reverse(long journalId, long periodId, LocalDate date) {
        return journalSvc.reverse(journalId, periodId, date, true).getId();
    }

    public ArReceipt lockReceipt(long id) {
        ArReceipt r = receipts.lockById(id).orElseThrow(() -> new DomainException("Receipt not found."));
        em.refresh(r);
        return r;
    }

    public Map<Long, ArTransaction> lockTransactions(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        List<Long> sorted = ids.stream().distinct().sorted().toList();
        List<ArTransaction> rows = transactions.lockByIdIn(sorted);
        Map<Long, ArTransaction> out = new LinkedHashMap<>();
        for (ArTransaction t : rows) {
            em.refresh(t);
            out.put(t.getId(), t);
        }
        return out;
    }
}
