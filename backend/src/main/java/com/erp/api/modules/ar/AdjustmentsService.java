package com.erp.api.modules.ar;

import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class AdjustmentsService {
    private final ArAdjustmentRepository adjustments;
    private final ArTransactionRepository txns;
    private final CustomerRepository customers;
    private final ArCashCore core;
    private final CurrentUser currentUser;
    private final EntityManager em;

    public AdjustmentsService(
            ArAdjustmentRepository adjustments,
            ArTransactionRepository txns,
            CustomerRepository customers,
            ArCashCore core,
            CurrentUser currentUser,
            EntityManager em
    ) {
        this.adjustments = adjustments;
        this.txns = txns;
        this.customers = customers;
        this.core = core;
        this.currentUser = currentUser;
        this.em = em;
    }

    public record AdjustmentInput(long transactionId, ArAdjustmentType type, BigDecimal amount,
                                  String reason, Long accountId, LocalDate glDate) {}

    private static BigDecimal functional(ArTransaction t, BigDecimal amount) {
        return ArRules.round2(amount.multiply(t.getRate()));
    }

    @Transactional
    public ArAdjustment postApproved(ArCashCore.Ctx c, ArTransaction t, ArAdjustmentType type, BigDecimal amount,
                                     String reason, long accountId, LocalDate glDate, Long approvedBy) {
        if (t.getStatus() != ArTransactionStatus.Complete || t.getTxnClass() == ArTransactionClass.CreditMemo) {
            throw new DomainException("Transaction " + t.getNumber() + " cannot be adjusted (it must be a complete invoice or debit memo).");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0 || amount.compareTo(t.getAmountDue()) > 0) {
            throw new DomainException("Adjustment amount must be between 0 and the amount due " + t.getAmountDue() + " of " + t.getNumber() + ".");
        }
        long periodId = core.periodId(c.ledger(), glDate);
        ArAdjustment a = new ArAdjustment();
        a.setTransactionId(t.getId());
        a.setType(type == null ? ArAdjustmentType.WriteOff : type);
        a.setAmount(ArRules.round2(amount));
        a.setReason(reason);
        a.setAccountId(accountId);
        a.setGlDate(glDate);
        a.setStatus(ArAdjustmentStatus.Approved);
        a.setApprovedBy(approvedBy);
        a.setNumber(core.nextNumber(ArCashCore.ADJUSTMENT_DOC, "ADJ", t.getOperatingUnitId(), glDate));

        BigDecimal fn = functional(t, a.getAmount());
        a.setGlJournalId(core.post(c, periodId, "AR adjustment " + a.getNumber(), a.getType() + " on " + t.getNumber() + ": " + reason,
                glDate, a.getNumber(), List.of(
                        new ArCashCore.NetLine(accountId, fn),
                        new ArCashCore.NetLine(c.setup().getReceivableAccountId(), fn.negate())
                )));
        t.setAmountAdjusted(t.getAmountAdjusted().add(a.getAmount()));
        ArRules.refreshBalance(t);
        txns.save(t);
        return adjustments.save(a);
    }

    @Transactional
    public long create(AdjustmentInput i) {
        ArTransaction t0 = txns.findById(i.transactionId()).orElseThrow(() -> new DomainException("Transaction not found."));
        core.ensurePerm(ArPerm.ADJUST, t0.getOperatingUnitId());
        if (i.reason() == null || i.reason().isBlank()) throw new DomainException("A reason is required.");
        ArCashCore.Ctx c = core.ctx(t0.getOperatingUnitId());
        LocalDate date = i.glDate() != null ? i.glDate() : ArRules.today();

        ArTransaction t = core.lockTransactions(List.of(i.transactionId())).get(i.transactionId());
        if (t.getStatus() != ArTransactionStatus.Complete || t.getTxnClass() == ArTransactionClass.CreditMemo) {
            throw new DomainException("Transaction " + t.getNumber() + " cannot be adjusted (it must be a complete invoice or debit memo).");
        }
        BigDecimal amt = ArRules.round2(i.amount());
        if (amt.compareTo(BigDecimal.ZERO) <= 0 || amt.compareTo(t.getAmountDue()) > 0) {
            throw new DomainException("Adjustment amount must be between 0 and the amount due " + t.getAmountDue() + " of " + t.getNumber() + ".");
        }
        long acct = i.accountId() != null ? i.accountId() : c.setup().getWriteOffAccountId();
        if (functional(t, amt).compareTo(c.setup().getWriteOffApprovalLimit()) <= 0) {
            return postApproved(c, t, i.type(), amt, i.reason().trim(), acct, date, currentUser.getId()).getId();
        }
        ArAdjustment a = new ArAdjustment();
        a.setTransactionId(t.getId());
        a.setType(i.type() == null ? ArAdjustmentType.WriteOff : i.type());
        a.setAmount(amt);
        a.setReason(i.reason().trim());
        a.setAccountId(acct);
        a.setGlDate(date);
        a.setStatus(ArAdjustmentStatus.Pending);
        a.setNumber(core.nextNumber(ArCashCore.ADJUSTMENT_DOC, "ADJ", t.getOperatingUnitId(), date));
        return adjustments.save(a).getId();
    }

    @Transactional
    public void approve(long id) {
        ArAdjustment a0 = adjustments.findById(id).orElseThrow(() -> new DomainException("Adjustment not found."));
        ArTransaction t0 = txns.findById(a0.getTransactionId()).orElseThrow();
        core.ensurePerm(ArPerm.ADJUST, t0.getOperatingUnitId());
        if (a0.getStatus() != ArAdjustmentStatus.Pending) throw new DomainException("Only a pending adjustment can be approved.");
        if (a0.getCreatedBy() != null && Objects.equals(a0.getCreatedBy(), currentUser.getId())) {
            throw new DomainException("An adjustment must be approved by a different user than the one who created it.");
        }
        ArCashCore.Ctx c = core.ctx(t0.getOperatingUnitId());
        ArTransaction t = core.lockTransactions(List.of(t0.getId())).get(t0.getId());
        em.refresh(a0);
        if (a0.getStatus() != ArAdjustmentStatus.Pending) throw new DomainException("Only a pending adjustment can be approved.");
        if (t.getStatus() != ArTransactionStatus.Complete || a0.getAmount().compareTo(t.getAmountDue()) > 0) {
            throw new DomainException("The amount due of " + t.getNumber() + " is now " + t.getAmountDue() + "; the adjustment can no longer be approved.");
        }
        long periodId = core.periodId(c.ledger(), a0.getGlDate());
        BigDecimal fn = functional(t, a0.getAmount());
        a0.setGlJournalId(core.post(c, periodId, "AR adjustment " + a0.getNumber(),
                a0.getType() + " on " + t.getNumber() + ": " + a0.getReason(), a0.getGlDate(), a0.getNumber(),
                List.of(
                        new ArCashCore.NetLine(a0.getAccountId(), fn),
                        new ArCashCore.NetLine(c.setup().getReceivableAccountId(), fn.negate())
                )));
        a0.setStatus(ArAdjustmentStatus.Approved);
        a0.setApprovedBy(currentUser.getId());
        t.setAmountAdjusted(t.getAmountAdjusted().add(a0.getAmount()));
        ArRules.refreshBalance(t);
        txns.save(t);
        adjustments.save(a0);
    }

    @Transactional
    public void reject(long id) {
        ArAdjustment a = adjustments.findById(id).orElseThrow(() -> new DomainException("Adjustment not found."));
        ArTransaction t = txns.findById(a.getTransactionId()).orElseThrow();
        core.ensurePerm(ArPerm.ADJUST, t.getOperatingUnitId());
        if (a.getStatus() != ArAdjustmentStatus.Pending) throw new DomainException("Only a pending adjustment can be rejected.");
        a.setStatus(ArAdjustmentStatus.Rejected);
        a.setApprovedBy(currentUser.getId());
        adjustments.save(a);
    }

    public Map<String, Object> list(String status, Long ouId, Long customerId, int page, int pageSize) {
        Set<Long> ouSet = new HashSet<>(core.visibleOus(ArPerm.VIEW, ouId));
        ArAdjustmentStatus stFilter = null;
        if (status != null && !status.isBlank()) try { stFilter = ArAdjustmentStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        final ArAdjustmentStatus fs = stFilter;

        Map<Long, ArTransaction> txnMap = new HashMap<>();
        txns.findAll().forEach(t -> txnMap.put(t.getId(), t));
        Map<Long, String> custNames = new HashMap<>();
        customers.findAll().forEach(c -> custNames.put(c.getId(), c.getName()));

        List<ArAdjustment> filtered = adjustments.findAllByOrderByIdDesc().stream()
                .filter(a -> {
                    ArTransaction t = txnMap.get(a.getTransactionId());
                    return t != null && ouSet.contains(t.getOperatingUnitId())
                            && (customerId == null || t.getCustomerId() == customerId)
                            && (fs == null || a.getStatus() == fs);
                }).toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, filtered.size());
        int toIdx = Math.min(fromIdx + ps, filtered.size());

        List<Map<String, Object>> rows = filtered.subList(fromIdx, toIdx).stream().map(a -> {
            ArTransaction t = txnMap.get(a.getTransactionId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("number", a.getNumber());
            m.put("transactionId", a.getTransactionId());
            m.put("transactionNumber", t.getNumber());
            m.put("customerId", t.getCustomerId());
            m.put("customerName", custNames.getOrDefault(t.getCustomerId(), ""));
            m.put("type", a.getType().name());
            m.put("amount", a.getAmount());
            m.put("currency", t.getCurrency());
            m.put("reason", a.getReason());
            m.put("glDate", a.getGlDate());
            m.put("status", a.getStatus().name());
            m.put("approvedBy", a.getApprovedBy());
            m.put("createdBy", a.getCreatedBy());
            m.put("operatingUnitId", t.getOperatingUnitId());
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }
}
