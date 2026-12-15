package com.erp.api.modules.ap;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.*;
import com.erp.api.modules.inv.InventoryOrg;
import com.erp.api.modules.inv.InventoryOrgRepository;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.*;
import com.erp.api.modules.po.*;
import com.erp.api.modules.tax.*;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class InvoiceService {
    public static final String INV_DOC = "AP_INVOICE";

    private final ApInvoiceRepository invoices;
    private final ApInvoiceLineRepository linesRepo;
    private final ApHoldRepository holds;
    private final ApSetupRepository setups;
    private final ApPrepaymentApplicationRepository prepApps;
    private final ApInvoicePaymentRepository invPayments;
    private final ApPaymentRepository payments;
    private final ApPeriodService apPeriods;
    private final ApMatchingService matching;
    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final PaymentTermRepository terms;
    private final PurchaseOrderRepository pos;
    private final PoLineRepository poLines;
    private final PoDistributionRepository poDists;
    private final ReceivingTransactionRepository recvTxns;
    private final ReceiptRepository receipts;
    private final InventoryOrgRepository invOrgs;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ExchangeRateRepository rates;
    private final CodeCombinationRepository combos;
    private final TaxCodeRepository taxCodes;
    private final TaxRateRepository taxRates;
    private final TaxLineRepository taxLines;
    private final TaxService tax;
    private final TaxAccounts taxAccounts;
    private final JournalRepository journals;
    private final JournalService journalSvc;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final WorkflowService wf;
    private final WorkflowInstanceRepository wfInsts;
    private final WorkflowStepRepository wfSteps;
    private final AppUserRepository users;
    private final AccessService access;
    private final CurrentUser currentUser;
    private final EntityManager em;

    public InvoiceService(
            ApInvoiceRepository invoices, ApInvoiceLineRepository linesRepo, ApHoldRepository holds,
            ApSetupRepository setups, ApPrepaymentApplicationRepository prepApps,
            ApInvoicePaymentRepository invPayments, ApPaymentRepository payments,
            ApPeriodService apPeriods, ApMatchingService matching,
            SupplierRepository suppliers, SupplierSiteRepository sites, PaymentTermRepository terms,
            PurchaseOrderRepository pos, PoLineRepository poLines, PoDistributionRepository poDists,
            ReceivingTransactionRepository recvTxns, ReceiptRepository receipts, InventoryOrgRepository invOrgs,
            OperatingUnitRepository ous, LedgerRepository ledgers, ExchangeRateRepository rates,
            CodeCombinationRepository combos, TaxCodeRepository taxCodes, TaxRateRepository taxRates,
            TaxLineRepository taxLines, TaxService tax, TaxAccounts taxAccounts,
            JournalRepository journals, JournalService journalSvc, NumberingService numbering,
            DocumentSequenceRepository seqs, WorkflowService wf, WorkflowInstanceRepository wfInsts,
            WorkflowStepRepository wfSteps, AppUserRepository users, AccessService access,
            CurrentUser currentUser, EntityManager em
    ) {
        this.invoices = invoices;
        this.linesRepo = linesRepo;
        this.holds = holds;
        this.setups = setups;
        this.prepApps = prepApps;
        this.invPayments = invPayments;
        this.payments = payments;
        this.apPeriods = apPeriods;
        this.matching = matching;
        this.suppliers = suppliers;
        this.sites = sites;
        this.terms = terms;
        this.pos = pos;
        this.poLines = poLines;
        this.poDists = poDists;
        this.recvTxns = recvTxns;
        this.receipts = receipts;
        this.invOrgs = invOrgs;
        this.ous = ous;
        this.ledgers = ledgers;
        this.rates = rates;
        this.combos = combos;
        this.taxCodes = taxCodes;
        this.taxRates = taxRates;
        this.taxLines = taxLines;
        this.tax = tax;
        this.taxAccounts = taxAccounts;
        this.journals = journals;
        this.journalSvc = journalSvc;
        this.numbering = numbering;
        this.seqs = seqs;
        this.wf = wf;
        this.wfInsts = wfInsts;
        this.wfSteps = wfSteps;
        this.users = users;
        this.access = access;
        this.currentUser = currentUser;
        this.em = em;
    }

    public record ApInvoiceLineInput(
            ApLineType type,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            String taxCode,
            String whtCode,
            Long poLineId,
            Long poDistributionId,
            Long distributionAccountId,
            Long receivingTransactionId
    ) {}

    public record ApInvoiceInput(
            long operatingUnitId,
            ApInvoiceType type,
            long supplierId,
            long supplierSiteId,
            String supplierInvoiceNumber,
            LocalDate invoiceDate,
            LocalDate glDate,
            String currency,
            BigDecimal rate,
            Long paymentTermId,
            String description,
            List<ApInvoiceLineInput> lines
    ) {}

    public record ApApplyPrepaymentInput(long prepaymentId, BigDecimal amount, LocalDate glDate) {}

    public List<Long> viewableOus() {
        List<Long> visible = access.visibleOus(ApPerm.VIEW);
        if (visible == null) return ous.findAll().stream().map(OperatingUnit::getId).toList();
        return visible;
    }

    private ApSetup setupFor(long ouId) {
        return setups.findByOperatingUnitId(ouId)
                .orElseThrow(() -> new DomainException("Payables setup is missing for this operating unit."));
    }

    private String nextNumber(long ouId, LocalDate date) {
        if (seqs.findByDocumentType(INV_DOC).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(INV_DOC);
            seq.setPrefix("AP");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(INV_DOC, ouId, date);
    }

    private BigDecimal resolveRate(String currency, String functional, LocalDate date, BigDecimal given) {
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

    private BigDecimal calcWht(String whtCode, Residency residency, LocalDate date, BigDecimal absBase) {
        if (whtCode == null || whtCode.isBlank() || absBase.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO;
        TaxCode tc = taxCodes.findByCodeAndIsActiveTrue(whtCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new DomainException("Unknown or inactive WHT code " + whtCode + "."));
        if (tc.getTaxType() != TaxKind.Wht) throw new DomainException("Tax code " + tc.getCode() + " is not a WHT code.");
        if (!taxRates.findByTaxCodeIdOrderByEffectiveFromAsc(tc.getId()).isEmpty()) {
            return tax.calculate(tc.getCode(), date, absBase, false).tax();
        }
        return tax.wht(tc.getCategory(), residency, date, absBase).withheld();
    }

    @Transactional
    public ApInvoice save(ApInvoiceInput i, Long existingId, Long sourceReceivingTxnId) {
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, i.operatingUnitId());
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("Add at least one invoice line.");
        OperatingUnit ou = ous.findById(i.operatingUnitId()).filter(OperatingUnit::isActive)
                .orElseThrow(() -> new DomainException("Operating unit not found or inactive."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        ApSetup setup = setupFor(ou.getId());

        Supplier sup = suppliers.findById(i.supplierId()).orElseThrow(() -> new DomainException("Supplier not found."));
        SupplierSite site = sites.findById(i.supplierSiteId()).orElseThrow(() -> new DomainException("Supplier site not found."));
        ApRules.ensureSupplierCanTransact(sup, site, false, false, List.of());

        String supInvNo = i.supplierInvoiceNumber() == null ? "" : i.supplierInvoiceNumber().trim();
        if (supInvNo.isEmpty()) throw new DomainException("Supplier invoice number is required.");

        ApInvoice inv;
        if (existingId != null) {
            inv = invoices.lockById(existingId).orElseThrow(() -> new DomainException("Invoice not found."));
            if (inv.getStatus() == ApInvoiceStatus.Cancelled) throw new DomainException("Cancelled invoices cannot be changed.");
            if (inv.getOperatingUnitId() != i.operatingUnitId()) throw new DomainException("Operating unit cannot be changed.");
            if (inv.getType() != i.type()) throw new DomainException("Invoice type cannot be changed.");
            if (inv.getStatus() == ApInvoiceStatus.Validated) {
                ensureUntouched(inv);
                unaccount(inv, true);
                inv.setStatus(ApInvoiceStatus.Draft);
            }
            if (invoices.existsBySupplierIdAndSupplierInvoiceNumberAndStatusNotAndIdNot(
                    sup.getId(), supInvNo, ApInvoiceStatus.Cancelled, inv.getId())) {
                throw new DomainException("Supplier invoice number " + supInvNo + " already exists for this supplier.");
            }
        } else {
            if (invoices.existsBySupplierIdAndSupplierInvoiceNumberAndStatusNot(sup.getId(), supInvNo, ApInvoiceStatus.Cancelled)) {
                throw new DomainException("Supplier invoice number " + supInvNo + " already exists for this supplier.");
            }
            inv = new ApInvoice();
            inv.setOperatingUnitId(ou.getId());
            inv.setLedgerId(ledger.getId());
            inv.setType(i.type() == null ? ApInvoiceType.Standard : i.type());
            inv.setNumber(nextNumber(ou.getId(), i.glDate() != null ? i.glDate() : i.invoiceDate()));
            inv.setSourceReceivingTxnId(sourceReceivingTxnId);
        }

        LocalDate invDate = i.invoiceDate() != null ? i.invoiceDate() : LocalDate.now(ZoneOffset.UTC);
        LocalDate glDate = i.glDate() != null ? i.glDate() : invDate;
        apPeriods.resolveOpenPeriodId(ledger, glDate);

        String currency = (i.currency() != null && !i.currency().isBlank() ? i.currency() : sup.getCurrency())
                .trim().toUpperCase(Locale.ROOT);
        BigDecimal rate = resolveRate(currency, ledger.getCurrency(), glDate, i.rate());

        inv.setSupplierId(sup.getId());
        inv.setSupplierSiteId(site.getId());
        inv.setSupplierInvoiceNumber(supInvNo);
        inv.setInvoiceDate(invDate);
        inv.setGlDate(glDate);
        inv.setCurrency(currency);
        inv.setRate(rate);
        inv.setPaymentTermId(i.paymentTermId() != null ? i.paymentTermId() : sup.getPaymentTermId());
        inv.setDescription(i.description() == null ? null : i.description().trim());
        inv.setLiabilityAccountId(site.getLiabilityAccountId() != null ? site.getLiabilityAccountId() : setup.getLiabilityAccountId());

        boolean memo = inv.getType() == ApInvoiceType.CreditMemo || inv.getType() == ApInvoiceType.DebitMemo;
        Residency residency = "SA".equalsIgnoreCase(sup.getCountryCode()) ? Residency.Resident : Residency.NonResident;
        String defaultWhtCode = sup.isWhtApplicable() && sup.getWhtTaxCodeId() != null
                ? taxCodes.findById(sup.getWhtTaxCodeId()).map(TaxCode::getCode).orElse(null)
                : null;

        List<ApInvoiceLine> built = new ArrayList<>();
        BigDecimal netSum = BigDecimal.ZERO;
        BigDecimal taxSum = BigDecimal.ZERO;
        BigDecimal whtSum = BigDecimal.ZERO;
        Long firstPoId = null;
        int n = 0;

        for (ApInvoiceLineInput li : i.lines()) {
            final int ln = ++n;
            ApInvoiceLine line = new ApInvoiceLine();
            line.setLineNumber(ln);
            line.setType(li.type() == null ? ApLineType.Item : li.type());
            line.setReceivingTransactionId(li.receivingTransactionId());
            if (li.receivingTransactionId() != null) {
                ReceivingTransaction rt = recvTxns.findById(li.receivingTransactionId()).orElse(null);
                if (rt != null) line.setReceiptId(rt.getReceiptId());
            }

            BigDecimal baseAmt;
            if (li.poLineId() != null) {
                PoLine pl = poLines.findById(li.poLineId())
                        .orElseThrow(() -> new DomainException("Line " + ln + ": PO line not found."));
                PurchaseOrder po = pos.findById(pl.getPoId()).orElseThrow();
                if (po.getSupplierId() != sup.getId() || po.getOperatingUnitId() != ou.getId()) {
                    throw new DomainException("Line " + ln + ": PO belongs to a different supplier or operating unit.");
                }
                if (!po.getCurrency().equalsIgnoreCase(currency)) {
                    throw new DomainException("Line " + ln + ": PO currency does not match invoice currency.");
                }
                if (firstPoId == null) firstPoId = po.getId();
                line.setPoLineId(pl.getId());
                line.setMatchBasis(pl.getItemId() != null ? MatchBasis.ThreeWay : MatchBasis.TwoWay);

                List<PoDistribution> dists = poDists.findByPoLineIdOrderByIdAsc(pl.getId());
                PoDistribution pd = li.poDistributionId() != null
                        ? poDists.findById(li.poDistributionId()).orElseThrow(() -> new DomainException("Line " + ln + ": PO distribution not found."))
                        : (dists.isEmpty() ? null : dists.get(0));
                if (pd != null) {
                    line.setPoDistributionId(pd.getId());
                    Long distAcct = null;
                    if (pd.getDestinationType() == DestinationType.Inventory && pd.getDestinationOrgId() != null) {
                        distAcct = invOrgs.findById(pd.getDestinationOrgId())
                                .map(InventoryOrg::getReceivingAccountId).orElse(null);
                    }
                    line.setDistributionAccountId(distAcct != null ? distAcct : pd.getChargeAccountId());
                } else {
                    if (li.distributionAccountId() == null) {
                        throw new DomainException("Line " + ln + ": distribution account is required.");
                    }
                    line.setDistributionAccountId(li.distributionAccountId());
                }

                BigDecimal qty = li.quantity() != null ? li.quantity() : BigDecimal.ONE;
                BigDecimal unitPrice = li.unitPrice() != null ? li.unitPrice() : pl.getUnitPrice();
                if (qty.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new DomainException("Line " + ln + ": matched quantity must be positive.");
                }
                line.setQuantity(qty);
                line.setUnitPrice(unitPrice);
                line.setDescription(li.description() == null || li.description().isBlank() ? pl.getDescription() : li.description().trim());
                baseAmt = ApRules.round2(qty.multiply(unitPrice));
                if (memo && baseAmt.compareTo(BigDecimal.ZERO) > 0) baseAmt = baseAmt.negate();
            } else {
                line.setMatchBasis(MatchBasis.None);
                String desc = li.description() == null ? "" : li.description().trim();
                if (desc.isEmpty()) throw new DomainException("Line " + ln + ": description is required.");
                line.setDescription(desc);

                if (inv.getType() == ApInvoiceType.Prepayment) {
                    line.setDistributionAccountId(setup.getPrepaymentAccountId());
                } else {
                    if (li.distributionAccountId() == null) {
                        throw new DomainException("Line " + ln + ": distribution account is required.");
                    }
                    CodeCombination cc = combos.findById(li.distributionAccountId())
                            .filter(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()) && c.isEnabled() && c.isAllowPosting())
                            .orElseThrow(() -> new DomainException("Line " + ln + ": distribution account is not postable in this ledger."));
                    line.setDistributionAccountId(cc.getId());
                }
                if (li.amount() != null) {
                    baseAmt = ApRules.round2(li.amount());
                } else if (li.quantity() != null && li.unitPrice() != null) {
                    baseAmt = ApRules.round2(li.quantity().multiply(li.unitPrice()));
                } else {
                    throw new DomainException("Line " + ln + ": amount is required.");
                }
                if (baseAmt.compareTo(BigDecimal.ZERO) == 0) {
                    throw new DomainException("Line " + ln + ": amount must not be zero.");
                }
                if (memo && baseAmt.compareTo(BigDecimal.ZERO) > 0) baseAmt = baseAmt.negate();
                line.setQuantity(li.quantity());
                line.setUnitPrice(li.unitPrice());
            }

            String tCode = li.taxCode() == null || li.taxCode().isBlank() ? null : li.taxCode().trim().toUpperCase(Locale.ROOT);
            BigDecimal taxAmt = BigDecimal.ZERO;
            if (tCode != null) {
                BigDecimal absTax = tax.calculate(tCode, invDate, baseAmt.abs(), false).tax();
                taxAmt = baseAmt.signum() < 0 ? absTax.negate() : absTax;
            }

            String wCode = li.whtCode() != null && !li.whtCode().isBlank()
                    ? li.whtCode().trim().toUpperCase(Locale.ROOT)
                    : (inv.getType() == ApInvoiceType.Standard ? defaultWhtCode : null);
            BigDecimal whtAmt = BigDecimal.ZERO;
            if (wCode != null) {
                BigDecimal absWht = calcWht(wCode, residency, invDate, baseAmt.abs());
                whtAmt = baseAmt.signum() < 0 ? absWht.negate() : absWht;
            }

            line.setAmount(baseAmt);
            line.setTaxCode(tCode);
            line.setTaxAmount(taxAmt);
            line.setWhtCode(wCode);
            line.setWhtAmount(whtAmt);
            built.add(line);

            netSum = netSum.add(baseAmt);
            taxSum = taxSum.add(taxAmt);
            whtSum = whtSum.add(whtAmt);
        }

        BigDecimal total = netSum.add(taxSum);
        if (!memo && total.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("Invoice total must be greater than zero.");
        }
        if (memo && total.compareTo(BigDecimal.ZERO) >= 0) {
            throw new DomainException("Credit/debit memo total must be negative.");
        }

        inv.setPoId(firstPoId);
        inv.setAmount(total);
        inv.setTaxAmount(taxSum);
        inv.setWhtAmount(whtSum);

        if (inv.getPaymentTermId() != null) {
            PaymentTerm pt = terms.findById(inv.getPaymentTermId()).orElse(null);
            if (pt != null) {
                inv.setDueDate(invDate.plusDays(pt.getDueDays()));
                if (pt.getDiscountDays() != null && pt.getDiscountPercent() != null && !memo) {
                    inv.setDiscountDate(invDate.plusDays(pt.getDiscountDays()));
                    inv.setDiscountAmount(ApRules.round2(total.multiply(pt.getDiscountPercent()).divide(BigDecimal.valueOf(100), 6, java.math.RoundingMode.HALF_UP)));
                } else {
                    inv.setDiscountDate(null);
                    inv.setDiscountAmount(BigDecimal.ZERO);
                }
            }
        } else {
            inv.setDueDate(invDate);
            inv.setDiscountDate(null);
            inv.setDiscountAmount(BigDecimal.ZERO);
        }

        BigDecimal fnTotal = ApRules.round2(total.abs().multiply(rate));
        boolean needsApproval = inv.getType() == ApInvoiceType.Standard
                && setup.getInvoiceApprovalThreshold() != null
                && fnTotal.compareTo(setup.getInvoiceApprovalThreshold()) >= 0;
        inv.setApprovalStatus(needsApproval ? ApApprovalStatus.Required : ApApprovalStatus.NotRequired);
        inv.setStatus(ApInvoiceStatus.Draft);
        inv.setPaymentStatus(ApPaymentStatus.Unpaid);

        invoices.saveAndFlush(inv);
        if (existingId != null) {
            linesRepo.deleteByInvoiceId(inv.getId());
            linesRepo.flush();
        }
        for (ApInvoiceLine l : built) l.setInvoiceId(inv.getId());
        linesRepo.saveAll(built);
        return inv;
    }

    @Transactional
    public ApInvoice validate(long id) {
        ApInvoice inv = invoices.lockById(id).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        if (inv.getStatus() == ApInvoiceStatus.Cancelled) throw new DomainException("Cancelled invoices cannot be validated.");
        if (inv.getStatus() == ApInvoiceStatus.Validated) throw new DomainException("Invoice is already validated.");

        Ledger ledger = ledgers.findById(inv.getLedgerId()).orElseThrow();
        apPeriods.resolveOpenPeriodId(ledger, inv.getGlDate());
        ApSetup setup = setupFor(inv.getOperatingUnitId());
        Supplier sup = suppliers.findById(inv.getSupplierId()).orElseThrow();
        List<ApInvoiceLine> lines = linesRepo.findByInvoiceIdOrderByLineNumberAsc(inv.getId());

        matching.evaluateHolds(inv, lines, sup, setup);
        accountInvoice(inv, lines, ledger, sup, setup);
        matching.applyBilled(inv, lines, 1);
        inv.setStatus(ApInvoiceStatus.Validated);
        invoices.save(inv);
        return inv;
    }

    private void accountInvoice(ApInvoice inv, List<ApInvoiceLine> lines, Ledger ledger, Supplier sup, ApSetup setup) {
        long periodId = apPeriods.resolveOpenPeriodId(ledger, inv.getGlDate());
        Map<Long, BigDecimal> net = new LinkedHashMap<>();
        List<TaxService.TaxLineRecord> taxRecs = new ArrayList<>();

        Map<Long, PoLine> plMap = new HashMap<>();
        List<Long> plIds = lines.stream().map(ApInvoiceLine::getPoLineId).filter(Objects::nonNull).distinct().toList();
        if (!plIds.isEmpty()) poLines.findAllById(plIds).forEach(p -> plMap.put(p.getId(), p));

        for (ApInvoiceLine l : lines) {
            BigDecimal cost = ApRules.round2(l.getAmount().multiply(inv.getRate()));
            if (l.getTaxCode() != null && l.getTaxAmount().compareTo(BigDecimal.ZERO) != 0) {
                TaxCode tc = taxCodes.findByCodeAndIsActiveTrue(l.getTaxCode()).orElseThrow();
                long taxAcct = taxAccounts.resolve(tc, ledger, TaxAccountKind.Input);
                TaxService.CalcResult calc = tax.calculate(tc.getCode(), inv.getInvoiceDate(), l.getAmount().abs(), false);
                BigDecimal recAmt = l.getAmount().signum() < 0 ? calc.recoverable().negate() : calc.recoverable();
                BigDecimal nonRecAmt = l.getTaxAmount().subtract(recAmt);
                BigDecimal recFn = ApRules.round2(recAmt.multiply(inv.getRate()));
                BigDecimal nonRecFn = ApRules.round2(nonRecAmt.multiply(inv.getRate()));
                if (recFn.compareTo(BigDecimal.ZERO) != 0) net.merge(taxAcct, recFn, BigDecimal::add);
                if (nonRecFn.compareTo(BigDecimal.ZERO) != 0) net.merge(l.getDistributionAccountId(), nonRecFn, BigDecimal::add);
                taxRecs.add(new TaxService.TaxLineRecord(
                        ApRules.SOURCE_MODULE, ApRules.DOC_TYPE, inv.getId(), String.valueOf(l.getLineNumber()),
                        tc.getCode(), TaxDirection.Input, inv.getGlDate(),
                        l.getAmount(), l.getTaxAmount(), recAmt, inv.getCurrency(), sup.getName(), sup.getVatNumber()
                ));
            }
            if (l.getMatchBasis() != MatchBasis.None && l.getPoLineId() != null && l.getQuantity() != null) {
                PoLine pl = plMap.get(l.getPoLineId());
                if (pl != null) {
                    BigDecimal expected = ApRules.round2(l.getQuantity().multiply(pl.getUnitPrice()));
                    if (inv.getType() == ApInvoiceType.CreditMemo || inv.getType() == ApInvoiceType.DebitMemo) {
                        expected = expected.negate();
                    }
                    BigDecimal expFn = ApRules.round2(expected.multiply(inv.getRate()));
                    BigDecimal varFn = cost.subtract(expFn);
                    if (expFn.compareTo(BigDecimal.ZERO) != 0) net.merge(l.getDistributionAccountId(), expFn, BigDecimal::add);
                    if (varFn.compareTo(BigDecimal.ZERO) != 0) net.merge(setup.getPriceVarianceAccountId(), varFn, BigDecimal::add);
                    continue;
                }
            }
            if (cost.compareTo(BigDecimal.ZERO) != 0) net.merge(l.getDistributionAccountId(), cost, BigDecimal::add);
        }

        BigDecimal total = net.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<JournalService.JournalLineInput> jl = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : net.entrySet()) {
            BigDecimal v = e.getValue();
            if (v.compareTo(BigDecimal.ZERO) > 0) jl.add(new JournalService.JournalLineInput(e.getKey(), v, BigDecimal.ZERO, "Invoice " + inv.getNumber()));
            else if (v.compareTo(BigDecimal.ZERO) < 0) jl.add(new JournalService.JournalLineInput(e.getKey(), BigDecimal.ZERO, v.negate(), "Invoice " + inv.getNumber()));
        }
        long liability = ApRules.liabilityAccount(inv, setup);
        if (total.compareTo(BigDecimal.ZERO) > 0) jl.add(new JournalService.JournalLineInput(liability, BigDecimal.ZERO, total, "Invoice " + inv.getNumber()));
        else if (total.compareTo(BigDecimal.ZERO) < 0) jl.add(new JournalService.JournalLineInput(liability, total.negate(), BigDecimal.ZERO, "Invoice " + inv.getNumber()));

        if (jl.size() >= 2) {
            Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                    ledger.getId(), "AP invoice " + inv.getNumber(),
                    sup.getName() + " " + inv.getSupplierInvoiceNumber() + " (" + inv.getCurrency() + " " + inv.getAmount() + ")",
                    JournalSources.PAYABLES, "Purchase Invoices", periodId, inv.getGlDate(),
                    ledger.getCurrency(), null, null, false, jl, ApRules.SOURCE_MODULE, inv.getNumber()
            ));
            inv.setGlJournalId(j.getId());
            for (TaxService.TaxLineRecord tr : taxRecs) tax.record(tr);
        }
    }

    private void unaccount(ApInvoice inv, boolean clearJournal) {
        List<ApInvoiceLine> lines = linesRepo.findByInvoiceIdOrderByLineNumberAsc(inv.getId());
        if (inv.getGlJournalId() != null) {
            Journal j = journals.findById(inv.getGlJournalId()).orElseThrow();
            journalSvc.reverse(j.getId(), j.getPeriodId(), j.getAccountingDate(), true);
            if (clearJournal) inv.setGlJournalId(null);
        }
        List<TaxLine> toRemove = taxLines.findAll().stream()
                .filter(t -> ApRules.SOURCE_MODULE.equals(t.getSourceModule())
                        && ApRules.DOC_TYPE.equals(t.getDocumentType())
                        && t.getDocumentId() == inv.getId())
                .toList();
        if (!toRemove.isEmpty()) taxLines.deleteAll(toRemove);
        matching.applyBilled(inv, lines, -1);
    }

    private void ensureUntouched(ApInvoice inv) {
        if (inv.getAmountPaid().compareTo(BigDecimal.ZERO) != 0 || inv.getPaymentStatus() != ApPaymentStatus.Unpaid) {
            throw new DomainException("The invoice has payments.");
        }
        if (inv.getPrepaymentApplied().compareTo(BigDecimal.ZERO) != 0) {
            throw new DomainException("A prepayment is applied to (or from) this invoice: unapply it first.");
        }
        if (inv.getApprovalStatus() == ApApprovalStatus.Pending) {
            throw new DomainException("The invoice is awaiting approval.");
        }
    }

    @Transactional
    public ApInvoice cancel(long id, String reason) {
        ApInvoice inv = invoices.lockById(id).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        if (inv.getStatus() == ApInvoiceStatus.Cancelled) throw new DomainException("The invoice is already cancelled.");
        ensureUntouched(inv);
        if (inv.getStatus() == ApInvoiceStatus.Validated) unaccount(inv, false);
        inv.setStatus(ApInvoiceStatus.Cancelled);
        inv.setHasOpenHolds(false);
        String note = " [Cancelled: " + (reason == null ? "" : reason.trim()) + "]";
        String desc = ((inv.getDescription() == null ? "" : inv.getDescription()) + note).trim();
        inv.setDescription(desc.length() > 500 ? desc.substring(0, 500) : desc);
        return invoices.save(inv);
    }

    @Transactional
    public ApHold addHold(long id, String reason) {
        ApInvoice inv = invoices.lockById(id).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        if (inv.getStatus() == ApInvoiceStatus.Cancelled) throw new DomainException("A cancelled invoice cannot be put on hold.");
        ApHold h = new ApHold();
        h.setInvoiceId(id);
        h.setHoldCode(ApRules.MANUAL);
        h.setReason(reason == null ? "" : reason.trim());
        h.setStatus(HoldStatus.Open);
        holds.save(h);
        inv.setHasOpenHolds(true);
        invoices.save(inv);
        return h;
    }

    @Transactional
    public ApHold releaseHold(long holdId, String reason) {
        ApHold h = holds.findById(holdId).orElseThrow(() -> new DomainException("Hold not found."));
        ApInvoice inv = invoices.lockById(h.getInvoiceId()).orElseThrow();
        access.ensure(ApPerm.HOLD_RELEASE, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        if (reason == null || reason.isBlank()) throw new DomainException("A reason is required to release a hold.");
        if (h.getStatus() != HoldStatus.Open) throw new DomainException("The hold is already released.");
        h.setStatus(HoldStatus.Released);
        h.setReleasedBy(currentUser.getId());
        h.setReleasedAt(Instant.now());
        h.setReleaseReason(reason.trim());
        holds.saveAndFlush(h);
        inv.setHasOpenHolds(holds.existsByInvoiceIdAndStatus(inv.getId(), HoldStatus.Open));
        invoices.save(inv);
        return h;
    }

    @Transactional
    public ApInvoice submitApproval(long id) {
        ApInvoice inv = invoices.lockById(id).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        if (inv.getStatus() != ApInvoiceStatus.Validated) throw new DomainException("Only validated invoices can be submitted for approval.");
        if (inv.getApprovalStatus() != ApApprovalStatus.Required && inv.getApprovalStatus() != ApApprovalStatus.Rejected) {
            throw new DomainException("The invoice approval status is " + inv.getApprovalStatus() + ".");
        }
        inv.setApprovalStatus(ApApprovalStatus.Pending);
        invoices.saveAndFlush(inv);
        wf.submit(ApRules.DOC_TYPE, inv.getId(), ApRules.round2(inv.getAmount().abs().multiply(inv.getRate())), inv.getOperatingUnitId(), false, null);
        return inv;
    }

    @Transactional
    public ApPrepaymentApplication applyPrepayment(long invoiceId, ApApplyPrepaymentInput i) {
        ApInvoice inv = invoices.lockById(invoiceId).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        ApInvoice pre = invoices.lockById(i.prepaymentId()).orElseThrow(() -> new DomainException("Prepayment not found."));
        if (inv.getType() != ApInvoiceType.Standard || inv.getStatus() != ApInvoiceStatus.Validated) {
            throw new DomainException("Prepayments are applied to validated standard invoices.");
        }
        if (pre.getType() != ApInvoiceType.Prepayment || pre.getStatus() != ApInvoiceStatus.Validated) {
            throw new DomainException("The source must be a validated prepayment.");
        }
        if (pre.getSupplierId() != inv.getSupplierId() || pre.getOperatingUnitId() != inv.getOperatingUnitId()) {
            throw new DomainException("The prepayment belongs to another supplier or operating unit.");
        }
        if (!pre.getCurrency().equalsIgnoreCase(inv.getCurrency())) {
            throw new DomainException("The prepayment and the invoice must have the same currency.");
        }
        if (pre.getAmountPaid().compareTo(pre.getAmount()) < 0) {
            throw new DomainException("The prepayment must be fully paid before it can be applied.");
        }
        BigDecimal availPre = pre.getAmount().subtract(pre.getPrepaymentApplied());
        if (i.amount().compareTo(BigDecimal.ZERO) <= 0 || i.amount().compareTo(availPre) > 0) {
            throw new DomainException("Only " + availPre + " of the prepayment is left to apply.");
        }
        BigDecimal openInv = ApRules.openBalance(inv);
        if (i.amount().compareTo(openInv) > 0) {
            throw new DomainException("The invoice has only " + openInv + " left to pay.");
        }

        ApSetup setup = setupFor(inv.getOperatingUnitId());
        Ledger ledger = ledgers.findById(inv.getLedgerId()).orElseThrow();
        LocalDate date = i.glDate() != null ? i.glDate() : (inv.getGlDate().isAfter(pre.getGlDate()) ? inv.getGlDate() : pre.getGlDate());
        long periodId = apPeriods.resolveOpenPeriodId(ledger, date);
        BigDecimal fn = ApRules.round2(i.amount().multiply(pre.getRate()));

        Journal j = journalSvc.createAndPost(new JournalService.JournalInput(
                ledger.getId(), "Prepayment " + pre.getNumber() + " applied to " + inv.getNumber(),
                "Prepayment " + pre.getNumber() + " applied to invoice " + inv.getNumber(),
                JournalSources.PAYABLES, "Purchase Invoices", periodId, date, ledger.getCurrency(), null, null, false,
                List.of(
                        new JournalService.JournalLineInput(ApRules.liabilityAccount(inv, setup), fn, BigDecimal.ZERO, "Prepayment " + pre.getNumber()),
                        new JournalService.JournalLineInput(setup.getPrepaymentAccountId(), BigDecimal.ZERO, fn, "Prepayment " + pre.getNumber())
                ),
                ApRules.SOURCE_MODULE, inv.getNumber()
        ));

        ApPrepaymentApplication app = new ApPrepaymentApplication();
        app.setPrepaymentId(pre.getId());
        app.setInvoiceId(inv.getId());
        app.setAmount(i.amount());
        app.setGlDate(date);
        app.setGlJournalId(j.getId());
        prepApps.save(app);

        pre.setPrepaymentApplied(pre.getPrepaymentApplied().add(i.amount()));
        inv.setPrepaymentApplied(inv.getPrepaymentApplied().add(i.amount()));
        inv.setPaymentStatus(settleStatus(inv));
        invoices.save(pre);
        invoices.save(inv);
        return app;
    }

    @Transactional
    public void unapplyPrepayment(long invoiceId, long applicationId) {
        ApInvoice inv = invoices.lockById(invoiceId).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.INVOICE_ENTER, ScopeType.OperatingUnit, inv.getOperatingUnitId());
        ApPrepaymentApplication app = prepApps.findById(applicationId)
                .filter(a -> a.getInvoiceId() == invoiceId)
                .orElseThrow(() -> new DomainException("Prepayment application not found."));
        ApInvoice pre = invoices.lockById(app.getPrepaymentId()).orElseThrow();
        if (app.getGlJournalId() != null) {
            Journal j = journals.findById(app.getGlJournalId()).orElseThrow();
            journalSvc.reverse(j.getId(), j.getPeriodId(), j.getAccountingDate(), true);
        }
        pre.setPrepaymentApplied(pre.getPrepaymentApplied().subtract(app.getAmount()));
        inv.setPrepaymentApplied(inv.getPrepaymentApplied().subtract(app.getAmount()));
        inv.setPaymentStatus(settleStatus(inv));
        prepApps.delete(app);
        invoices.save(pre);
        invoices.save(inv);
    }

    @Transactional
    public ApInvoice debitMemoFromReturn(long receivingTransactionId) {
        ReceivingTransaction t = recvTxns.findById(receivingTransactionId)
                .orElseThrow(() -> new DomainException("Receiving transaction not found."));
        if (t.getType() != ReceivingTxnType.ReturnToVendor) {
            throw new DomainException("Only a return to vendor can be turned into a debit memo.");
        }
        if (invoices.existsBySourceReceivingTxnIdAndStatusNot(t.getId(), ApInvoiceStatus.Cancelled)) {
            throw new DomainException("A debit memo already exists for this return.");
        }
        PoLine pl = poLines.findById(t.getPoLineId()).orElseThrow();
        PurchaseOrder po = pos.findById(pl.getPoId()).orElseThrow();
        Receipt r = receipts.findById(t.getReceiptId()).orElseThrow();

        ApInvoiceInput input = new ApInvoiceInput(
                po.getOperatingUnitId(), ApInvoiceType.DebitMemo, po.getSupplierId(), po.getSupplierSiteId(),
                "RTV-" + r.getNumber() + "-" + t.getId(), t.getTransactionDate(), null, po.getCurrency(), null, null,
                "Return to vendor " + r.getNumber(),
                List.of(new ApInvoiceLineInput(ApLineType.Item, null, t.getQuantity(), pl.getUnitPrice(),
                        null, pl.getTaxCode(), null, pl.getId(), t.getPoDistributionId(), null, null))
        );
        return save(input, null, t.getId());
    }

    public List<Map<String, Object>> candidates(long supplierId, String poNumber) {
        return matching.candidates(supplierId, poNumber, viewableOus());
    }

    public Map<String, Object> list(String status, Long supplierId, Long ouId, Boolean onHold, Boolean payable, String q, int page, int pageSize) {
        Set<Long> ousSet = new HashSet<>(viewableOus());
        if (ousSet.isEmpty()) return Map.of("total", 0, "rows", List.of());

        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));
        Map<Long, OperatingUnit> ouMap = new HashMap<>();
        ous.findAll().forEach(o -> ouMap.put(o.getId(), o));

        ApInvoiceStatus stFilter = null;
        if (status != null && !status.isBlank()) {
            try { stFilter = ApInvoiceStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        }
        final ApInvoiceStatus finalSt = stFilter;
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        List<ApInvoice> filtered = invoices.findAll().stream()
                .filter(i -> ousSet.contains(i.getOperatingUnitId()))
                .filter(i -> finalSt == null || i.getStatus() == finalSt)
                .filter(i -> supplierId == null || i.getSupplierId() == supplierId)
                .filter(i -> ouId == null || i.getOperatingUnitId() == ouId)
                .filter(i -> onHold == null || i.isHasOpenHolds() == onHold)
                .filter(i -> payable == null || !payable || ApRules.isPayable(i))
                .filter(i -> {
                    if (needle.isEmpty()) return true;
                    Supplier sp = supMap.get(i.getSupplierId());
                    return i.getNumber().toLowerCase(Locale.ROOT).contains(needle)
                            || i.getSupplierInvoiceNumber().toLowerCase(Locale.ROOT).contains(needle)
                            || (sp != null && sp.getName().toLowerCase(Locale.ROOT).contains(needle));
                })
                .sorted(Comparator.comparing(ApInvoice::getInvoiceDate).reversed().thenComparing(ApInvoice::getId, Comparator.reverseOrder()))
                .toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, filtered.size());
        int toIdx = Math.min(fromIdx + ps, filtered.size());

        List<Map<String, Object>> rows = filtered.subList(fromIdx, toIdx).stream().map(i -> {
            Supplier sp = supMap.get(i.getSupplierId());
            OperatingUnit ou = ouMap.get(i.getOperatingUnitId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", i.getId());
            m.put("number", i.getNumber());
            m.put("supplierInvoiceNumber", i.getSupplierInvoiceNumber());
            m.put("type", i.getType().name());
            m.put("supplierId", i.getSupplierId());
            m.put("supplierName", sp == null ? "" : sp.getName());
            m.put("ouId", i.getOperatingUnitId());
            m.put("ouCode", ou == null ? "" : ou.getCode());
            m.put("invoiceDate", i.getInvoiceDate());
            m.put("glDate", i.getGlDate());
            m.put("dueDate", i.getDueDate());
            m.put("currency", i.getCurrency());
            m.put("amount", i.getAmount());
            m.put("amountPaid", i.getAmountPaid());
            m.put("prepaymentApplied", i.getPrepaymentApplied());
            m.put("openBalance", ApRules.openBalance(i));
            m.put("status", i.getStatus().name());
            m.put("approvalStatus", i.getApprovalStatus().name());
            m.put("paymentStatus", i.getPaymentStatus().name());
            m.put("hasOpenHolds", i.isHasOpenHolds());
            m.put("payable", ApRules.isPayable(i));
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        ApInvoice inv = invoices.findById(id).orElseThrow(() -> new DomainException("Invoice not found."));
        access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, inv.getOperatingUnitId());

        Supplier sup = suppliers.findById(inv.getSupplierId()).orElseThrow();
        SupplierSite site = sites.findById(inv.getSupplierSiteId()).orElseThrow();
        OperatingUnit ou = ous.findById(inv.getOperatingUnitId()).orElseThrow();
        Ledger ledger = ledgers.findById(inv.getLedgerId()).orElseThrow();
        List<ApInvoiceLine> lines = linesRepo.findByInvoiceIdOrderByLineNumberAsc(id);

        Set<Long> plIds = new HashSet<>();
        Set<Long> accIds = new HashSet<>();
        for (ApInvoiceLine l : lines) {
            if (l.getPoLineId() != null) plIds.add(l.getPoLineId());
            accIds.add(l.getDistributionAccountId());
        }
        Map<Long, PoLine> plMap = new HashMap<>();
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        if (!plIds.isEmpty()) {
            poLines.findAllById(plIds).forEach(pl -> plMap.put(pl.getId(), pl));
            Set<Long> poIds = new HashSet<>();
            plMap.values().forEach(pl -> poIds.add(pl.getPoId()));
            if (!poIds.isEmpty()) pos.findAllById(poIds).forEach(p -> poMap.put(p.getId(), p));
        }
        Map<Long, String> accCodes = new HashMap<>();
        if (!accIds.isEmpty()) combos.findByIdIn(accIds).forEach(c -> accCodes.put(c.getId(), c.getCode()));

        List<ApHold> holdList = holds.findByInvoiceIdOrderByIdAsc(id);
        List<ApInvoicePayment> ipList = invPayments.findByInvoiceIdOrderByIdAsc(id);
        Set<Long> payIds = new HashSet<>();
        ipList.forEach(ip -> payIds.add(ip.getPaymentId()));
        Map<Long, ApPayment> payMap = new HashMap<>();
        if (!payIds.isEmpty()) payments.findAllById(payIds).forEach(p -> payMap.put(p.getId(), p));

        List<Map<String, Object>> payViews = ipList.stream().map(ip -> {
            ApPayment p = payMap.get(ip.getPaymentId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("paymentId", ip.getPaymentId());
            m.put("number", p == null ? "" : p.getNumber());
            m.put("paymentDate", p == null ? null : p.getPaymentDate());
            m.put("method", p == null ? null : p.getMethod().name());
            m.put("status", p == null ? null : p.getStatus().name());
            m.put("currency", p == null ? inv.getCurrency() : p.getCurrency());
            m.put("amountPaid", ip.getAmountPaid());
            m.put("whtWithheld", ip.getWhtWithheld());
            m.put("discountTaken", ip.getDiscountTaken());
            return m;
        }).toList();

        List<ApPrepaymentApplication> appRows = prepApps.findByInvoiceIdOrPrepaymentIdOrderByIdAsc(id, id);
        Set<Long> relInvIds = new HashSet<>();
        for (ApPrepaymentApplication a : appRows) { relInvIds.add(a.getPrepaymentId()); relInvIds.add(a.getInvoiceId()); }
        Map<Long, String> invNums = new HashMap<>();
        if (!relInvIds.isEmpty()) invoices.findAllById(relInvIds).forEach(x -> invNums.put(x.getId(), x.getNumber()));
        List<Map<String, Object>> appViews = appRows.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("prepaymentId", a.getPrepaymentId());
            m.put("prepaymentNumber", invNums.getOrDefault(a.getPrepaymentId(), ""));
            m.put("invoiceId", a.getInvoiceId());
            m.put("invoiceNumber", invNums.getOrDefault(a.getInvoiceId(), ""));
            m.put("amount", a.getAmount());
            m.put("glDate", a.getGlDate());
            m.put("glJournalId", a.getGlJournalId());
            return m;
        }).toList();

        String journalNum = inv.getGlJournalId() == null ? null
                : journals.findById(inv.getGlJournalId()).map(Journal::getNumber).orElse(null);

        List<WorkflowInstance> insts = wfInsts.findByDocumentTypeAndDocumentIdOrderByIdDesc(ApRules.DOC_TYPE, id);
        List<Long> iids = insts.stream().map(WorkflowInstance::getId).toList();
        List<WorkflowStep> steps = iids.isEmpty() ? List.of() : wfSteps.findByInstanceIdInOrderBySeqAsc(iids);
        Map<Long, String> userNames = new HashMap<>();
        users.findAll().forEach(u -> userNames.put(u.getId(), u.getFullName()));

        List<Map<String, Object>> history = insts.stream().map(w -> {
            List<Map<String, Object>> sw = steps.stream().filter(s -> s.getInstanceId() == w.getId()).map(s -> {
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("seq", s.getSeq());
                sm.put("approver", userNames.get(s.getApproverUserId()));
                sm.put("status", s.getStatus().name());
                sm.put("actedAt", s.getActedAt());
                sm.put("comment", s.getComment());
                return sm;
            }).toList();
            Map<String, Object> wm = new LinkedHashMap<>();
            wm.put("instanceId", w.getId());
            wm.put("status", w.getStatus().name());
            wm.put("amount", w.getAmount());
            wm.put("submittedBy", userNames.get(w.getSubmittedBy()));
            wm.put("createdAt", w.getCreatedAt());
            wm.put("steps", sw);
            return wm;
        }).toList();

        List<Map<String, Object>> lineViews = lines.stream().map(l -> {
            PoLine pl = l.getPoLineId() == null ? null : plMap.get(l.getPoLineId());
            PurchaseOrder po = pl == null ? null : poMap.get(pl.getPoId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("type", l.getType().name());
            m.put("description", l.getDescription());
            m.put("quantity", l.getQuantity());
            m.put("unitPrice", l.getUnitPrice());
            m.put("amount", l.getAmount());
            m.put("taxCode", l.getTaxCode());
            m.put("taxAmount", l.getTaxAmount());
            m.put("whtCode", l.getWhtCode());
            m.put("whtAmount", l.getWhtAmount());
            m.put("matchBasis", l.getMatchBasis().name());
            m.put("poLineId", l.getPoLineId());
            m.put("poDistributionId", l.getPoDistributionId());
            m.put("receiptId", l.getReceiptId());
            m.put("poNumber", po == null ? null : po.getNumber());
            m.put("poLineNumber", pl == null ? null : pl.getLineNumber());
            m.put("distributionAccountId", l.getDistributionAccountId());
            m.put("accountCode", accCodes.get(l.getDistributionAccountId()));
            return m;
        }).toList();

        List<Map<String, Object>> holdViews = holdList.stream().map(h -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.getId());
            m.put("lineId", h.getLineId());
            m.put("holdCode", h.getHoldCode());
            m.put("reason", h.getReason());
            m.put("status", h.getStatus().name());
            m.put("createdAt", h.getCreatedAt());
            m.put("releasedAt", h.getReleasedAt());
            m.put("releaseReason", h.getReleaseReason());
            m.put("releasedBy", h.getReleasedBy() == null ? null : userNames.get(h.getReleasedBy()));
            return m;
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", inv.getId());
        out.put("number", inv.getNumber());
        out.put("supplierInvoiceNumber", inv.getSupplierInvoiceNumber());
        out.put("type", inv.getType().name());
        out.put("ouId", inv.getOperatingUnitId());
        out.put("ouCode", ou.getCode());
        out.put("ledgerId", inv.getLedgerId());
        out.put("functionalCurrency", ledger.getCurrency());
        out.put("supplierId", inv.getSupplierId());
        out.put("supplierName", sup.getName());
        out.put("supplierSiteId", inv.getSupplierSiteId());
        out.put("siteCode", site.getCode());
        out.put("poId", inv.getPoId());
        out.put("invoiceDate", inv.getInvoiceDate());
        out.put("glDate", inv.getGlDate());
        out.put("currency", inv.getCurrency());
        out.put("rate", inv.getRate());
        out.put("paymentTermId", inv.getPaymentTermId());
        out.put("dueDate", inv.getDueDate());
        out.put("discountDate", inv.getDiscountDate());
        out.put("discountAmount", inv.getDiscountAmount());
        out.put("amount", inv.getAmount());
        out.put("taxAmount", inv.getTaxAmount());
        out.put("whtAmount", inv.getWhtAmount());
        out.put("amountPaid", inv.getAmountPaid());
        out.put("prepaymentApplied", inv.getPrepaymentApplied());
        out.put("openBalance", ApRules.openBalance(inv));
        out.put("functionalTotal", ApRules.round2(inv.getAmount().multiply(inv.getRate())));
        out.put("description", inv.getDescription());
        out.put("status", inv.getStatus().name());
        out.put("approvalStatus", inv.getApprovalStatus().name());
        out.put("paymentStatus", inv.getPaymentStatus().name());
        out.put("hasOpenHolds", inv.isHasOpenHolds());
        out.put("payable", ApRules.isPayable(inv));
        out.put("glJournalId", inv.getGlJournalId());
        out.put("journalNumber", journalNum);
        out.put("sourceReceivingTxnId", inv.getSourceReceivingTxnId());
        out.put("lines", lineViews);
        out.put("holds", holdViews);
        out.put("payments", payViews);
        out.put("prepaymentApplications", appViews);
        out.put("history", history);
        return out;
    }

    public List<Map<String, Object>> holdsList(Long ouId, String status, String code) {
        Set<Long> ousSet = new HashSet<>(viewableOus());
        if (ousSet.isEmpty()) return List.of();
        boolean allStatus = "all".equalsIgnoreCase(status);
        HoldStatus wantStatus = HoldStatus.Open;
        if (!allStatus && status != null && !status.isBlank()) {
            try { wantStatus = HoldStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        }
        final HoldStatus fs = wantStatus;

        Map<Long, ApInvoice> invMap = new HashMap<>();
        invoices.findAll().forEach(i -> invMap.put(i.getId(), i));
        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));

        return holds.findAll().stream()
                .filter(h -> {
                    ApInvoice inv = invMap.get(h.getInvoiceId());
                    if (inv == null || inv.getStatus() == ApInvoiceStatus.Cancelled || !ousSet.contains(inv.getOperatingUnitId())) {
                        return false;
                    }
                    if (!allStatus && h.getStatus() != fs) return false;
                    if (ouId != null && inv.getOperatingUnitId() != ouId) return false;
                    return code == null || code.isBlank() || code.equals(h.getHoldCode());
                })
                .sorted(Comparator.comparing(ApHold::getCreatedAt))
                .limit(500)
                .map(h -> {
                    ApInvoice inv = invMap.get(h.getInvoiceId());
                    Supplier sup = supMap.get(inv.getSupplierId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", h.getId());
                    m.put("invoiceId", h.getInvoiceId());
                    m.put("invoiceNumber", inv.getNumber());
                    m.put("supplierInvoiceNumber", inv.getSupplierInvoiceNumber());
                    m.put("supplierId", inv.getSupplierId());
                    m.put("supplierName", sup == null ? "" : sup.getName());
                    m.put("ouId", inv.getOperatingUnitId());
                    m.put("currency", inv.getCurrency());
                    m.put("amount", inv.getAmount());
                    m.put("holdCode", h.getHoldCode());
                    m.put("reason", h.getReason());
                    m.put("status", h.getStatus().name());
                    m.put("createdAt", h.getCreatedAt());
                    m.put("releasedAt", h.getReleasedAt());
                    m.put("releaseReason", h.getReleaseReason());
                    return m;
                }).toList();
    }

    private static ApPaymentStatus settleStatus(ApInvoice inv) {
        if (ApRules.openBalance(inv).compareTo(BigDecimal.ZERO) <= 0) return ApPaymentStatus.Paid;
        return inv.getAmountPaid().compareTo(BigDecimal.ZERO) > 0 ? ApPaymentStatus.PartiallyPaid : ApPaymentStatus.Unpaid;
    }
}
