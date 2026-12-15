package com.erp.api.modules.ar;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class ApplicationsService {
    private final ArReceiptRepository receipts;
    private final ArTransactionRepository txns;
    private final ArApplicationRepository apps;
    private final BankAccountRepository bankAccts;
    private final ArCashCore core;
    private final AdjustmentsService adjustments;
    private final ReceiptsService receiptsSvc;

    public ApplicationsService(
            ArReceiptRepository receipts,
            ArTransactionRepository txns,
            ArApplicationRepository apps,
            BankAccountRepository bankAccts,
            ArCashCore core,
            AdjustmentsService adjustments,
            ReceiptsService receiptsSvc
    ) {
        this.receipts = receipts;
        this.txns = txns;
        this.apps = apps;
        this.bankAccts = bankAccts;
        this.core = core;
        this.adjustments = adjustments;
        this.receiptsSvc = receiptsSvc;
    }

    public record ApplyLine(long transactionId, BigDecimal amount) {}
    public record ApplyInput(List<ApplyLine> lines, BigDecimal onAccount, boolean writeOffRemainder, LocalDate glDate) {}
    public record RefundInput(BigDecimal amount, LocalDate glDate) {}
    public record BulkLine(long transactionId, BigDecimal amount) {}
    public record BulkReceiptInput(ReceiptsService.ReceiptInput receipt, List<BulkLine> transactions) {}
    public record AppliedRow(long applicationId, long transactionId, String transactionNumber, BigDecimal amount) {}
    private record PlanItem(ArTransaction t, BigDecimal amt) {}

    private ArCashCore.Ctx open(long receiptId) {
        ArReceipt r0 = receipts.findById(receiptId).orElseThrow(() -> new DomainException("Receipt not found."));
        core.ensurePerm(ArPerm.RECEIPT_ENTER, r0.getOperatingUnitId());
        return core.ctx(r0.getOperatingUnitId());
    }

    @Transactional
    public List<AppliedRow> apply(long receiptId, ApplyInput i) {
        ArCashCore.Ctx c = open(receiptId);
        return applyLocked(c, receiptId, i.lines() == null ? List.of() : i.lines(),
                i.onAccount() == null ? BigDecimal.ZERO : i.onAccount(), i.glDate(), i.writeOffRemainder());
    }

    private List<AppliedRow> applyLocked(ArCashCore.Ctx c, long receiptId, List<ApplyLine> rawLines,
                                         BigDecimal rawOnAccount, LocalDate glDate, boolean writeOff) {
        BigDecimal onAcct = ArRules.round2(rawOnAccount);
        if (rawLines.isEmpty() && onAcct.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("Nothing to apply.");
        }
        List<Long> ids = rawLines.stream().map(ApplyLine::transactionId).toList();
        if (ids.stream().distinct().count() != ids.size()) {
            throw new DomainException("A transaction can appear only once.");
        }

        ArReceipt r = core.lockReceipt(receiptId);
        if (r.getStatus() != ArReceiptStatus.Confirmed) throw new DomainException("Only a confirmed receipt can be applied.");
        if (r.getCustomerId() == null) throw new DomainException("An unidentified receipt must be assigned to a customer before it can be applied.");

        LocalDate date = glDate != null ? glDate : r.getGlDate();
        long periodId = core.periodId(c.ledger(), date);
        Map<Long, ArTransaction> txnMap = core.lockTransactions(ids);
        if (txnMap.size() != ids.size()) throw new DomainException("Transaction not found.");

        List<PlanItem> planned = new ArrayList<>();
        BigDecimal sumLines = BigDecimal.ZERO;
        for (ApplyLine l : rawLines) {
            ArTransaction t = txnMap.get(l.transactionId());
            if (!Objects.equals(t.getCustomerId(), r.getCustomerId())) {
                throw new DomainException("Transaction " + t.getNumber() + " belongs to a different customer than the receipt.");
            }
            if (!t.getCurrency().equalsIgnoreCase(r.getCurrency())) {
                throw new DomainException("Transaction " + t.getNumber() + " is in " + t.getCurrency() + " but the receipt is in " + r.getCurrency() + ".");
            }
            if (t.getOperatingUnitId() != r.getOperatingUnitId()) {
                throw new DomainException("Transaction " + t.getNumber() + " belongs to a different operating unit.");
            }
            if (t.getStatus() != ArTransactionStatus.Complete || t.getTxnClass() == ArTransactionClass.CreditMemo) {
                throw new DomainException("Transaction " + t.getNumber() + " must be a complete invoice or debit memo.");
            }
            if (t.getAmountDue().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Transaction " + t.getNumber() + " has nothing left to pay.");
            }
            BigDecimal a = ArRules.round2(l.amount() != null ? l.amount() : t.getAmountDue());
            if (a.compareTo(BigDecimal.ZERO) <= 0 || a.compareTo(t.getAmountDue()) > 0) {
                throw new DomainException("Amount for " + t.getNumber() + " must be between 0 and its amount due " + t.getAmountDue() + ".");
            }
            planned.add(new PlanItem(t, a));
            sumLines = sumLines.add(a);
        }

        BigDecimal total = sumLines.add(onAcct);
        BigDecimal unapplied = ArRules.unapplied(r);
        if (total.compareTo(unapplied) > 0) {
            throw new DomainException("The amount to apply " + total + " exceeds the unapplied balance " + unapplied + " of receipt " + r.getNumber() + ".");
        }

        List<AppliedRow> done = new ArrayList<>();
        List<ArTransaction> appliedTxns = new ArrayList<>();
        for (PlanItem p : planned) {
            ArTransaction t = p.t();
            BigDecimal amt = p.amt();
            BigDecimal unappliedF = ArRules.round2(amt.multiply(r.getRate()));
            BigDecimal recF = ArRules.round2(amt.multiply(t.getRate()));
            BigDecimal fx = unappliedF.subtract(recF);

            ArApplication app = new ArApplication();
            app.setReceiptId(r.getId());
            app.setAppliedToTransactionId(t.getId());
            app.setKind(ArApplicationKind.Invoice);
            app.setAmount(amt);
            app.setExchangeGainLoss(fx);
            app.setGlDate(date);
            app.setStatus(ArApplicationStatus.Applied);
            app.setGlJournalId(core.post(c, periodId, "AR application " + r.getNumber(),
                    r.getNumber() + " to " + t.getNumber(), date, r.getNumber(), List.of(
                            new ArCashCore.NetLine(c.setup().getUnappliedAccountId(), unappliedF),
                            new ArCashCore.NetLine(c.setup().getReceivableAccountId(), recF.negate()),
                            new ArCashCore.NetLine(fx.compareTo(BigDecimal.ZERO) > 0 ? c.setup().getExchangeGainAccountId() : c.setup().getExchangeLossAccountId(), fx.negate())
                    )));
            app = apps.save(app);
            t.setAmountApplied(t.getAmountApplied().add(amt));
            ArRules.refreshBalance(t);
            txns.save(t);
            r.setAmountApplied(r.getAmountApplied().add(amt));
            done.add(new AppliedRow(app.getId(), t.getId(), t.getNumber(), app.getAmount()));
            appliedTxns.add(t);
        }

        if (onAcct.compareTo(BigDecimal.ZERO) > 0) {
            ArApplication oa = new ArApplication();
            oa.setReceiptId(r.getId());
            oa.setKind(ArApplicationKind.OnAccount);
            oa.setAmount(onAcct);
            oa.setGlDate(date);
            oa.setStatus(ArApplicationStatus.Applied);
            apps.save(oa);
            r.setAmountApplied(r.getAmountApplied().add(onAcct));
        }
        receipts.save(r);

        if (writeOff) {
            for (ArTransaction t : appliedTxns) {
                if (t.getAmountDue().compareTo(BigDecimal.ZERO) > 0
                        && ArRules.functionalDue(t).compareTo(c.setup().getSmallBalanceLimit()) <= 0) {
                    adjustments.postApproved(c, t, ArAdjustmentType.SmallBalance, t.getAmountDue(),
                            "Small balance written off with receipt " + r.getNumber(),
                            c.setup().getWriteOffAccountId(), date, null);
                }
            }
        }
        return done;
    }

    @Transactional
    public void unapply(long receiptId, long appId, LocalDate date) {
        ArCashCore.Ctx c = open(receiptId);
        ArReceipt r = core.lockReceipt(receiptId);
        ArApplication a = apps.findByIdAndReceiptId(appId, receiptId)
                .orElseThrow(() -> new DomainException("Application not found."));
        if (r.getStatus() != ArReceiptStatus.Confirmed) throw new DomainException("The receipt is reversed.");
        if (a.getStatus() != ArApplicationStatus.Applied) throw new DomainException("The application is already reversed.");

        LocalDate d = date != null ? date : a.getGlDate();
        long periodId = core.periodId(c.ledger(), d);
        if (a.getGlJournalId() != null) a.setReversalJournalId(core.reverse(a.getGlJournalId(), periodId, d));
        if (a.getAppliedToTransactionId() != null) {
            ArTransaction t = core.lockTransactions(List.of(a.getAppliedToTransactionId())).get(a.getAppliedToTransactionId());
            t.setAmountApplied(t.getAmountApplied().subtract(a.getAmount()));
            ArRules.refreshBalance(t);
            txns.save(t);
        }
        r.setAmountApplied(r.getAmountApplied().subtract(a.getAmount()));
        a.setStatus(ArApplicationStatus.Reversed);
        apps.save(a);
        receipts.save(r);
    }

    @Transactional
    public void refund(long receiptId, RefundInput i) {
        ArCashCore.Ctx c = open(receiptId);
        ArReceipt r = core.lockReceipt(receiptId);
        if (r.getStatus() != ArReceiptStatus.Confirmed) throw new DomainException("Only a confirmed receipt can be refunded.");
        BigDecimal amt = ArRules.round2(i.amount());
        BigDecimal unapplied = ArRules.unapplied(r);
        if (amt.compareTo(BigDecimal.ZERO) <= 0 || amt.compareTo(unapplied) > 0) {
            throw new DomainException("The refund " + amt + " exceeds the unapplied balance " + unapplied + ".");
        }
        LocalDate date = i.glDate() != null ? i.glDate() : r.getGlDate();
        long periodId = core.periodId(c.ledger(), date);
        BankAccount bank = bankAccts.findById(r.getBankAccountId()).orElseThrow();
        BigDecimal fn = ArRules.round2(amt.multiply(r.getRate()));

        ArApplication app = new ArApplication();
        app.setReceiptId(r.getId());
        app.setKind(ArApplicationKind.Refund);
        app.setAmount(amt);
        app.setGlDate(date);
        app.setStatus(ArApplicationStatus.Applied);
        app.setGlJournalId(core.post(c, periodId, "AR refund " + r.getNumber(),
                "Refund of receipt " + r.getNumber(), date, r.getNumber(), List.of(
                        new ArCashCore.NetLine(c.setup().getUnappliedAccountId(), fn),
                        new ArCashCore.NetLine(bank.getCashAccountId(), fn.negate())
                )));
        apps.save(app);
        r.setAmountApplied(r.getAmountApplied().add(amt));
        receipts.save(r);
    }

    private List<ApplyLine> allocate(List<ArTransaction> open, String reference, BigDecimal available) {
        String ref = reference == null ? "" : reference.toUpperCase(Locale.ROOT);
        List<ArTransaction> ordered = open.stream()
                .sorted(Comparator.comparing((ArTransaction t) -> !ref.contains(t.getNumber().toUpperCase(Locale.ROOT)))
                        .thenComparing(t -> t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate())
                        .thenComparingLong(ArTransaction::getId))
                .toList();
        List<ApplyLine> plan = new ArrayList<>();
        BigDecimal rem = available;
        for (ArTransaction t : ordered) {
            if (rem.compareTo(BigDecimal.ZERO) <= 0) break;
            BigDecimal a = t.getAmountDue().min(rem);
            plan.add(new ApplyLine(t.getId(), a));
            rem = rem.subtract(a);
        }
        return plan;
    }

    private List<ArTransaction> openItems(ArReceipt r) {
        return txns.findByCustomerIdAndStatusAndOperatingUnitIdIn(r.getCustomerId(), ArTransactionStatus.Complete, List.of(r.getOperatingUnitId()))
                .stream()
                .filter(t -> t.getCurrency().equalsIgnoreCase(r.getCurrency())
                        && t.getTxnClass() != ArTransactionClass.CreditMemo
                        && t.getAmountDue().compareTo(BigDecimal.ZERO) > 0)
                .toList();
    }

    @Transactional
    public List<AppliedRow> autoApply(long receiptId, LocalDate glDate) {
        ArCashCore.Ctx c = open(receiptId);
        ArReceipt r = core.lockReceipt(receiptId);
        if (r.getCustomerId() == null) throw new DomainException("An unidentified receipt must be assigned to a customer before it can be applied.");
        List<ApplyLine> plan = allocate(openItems(r), r.getReference(), ArRules.unapplied(r));
        return plan.isEmpty() ? List.of() : applyLocked(c, receiptId, plan, BigDecimal.ZERO, glDate, false);
    }

    @Transactional
    public Map<String, Object> bulk(BulkReceiptInput i) {
        if (i.receipt().customerId() == null) throw new DomainException("A bulk receipt needs a customer.");
        core.ensurePerm(ArPerm.RECEIPT_ENTER, i.receipt().operatingUnitId());
        ArCashCore.Ctx c = core.ctx(i.receipt().operatingUnitId());
        ArReceipt r = receiptsSvc.createCore(c, i.receipt());

        List<BulkLine> picked = i.transactions() == null ? List.of() : i.transactions();
        List<ApplyLine> lines;
        if (picked.isEmpty()) {
            lines = allocate(openItems(r), r.getReference(), r.getAmount());
        } else if (picked.stream().allMatch(p -> p.amount() != null)) {
            lines = picked.stream().map(p -> new ApplyLine(p.transactionId(), p.amount())).toList();
        } else {
            Set<Long> pickIds = new HashSet<>();
            picked.forEach(p -> pickIds.add(p.transactionId()));
            List<ArTransaction> sel = openItems(r).stream().filter(t -> pickIds.contains(t.getId())).toList();
            Map<Long, BigDecimal> given = new LinkedHashMap<>();
            BigDecimal sumGiven = BigDecimal.ZERO;
            for (BulkLine p : picked) {
                if (p.amount() != null) {
                    given.put(p.transactionId(), p.amount());
                    sumGiven = sumGiven.add(p.amount());
                }
            }
            lines = new ArrayList<>();
            given.forEach((k, v) -> lines.add(new ApplyLine(k, v)));
            List<ArTransaction> rest = sel.stream().filter(t -> !given.containsKey(t.getId())).toList();
            lines.addAll(allocate(rest, null, r.getAmount().subtract(sumGiven)));
        }

        List<AppliedRow> applied = lines.isEmpty() ? List.of() : applyLocked(c, r.getId(), lines, BigDecimal.ZERO, null, false);
        BigDecimal used = applied.stream().map(AppliedRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("receiptId", r.getId(), "number", r.getNumber(), "applied", applied, "unapplied", r.getAmount().subtract(used));
    }
}
