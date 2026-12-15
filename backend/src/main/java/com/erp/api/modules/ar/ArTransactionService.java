package com.erp.api.modules.ar;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.inv.Item;
import com.erp.api.modules.inv.ItemRepository;
import com.erp.api.modules.inv.Uom;
import com.erp.api.modules.inv.UomRepository;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.PaymentTerm;
import com.erp.api.modules.po.PaymentTermRepository;
import com.erp.api.modules.tax.*;
import com.erp.api.modules.zatca.EInvoiceIssuer;
import com.erp.api.modules.zatca.ZatcaDocument;
import com.erp.api.modules.zatca.ZatcaDocumentRepository;
import com.erp.api.modules.zatca.ZatcaInvoiceKind;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class ArTransactionService {
    private final ArTransactionRepository txns;
    private final ArTransactionLineRepository linesRepo;
    private final ArApplicationRepository appsRepo;
    private final ArSetupRepository setups;
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final ItemRepository items;
    private final UomRepository uoms;
    private final PaymentTermRepository terms;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final TaxCodeRepository taxCodes;
    private final TaxService tax;
    private final TaxAccounts taxAccounts;
    private final JournalService journalSvc;
    private final ZatcaDocumentRepository zatcaDocs;
    private final EInvoiceIssuer eInvoiceIssuer;
    private final ArCashCore core;
    private final AccessService access;

    public ArTransactionService(
            ArTransactionRepository txns, ArTransactionLineRepository linesRepo, ArApplicationRepository appsRepo,
            ArSetupRepository setups, CustomerRepository customers, CustomerSiteRepository sites,
            ItemRepository items, UomRepository uoms, PaymentTermRepository terms,
            OperatingUnitRepository ous, LedgerRepository ledgers, CodeCombinationRepository combos,
            TaxCodeRepository taxCodes, TaxService tax, TaxAccounts taxAccounts,
            JournalService journalSvc, ZatcaDocumentRepository zatcaDocs,
            EInvoiceIssuer eInvoiceIssuer, ArCashCore core, AccessService access
    ) {
        this.txns = txns;
        this.linesRepo = linesRepo;
        this.appsRepo = appsRepo;
        this.setups = setups;
        this.customers = customers;
        this.sites = sites;
        this.items = items;
        this.uoms = uoms;
        this.terms = terms;
        this.ous = ous;
        this.ledgers = ledgers;
        this.combos = combos;
        this.taxCodes = taxCodes;
        this.tax = tax;
        this.taxAccounts = taxAccounts;
        this.journalSvc = journalSvc;
        this.zatcaDocs = zatcaDocs;
        this.eInvoiceIssuer = eInvoiceIssuer;
        this.core = core;
        this.access = access;
    }

    public record ArTransactionLineInput(
            ArLineType type, Long itemId, String description, BigDecimal quantity, String uomCode,
            BigDecimal unitPrice, String taxCode, Long revenueAccountId, BigDecimal discountAmount, Long sourceLineId
    ) {}

    public record ArTransactionInput(
            @JsonProperty("class") ArTransactionClass txnClass, long operatingUnitId, long customerId, Long billToSiteId, Long shipToSiteId,
            LocalDate transactionDate, LocalDate glDate, LocalDate supplyDate, String currency, BigDecimal rate,
            Long paymentTermId, ZatcaInvoiceKind zatcaKind, Long referenceTransactionId, String creditReason,
            String customerPo, String description, List<ArTransactionLineInput> lines, String source, Long sourceId
    ) {}

    public record CreditMemoLineRequest(int lineNumber, BigDecimal quantity) {}
    public record CreditMemoRequest(String reason, LocalDate transactionDate, List<CreditMemoLineRequest> lines) {}

    @Transactional
    public ArTransaction createDraft(ArTransactionInput i, boolean systemCall) {
        return save(i, null, systemCall);
    }

    @Transactional
    public ArTransaction updateDraft(long id, ArTransactionInput i) {
        return save(i, id, false);
    }

    private ArTransaction save(ArTransactionInput i, Long id, boolean systemCall) {
        if (!systemCall) access.ensure(ArPerm.TXN_ENTER, ScopeType.OperatingUnit, i.operatingUnitId());
        ArTransaction t;
        if (id != null) {
            t = txns.lockById(id).orElseThrow(() -> new DomainException("Transaction not found."));
            if (t.getStatus() != ArTransactionStatus.Draft) throw new DomainException("Only draft transactions can be changed.");
            if (t.getOperatingUnitId() != i.operatingUnitId()) throw new DomainException("The operating unit of a transaction cannot be changed.");
            if (t.getTxnClass() != i.txnClass()) throw new DomainException("The class of a transaction cannot be changed.");
        } else {
            t = new ArTransaction();
        }

        Customer cust = customers.findById(i.customerId()).orElseThrow(() -> new DomainException("Customer not found."));
        if (!cust.isActive()) throw new DomainException("Customer " + cust.getNumber() + " is inactive.");
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("Add at least one line.");

        CustomerSite billTo = resolveSite(cust.getId(), i.operatingUnitId(), i.billToSiteId(), true);
        CustomerSite shipTo = i.shipToSiteId() == null ? null : resolveSite(cust.getId(), i.operatingUnitId(), i.shipToSiteId(), false);

        LocalDate txnDate = i.transactionDate() != null ? i.transactionDate() : ArRules.today();
        LocalDate glDate = i.glDate() != null ? i.glDate() : txnDate;
        ArTransactionClass cls = i.txnClass() == null ? ArTransactionClass.Invoice : i.txnClass();
        boolean memo = ArRules.isMemo(cls);
        int sign = cls == ArTransactionClass.CreditMemo ? -1 : 1;
        if (memo && (i.creditReason() == null || i.creditReason().isBlank())) {
            throw new DomainException("A credit or debit memo needs a reason.");
        }

        ArTransaction reference = null;
        if (i.referenceTransactionId() != null) {
            if (!memo) throw new DomainException("Only credit and debit memos can reference an invoice.");
            reference = txns.findById(i.referenceTransactionId())
                    .orElseThrow(() -> new DomainException("Referenced invoice not found."));
            if (reference.getTxnClass() != ArTransactionClass.Invoice) throw new DomainException("A memo can only reference an invoice.");
            if (reference.getStatus() != ArTransactionStatus.Complete) throw new DomainException("Invoice " + reference.getNumber() + " is not complete.");
            if (reference.getCustomerId() != cust.getId() || reference.getOperatingUnitId() != i.operatingUnitId()) {
                throw new DomainException("Invoice " + reference.getNumber() + " belongs to another customer or operating unit.");
            }
        }

        ArCashCore.Ctx c = core.ctx(i.operatingUnitId());
        String currency = (i.currency() != null && !i.currency().isBlank() ? i.currency()
                : (reference != null ? reference.getCurrency() : cust.getCurrency())).trim().toUpperCase(Locale.ROOT);
        BigDecimal givenRate = i.rate() != null ? i.rate()
                : (reference != null && reference.getCurrency().equalsIgnoreCase(currency) ? reference.getRate() : null);
        BigDecimal rate = core.rate(currency, c.ledger().getCurrency(), txnDate, givenRate);
        if (reference != null && !reference.getCurrency().equalsIgnoreCase(currency)) {
            throw new DomainException("The memo must be in the invoice currency (" + reference.getCurrency() + ").");
        }
        core.periodId(c.ledger(), glDate);

        List<ArTransactionLine> built = new ArrayList<>();
        int n = 0;
        for (ArTransactionLineInput li : i.lines()) {
            built.add(buildLine(li, ++n, sign, cust, c.setup(), txnDate));
        }

        Set<Long> acctIds = new HashSet<>();
        built.forEach(l -> acctIds.add(l.getRevenueAccountId()));
        long validCount = combos.findByIdIn(acctIds).stream()
                .filter(cc -> Objects.equals(cc.getCoaId(), c.ledger().getCoaId())).count();
        if (validCount != acctIds.size()) {
            throw new DomainException("A revenue account is not a valid account of the operating unit's chart of accounts.");
        }

        BigDecimal taxSum = built.stream().map(ArTransactionLine::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal netSum = built.stream().map(ArTransactionLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = netSum.add(taxSum);
        if (cls == ArTransactionClass.CreditMemo && reference != null) {
            ensureCreditWithinInvoice(reference, total.negate(), id);
        }

        Long termId = i.paymentTermId() != null ? i.paymentTermId()
                : (cust.getPaymentTermId() != null ? cust.getPaymentTermId() : c.setup().getDefaultPaymentTermId());
        if (termId != null && !terms.existsById(termId)) throw new DomainException("Payment term not found.");

        if (id == null) {
            t.setOperatingUnitId(i.operatingUnitId());
            t.setLedgerId(c.ledger().getId());
            t.setTxnClass(cls);
            t.setSource(i.source() == null || i.source().isBlank() ? ArRules.MANUAL : i.source().trim().toUpperCase(Locale.ROOT));
            t.setSourceId(i.sourceId());
            t.setNumber("DRAFT-" + UUID.randomUUID().toString().substring(0, 8));
        } else {
            linesRepo.deleteByTransactionId(t.getId());
            linesRepo.flush();
        }

        t.setCustomerId(cust.getId());
        t.setBillToSiteId(billTo.getId());
        t.setShipToSiteId(shipTo == null ? null : shipTo.getId());
        t.setTransactionDate(txnDate);
        t.setGlDate(glDate);
        t.setSupplyDate(i.supplyDate());
        t.setCurrency(currency);
        t.setRate(rate);
        t.setPaymentTermId(termId);
        t.setZatcaKind(i.zatcaKind() != null ? i.zatcaKind() : cust.getInvoiceKind());
        t.setReferenceTransactionId(reference == null ? null : reference.getId());
        t.setCreditReason(memo ? i.creditReason().trim() : null);
        t.setCustomerPo(clean(i.customerPo()));
        t.setDescription(clean(i.description()));
        t.setStatus(ArTransactionStatus.Draft);
        t.setTaxAmount(taxSum);
        t.setAmount(total);
        ArRules.refreshBalance(t);
        t = txns.saveAndFlush(t);
        if (id == null && t.getNumber().startsWith("DRAFT-")) {
            t.setNumber("DRAFT-" + t.getId());
            t = txns.saveAndFlush(t);
        }

        for (ArTransactionLine l : built) l.setTransactionId(t.getId());
        linesRepo.saveAllAndFlush(built);
        return t;
    }

    private CustomerSite resolveSite(long customerId, long ouId, Long siteId, boolean billTo) {
        CustomerSite site;
        if (siteId != null) {
            site = sites.findByIdAndCustomerId(siteId, customerId)
                    .orElseThrow(() -> new DomainException((billTo ? "Bill-to" : "Ship-to") + " site not found."));
        } else {
            site = sites.findByCustomerIdAndIsActiveTrueOrderByCodeAsc(customerId).stream()
                    .filter(s -> s.getOperatingUnitId() == ouId && (billTo ? s.isBillTo() : s.isShipTo()))
                    .max(Comparator.comparing(CustomerSite::isPrimary).thenComparing(CustomerSite::getId, Comparator.reverseOrder()))
                    .orElseThrow(() -> new DomainException("The customer has no active bill-to site in this operating unit."));
        }
        if (!site.isActive()) throw new DomainException("Site " + site.getCode() + " is inactive.");
        if (site.getOperatingUnitId() != ouId) throw new DomainException("Site " + site.getCode() + " belongs to another operating unit.");
        if (billTo && !site.isBillTo()) throw new DomainException("Site " + site.getCode() + " is not a bill-to site.");
        if (!billTo && !site.isShipTo()) throw new DomainException("Site " + site.getCode() + " is not a ship-to site.");
        return site;
    }

    private ArTransactionLine buildLine(ArTransactionLineInput li, int n, int sign, Customer cust, ArSetup setup, LocalDate date) {
        final int ln = n;
        ArTransactionLine l = new ArTransactionLine();
        l.setLineNumber(ln);
        l.setType(li.type() == null ? ArLineType.Item : li.type());
        l.setItemId(li.itemId());
        String desc = li.description() == null ? "" : li.description().trim();
        String uomCode = clean(li.uomCode());
        if (li.itemId() != null) {
            Item item = items.findById(li.itemId()).orElseThrow(() -> new DomainException("Line " + ln + ": item not found."));
            if (desc.isEmpty()) desc = item.getDescription();
            if (uomCode == null) uomCode = uoms.findById(item.getPrimaryUomId()).map(Uom::getCode).orElse(null);
        }
        if (desc.isEmpty()) throw new DomainException("Line " + ln + ": a description is required.");
        l.setDescription(desc);
        l.setUomCode(uomCode);
        l.setSourceLineId(li.sourceLineId());

        BigDecimal qty = li.quantity().multiply(BigDecimal.valueOf(sign));
        l.setQuantity(qty);
        l.setUnitPrice(li.unitPrice());
        l.setDiscountAmount(li.discountAmount() == null ? BigDecimal.ZERO : li.discountAmount());
        l.setAmount(ArRules.round2(qty.multiply(li.unitPrice())));

        String tCode = (li.taxCode() == null || li.taxCode().isBlank())
                ? (cust.getDefaultTaxCode() == null ? ArRules.STANDARD_VAT_CODE : cust.getDefaultTaxCode())
                : li.taxCode();
        tCode = tCode.trim().toUpperCase(Locale.ROOT);
        l.setTaxCode(tCode);
        TaxService.CalcResult calc = tax.calculate(tCode, date, l.getAmount().abs(), false);
        l.setTaxRate(calc.rate());
        l.setTaxAmount(l.getAmount().signum() < 0 ? calc.tax().negate() : calc.tax());

        long revAcct = li.revenueAccountId() != null ? li.revenueAccountId()
                : (l.getType() == ArLineType.Freight ? setup.getFreightRevenueAccountId() : setup.getRevenueAccountId());
        l.setRevenueAccountId(revAcct);
        return l;
    }

    private void ensureCreditWithinInvoice(ArTransaction invoice, BigDecimal credit, Long selfId) {
        List<ArTransaction> earlierMemos = selfId == null
                ? txns.findByReferenceTransactionIdAndTxnClassAndStatus(invoice.getId(), ArTransactionClass.CreditMemo, ArTransactionStatus.Complete)
                : txns.findByReferenceTransactionIdAndTxnClassAndStatusAndIdNot(invoice.getId(), ArTransactionClass.CreditMemo, ArTransactionStatus.Complete, selfId);
        BigDecimal earlier = earlierMemos.stream().map(ArTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).negate();
        BigDecimal room = invoice.getAmount().subtract(earlier);
        if (credit.compareTo(room) > 0) {
            throw new DomainException("The credit memo (" + credit + ") exceeds what is left to credit on invoice " + invoice.getNumber() + " (" + room + ").");
        }
    }

    @Transactional
    public ArTransaction createCreditMemo(long invoiceId, CreditMemoRequest req) {
        ArTransaction inv = txns.findById(invoiceId).orElseThrow(() -> new DomainException("Transaction not found."));
        if (inv.getTxnClass() != ArTransactionClass.Invoice || inv.getStatus() != ArTransactionStatus.Complete) {
            throw new DomainException("Credit memos can only be created from a complete invoice.");
        }
        List<ArTransactionLine> lines = linesRepo.findByTransactionIdOrderByLineNumberAsc(inv.getId());
        List<ArTransactionLineInput> picked = new ArrayList<>();
        for (ArTransactionLine l : lines) {
            BigDecimal qty = req.lines() == null ? null : req.lines().stream()
                    .filter(x -> x.lineNumber() == l.getLineNumber())
                    .map(CreditMemoLineRequest::quantity)
                    .findFirst().orElse(null);
            if (qty == null) qty = l.getQuantity();
            if (qty.compareTo(BigDecimal.ZERO) < 0 || qty.compareTo(l.getQuantity()) > 0) {
                throw new DomainException("Line " + l.getLineNumber() + ": quantity must be between 0 and " + l.getQuantity() + ".");
            }
            if (qty.compareTo(BigDecimal.ZERO) == 0) continue;
            picked.add(new ArTransactionLineInput(
                    l.getType(), l.getItemId(), l.getDescription(), qty, l.getUomCode(),
                    l.getUnitPrice(), l.getTaxCode(), l.getRevenueAccountId(), BigDecimal.ZERO, l.getSourceLineId()
            ));
        }
        if (picked.isEmpty()) throw new DomainException("Choose at least one line to credit.");
        String reason = (req.reason() == null || req.reason().isBlank()) ? "Credit for invoice " + inv.getNumber() : req.reason().trim();
        LocalDate date = req.transactionDate() != null ? req.transactionDate() : ArRules.today();
        return createDraft(new ArTransactionInput(
                ArTransactionClass.CreditMemo, inv.getOperatingUnitId(), inv.getCustomerId(),
                inv.getBillToSiteId(), inv.getShipToSiteId(), date, null, inv.getSupplyDate(),
                inv.getCurrency(), null, inv.getPaymentTermId(), inv.getZatcaKind(), inv.getId(),
                reason, inv.getCustomerPo(), null, picked, ArRules.MANUAL, null
        ), false);
    }

    @Transactional
    public ArTransaction cancel(long id) {
        ArTransaction t = txns.lockById(id).orElseThrow(() -> new DomainException("Transaction not found."));
        access.ensure(ArPerm.TXN_ENTER, ScopeType.OperatingUnit, t.getOperatingUnitId());
        if (t.getStatus() != ArTransactionStatus.Draft) throw new DomainException("Only draft transactions can be cancelled.");
        t.setStatus(ArTransactionStatus.Cancelled);
        return txns.save(t);
    }

    @Transactional
    public ArTransaction complete(long id) {
        ArTransaction t = completeCore(id, false);
        eInvoiceIssuer.issue(t.getId());
        return t;
    }

    @Transactional
    public ArTransaction createAndComplete(ArTransactionInput i, boolean systemCall) {
        ArTransaction draft = createDraft(i, systemCall);
        ArTransaction t = completeCore(draft.getId(), systemCall);
        eInvoiceIssuer.issue(t.getId());
        return t;
    }

    private ArTransaction completeCore(long id, boolean systemCall) {
        ArTransaction t = txns.lockById(id).orElseThrow(() -> new DomainException("Transaction not found."));
        if (!systemCall) access.ensure(ArPerm.TXN_ENTER, ScopeType.OperatingUnit, t.getOperatingUnitId());
        if (t.getStatus() != ArTransactionStatus.Draft) throw new DomainException("Only draft transactions can be completed.");

        List<ArTransactionLine> lines = linesRepo.findByTransactionIdOrderByLineNumberAsc(t.getId());
        if (lines.isEmpty()) throw new DomainException("The transaction has no lines.");
        Customer cust = customers.findById(t.getCustomerId()).orElseThrow();
        if (!cust.isActive()) throw new DomainException("Customer " + cust.getNumber() + " is inactive.");
        CustomerSite site = sites.findById(t.getBillToSiteId())
                .orElseThrow(() -> new DomainException("Bill-to site not found."));
        if (!site.isActive()) throw new DomainException("Bill-to site " + site.getCode() + " is inactive.");
        if (t.getZatcaKind() == ZatcaInvoiceKind.Standard && !CustomerService.isValidVat(cust.getVatNumber())) {
            throw new DomainException("A Standard (B2B) invoice needs the customer's VAT number: add it to the customer first.");
        }

        ArCashCore.Ctx c = core.ctx(t.getOperatingUnitId());
        long periodId = core.periodId(c.ledger(), t.getGlDate());
        ArTransaction reference = t.getReferenceTransactionId() == null ? null
                : txns.lockById(t.getReferenceTransactionId()).orElse(null);
        if (t.getTxnClass() == ArTransactionClass.CreditMemo && reference != null) {
            ensureCreditWithinInvoice(reference, t.getAmount().negate(), t.getId());
        }
        PaymentTerm term = t.getPaymentTermId() == null ? null : terms.findById(t.getPaymentTermId()).orElse(null);
        t.setNumber(core.nextNumber(ArRules.docType(t.getTxnClass()), ArRules.prefix(t.getTxnClass()), t.getOperatingUnitId(), t.getTransactionDate()));
        t.setDueDate(t.getTransactionDate().plusDays(term == null ? 0 : term.getDueDays()));

        postInvoiceJournal(t, lines, cust, c, periodId);
        t.setStatus(ArTransactionStatus.Complete);
        t.setCompletedAt(Instant.now());
        ArRules.refreshBalance(t);
        t = txns.saveAndFlush(t);

        if (t.getTxnClass() == ArTransactionClass.CreditMemo && reference != null) {
            autoApplyCreditMemo(t, reference);
        }
        return txns.saveAndFlush(t);
    }

    private void postInvoiceJournal(ArTransaction t, List<ArTransactionLine> lines, Customer cust, ArCashCore.Ctx c, long periodId) {
        Map<Long, BigDecimal> net = new LinkedHashMap<>();
        Map<String, TaxCode> codes = new HashMap<>();
        taxCodes.findAll().forEach(tc -> codes.put(tc.getCode(), tc));
        List<TaxService.TaxLineRecord> taxRecs = new ArrayList<>();
        String docType = ArRules.docType(t.getTxnClass());

        for (ArTransactionLine l : lines) {
            BigDecimal fn = ArRules.round2(l.getAmount().multiply(t.getRate()));
            BigDecimal taxFn = ArRules.round2(l.getTaxAmount().multiply(t.getRate()));
            net.merge(l.getRevenueAccountId(), fn.negate(), BigDecimal::add);
            if (taxFn.compareTo(BigDecimal.ZERO) != 0) {
                TaxCode tc = codes.get(l.getTaxCode());
                long taxAcct = taxAccounts.resolve(tc, c.ledger(), TaxAccountKind.Output);
                net.merge(taxAcct, taxFn.negate(), BigDecimal::add);
            }
            net.merge(c.setup().getReceivableAccountId(), fn.add(taxFn), BigDecimal::add);
            taxRecs.add(new TaxService.TaxLineRecord(
                    ArRules.SOURCE_MODULE, docType, t.getId(), String.valueOf(l.getLineNumber()),
                    l.getTaxCode(), TaxDirection.Output, t.getGlDate(), fn, taxFn, BigDecimal.ZERO,
                    c.ledger().getCurrency(), cust.getName(), cust.getVatNumber()
            ));
        }

        List<JournalService.JournalLineInput> jl = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : net.entrySet()) {
            BigDecimal v = e.getValue();
            if (v.compareTo(BigDecimal.ZERO) > 0) jl.add(new JournalService.JournalLineInput(e.getKey(), v, BigDecimal.ZERO, t.getNumber()));
            else if (v.compareTo(BigDecimal.ZERO) < 0) jl.add(new JournalService.JournalLineInput(e.getKey(), BigDecimal.ZERO, v.negate(), t.getNumber()));
        }
        if (jl.size() >= 2) {
            Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                    c.ledger().getId(), "AR " + ArRules.prefix(t.getTxnClass()) + " " + t.getNumber(),
                    cust.getName() + " (" + t.getCurrency() + " " + t.getAmount() + ")",
                    JournalSources.RECEIVABLES, "SALES", periodId, t.getGlDate(),
                    c.ledger().getCurrency(), null, null, false, jl, ArRules.SOURCE_MODULE, t.getNumber()
            ));
            t.setGlJournalId(j.getId());
        }
        for (TaxService.TaxLineRecord r : taxRecs) tax.record(r);
    }

    private void autoApplyCreditMemo(ArTransaction memo, ArTransaction invoice) {
        BigDecimal amt = memo.getAmount().negate().min(invoice.getAmountDue());
        if (amt.compareTo(BigDecimal.ZERO) <= 0) return;
        ArApplication app = new ArApplication();
        app.setCreditMemoId(memo.getId());
        app.setAppliedToTransactionId(invoice.getId());
        app.setKind(ArApplicationKind.Invoice);
        app.setAmount(amt);
        app.setGlDate(memo.getGlDate());
        app.setStatus(ArApplicationStatus.Applied);
        appsRepo.save(app);
        memo.setAmountApplied(memo.getAmountApplied().add(amt));
        invoice.setAmountApplied(invoice.getAmountApplied().add(amt));
        ArRules.refreshBalance(memo);
        ArRules.refreshBalance(invoice);
        txns.save(memo);
        txns.save(invoice);
    }

    public Map<String, Object> list(String cls, String status, String dueStatus, Boolean overdue,
                                    Long customerId, Long ouId, LocalDate from, LocalDate to, String q, int page, int pageSize) {
        List<Long> ouList = core.visibleOus(ArPerm.VIEW, null);
        Set<Long> ouSet = new HashSet<>(ouList);
        LocalDate td = ArRules.today();

        ArTransactionClass cFilter = null;
        if (cls != null && !cls.isBlank()) try { cFilter = ArTransactionClass.valueOf(cls.trim()); } catch (IllegalArgumentException ignored) {}
        ArTransactionStatus sFilter = null;
        if (status != null && !status.isBlank()) try { sFilter = ArTransactionStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        ArDueStatus dFilter = null;
        if (dueStatus != null && !dueStatus.isBlank()) try { dFilter = ArDueStatus.valueOf(dueStatus.trim()); } catch (IllegalArgumentException ignored) {}
        final ArTransactionClass fc = cFilter;
        final ArTransactionStatus fs = sFilter;
        final ArDueStatus fd = dFilter;
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));
        Map<Long, String> ouCodes = new HashMap<>();
        ous.findAll().forEach(o -> ouCodes.put(o.getId(), o.getCode()));
        Map<Long, String> zStatus = new HashMap<>();
        zatcaDocs.findAll().forEach(z -> zStatus.put(z.getTransactionId(), z.getStatus().name()));

        List<ArTransaction> filtered = txns.findAll().stream()
                .filter(t -> ouSet.contains(t.getOperatingUnitId()))
                .filter(t -> fc == null || t.getTxnClass() == fc)
                .filter(t -> fs == null || t.getStatus() == fs)
                .filter(t -> fd == null || (t.getDueDate() != null && t.getDueStatus() == fd && t.getStatus() == ArTransactionStatus.Complete))
                .filter(t -> overdue == null || !overdue || (t.getStatus() == ArTransactionStatus.Complete
                        && t.getTxnClass() != ArTransactionClass.CreditMemo && t.getDueStatus() != ArDueStatus.Closed
                        && t.getDueDate() != null && t.getDueDate().isBefore(td)))
                .filter(t -> customerId == null || t.getCustomerId() == customerId)
                .filter(t -> ouId == null || t.getOperatingUnitId() == ouId)
                .filter(t -> from == null || !t.getTransactionDate().isBefore(from))
                .filter(t -> to == null || !t.getTransactionDate().isAfter(to))
                .filter(t -> {
                    if (needle.isEmpty()) return true;
                    Customer c = custMap.get(t.getCustomerId());
                    return t.getNumber().toLowerCase(Locale.ROOT).contains(needle)
                            || (c != null && c.getName().toLowerCase(Locale.ROOT).contains(needle))
                            || (t.getCustomerPo() != null && t.getCustomerPo().toLowerCase(Locale.ROOT).contains(needle));
                })
                .sorted(Comparator.comparing(ArTransaction::getTransactionDate).reversed().thenComparing(ArTransaction::getId, Comparator.reverseOrder()))
                .toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, filtered.size());
        int toIdx = Math.min(fromIdx + ps, filtered.size());

        List<Map<String, Object>> rows = filtered.subList(fromIdx, toIdx).stream().map(t -> {
            Customer c = custMap.get(t.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("number", t.getNumber());
            m.put("class", t.getTxnClass().name());
            m.put("status", t.getStatus().name());
            m.put("dueStatus", t.getDueStatus().name());
            m.put("customerId", t.getCustomerId());
            m.put("customerName", c == null ? "" : c.getName());
            m.put("customerNumber", c == null ? "" : c.getNumber());
            m.put("ouId", t.getOperatingUnitId());
            m.put("ouCode", ouCodes.getOrDefault(t.getOperatingUnitId(), ""));
            m.put("transactionDate", t.getTransactionDate());
            m.put("glDate", t.getGlDate());
            m.put("dueDate", t.getDueDate());
            m.put("currency", t.getCurrency());
            m.put("amount", t.getAmount());
            m.put("taxAmount", t.getTaxAmount());
            m.put("amountDue", t.getAmountDue());
            m.put("zatcaKind", t.getZatcaKind().name());
            m.put("source", t.getSource());
            m.put("einvoiceStatus", zStatus.get(t.getId()));
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        ArTransaction t = txns.findById(id).orElseThrow(() -> new DomainException("Transaction not found."));
        access.ensure(ArPerm.VIEW, ScopeType.OperatingUnit, t.getOperatingUnitId());
        Customer cust = customers.findById(t.getCustomerId()).orElseThrow();
        CustomerSite bSite = sites.findById(t.getBillToSiteId()).orElse(null);
        CustomerSite sSite = t.getShipToSiteId() == null ? null : sites.findById(t.getShipToSiteId()).orElse(null);
        List<ArTransactionLine> lines = linesRepo.findByTransactionIdOrderByLineNumberAsc(id);
        OperatingUnit ou = ous.findById(t.getOperatingUnitId()).orElseThrow();
        String termName = t.getPaymentTermId() == null ? null : terms.findById(t.getPaymentTermId()).map(PaymentTerm::getName).orElse(null);
        String refNum = t.getReferenceTransactionId() == null ? null : txns.findById(t.getReferenceTransactionId()).map(ArTransaction::getNumber).orElse(null);
        ZatcaDocument doc = zatcaDocs.findByTransactionId(id).orElse(null);

        Map<String, Object> einv = null;
        if (doc != null) {
            einv = new LinkedHashMap<>();
            einv.put("status", doc.getStatus().name());
            einv.put("uuid", doc.getUuid());
            einv.put("icv", doc.getIcv());
            einv.put("submittedAt", doc.getSubmittedAt());
            einv.put("warnings", doc.getWarnings());
            einv.put("errors", doc.getErrors());
            einv.put("attempts", doc.getAttempts());
        }

        List<Map<String, Object>> lineViews = lines.stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("type", l.getType().name());
            m.put("itemId", l.getItemId());
            m.put("description", l.getDescription());
            m.put("quantity", l.getQuantity());
            m.put("uomCode", l.getUomCode());
            m.put("unitPrice", l.getUnitPrice());
            m.put("discountAmount", l.getDiscountAmount());
            m.put("amount", l.getAmount());
            m.put("taxCode", l.getTaxCode());
            m.put("taxRate", l.getTaxRate());
            m.put("taxAmount", l.getTaxAmount());
            m.put("revenueAccountId", l.getRevenueAccountId());
            m.put("sourceLineId", l.getSourceLineId());
            return m;
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", t.getId());
        out.put("number", t.getNumber());
        out.put("class", t.getTxnClass().name());
        out.put("status", t.getStatus().name());
        out.put("dueStatus", t.getDueStatus().name());
        out.put("ouId", t.getOperatingUnitId());
        out.put("ouCode", ou.getCode());
        out.put("ledgerId", t.getLedgerId());
        out.put("customerId", t.getCustomerId());
        out.put("customerNumber", cust.getNumber());
        out.put("customerName", cust.getName());
        out.put("customerVat", cust.getVatNumber());
        out.put("billToSiteId", t.getBillToSiteId());
        out.put("billToSite", bSite == null ? null : bSite.getCode() + " - " + bSite.getName());
        out.put("shipToSiteId", t.getShipToSiteId());
        out.put("shipToSite", sSite == null ? null : sSite.getCode() + " - " + sSite.getName());
        out.put("transactionDate", t.getTransactionDate());
        out.put("glDate", t.getGlDate());
        out.put("supplyDate", t.getSupplyDate());
        out.put("currency", t.getCurrency());
        out.put("rate", t.getRate());
        out.put("paymentTermId", t.getPaymentTermId());
        out.put("paymentTerm", termName);
        out.put("dueDate", t.getDueDate());
        out.put("amount", t.getAmount());
        out.put("taxAmount", t.getTaxAmount());
        out.put("amountApplied", t.getAmountApplied());
        out.put("amountAdjusted", t.getAmountAdjusted());
        out.put("amountDue", t.getAmountDue());
        out.put("zatcaKind", t.getZatcaKind().name());
        out.put("referenceTransactionId", t.getReferenceTransactionId());
        out.put("referenceNumber", refNum);
        out.put("creditReason", t.getCreditReason());
        out.put("customerPo", t.getCustomerPo());
        out.put("description", t.getDescription());
        out.put("source", t.getSource());
        out.put("sourceId", t.getSourceId());
        out.put("glJournalId", t.getGlJournalId());
        out.put("completedAt", t.getCompletedAt());
        out.put("netAmount", t.getAmount().subtract(t.getTaxAmount()));
        out.put("lines", lineViews);
        out.put("einvoice", einv);
        return out;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
