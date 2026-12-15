package com.erp.api.modules.ar;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.cm.BankStatementLineRepository;
import com.erp.api.modules.gl.Journal;
import com.erp.api.modules.gl.JournalRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class ReceiptsService {
    private final ArReceiptRepository receipts;
    private final ArApplicationRepository apps;
    private final ArTransactionRepository txns;
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final BankAccountRepository bankAccts;
    private final BankStatementLineRepository stmtLines;
    private final JournalRepository journals;
    private final ArCashCore core;
    private final AccessService access;

    public ReceiptsService(
            ArReceiptRepository receipts, ArApplicationRepository apps, ArTransactionRepository txns,
            CustomerRepository customers, CustomerSiteRepository sites, BankAccountRepository bankAccts,
            BankStatementLineRepository stmtLines, JournalRepository journals, ArCashCore core, AccessService access
    ) {
        this.receipts = receipts;
        this.apps = apps;
        this.txns = txns;
        this.customers = customers;
        this.sites = sites;
        this.bankAccts = bankAccts;
        this.stmtLines = stmtLines;
        this.journals = journals;
        this.core = core;
        this.access = access;
    }

    public record ReceiptInput(
            long operatingUnitId, Long customerId, Long customerSiteId, long bankAccountId,
            ArReceiptMethod method, LocalDate receiptDate, LocalDate glDate,
            BigDecimal amount, String reference, String comments
    ) {}

    @Transactional
    public long create(ReceiptInput i) {
        core.ensurePerm(ArPerm.RECEIPT_ENTER, i.operatingUnitId());
        ArCashCore.Ctx c = core.ctx(i.operatingUnitId());
        return createCore(c, i).getId();
    }

    @Transactional
    public ArReceipt createCore(ArCashCore.Ctx c, ReceiptInput i) {
        BankAccount bank = bankAccts.findById(i.bankAccountId())
                .orElseThrow(() -> new DomainException("Bank account not found."));
        if (!bank.isActive()) throw new DomainException("Bank account " + bank.getName() + " is inactive.");
        if (bank.getLegalEntityId() != c.ou().getLegalEntityId()) {
            throw new DomainException("Bank account " + bank.getName() + " belongs to a different legal entity than the operating unit.");
        }
        if (i.customerId() != null) {
            Customer cu = customers.findById(i.customerId())
                    .orElseThrow(() -> new DomainException("Customer not found."));
            if (!cu.isActive()) throw new DomainException("Customer " + cu.getName() + " is inactive.");
            if (i.customerSiteId() != null && sites.findByIdAndCustomerId(i.customerSiteId(), i.customerId()).isEmpty()) {
                throw new DomainException("The site does not belong to the customer.");
            }
        } else if (i.customerSiteId() != null) {
            throw new DomainException("A site needs a customer.");
        }

        if (i.amount() == null || i.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("Receipt amount must be greater than zero.");
        }
        LocalDate rDate = i.receiptDate() != null ? i.receiptDate() : ArRules.today();
        LocalDate glDate = i.glDate() != null ? i.glDate() : rDate;
        long periodId = core.periodId(c.ledger(), glDate);

        ArReceipt r = new ArReceipt();
        r.setOperatingUnitId(c.ou().getId());
        r.setLedgerId(c.ledger().getId());
        r.setCustomerId(i.customerId());
        r.setCustomerSiteId(i.customerSiteId());
        r.setBankAccountId(bank.getId());
        r.setMethod(i.method() == null ? ArReceiptMethod.BankTransfer : i.method());
        r.setReceiptDate(rDate);
        r.setGlDate(glDate);
        r.setCurrency(bank.getCurrency());
        r.setRate(core.rate(bank.getCurrency(), c.ledger().getCurrency(), glDate, null));
        r.setAmount(ArRules.round2(i.amount()));
        r.setReference(i.reference() == null ? null : i.reference().trim());
        r.setComments(i.comments() == null ? null : i.comments().trim());
        r.setStatus(ArReceiptStatus.Confirmed);
        r.setNumber(core.nextNumber(ArCashCore.RECEIPT_DOC, "RCT", c.ou().getId(), rDate));

        BigDecimal fn = ArRules.round2(r.getAmount().multiply(r.getRate()));
        r.setGlJournalId(core.post(c, periodId, "AR receipt " + r.getNumber(), r.getReference(), glDate, r.getNumber(),
                List.of(
                        new ArCashCore.NetLine(bank.getCashAccountId(), fn),
                        new ArCashCore.NetLine(c.setup().getUnappliedAccountId(), fn.negate())
                )));
        return receipts.saveAndFlush(r);
    }

    @Transactional
    public void reverse(long id, String reason, LocalDate date) {
        ArReceipt first = receipts.findById(id).orElseThrow(() -> new DomainException("Receipt not found."));
        core.ensurePerm(ArPerm.RECEIPT_ENTER, first.getOperatingUnitId());
        if (reason == null || reason.isBlank()) throw new DomainException("A reason is required.");
        ArCashCore.Ctx c = core.ctx(first.getOperatingUnitId());
        ArReceipt r = core.lockReceipt(id);
        if (r.getStatus() == ArReceiptStatus.Reversed) throw new DomainException("The receipt is already reversed.");
        if (stmtLines.existsBySourceTypeAndSourceId(ArCashCore.RECEIPT_SOURCE, id)) {
            throw new DomainException("The receipt is reconciled to a bank statement line; unreconcile it first.");
        }
        LocalDate revDate = date != null ? date : ArRules.today();
        long periodId = core.periodId(c.ledger(), revDate);

        List<ArApplication> appList = apps.findByReceiptIdAndStatusOrderByIdAsc(id, ArApplicationStatus.Applied);
        List<Long> txnIds = appList.stream().map(ArApplication::getAppliedToTransactionId).filter(Objects::nonNull).toList();
        Map<Long, ArTransaction> txnMap = core.lockTransactions(txnIds);
        for (ArApplication a : appList) {
            if (a.getGlJournalId() != null) {
                a.setReversalJournalId(core.reverse(a.getGlJournalId(), periodId, revDate));
            }
            if (a.getAppliedToTransactionId() != null) {
                ArTransaction t = txnMap.get(a.getAppliedToTransactionId());
                t.setAmountApplied(t.getAmountApplied().subtract(a.getAmount()));
                ArRules.refreshBalance(t);
                txns.save(t);
            }
            a.setStatus(ArApplicationStatus.Reversed);
            apps.save(a);
        }
        r.setAmountApplied(BigDecimal.ZERO);
        if (r.getGlJournalId() == null) throw new DomainException("The receipt has no journal.");
        r.setReversalJournalId(core.reverse(r.getGlJournalId(), periodId, revDate));
        r.setStatus(ArReceiptStatus.Reversed);
        r.setReversalReason(reason.trim());
        r.setReversalDate(revDate);
        receipts.save(r);
    }

    public Map<String, Object> list(Long customerId, Long bankAccountId, String status, LocalDate from, LocalDate to,
                                    boolean unappliedOnly, String q, Long ouId, int page, int pageSize) {
        List<Long> ouList = core.visibleOus(ArPerm.VIEW, ouId);
        ArReceiptStatus stFilter = null;
        if (status != null && !status.isBlank()) {
            try { stFilter = ArReceiptStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        }
        final ArReceiptStatus fs = stFilter;
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        List<ArReceipt> all = receipts.findByOperatingUnitIdInOrderByReceiptDateDescIdDesc(ouList);
        Map<Long, BigDecimal> onAcctByRct = new HashMap<>();
        List<Long> allIds = all.stream().map(ArReceipt::getId).toList();
        if (!allIds.isEmpty()) {
            for (ArApplication a : apps.findByReceiptIdInAndKindAndStatus(allIds, ArApplicationKind.OnAccount, ArApplicationStatus.Applied)) {
                if (a.getReceiptId() != null) onAcctByRct.merge(a.getReceiptId(), a.getAmount(), BigDecimal::add);
            }
        }

        List<ArReceipt> filtered = all.stream()
                .filter(r -> customerId == null || Objects.equals(r.getCustomerId(), customerId))
                .filter(r -> bankAccountId == null || r.getBankAccountId() == bankAccountId)
                .filter(r -> from == null || !r.getReceiptDate().isBefore(from))
                .filter(r -> to == null || !r.getReceiptDate().isAfter(to))
                .filter(r -> fs == null || r.getStatus() == fs)
                .filter(r -> !unappliedOnly || (r.getStatus() == ArReceiptStatus.Confirmed
                        && ArRules.unapplied(r).add(onAcctByRct.getOrDefault(r.getId(), BigDecimal.ZERO)).compareTo(BigDecimal.ZERO) > 0))
                .filter(r -> needle.isEmpty()
                        || r.getNumber().toLowerCase(Locale.ROOT).contains(needle)
                        || (r.getReference() != null && r.getReference().toLowerCase(Locale.ROOT).contains(needle)))
                .toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, filtered.size());
        int toIdx = Math.min(fromIdx + ps, filtered.size());

        Map<Long, String> custNames = new HashMap<>();
        customers.findAll().forEach(c -> custNames.put(c.getId(), c.getName()));
        Map<Long, String> bankNames = new HashMap<>();
        bankAccts.findAll().forEach(b -> bankNames.put(b.getId(), b.getName()));

        List<Map<String, Object>> rows = filtered.subList(fromIdx, toIdx).stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("operatingUnitId", r.getOperatingUnitId());
            m.put("customerId", r.getCustomerId());
            m.put("customerName", r.getCustomerId() == null ? null : custNames.get(r.getCustomerId()));
            m.put("bankAccountId", r.getBankAccountId());
            m.put("bankAccountName", bankNames.getOrDefault(r.getBankAccountId(), ""));
            m.put("method", r.getMethod().name());
            m.put("receiptDate", r.getReceiptDate());
            m.put("glDate", r.getGlDate());
            m.put("currency", r.getCurrency());
            m.put("amount", r.getAmount());
            m.put("amountApplied", r.getAmountApplied());
            m.put("unapplied", ArRules.unapplied(r));
            m.put("onAccount", onAcctByRct.getOrDefault(r.getId(), BigDecimal.ZERO));
            m.put("reference", r.getReference());
            m.put("status", r.getStatus().name());
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        ArReceipt r = receipts.findById(id).orElseThrow(() -> new DomainException("Receipt not found."));
        access.ensure(ArPerm.VIEW, ScopeType.OperatingUnit, r.getOperatingUnitId());
        Customer cu = r.getCustomerId() == null ? null : customers.findById(r.getCustomerId()).orElse(null);
        String bankName = bankAccts.findById(r.getBankAccountId()).map(BankAccount::getName).orElse("");

        List<ArApplication> appList = apps.findByReceiptIdOrderByIdAsc(id);
        List<Long> txnIds = appList.stream().map(ArApplication::getAppliedToTransactionId).filter(Objects::nonNull).toList();
        Map<Long, String> txnNums = new HashMap<>();
        if (!txnIds.isEmpty()) txns.findByIdIn(txnIds).forEach(t -> txnNums.put(t.getId(), t.getNumber()));

        List<Map<String, Object>> appViews = appList.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("kind", a.getKind().name());
            m.put("appliedToTransactionId", a.getAppliedToTransactionId());
            m.put("transactionNumber", a.getAppliedToTransactionId() == null ? null : txnNums.get(a.getAppliedToTransactionId()));
            m.put("amount", a.getAmount());
            m.put("exchangeGainLoss", a.getExchangeGainLoss());
            m.put("glDate", a.getGlDate());
            m.put("status", a.getStatus().name());
            return m;
        }).toList();

        BigDecimal onAccount = appList.stream()
                .filter(a -> a.getKind() == ArApplicationKind.OnAccount && a.getStatus() == ArApplicationStatus.Applied)
                .map(ArApplication::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> j = r.getGlJournalId() == null ? null : journals.findById(r.getGlJournalId())
                .map(x -> Map.<String, Object>of("id", x.getId(), "number", x.getNumber(), "accountingDate", x.getAccountingDate()))
                .orElse(null);
        Map<String, Object> rj = r.getReversalJournalId() == null ? null : journals.findById(r.getReversalJournalId())
                .map(x -> Map.<String, Object>of("id", x.getId(), "number", x.getNumber(), "accountingDate", x.getAccountingDate()))
                .orElse(null);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", r.getId());
        out.put("number", r.getNumber());
        out.put("operatingUnitId", r.getOperatingUnitId());
        out.put("customerId", r.getCustomerId());
        out.put("customerNumber", cu == null ? null : cu.getNumber());
        out.put("customerName", cu == null ? null : cu.getName());
        out.put("customerSiteId", r.getCustomerSiteId());
        out.put("bankAccountId", r.getBankAccountId());
        out.put("bankAccountName", bankName);
        out.put("method", r.getMethod().name());
        out.put("receiptDate", r.getReceiptDate());
        out.put("glDate", r.getGlDate());
        out.put("currency", r.getCurrency());
        out.put("rate", r.getRate());
        out.put("amount", r.getAmount());
        out.put("amountApplied", r.getAmountApplied());
        out.put("unapplied", ArRules.unapplied(r));
        out.put("onAccount", onAccount);
        out.put("reference", r.getReference());
        out.put("comments", r.getComments());
        out.put("status", r.getStatus().name());
        out.put("reversalReason", r.getReversalReason());
        out.put("reversalDate", r.getReversalDate());
        out.put("journal", j);
        out.put("reversalJournal", rj);
        out.put("reconciled", stmtLines.existsBySourceTypeAndSourceId(ArCashCore.RECEIPT_SOURCE, id));
        out.put("applications", appViews);
        return out;
    }
}
