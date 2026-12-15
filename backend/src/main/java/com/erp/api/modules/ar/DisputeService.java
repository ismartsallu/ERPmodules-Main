package com.erp.api.modules.ar;

import com.erp.api.modules.common.LookupType;
import com.erp.api.modules.common.LookupTypeRepository;
import com.erp.api.modules.common.LookupValue;
import com.erp.api.modules.common.LookupValueRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class DisputeService {
    public static final String DISPUTE_CATEGORIES = "AR_DISPUTE_CATEGORY";

    public record DisputeInput(long transactionId, BigDecimal amount, String category, String reason) {}
    public record ResolveDisputeInput(String resolution, boolean creditMemo, LocalDate creditMemoDate) {}
    public record RejectDisputeInput(String resolution) {}

    private final ArDisputeRepository disputes;
    private final ArTransactionRepository txns;
    private final ArTransactionLineRepository txnLines;
    private final CustomerRepository customers;
    private final LookupTypeRepository lookupTypes;
    private final LookupValueRepository lookupValues;
    private final ArTransactionService txnSvc;
    private final ArCashCore core;
    private final AccessService access;
    private final CurrentUser currentUser;

    public DisputeService(
            ArDisputeRepository disputes,
            ArTransactionRepository txns,
            ArTransactionLineRepository txnLines,
            CustomerRepository customers,
            LookupTypeRepository lookupTypes,
            LookupValueRepository lookupValues,
            ArTransactionService txnSvc,
            ArCashCore core,
            AccessService access,
            CurrentUser currentUser
    ) {
        this.disputes = disputes;
        this.txns = txns;
        this.txnLines = txnLines;
        this.customers = customers;
        this.lookupTypes = lookupTypes;
        this.lookupValues = lookupValues;
        this.txnSvc = txnSvc;
        this.core = core;
        this.access = access;
        this.currentUser = currentUser;
    }

    @Transactional
    public void ensureLookup() {
        if (lookupTypes.findByCode(DISPUTE_CATEGORIES).isPresent()) return;
        LookupType lt = new LookupType();
        lt.setCode(DISPUTE_CATEGORIES);
        lt.setName("AR dispute category");
        lt = lookupTypes.saveAndFlush(lt);
        List<String[]> vals = List.of(
                new String[]{"PRICE", "Price"},
                new String[]{"QUANTITY", "Quantity"},
                new String[]{"QUALITY", "Quality"},
                new String[]{"DELIVERY", "Delivery"},
                new String[]{"OTHER", "Other"}
        );
        for (int i = 0; i < vals.size(); i++) {
            LookupValue lv = new LookupValue();
            lv.setTypeId(lt.getId());
            lv.setCode(vals.get(i)[0]);
            lv.setMeaning(vals.get(i)[1]);
            lv.setSortOrder((i + 1) * 10);
            try { lookupValues.save(lv); } catch (DataIntegrityViolationException ignored) {}
        }
    }

    public List<Map<String, String>> categories() {
        ensureLookup();
        LookupType lt = lookupTypes.findByCode(DISPUTE_CATEGORIES).orElseThrow();
        return lookupValues.findByTypeIdAndIsActiveTrueOrderBySortOrderAscCodeAsc(lt.getId()).stream()
                .map(v -> Map.of("code", v.getCode(), "meaning", v.getMeaning()))
                .toList();
    }

    @Transactional
    public ArDispute open(DisputeInput i) {
        ArTransaction t = txns.findById(i.transactionId()).orElseThrow(() -> new DomainException("Transaction not found."));
        access.ensure(ArPerm.COLLECTIONS, ScopeType.OperatingUnit, t.getOperatingUnitId());
        if (t.getStatus() != ArTransactionStatus.Complete || t.getAmountDue().compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("Only a complete invoice or debit memo with an open balance can be disputed.");
        }
        if (i.amount() == null || i.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("Disputed amount must be positive.");
        }
        ensureLookup();
        String cat = i.category() == null ? "" : i.category().trim().toUpperCase(Locale.ROOT);
        LookupType lt = lookupTypes.findByCode(DISPUTE_CATEGORIES).orElseThrow();
        boolean validCat = lookupValues.findByTypeIdAndIsActiveTrueOrderBySortOrderAscCodeAsc(lt.getId()).stream()
                .anyMatch(v -> v.getCode().equalsIgnoreCase(cat));
        if (!validCat) throw new DomainException("Unknown dispute category " + i.category() + ".");

        BigDecimal room = t.getAmountDue().subtract(t.getDisputeAmount());
        if (i.amount().compareTo(room) > 0) {
            throw new DomainException(String.format(Locale.ROOT,
                    "The disputed amount (%.2f) exceeds the undisputed balance of %s (%.2f).", i.amount(), t.getNumber(), room));
        }

        ArDispute d = new ArDispute();
        d.setTransactionId(t.getId());
        d.setAmount(ArRules.round2(i.amount()));
        d.setCategory(cat);
        d.setReason(i.reason().trim());
        d.setStatus(ArDisputeStatus.Open);
        d = disputes.saveAndFlush(d);
        recompute(t);
        return d;
    }

    private void recompute(ArTransaction t) {
        List<ArDispute> open = disputes.findByTransactionIdAndStatus(t.getId(), ArDisputeStatus.Open);
        BigDecimal sum = open.stream().map(ArDispute::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cap = t.getAmountDue().max(BigDecimal.ZERO);
        t.setDisputeAmount(sum.min(cap));
        t.setInDispute(!open.isEmpty());
        String joined = String.join("; ", open.stream().map(ArDispute::getReason).toList());
        t.setDisputeReason(open.isEmpty() ? null : (joined.length() > 500 ? joined.substring(0, 500) : joined));
        txns.save(t);
    }

    @Transactional
    public ArDispute resolve(long id, ResolveDisputeInput i) {
        ArDispute d = disputes.findById(id).orElseThrow(() -> new DomainException("Dispute not found."));
        ArTransaction t = txns.findById(d.getTransactionId()).orElseThrow(() -> new DomainException("Transaction not found."));
        access.ensure(ArPerm.COLLECTIONS, ScopeType.OperatingUnit, t.getOperatingUnitId());
        if (d.getStatus() != ArDisputeStatus.Open) throw new DomainException("The dispute is already " + d.getStatus() + ".");

        if (i.creditMemo()) {
            if (t.getTxnClass() != ArTransactionClass.Invoice) {
                throw new DomainException("A credit memo can only be raised against an invoice.");
            }
            ArTransactionLine line = txnLines.findByTransactionIdOrderByLineNumberAsc(t.getId()).stream()
                    .max(Comparator.comparing(ArTransactionLine::getAmount))
                    .orElseThrow(() -> new DomainException("Invoice has no lines."));
            BigDecimal rate = line.getTaxRate().divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP);
            BigDecimal onePlus = BigDecimal.ONE.add(rate);
            BigDecimal net = d.getAmount().divide(onePlus, 2, RoundingMode.HALF_UP);
            for (BigDecimal cand : List.of(net, net.add(new BigDecimal("0.01")), net.subtract(new BigDecimal("0.01")))) {
                if (ArRules.round2(cand.add(ArRules.round2(cand.multiply(rate)))).compareTo(d.getAmount()) == 0) {
                    net = cand;
                    break;
                }
            }
            ArTransaction memo = txnSvc.createDraft(new ArTransactionService.ArTransactionInput(
                    ArTransactionClass.CreditMemo, t.getOperatingUnitId(), t.getCustomerId(),
                    t.getBillToSiteId(), t.getShipToSiteId(),
                    i.creditMemoDate() != null ? i.creditMemoDate() : ArRules.today(),
                    null, t.getSupplyDate(), t.getCurrency(), null, t.getPaymentTermId(),
                    t.getZatcaKind(), t.getId(), "Dispute resolved: " + i.resolution().trim(),
                    t.getCustomerPo(), null,
                    List.of(new ArTransactionService.ArTransactionLineInput(
                            ArLineType.Misc, null, "Credit for disputed amount on " + t.getNumber(),
                            BigDecimal.ONE, null, net, line.getTaxCode(), line.getRevenueAccountId(),
                            BigDecimal.ZERO, null
                    )),
                    ArRules.MANUAL, null
            ), false);
            ArTransaction done = txnSvc.complete(memo.getId());
            d.setCreditMemoId(done.getId());
            t = txns.findById(t.getId()).orElseThrow();
        }

        d.setStatus(ArDisputeStatus.Resolved);
        d.setResolution(i.resolution().trim());
        d.setResolvedBy(currentUser.getId());
        d.setResolvedAt(Instant.now());
        d = disputes.save(d);
        recompute(t);
        return d;
    }

    @Transactional
    public ArDispute reject(long id, RejectDisputeInput i) {
        ArDispute d = disputes.findById(id).orElseThrow(() -> new DomainException("Dispute not found."));
        ArTransaction t = txns.findById(d.getTransactionId()).orElseThrow(() -> new DomainException("Transaction not found."));
        access.ensure(ArPerm.COLLECTIONS, ScopeType.OperatingUnit, t.getOperatingUnitId());
        if (d.getStatus() != ArDisputeStatus.Open) throw new DomainException("The dispute is already " + d.getStatus() + ".");
        d.setStatus(ArDisputeStatus.Rejected);
        d.setResolution(i.resolution().trim());
        d.setResolvedBy(currentUser.getId());
        d.setResolvedAt(Instant.now());
        d = disputes.save(d);
        recompute(t);
        return d;
    }

    public Map<String, Object> list(String status, Long customerId, Long transactionId,
                                    String category, Long ouId, int page, int pageSize) {
        Set<Long> ouSet = new HashSet<>(core.visibleOus(ArPerm.VIEW, ouId));
        ArDisputeStatus stFilter = null;
        if (status != null && !status.isBlank()) try { stFilter = ArDisputeStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        final ArDisputeStatus fs = stFilter;
        String cat = category == null || category.isBlank() ? null : category.trim().toUpperCase(Locale.ROOT);

        Map<Long, ArTransaction> txnMap = new HashMap<>();
        txns.findAll().forEach(t -> txnMap.put(t.getId(), t));
        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));

        List<ArDispute> filtered = disputes.findAllByOrderByIdDesc().stream()
                .filter(d -> {
                    ArTransaction t = txnMap.get(d.getTransactionId());
                    return t != null && ouSet.contains(t.getOperatingUnitId())
                            && (fs == null || d.getStatus() == fs)
                            && (customerId == null || t.getCustomerId() == customerId)
                            && (transactionId == null || d.getTransactionId() == transactionId)
                            && (cat == null || d.getCategory().equalsIgnoreCase(cat));
                }).toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, filtered.size());
        int toIdx = Math.min(fromIdx + ps, filtered.size());

        List<Map<String, Object>> rows = filtered.subList(fromIdx, toIdx).stream().map(d -> {
            ArTransaction t = txnMap.get(d.getTransactionId());
            Customer c = custMap.get(t.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("transactionId", d.getTransactionId());
            m.put("transactionNumber", t.getNumber());
            m.put("currency", t.getCurrency());
            m.put("amountDue", t.getAmountDue());
            m.put("customerId", t.getCustomerId());
            m.put("customerNumber", c == null ? "" : c.getNumber());
            m.put("customerName", c == null ? "" : c.getName());
            m.put("ouId", t.getOperatingUnitId());
            m.put("amount", d.getAmount());
            m.put("category", d.getCategory());
            m.put("reason", d.getReason());
            m.put("status", d.getStatus().name());
            m.put("resolution", d.getResolution());
            m.put("creditMemoId", d.getCreditMemoId());
            m.put("resolvedAt", d.getResolvedAt());
            m.put("createdAt", d.getCreatedAt());
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }
}
