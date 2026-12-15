package com.erp.api.modules.ap;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.*;
import com.erp.api.modules.tax.*;
import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class PaymentService {
    public static final String PAY_DOC = "PAYMENT";
    public static final String BATCH_DOC = "AP_PAYMENT_BATCH";

    private final ApPaymentRepository payments;
    private final ApInvoicePaymentRepository invPayments;
    private final ApPaymentVoidInfoRepository voidInfos;
    private final ApPaymentBatchRepository batches;
    private final ApBatchInvoiceRepository batchInvoices;
    private final ApBatchExclusionRepository batchExclusions;
    private final ApInvoiceRepository invoices;
    private final ApInvoiceLineRepository invLines;
    private final ApSetupRepository setups;
    private final BankAccountRepository bankAccts;
    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final SupplierBankAccountRepository supBanks;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ExchangeRateRepository rates;
    private final TaxCodeRepository taxCodes;
    private final TaxService tax;
    private final TaxAccounts taxAccounts;
    private final JournalRepository journals;
    private final JournalService journalSvc;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final ApPeriodService apPeriods;
    private final AccessService access;
    private final EntityManager em;

    public PaymentService(
            ApPaymentRepository payments, ApInvoicePaymentRepository invPayments,
            ApPaymentVoidInfoRepository voidInfos, ApPaymentBatchRepository batches,
            ApBatchInvoiceRepository batchInvoices, ApBatchExclusionRepository batchExclusions,
            ApInvoiceRepository invoices, ApInvoiceLineRepository invLines, ApSetupRepository setups,
            BankAccountRepository bankAccts, SupplierRepository suppliers, SupplierSiteRepository sites,
            SupplierBankAccountRepository supBanks, OperatingUnitRepository ous,
            LedgerRepository ledgers, ExchangeRateRepository rates, TaxCodeRepository taxCodes,
            TaxService tax, TaxAccounts taxAccounts, JournalRepository journals,
            JournalService journalSvc, NumberingService numbering, DocumentSequenceRepository seqs,
            ApPeriodService apPeriods, AccessService access, EntityManager em
    ) {
        this.payments = payments;
        this.invPayments = invPayments;
        this.voidInfos = voidInfos;
        this.batches = batches;
        this.batchInvoices = batchInvoices;
        this.batchExclusions = batchExclusions;
        this.invoices = invoices;
        this.invLines = invLines;
        this.setups = setups;
        this.bankAccts = bankAccts;
        this.suppliers = suppliers;
        this.sites = sites;
        this.supBanks = supBanks;
        this.ous = ous;
        this.ledgers = ledgers;
        this.rates = rates;
        this.taxCodes = taxCodes;
        this.tax = tax;
        this.taxAccounts = taxAccounts;
        this.journals = journals;
        this.journalSvc = journalSvc;
        this.numbering = numbering;
        this.seqs = seqs;
        this.apPeriods = apPeriods;
        this.access = access;
        this.em = em;
    }

    public record PayInvoicePick(long invoiceId, BigDecimal amount) {}
    public record PaymentInput(long bankAccountId, long supplierId, long siteId, PaymentMethod method,
                               LocalDate paymentDate, List<PayInvoicePick> invoices) {}
    public record BatchInput(long ouId, long bankAccountId, PaymentMethod method, LocalDate paymentDate,
                             LocalDate payThroughDate, Long supplierId) {}
    public record PayCalc(ApInvoice inv, BigDecimal portion, BigDecimal wht, BigDecimal disc) {
        public BigDecimal cash() { return portion.subtract(wht).subtract(disc); }
    }
    private record Ctx(OperatingUnit ou, Ledger ledger, ApSetup setup, BankAccount bank) {}
    public record RenderedFile(String content, String fileName, String contentType) {}

    public static PayCalc compute(ApInvoice i, BigDecimal portion, LocalDate date) {
        BigDecimal wht = i.getAmount().compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : ApRules.round2(i.getWhtAmount().multiply(portion).divide(i.getAmount(), 6, RoundingMode.HALF_UP));
        BigDecimal disc = i.getAmount().compareTo(BigDecimal.ZERO) != 0
                && i.getDiscountAmount().compareTo(BigDecimal.ZERO) != 0
                && i.getDiscountDate() != null && !date.isAfter(i.getDiscountDate())
                ? ApRules.round2(i.getDiscountAmount().multiply(portion).divide(i.getAmount(), 6, RoundingMode.HALF_UP))
                : BigDecimal.ZERO;
        return new PayCalc(i, portion, wht, disc);
    }

    private Ctx ctx(long ouId, long bankAccountId) {
        OperatingUnit ou = ous.findById(ouId).filter(OperatingUnit::isActive)
                .orElseThrow(() -> new DomainException("Operating unit not found or inactive."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        ApSetup setup = setups.findByOperatingUnitId(ouId)
                .orElseThrow(() -> new DomainException("Payables setup is missing for this operating unit."));
        BankAccount bank = bankAccts.findById(bankAccountId)
                .orElseThrow(() -> new DomainException("Bank account not found."));
        if (!bank.isActive()) throw new DomainException("Bank account " + bank.getName() + " is inactive.");
        if (bank.getLegalEntityId() != ou.getLegalEntityId()) {
            throw new DomainException("Bank account " + bank.getName() + " belongs to a different legal entity than the operating unit.");
        }
        return new Ctx(ou, ledger, setup, bank);
    }

    private BigDecimal rate(String cur, String functional, LocalDate date) {
        if (cur.equalsIgnoreCase(functional)) return BigDecimal.ONE;
        return rates.findAll().stream()
                .filter(r -> r.getFromCurrency().equalsIgnoreCase(cur)
                        && r.getToCurrency().equalsIgnoreCase(functional)
                        && "CORPORATE".equalsIgnoreCase(r.getRateType())
                        && !r.getRateDate().isAfter(date))
                .max(Comparator.comparing(ExchangeRate::getRateDate))
                .map(ExchangeRate::getRate)
                .orElseThrow(() -> new DomainException("No CORPORATE exchange rate " + cur + "->" + functional + " on or before " + date + "."));
    }

    private String currencyProblem(Ctx c, String currency) {
        return c.bank().getCurrency().equalsIgnoreCase(currency) || c.bank().getCurrency().equalsIgnoreCase(c.ledger().getCurrency())
                ? null
                : "Bank account " + c.bank().getName() + " (" + c.bank().getCurrency() + ") cannot pay in " + currency + ".";
    }

    private void ensureSeq(String type, String prefix) {
        if (seqs.findByDocumentType(type).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(type);
            seq.setPrefix(prefix);
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
    }

    private Set<Long> inOpenBatchInvoiceIds() {
        List<Long> openBatchIds = batches.findByStatus(PaymentBatchStatus.Selected).stream().map(ApPaymentBatch::getId).toList();
        if (openBatchIds.isEmpty()) return Set.of();
        Set<Long> ids = new HashSet<>();
        for (Long bid : openBatchIds) batchInvoices.findByBatchId(bid).forEach(x -> ids.add(x.getInvoiceId()));
        return ids;
    }

    private List<PayCalc> buildCalcs(List<ApInvoice> orderedInvs, Map<Long, BigDecimal> pickedAmts,
                                     long supplierId, long siteId, LocalDate date) {
        List<PayCalc> calcs = new ArrayList<>();
        String firstCur = orderedInvs.get(0).getCurrency();
        long firstOu = orderedInvs.get(0).getOperatingUnitId();
        for (ApInvoice i : orderedInvs) {
            if (i.getSupplierId() != supplierId || i.getSupplierSiteId() != siteId) {
                throw new DomainException("Invoice " + i.getNumber() + " belongs to a different supplier or site.");
            }
            if (!i.getCurrency().equalsIgnoreCase(firstCur) || i.getOperatingUnitId() != firstOu) {
                throw new DomainException("A payment can only settle invoices of one currency and operating unit.");
            }
            if (i.getStatus() != ApInvoiceStatus.Validated || i.isHasOpenHolds()
                    || (i.getApprovalStatus() != ApApprovalStatus.NotRequired && i.getApprovalStatus() != ApApprovalStatus.Approved)) {
                throw new DomainException("Invoice " + i.getNumber() + " is not payable (it must be validated, free of holds and approved).");
            }
            BigDecimal open = ApRules.openBalance(i);
            if (open.compareTo(BigDecimal.ZERO) == 0) throw new DomainException("Invoice " + i.getNumber() + " has nothing left to pay.");
            BigDecimal picked = pickedAmts.get(i.getId());
            BigDecimal p = picked != null ? picked : open;
            if (p.compareTo(BigDecimal.ZERO) == 0 || p.signum() != open.signum() || p.abs().compareTo(open.abs()) > 0) {
                throw new DomainException("Amount for invoice " + i.getNumber() + " must be between 0 and its open balance " + open + ".");
            }
            calcs.add(compute(i, ApRules.round2(p), date));
        }
        return calcs;
    }

    private ApPayment createCore(Ctx c, Long batchId, long supplierId, long siteId, PaymentMethod method,
                                 LocalDate date, List<PayCalc> calcs) {
        String currency = calcs.get(0).inv().getCurrency();
        String cp = currencyProblem(c, currency);
        if (cp != null) throw new DomainException(cp);
        long periodId = apPeriods.resolveOpenPeriodId(c.ledger(), date);
        BigDecimal cash = calcs.stream().map(PayCalc::cash).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (cash.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("The payment's net cash amount must be greater than zero.");
        }
        Supplier sup = suppliers.findById(supplierId).orElseThrow();
        BigDecimal wht = calcs.stream().map(PayCalc::wht).reduce(BigDecimal.ZERO, BigDecimal::add);
        Long whtAcct = null;
        if (wht.compareTo(BigDecimal.ZERO) != 0) {
            if (sup.getWhtTaxCodeId() == null) {
                throw new DomainException("Supplier " + sup.getNumber() + " has WHT to withhold but no WHT tax code.");
            }
            TaxCode tc = taxCodes.findById(sup.getWhtTaxCodeId())
                    .orElseThrow(() -> new DomainException("Supplier " + sup.getNumber() + " has WHT to withhold but no WHT tax code."));
            whtAcct = taxAccounts.resolve(tc, c.ledger(), TaxAccountKind.WhtPayable);
        }

        SupplierBankAccount sb = null;
        if (method == PaymentMethod.BankTransfer) {
            sb = supBanks.findBySupplierIdOrderByIsPrimaryDescIdAsc(supplierId).stream()
                    .filter(b -> b.getStatus() == BankAccountStatus.Active && b.isPrimary()
                            && (b.getSiteId() == null || Objects.equals(b.getSiteId(), siteId)))
                    .max(Comparator.comparing((SupplierBankAccount b) -> b.getSiteId() != null)
                            .thenComparing(SupplierBankAccount::getId, Comparator.reverseOrder()))
                    .orElseThrow(() -> new DomainException("Supplier " + sup.getName() + " has no active primary bank account."));
        }

        ensureSeq(PAY_DOC, "PAY");
        ApPayment p = new ApPayment();
        p.setOperatingUnitId(c.ou().getId());
        p.setBankAccountId(c.bank().getId());
        p.setSupplierId(supplierId);
        p.setSupplierSiteId(siteId);
        p.setSupplierBankAccountId(sb == null ? null : sb.getId());
        p.setBatchId(batchId);
        p.setMethod(method);
        p.setPaymentDate(date);
        p.setCurrency(currency);
        p.setRate(rate(currency, c.ledger().getCurrency(), date));
        p.setAmount(cash);
        p.setStatus(ApPaymentDocStatus.Created);
        p.setNumber(numbering.next(PAY_DOC, c.ou().getId(), date));

        if (method == PaymentMethod.Cheque) {
            BankAccount lockedBank = em.find(BankAccount.class, c.bank().getId(), LockModeType.PESSIMISTIC_WRITE);
            em.refresh(lockedBank);
            p.setChequeNumber(String.valueOf(lockedBank.getNextChequeNumber()));
            lockedBank.setNextChequeNumber(lockedBank.getNextChequeNumber() + 1);
            bankAccts.save(lockedBank);
        }

        BigDecimal liab = BigDecimal.ZERO, whtF = BigDecimal.ZERO, discF = BigDecimal.ZERO;
        Map<Long, BigDecimal> net = new LinkedHashMap<>();
        for (PayCalc x : calcs) {
            BigDecimal lf = ApRules.round2(x.portion().multiply(x.inv().getRate()));
            liab = liab.add(lf);
            whtF = whtF.add(ApRules.round2(x.wht().multiply(x.inv().getRate())));
            discF = discF.add(ApRules.round2(x.disc().multiply(x.inv().getRate())));
            if (lf.compareTo(BigDecimal.ZERO) != 0) {
                net.merge(ApRules.liabilityAccount(x.inv(), c.setup()), lf, BigDecimal::add);
            }
        }
        BigDecimal bankF = ApRules.round2(cash.multiply(p.getRate()));
        BigDecimal fx = bankF.subtract(liab.subtract(whtF).subtract(discF));
        long bankAcct = c.bank().getClearingAccountId() != null ? c.bank().getClearingAccountId() : c.bank().getCashAccountId();
        net.merge(bankAcct, bankF.negate(), BigDecimal::add);
        if (whtAcct != null && whtF.compareTo(BigDecimal.ZERO) != 0) net.merge(whtAcct, whtF.negate(), BigDecimal::add);
        if (discF.compareTo(BigDecimal.ZERO) != 0) net.merge(c.setup().getDiscountTakenAccountId(), discF.negate(), BigDecimal::add);
        if (fx.compareTo(BigDecimal.ZERO) > 0) net.merge(c.setup().getExchangeLossAccountId(), fx, BigDecimal::add);
        else if (fx.compareTo(BigDecimal.ZERO) < 0) net.merge(c.setup().getExchangeGainAccountId(), fx, BigDecimal::add);

        List<JournalService.JournalLineInput> jl = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : net.entrySet()) {
            BigDecimal v = e.getValue();
            if (v.compareTo(BigDecimal.ZERO) > 0) jl.add(new JournalService.JournalLineInput(e.getKey(), v, BigDecimal.ZERO, "Payment " + p.getNumber(), p.getNumber()));
            else if (v.compareTo(BigDecimal.ZERO) < 0) jl.add(new JournalService.JournalLineInput(e.getKey(), BigDecimal.ZERO, v.negate(), "Payment " + p.getNumber(), p.getNumber()));
        }

        String desc = sup.getName() + " - " + String.join(", ", calcs.stream().map(x -> x.inv().getNumber()).toList());
        Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                c.ledger().getId(), "AP payment " + p.getNumber(), desc,
                JournalSources.PAYABLES, "Payments", periodId, date, c.ledger().getCurrency(), null, null, false,
                jl, ApRules.SOURCE_MODULE, p.getNumber()
        ));
        p.setGlJournalId(j.getId());
        payments.saveAndFlush(p);

        for (PayCalc x : calcs) {
            ApInvoicePayment link = new ApInvoicePayment();
            link.setPaymentId(p.getId());
            link.setInvoiceId(x.inv().getId());
            link.setAmountPaid(x.portion());
            link.setWhtWithheld(x.wht());
            link.setDiscountTaken(x.disc());
            invPayments.save(link);

            x.inv().setAmountPaid(x.inv().getAmountPaid().add(x.portion()));
            settleInvoice(x.inv());
            invoices.save(x.inv());
        }
        recordWht(p, calcs, date, sup.getName(), sup.getWhtTaxCodeId(), 1);
        return p;
    }

    private void recordWht(ApPayment p, List<PayCalc> parts, LocalDate date, String supName, Long supWhtId, int sign) {
        for (PayCalc x : parts) {
            if (x.wht().compareTo(BigDecimal.ZERO) == 0) continue;
            ApInvoice inv = x.inv();
            String code = invLines.findByInvoiceIdOrderByLineNumberAsc(inv.getId()).stream()
                    .filter(l -> l.getWhtCode() != null && l.getWhtAmount().compareTo(BigDecimal.ZERO) != 0)
                    .map(ApInvoiceLine::getWhtCode)
                    .findFirst().orElse(null);
            if (code == null && supWhtId != null) {
                code = taxCodes.findById(supWhtId).map(TaxCode::getCode).orElse(null);
            }
            if (code == null) throw new DomainException("Invoice " + inv.getNumber() + " withholds tax but has no WHT tax code.");
            BigDecimal taxable = inv.getAmount().compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                    : ApRules.round2(x.portion().multiply(inv.getAmount().subtract(inv.getTaxAmount())).divide(inv.getAmount(), 6, RoundingMode.HALF_UP));
            BigDecimal s = BigDecimal.valueOf(sign);
            tax.record(new TaxService.TaxLineRecord(
                    ApRules.SOURCE_MODULE, "AP_PAYMENT", p.getId(), inv.getNumber(), code, TaxDirection.Withheld,
                    date, taxable.multiply(s), x.wht().multiply(s), BigDecimal.ZERO, inv.getCurrency(), supName, null
            ));
        }
    }

    @Transactional
    public long create(PaymentInput i) {
        if (i.invoices() == null || i.invoices().isEmpty()) throw new DomainException("Select at least one invoice.");
        List<Long> ids = i.invoices().stream().map(PayInvoicePick::invoiceId).toList();
        if (ids.stream().distinct().count() != ids.size()) throw new DomainException("An invoice can appear only once in a payment.");

        ApInvoice firstInv = invoices.findById(ids.get(0)).orElseThrow(() -> new DomainException("Invoice not found."));
        long ouId = firstInv.getOperatingUnitId();
        access.ensure(ApPerm.PAY, ScopeType.OperatingUnit, ouId);
        Ctx c = ctx(ouId, i.bankAccountId());

        Supplier sup = suppliers.findById(i.supplierId()).orElseThrow(() -> new DomainException("Supplier not found."));
        SupplierSite site = sites.findById(i.siteId()).orElseThrow(() -> new DomainException("Supplier site not found."));
        List<SupplierBankAccount> sbs = supBanks.findBySupplierIdOrderByIsPrimaryDescIdAsc(sup.getId());
        ApRules.ensureSupplierCanTransact(sup, site, true, i.method() == PaymentMethod.BankTransfer, sbs);

        Set<Long> inBatch = inOpenBatchInvoiceIds();
        for (Long invId : ids) {
            if (inBatch.contains(invId)) throw new DomainException("An invoice is already selected in an open payment batch.");
        }
        Map<Long, ApInvoice> locked = new HashMap<>();
        invoices.lockByIdIn(ids).forEach(x -> locked.put(x.getId(), x));
        if (locked.size() != ids.size()) throw new DomainException("Invoice not found.");

        List<ApInvoice> ordered = new ArrayList<>();
        Map<Long, BigDecimal> pickedAmts = new HashMap<>();
        for (PayInvoicePick p : i.invoices()) {
            ordered.add(locked.get(p.invoiceId()));
            if (p.amount() != null) pickedAmts.put(p.invoiceId(), p.amount());
        }
        List<PayCalc> calcs = buildCalcs(ordered, pickedAmts, i.supplierId(), i.siteId(), i.paymentDate());
        ApPayment p = createCore(c, null, i.supplierId(), i.siteId(), i.method(), i.paymentDate(), calcs);
        return p.getId();
    }

    @Transactional
    public long createBatch(BatchInput i) {
        access.ensure(ApPerm.PAY, ScopeType.OperatingUnit, i.ouId());
        Ctx c = ctx(i.ouId(), i.bankAccountId());
        ensureSeq(BATCH_DOC, "PB");
        em.find(OperatingUnit.class, i.ouId(), LockModeType.PESSIMISTIC_WRITE);

        Set<Long> inBatch = inOpenBatchInvoiceIds();
        List<ApInvoice> invs = invoices.findByOperatingUnitIdInAndStatus(List.of(i.ouId()), ApInvoiceStatus.Validated).stream()
                .filter(ApRules::isPayable)
                .filter(x -> !inBatch.contains(x.getId()))
                .filter(x -> (x.getDueDate() != null && !x.getDueDate().isAfter(i.payThroughDate())) || x.getAmount().compareTo(BigDecimal.ZERO) < 0)
                .filter(x -> i.supplierId() == null || x.getSupplierId() == i.supplierId())
                .toList();

        ApPaymentBatch b = new ApPaymentBatch();
        b.setOperatingUnitId(i.ouId());
        b.setBankAccountId(c.bank().getId());
        b.setMethod(i.method());
        b.setPaymentDate(i.paymentDate());
        b.setPayThroughDate(i.payThroughDate());
        b.setSupplierId(i.supplierId());
        b.setStatus(PaymentBatchStatus.Selected);
        b.setNumber(numbering.next(BATCH_DOC, i.ouId(), i.paymentDate()));
        batches.saveAndFlush(b);

        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, SupplierSite> siteMap = new HashMap<>();
        sites.findAll().forEach(s -> siteMap.put(s.getId(), s));

        int selected = 0;
        Set<String> skipped = new LinkedHashSet<>();
        for (Group g : group(invs)) {
            String problem = groupProblem(c, g, i.paymentDate(), i.method(), supMap.get(g.supplierId), siteMap.get(g.siteId));
            if (problem == null) {
                for (ApInvoice inv : g.invs) {
                    ApBatchInvoice bi = new ApBatchInvoice();
                    bi.setBatchId(b.getId());
                    bi.setInvoiceId(inv.getId());
                    batchInvoices.save(bi);
                }
                selected++;
            } else {
                ApBatchExclusion ex = new ApBatchExclusion();
                ex.setBatchId(b.getId());
                ex.setSupplierId(g.supplierId);
                ex.setSupplierSiteId(g.siteId);
                ex.setReason(problem.length() > 400 ? problem.substring(0, 400) : problem);
                batchExclusions.save(ex);
                skipped.add(problem);
            }
        }
        if (selected == 0) {
            throw new DomainException("No payable invoices due by " + i.payThroughDate() + "."
                    + (skipped.isEmpty() ? "" : " Skipped: " + String.join(" ", skipped)));
        }
        return b.getId();
    }

    @Transactional
    public void removeInvoice(long batchId, long invoiceId) {
        ApPaymentBatch b = batch(batchId, ApPerm.PAY);
        if (b.getStatus() != PaymentBatchStatus.Selected) throw new DomainException("Only a selected batch can be changed.");
        ApBatchInvoice row = batchInvoices.findByBatchIdAndInvoiceId(batchId, invoiceId)
                .orElseThrow(() -> new DomainException("The invoice is not in this batch."));
        batchInvoices.delete(row);
    }

    @Transactional
    public void cancelBatch(long batchId) {
        ApPaymentBatch b = batch(batchId, ApPerm.PAY);
        if (b.getStatus() != PaymentBatchStatus.Selected) throw new DomainException("Only a selected batch can be cancelled.");
        batchInvoices.deleteByBatchId(batchId);
        b.setStatus(PaymentBatchStatus.Cancelled);
        batches.save(b);
    }

    @Transactional
    public void confirmBatch(long batchId) {
        ApPaymentBatch b = batch(batchId, ApPerm.PAY);
        Ctx c = ctx(b.getOperatingUnitId(), b.getBankAccountId());
        em.find(OperatingUnit.class, b.getOperatingUnitId(), LockModeType.PESSIMISTIC_WRITE);
        em.refresh(b);
        if (b.getStatus() != PaymentBatchStatus.Selected) throw new DomainException("Only a selected batch can be confirmed.");
        apPeriods.resolveOpenPeriodId(c.ledger(), b.getPaymentDate());

        List<Long> ids = batchInvoices.findByBatchId(batchId).stream().map(ApBatchInvoice::getInvoiceId).toList();
        List<ApInvoice> invs = ids.isEmpty() ? List.of() : invoices.lockByIdIn(ids);
        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, SupplierSite> siteMap = new HashMap<>();
        sites.findAll().forEach(s -> siteMap.put(s.getId(), s));

        List<ApPayment> created = new ArrayList<>();
        List<ApInvoice> eligible = invs.stream().filter(ApRules::isPayable).toList();
        for (Group g : group(eligible)) {
            String problem = groupProblem(c, g, b.getPaymentDate(), b.getMethod(), supMap.get(g.supplierId), siteMap.get(g.siteId));
            if (problem != null) {
                ApBatchExclusion ex = new ApBatchExclusion();
                ex.setBatchId(b.getId());
                ex.setSupplierId(g.supplierId);
                ex.setSupplierSiteId(g.siteId);
                ex.setReason(problem.length() > 400 ? problem.substring(0, 400) : problem);
                batchExclusions.save(ex);
                continue;
            }
            List<PayCalc> calcs = g.invs.stream().map(inv -> compute(inv, ApRules.openBalance(inv), b.getPaymentDate())).toList();
            created.add(createCore(c, b.getId(), g.supplierId, g.siteId, b.getMethod(), b.getPaymentDate(), calcs));
        }
        if (created.isEmpty()) throw new DomainException("No payments could be created from this batch; review the exclusions.");
        b.setStatus(PaymentBatchStatus.Confirmed);
        if (b.getMethod() == PaymentMethod.BankTransfer) {
            b.setFileName(b.getNumber() + "." + PaymentFileHelper.extension(c.bank().getPaymentFileFormat()));
        }
        batches.save(b);
    }

    public RenderedFile paymentFile(long batchId) {
        ApPaymentBatch b = batch(batchId, ApPerm.VIEW);
        if (b.getStatus() != PaymentBatchStatus.Confirmed || b.getMethod() != PaymentMethod.BankTransfer) {
            throw new DomainException("A bank file exists only for a confirmed bank-transfer batch.");
        }
        BankAccount bank = bankAccts.findById(b.getBankAccountId()).orElseThrow();
        List<ApPayment> pays = payments.findByBatchIdOrderByIdAsc(batchId).stream()
                .filter(p -> p.getStatus() != ApPaymentDocStatus.Voided).toList();
        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, SupplierBankAccount> sbMap = new HashMap<>();
        supBanks.findAll().forEach(sb -> sbMap.put(sb.getId(), sb));

        List<PaymentFileHelper.PaymentFileRow> rows = new ArrayList<>();
        for (ApPayment p : pays) {
            if (p.getSupplierBankAccountId() == null) continue;
            SupplierBankAccount sb = sbMap.get(p.getSupplierBankAccountId());
            if (sb == null || sb.getStatus() != BankAccountStatus.Active || !sb.isPrimary()) continue;
            Supplier sup = supMap.get(p.getSupplierId());
            List<Long> invIds = invPayments.findByPaymentIdOrderByIdAsc(p.getId()).stream().map(ApInvoicePayment::getInvoiceId).toList();
            Map<Long, String> supInvNos = new HashMap<>();
            if (!invIds.isEmpty()) invoices.findAllById(invIds).forEach(x -> supInvNos.put(x.getId(), x.getSupplierInvoiceNumber()));
            String ref = String.join("; ", invIds.stream().map(id -> supInvNos.getOrDefault(id, "")).filter(s -> !s.isEmpty()).toList());
            rows.add(new PaymentFileHelper.PaymentFileRow(
                    p.getNumber(), sup == null ? "" : sup.getName(), sb.getIban(), sb.getSwiftCode(),
                    p.getAmount(), p.getCurrency(), p.getPaymentDate(), ref
            ));
        }
        String name = b.getFileName() != null ? b.getFileName()
                : b.getNumber() + "." + PaymentFileHelper.extension(bank.getPaymentFileFormat());
        String content = PaymentFileHelper.render(
                bank.getPaymentFileFormat(), bank.getIban() != null ? bank.getIban() : bank.getAccountNumber(),
                b.getNumber(), b.getPaymentDate(), rows);
        return new RenderedFile(content, name, "text/plain");
    }

    @Transactional
    public void voidPayment(long id, String reason, LocalDate date) {
        ApPayment first = payments.findById(id).orElseThrow(() -> new DomainException("Payment not found."));
        access.ensure(ApPerm.PAY, ScopeType.OperatingUnit, first.getOperatingUnitId());
        if (reason == null || reason.isBlank()) throw new DomainException("A reason is required.");
        OperatingUnit ou = ous.findById(first.getOperatingUnitId()).orElseThrow();
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();

        ApPayment p = payments.lockById(id).orElseThrow();
        em.refresh(p);
        if (p.getStatus() == ApPaymentDocStatus.Cleared) throw new DomainException("A cleared (reconciled) payment cannot be voided.");
        if (p.getStatus() == ApPaymentDocStatus.Voided) throw new DomainException("The payment is already voided.");
        long periodId = apPeriods.resolveOpenPeriodId(ledger, date);
        if (p.getGlJournalId() == null) throw new DomainException("The payment has no journal.");
        Journal rev = journalSvc.reverse(p.getGlJournalId(), periodId, date, true);

        List<ApInvoicePayment> links = invPayments.findByPaymentIdOrderByIdAsc(id);
        List<Long> invIds = links.stream().map(ApInvoicePayment::getInvoiceId).toList();
        Map<Long, ApInvoice> invMap = new HashMap<>();
        if (!invIds.isEmpty()) invoices.lockByIdIn(invIds).forEach(x -> invMap.put(x.getId(), x));
        List<PayCalc> whtParts = new ArrayList<>();
        for (ApInvoicePayment l : links) {
            ApInvoice inv = invMap.get(l.getInvoiceId());
            inv.setAmountPaid(inv.getAmountPaid().subtract(l.getAmountPaid()));
            settleInvoice(inv);
            invoices.save(inv);
            whtParts.add(new PayCalc(inv, l.getAmountPaid(), l.getWhtWithheld(), l.getDiscountTaken()));
        }
        Supplier vsup = suppliers.findById(p.getSupplierId()).orElseThrow();
        recordWht(p, whtParts, date, vsup.getName(), vsup.getWhtTaxCodeId(), -1);
        p.setStatus(ApPaymentDocStatus.Voided);
        p.setVoidJournalId(rev.getId());
        payments.save(p);

        ApPaymentVoidInfo vi = new ApPaymentVoidInfo();
        vi.setPaymentId(id);
        vi.setVoidDate(date);
        vi.setReason(reason.trim());
        voidInfos.save(vi);
    }

    @Transactional
    public void markCleared(long paymentId, LocalDate clearedDate) {
        ApPayment p = payments.lockById(paymentId).orElseThrow(() -> new DomainException("Payment not found."));
        em.refresh(p);
        if (p.getStatus() != ApPaymentDocStatus.Created) {
            throw new DomainException("Only a payment in status Created can be cleared (it is " + p.getStatus() + ").");
        }
        BankAccount bank = bankAccts.findById(p.getBankAccountId()).orElseThrow();
        if (bank.getClearingAccountId() != null) {
            OperatingUnit ou = ous.findById(p.getOperatingUnitId()).orElseThrow();
            Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
            long periodId = apPeriods.resolveOpenPeriodId(ledger, clearedDate);
            BigDecimal amt = ApRules.round2(p.getAmount().multiply(p.getRate()));
            journalSvc.createAndPost(new JournalService.JournalInput(
                    ledger.getId(), "AP payment " + p.getNumber() + " cleared", null,
                    JournalSources.PAYABLES, "Payments", periodId, clearedDate, ledger.getCurrency(), null, null, false,
                    List.of(
                            new JournalService.JournalLineInput(bank.getClearingAccountId(), amt, BigDecimal.ZERO, "Cleared " + p.getNumber(), p.getNumber()),
                            new JournalService.JournalLineInput(bank.getCashAccountId(), BigDecimal.ZERO, amt, "Cleared " + p.getNumber(), p.getNumber())
                    ),
                    ApRules.SOURCE_MODULE, p.getNumber()
            ));
        }
        p.setStatus(ApPaymentDocStatus.Cleared);
        p.setClearedDate(clearedDate);
        payments.save(p);
    }

    @Transactional
    public void markUncleared(long paymentId) {
        ApPayment p = payments.lockById(paymentId).orElseThrow(() -> new DomainException("Payment not found."));
        em.refresh(p);
        if (p.getStatus() != ApPaymentDocStatus.Cleared || p.getClearedDate() == null) {
            throw new DomainException("Payment " + p.getNumber() + " is not cleared.");
        }
        BankAccount bank = bankAccts.findById(p.getBankAccountId()).orElseThrow();
        if (bank.getClearingAccountId() != null) {
            OperatingUnit ou = ous.findById(p.getOperatingUnitId()).orElseThrow();
            Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
            long periodId = apPeriods.resolveOpenPeriodId(ledger, p.getClearedDate());
            BigDecimal amt = ApRules.round2(p.getAmount().multiply(p.getRate()));
            journalSvc.createAndPost(new JournalService.JournalInput(
                    ledger.getId(), "AP payment " + p.getNumber() + " un-cleared", null,
                    JournalSources.PAYABLES, "Payments", periodId, p.getClearedDate(), ledger.getCurrency(), null, null, false,
                    List.of(
                            new JournalService.JournalLineInput(bank.getCashAccountId(), amt, BigDecimal.ZERO, "Un-cleared " + p.getNumber(), p.getNumber()),
                            new JournalService.JournalLineInput(bank.getClearingAccountId(), BigDecimal.ZERO, amt, "Un-cleared " + p.getNumber(), p.getNumber())
                    ),
                    ApRules.SOURCE_MODULE, p.getNumber()
            ));
        }
        p.setStatus(ApPaymentDocStatus.Created);
        p.setClearedDate(null);
        payments.save(p);
    }

    public List<Map<String, Object>> payables(Long ouId, Long supplierId, LocalDate payThrough, String currency) {
        List<Long> ouList = ousFor(ouId);
        if (ouList.isEmpty()) return List.of();
        Set<Long> inBatch = inOpenBatchInvoiceIds();
        String cur = currency == null || currency.isBlank() ? null : currency.trim().toUpperCase(Locale.ROOT);

        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, SupplierSite> siteMap = new HashMap<>();
        sites.findAll().forEach(s -> siteMap.put(s.getId(), s));

        return invoices.findByOperatingUnitIdInAndStatus(ouList, ApInvoiceStatus.Validated).stream()
                .filter(ApRules::isPayable)
                .filter(i -> !inBatch.contains(i.getId()))
                .filter(i -> supplierId == null || i.getSupplierId() == supplierId)
                .filter(i -> payThrough == null || (i.getDueDate() != null && !i.getDueDate().isAfter(payThrough)) || i.getAmount().compareTo(BigDecimal.ZERO) < 0)
                .filter(i -> cur == null || i.getCurrency().equalsIgnoreCase(cur))
                .sorted(Comparator.comparing(ApInvoice::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())).thenComparingLong(ApInvoice::getId))
                .map(i -> {
                    Supplier sp = supMap.get(i.getSupplierId());
                    SupplierSite st = siteMap.get(i.getSupplierSiteId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("invoiceId", i.getId());
                    m.put("number", i.getNumber());
                    m.put("supplierInvoiceNumber", i.getSupplierInvoiceNumber());
                    m.put("type", i.getType().name());
                    m.put("operatingUnitId", i.getOperatingUnitId());
                    m.put("supplierId", i.getSupplierId());
                    m.put("supplierName", sp == null ? "" : sp.getName());
                    m.put("siteId", i.getSupplierSiteId());
                    m.put("siteCode", st == null ? "" : st.getCode());
                    m.put("currency", i.getCurrency());
                    m.put("amount", i.getAmount());
                    m.put("openBalance", ApRules.openBalance(i));
                    m.put("dueDate", i.getDueDate());
                    m.put("discountDate", i.getDiscountDate());
                    m.put("discountAmount", i.getDiscountAmount());
                    m.put("whtAmount", i.getWhtAmount());
                    return m;
                }).toList();
    }

    public List<Map<String, Object>> paymentBankAccounts(long ouId) {
        access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, ouId);
        OperatingUnit ou = ous.findById(ouId).orElseThrow(() -> new DomainException("Operating unit not found."));
        return bankAccts.findByLegalEntityIdAndIsActiveTrueOrderByNameAsc(ou.getLegalEntityId()).stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("name", b.getName());
            m.put("currency", b.getCurrency());
            m.put("accountNumber", b.getAccountNumber());
            m.put("iban", b.getIban());
            m.put("paymentFileFormat", b.getPaymentFileFormat());
            return m;
        }).toList();
    }

    public Map<String, Object> list(Long bankAccountId, Long supplierId, LocalDate from, LocalDate to,
                                    String status, Long ouId, int page, int pageSize) {
        List<Long> ouList = ousFor(ouId);
        if (ouList.isEmpty()) return Map.of("total", 0, "rows", List.of());

        ApPaymentDocStatus stFilter = null;
        if (status != null && !status.isBlank()) {
            try { stFilter = ApPaymentDocStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        }
        final ApPaymentDocStatus fs = stFilter;

        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, BankAccount> bankMap = new HashMap<>();
        bankAccts.findAll().forEach(b -> bankMap.put(b.getId(), b));

        List<ApPayment> all = payments.findByOperatingUnitIdInOrderByPaymentDateDescIdDesc(ouList).stream()
                .filter(p -> bankAccountId == null || p.getBankAccountId() == bankAccountId)
                .filter(p -> supplierId == null || p.getSupplierId() == supplierId)
                .filter(p -> from == null || !p.getPaymentDate().isBefore(from))
                .filter(p -> to == null || !p.getPaymentDate().isAfter(to))
                .filter(p -> fs == null || p.getStatus() == fs)
                .toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, all.size());
        int toIdx = Math.min(fromIdx + ps, all.size());

        List<Map<String, Object>> rows = all.subList(fromIdx, toIdx).stream().map(p -> {
            Supplier sp = supMap.get(p.getSupplierId());
            BankAccount ba = bankMap.get(p.getBankAccountId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("number", p.getNumber());
            m.put("supplierId", p.getSupplierId());
            m.put("supplierName", sp == null ? "" : sp.getName());
            m.put("bankAccountId", p.getBankAccountId());
            m.put("bankAccountName", ba == null ? "" : ba.getName());
            m.put("method", p.getMethod().name());
            m.put("paymentDate", p.getPaymentDate());
            m.put("currency", p.getCurrency());
            m.put("amount", p.getAmount());
            m.put("chequeNumber", p.getChequeNumber());
            m.put("status", p.getStatus().name());
            m.put("batchId", p.getBatchId());
            return m;
        }).toList();
        return Map.of("total", all.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        ApPayment p = payments.findById(id).orElseThrow(() -> new DomainException("Payment not found."));
        access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, p.getOperatingUnitId());
        Supplier sup = suppliers.findById(p.getSupplierId()).orElseThrow();
        SupplierSite site = sites.findById(p.getSupplierSiteId()).orElseThrow();
        BankAccount bank = bankAccts.findById(p.getBankAccountId()).orElseThrow();
        SupplierBankAccount sb = p.getSupplierBankAccountId() == null ? null
                : supBanks.findById(p.getSupplierBankAccountId()).orElse(null);

        List<Map<String, Object>> invs = invoiceRows(id);
        Map<String, Object> jSummary = p.getGlJournalId() == null ? null : journals.findById(p.getGlJournalId())
                .map(j -> Map.<String, Object>of("id", j.getId(), "number", j.getNumber(), "accountingDate", j.getAccountingDate()))
                .orElse(null);
        Map<String, Object> vjSummary = p.getVoidJournalId() == null ? null : journals.findById(p.getVoidJournalId())
                .map(j -> Map.<String, Object>of("id", j.getId(), "number", j.getNumber(), "accountingDate", j.getAccountingDate()))
                .orElse(null);
        Map<String, Object> voided = voidInfos.findByPaymentId(id)
                .map(v -> Map.<String, Object>of("voidDate", v.getVoidDate(), "reason", v.getReason()))
                .orElse(null);
        String batchNum = p.getBatchId() == null ? null : batches.findById(p.getBatchId()).map(ApPaymentBatch::getNumber).orElse(null);

        BigDecimal gross = invs.stream().map(r -> (BigDecimal) r.get("gross")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal wht = invs.stream().map(r -> (BigDecimal) r.get("wht")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal disc = invs.stream().map(r -> (BigDecimal) r.get("discount")).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", p.getId());
        out.put("number", p.getNumber());
        out.put("operatingUnitId", p.getOperatingUnitId());
        out.put("supplierId", p.getSupplierId());
        out.put("supplierName", sup.getName());
        out.put("siteId", site.getId());
        out.put("siteCode", site.getCode());
        out.put("bankAccountId", p.getBankAccountId());
        out.put("bankAccountName", bank.getName());
        out.put("supplierBankIban", sb == null ? null : sb.getIbanLast4());
        out.put("supplierBankName", sb == null ? null : sb.getBankName());
        out.put("method", p.getMethod().name());
        out.put("paymentDate", p.getPaymentDate());
        out.put("currency", p.getCurrency());
        out.put("rate", p.getRate());
        out.put("amount", p.getAmount());
        out.put("chequeNumber", p.getChequeNumber());
        out.put("status", p.getStatus().name());
        out.put("clearedDate", p.getClearedDate());
        out.put("batchId", p.getBatchId());
        out.put("batchNumber", batchNum);
        out.put("gross", gross);
        out.put("wht", wht);
        out.put("discount", disc);
        out.put("invoices", invs);
        out.put("journal", jSummary);
        out.put("voidJournal", vjSummary);
        out.put("voided", voided);
        return out;
    }

    public Map<String, Object> listBatches(Long ouId, String status) {
        List<Long> ouList = ousFor(ouId);
        if (ouList.isEmpty()) return Map.of("total", 0, "rows", List.of());

        PaymentBatchStatus stFilter = null;
        if (status != null && !status.isBlank()) {
            try { stFilter = PaymentBatchStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        }
        final PaymentBatchStatus fs = stFilter;

        Map<Long, String> bankNames = new HashMap<>();
        bankAccts.findAll().forEach(b -> bankNames.put(b.getId(), b.getName()));

        List<Map<String, Object>> rows = batches.findByOperatingUnitIdInOrderByIdDesc(ouList).stream()
                .filter(b -> fs == null || b.getStatus() == fs)
                .limit(200)
                .map(b -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", b.getId());
                    m.put("number", b.getNumber());
                    m.put("operatingUnitId", b.getOperatingUnitId());
                    m.put("status", b.getStatus().name());
                    m.put("method", b.getMethod().name());
                    m.put("paymentDate", b.getPaymentDate());
                    m.put("payThroughDate", b.getPayThroughDate());
                    m.put("bankAccountName", bankNames.getOrDefault(b.getBankAccountId(), ""));
                    m.put("fileName", b.getFileName());
                    m.put("invoices", batchInvoices.countByBatchId(b.getId()));
                    m.put("payments", payments.countByBatchId(b.getId()));
                    return m;
                }).toList();
        return Map.of("total", rows.size(), "rows", rows);
    }

    public Map<String, Object> batchPreview(long batchId) {
        ApPaymentBatch b = batch(batchId, ApPerm.VIEW);
        BankAccount bank = bankAccts.findById(b.getBankAccountId()).orElseThrow();
        Map<Long, String> sups = new HashMap<>();
        suppliers.findAll().forEach(s -> sups.put(s.getId(), s.getName()));
        Map<Long, String> siteCodes = new HashMap<>();
        sites.findAll().forEach(s -> siteCodes.put(s.getId(), s.getCode()));

        List<Map<String, Object>> payViews = new ArrayList<>();
        Map<String, BigDecimal> curTotals = new LinkedHashMap<>();
        Map<String, Integer> curCounts = new LinkedHashMap<>();

        if (b.getStatus() == PaymentBatchStatus.Confirmed) {
            for (ApPayment p : payments.findByBatchIdOrderByIdAsc(batchId)) {
                List<Map<String, Object>> inv = invoiceRows(p.getId());
                BigDecimal gross = inv.stream().map(r -> (BigDecimal) r.get("gross")).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal wht = inv.stream().map(r -> (BigDecimal) r.get("wht")).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal disc = inv.stream().map(r -> (BigDecimal) r.get("discount")).reduce(BigDecimal.ZERO, BigDecimal::add);

                Map<String, Object> m = new LinkedHashMap<>();
                m.put("paymentId", p.getId());
                m.put("number", p.getNumber());
                m.put("supplierId", p.getSupplierId());
                m.put("supplierName", sups.getOrDefault(p.getSupplierId(), ""));
                m.put("siteId", p.getSupplierSiteId());
                m.put("siteCode", siteCodes.get(p.getSupplierSiteId()));
                m.put("currency", p.getCurrency());
                m.put("gross", gross);
                m.put("wht", wht);
                m.put("discount", disc);
                m.put("cash", p.getAmount());
                m.put("status", p.getStatus().name());
                m.put("invoices", inv);
                payViews.add(m);
                if (p.getStatus() != ApPaymentDocStatus.Voided) {
                    curTotals.merge(p.getCurrency(), p.getAmount(), BigDecimal::add);
                    curCounts.merge(p.getCurrency(), 1, Integer::sum);
                }
            }
        } else if (b.getStatus() == PaymentBatchStatus.Selected) {
            List<Long> ids = batchInvoices.findByBatchId(batchId).stream().map(ApBatchInvoice::getInvoiceId).toList();
            List<ApInvoice> invs = ids.isEmpty() ? List.of() : invoices.findAllById(ids);
            for (Group g : group(invs)) {
                List<PayCalc> calcs = g.invs.stream().map(inv -> compute(inv, ApRules.openBalance(inv), b.getPaymentDate())).toList();
                BigDecimal gross = calcs.stream().map(PayCalc::portion).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal wht = calcs.stream().map(PayCalc::wht).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal disc = calcs.stream().map(PayCalc::disc).reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal cash = calcs.stream().map(PayCalc::cash).reduce(BigDecimal.ZERO, BigDecimal::add);

                List<Map<String, Object>> ci = calcs.stream().map(x -> {
                    Map<String, Object> im = new LinkedHashMap<>();
                    im.put("invoiceId", x.inv().getId());
                    im.put("number", x.inv().getNumber());
                    im.put("supplierInvoiceNumber", x.inv().getSupplierInvoiceNumber());
                    im.put("dueDate", x.inv().getDueDate());
                    im.put("gross", x.portion());
                    im.put("wht", x.wht());
                    im.put("discount", x.disc());
                    im.put("cash", x.cash());
                    return im;
                }).toList();

                Map<String, Object> m = new LinkedHashMap<>();
                m.put("paymentId", null);
                m.put("number", null);
                m.put("supplierId", g.supplierId);
                m.put("supplierName", sups.getOrDefault(g.supplierId, ""));
                m.put("siteId", g.siteId);
                m.put("siteCode", siteCodes.get(g.siteId));
                m.put("currency", g.currency);
                m.put("gross", gross);
                m.put("wht", wht);
                m.put("discount", disc);
                m.put("cash", cash);
                m.put("status", "Selected");
                m.put("invoices", ci);
                payViews.add(m);
                curTotals.merge(g.currency, cash, BigDecimal::add);
                curCounts.merge(g.currency, 1, Integer::sum);
            }
        }

        List<Map<String, Object>> excl = batchExclusions.findByBatchIdOrderByIdAsc(batchId).stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("supplierId", x.getSupplierId());
            m.put("supplierName", sups.get(x.getSupplierId()));
            m.put("supplierSiteId", x.getSupplierSiteId());
            m.put("siteCode", x.getSupplierSiteId() == null ? null : siteCodes.get(x.getSupplierSiteId()));
            m.put("reason", x.getReason());
            return m;
        }).toList();

        List<Map<String, Object>> totals = curTotals.entrySet().stream()
                .map(e -> Map.<String, Object>of("currency", e.getKey(), "count", curCounts.get(e.getKey()), "cash", e.getValue()))
                .toList();

        Map<String, Object> batchHdr = new LinkedHashMap<>();
        batchHdr.put("id", b.getId());
        batchHdr.put("number", b.getNumber());
        batchHdr.put("operatingUnitId", b.getOperatingUnitId());
        batchHdr.put("bankAccountId", b.getBankAccountId());
        batchHdr.put("bankAccountName", bank.getName());
        batchHdr.put("bankAccountCurrency", bank.getCurrency());
        batchHdr.put("method", b.getMethod().name());
        batchHdr.put("paymentDate", b.getPaymentDate());
        batchHdr.put("payThroughDate", b.getPayThroughDate());
        batchHdr.put("supplierId", b.getSupplierId());
        batchHdr.put("status", b.getStatus().name());
        batchHdr.put("fileName", b.getFileName());
        batchHdr.put("fileFormat", bank.getPaymentFileFormat());

        return Map.of("batch", batchHdr, "payments", payViews, "exclusions", excl, "totals", totals);
    }

    private List<Map<String, Object>> invoiceRows(long paymentId) {
        List<ApInvoicePayment> links = invPayments.findByPaymentIdOrderByIdAsc(paymentId);
        List<Long> ids = links.stream().map(ApInvoicePayment::getInvoiceId).toList();
        Map<Long, ApInvoice> invMap = new HashMap<>();
        if (!ids.isEmpty()) invoices.findAllById(ids).forEach(i -> invMap.put(i.getId(), i));
        return links.stream().map(ip -> {
            ApInvoice i = invMap.get(ip.getInvoiceId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("invoiceId", ip.getInvoiceId());
            m.put("number", i == null ? "" : i.getNumber());
            m.put("supplierInvoiceNumber", i == null ? "" : i.getSupplierInvoiceNumber());
            m.put("dueDate", i == null ? null : i.getDueDate());
            m.put("gross", ip.getAmountPaid());
            m.put("wht", ip.getWhtWithheld());
            m.put("discount", ip.getDiscountTaken());
            m.put("cash", ip.getAmountPaid().subtract(ip.getWhtWithheld()).subtract(ip.getDiscountTaken()));
            return m;
        }).toList();
    }

    private List<Long> ousFor(Long ouId) {
        if (ouId != null) {
            access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, ouId);
            return List.of(ouId);
        }
        List<Long> visible = access.visibleOus(ApPerm.VIEW);
        return visible == null ? ous.findAll().stream().map(OperatingUnit::getId).toList() : visible;
    }

    private ApPaymentBatch batch(long id, String perm) {
        ApPaymentBatch b = batches.findById(id).orElseThrow(() -> new DomainException("Payment batch not found."));
        access.ensure(perm, ScopeType.OperatingUnit, b.getOperatingUnitId());
        return b;
    }

    private record GroupKey(long supplierId, long siteId, String currency) {}
    private record Group(long supplierId, long siteId, String currency, List<ApInvoice> invs) {}

    private static List<Group> group(List<ApInvoice> invs) {
        Map<GroupKey, List<ApInvoice>> by = new LinkedHashMap<>();
        for (ApInvoice i : invs) {
            by.computeIfAbsent(new GroupKey(i.getSupplierId(), i.getSupplierSiteId(), i.getCurrency()), k -> new ArrayList<>()).add(i);
        }
        return by.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<GroupKey, List<ApInvoice>> e) -> e.getKey().supplierId())
                        .thenComparingLong(e -> e.getKey().siteId()))
                .map(e -> {
                    List<ApInvoice> sorted = e.getValue().stream()
                            .sorted(Comparator.comparing(ApInvoice::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())).thenComparingLong(ApInvoice::getId))
                            .toList();
                    return new Group(e.getKey().supplierId(), e.getKey().siteId(), e.getKey().currency(), sorted);
                }).toList();
    }

    private String groupProblem(Ctx c, Group g, LocalDate date, PaymentMethod method, Supplier sup, SupplierSite site) {
        String cp = currencyProblem(c, g.currency());
        if (cp != null) return cp;
        try {
            List<SupplierBankAccount> sbs = supBanks.findBySupplierIdOrderByIsPrimaryDescIdAsc(g.supplierId());
            ApRules.ensureSupplierCanTransact(sup, site, true, method == PaymentMethod.BankTransfer, sbs);
        } catch (DomainException ex) {
            return ex.getMessage();
        }
        BigDecimal cash = g.invs().stream().map(i -> compute(i, ApRules.openBalance(i), date).cash())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return cash.compareTo(BigDecimal.ZERO) > 0 ? null : "The net amount payable after credit memos is not positive.";
    }

    private static void settleInvoice(ApInvoice i) {
        if (ApRules.openBalance(i).compareTo(BigDecimal.ZERO) == 0) i.setPaymentStatus(ApPaymentStatus.Paid);
        else if (i.getAmountPaid().compareTo(BigDecimal.ZERO) == 0 && i.getPrepaymentApplied().compareTo(BigDecimal.ZERO) == 0) {
            i.setPaymentStatus(ApPaymentStatus.Unpaid);
        } else {
            i.setPaymentStatus(ApPaymentStatus.PartiallyPaid);
        }
    }
}
