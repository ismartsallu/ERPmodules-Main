package com.erp.api.modules.inv;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.workflow.WorkflowListener;
import com.erp.api.modules.workflow.WorkflowService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class MoveOrderService {
    public static final String DOC_TYPE = "MOVE_ORDER";
    private static final String ISSUE_TYPE = "MOVE_ORDER_ISSUE";

    public record MoveOrderLineInput(long itemId, BigDecimal quantity, Long uomId,
                                     Long fromSubInventoryId, Long toSubInventoryId,
                                     Long toLocatorId, Long toAccountId, Long reasonId) {}
    public record MoveOrderInput(long orgId, MoveOrderType type, String description, LocalDate dateRequired,
                                 List<MoveOrderLineInput> lines) {}
    public record TransactLineInput(long lineId, BigDecimal quantity) {}
    public record TransactInput(List<TransactLineInput> lines) {}

    private final MoveOrderRepository moRepo;
    private final MoveOrderLineRepository lineRepo;
    private final MoveOrderAllocationRepository allocRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ItemRepository itemRepo;
    private final TransactionTypeRepository txnTypeRepo;
    private final DocumentSequenceRepository seqRepo;
    private final ItemCostRepository costRepo;
    private final InventoryOrgParameterRepository paramRepo;
    private final PickingRuleRepository ruleRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final LotRepository lotRepo;
    private final ReservationRepository resRepo;
    private final ReservationService reservations;
    private final NumberingService numbering;
    private final WorkflowService wf;
    private final InventoryEngine engine;
    private final CurrentUser currentUser;
    private final boolean requireApproval;

    public MoveOrderService(
            MoveOrderRepository moRepo, MoveOrderLineRepository lineRepo,
            MoveOrderAllocationRepository allocRepo, InventoryOrgRepository orgRepo,
            SubInventoryRepository subRepo, LocatorRepository locatorRepo,
            ItemRepository itemRepo, TransactionTypeRepository txnTypeRepo,
            DocumentSequenceRepository seqRepo, ItemCostRepository costRepo,
            InventoryOrgParameterRepository paramRepo, PickingRuleRepository ruleRepo,
            OnHandBalanceRepository onHandRepo, LotRepository lotRepo,
            ReservationRepository resRepo, ReservationService reservations,
            NumberingService numbering, WorkflowService wf, InventoryEngine engine,
            CurrentUser currentUser,
            @Value("${erp.inv.require-move-order-approval:true}") boolean requireApproval) {
        this.moRepo = moRepo;
        this.lineRepo = lineRepo;
        this.allocRepo = allocRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.itemRepo = itemRepo;
        this.txnTypeRepo = txnTypeRepo;
        this.seqRepo = seqRepo;
        this.costRepo = costRepo;
        this.paramRepo = paramRepo;
        this.ruleRepo = ruleRepo;
        this.onHandRepo = onHandRepo;
        this.lotRepo = lotRepo;
        this.resRepo = resRepo;
        this.reservations = reservations;
        this.numbering = numbering;
        this.wf = wf;
        this.engine = engine;
        this.currentUser = currentUser;
        this.requireApproval = requireApproval;
    }

    public MoveOrder get(long id) {
        return moRepo.findById(id).orElseThrow(() -> new DomainException("Move order not found."));
    }

    private Long issueAccount() {
        return txnTypeRepo.findByCode(ISSUE_TYPE).map(TransactionType::getDistributionAccountId).orElse(null);
    }

    private void validate(MoveOrderInput i) {
        if (!orgRepo.existsById(i.orgId())) throw new DomainException("Inventory organization not found.");
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("At least one line is required.");
        Long defaultIssueAcct = issueAccount();
        int n = 0;
        for (MoveOrderLineInput l : i.lines()) {
            n++;
            final int lineNum = n;
            if (l.quantity() == null || l.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Line " + lineNum + ": quantity must be positive.");
            }
            Item item = itemRepo.findById(l.itemId()).orElseThrow(() -> new DomainException("Line " + lineNum + ": item not found."));
            if (l.uomId() != null && l.uomId() != item.getPrimaryUomId()) {
                throw new DomainException("Line " + n + ": only the item's primary UOM is supported.");
            }
            if (l.toSubInventoryId() == null && l.toAccountId() == null && defaultIssueAcct == null) {
                throw new DomainException("Line " + n + ": set the GL account on transaction type " + ISSUE_TYPE
                        + " (Inventory setup > Transaction types) before issuing to an account.");
            }
            if (l.toSubInventoryId() != null && l.toAccountId() != null) {
                throw new DomainException("Line " + n + ": give either a destination sub-inventory or an account, not both.");
            }
            if (l.fromSubInventoryId() != null && !subRepo.existsByIdAndOrgId(l.fromSubInventoryId(), i.orgId())) {
                throw new DomainException("Line " + n + ": sub-inventory does not belong to the organization.");
            }
            if (l.toSubInventoryId() != null && !subRepo.existsByIdAndOrgId(l.toSubInventoryId(), i.orgId())) {
                throw new DomainException("Line " + n + ": sub-inventory does not belong to the organization.");
            }
            if (l.toLocatorId() != null && (l.toSubInventoryId() == null
                    || !locatorRepo.existsByIdAndSubInventoryId(l.toLocatorId(), l.toSubInventoryId()))) {
                throw new DomainException("Line " + n + ": the locator does not belong to the destination sub-inventory.");
            }
        }
    }

    private void setLines(MoveOrder m, MoveOrderInput i) {
        Long acct = issueAccount();
        int n = 0;
        List<MoveOrderLine> rows = new ArrayList<>();
        for (MoveOrderLineInput l : i.lines()) {
            MoveOrderLine row = new MoveOrderLine();
            row.setMoveOrderId(m.getId());
            row.setLineNumber(++n);
            row.setItemId(l.itemId());
            row.setQuantity(l.quantity());
            row.setUomId(l.uomId());
            row.setFromSubInventoryId(l.fromSubInventoryId());
            row.setToSubInventoryId(l.toSubInventoryId());
            row.setToLocatorId(l.toLocatorId());
            row.setToAccountId(l.toSubInventoryId() == null ? (l.toAccountId() != null ? l.toAccountId() : acct) : null);
            row.setReasonId(l.reasonId());
            rows.add(row);
        }
        lineRepo.saveAll(rows);
    }

    private String nextNumber(long orgId) {
        long ou = orgRepo.findById(orgId).orElseThrow().getOperatingUnitId();
        if (seqRepo.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("MO");
            seq.setPadding(6);
            try { seqRepo.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DOC_TYPE, ou, LocalDate.now());
    }

    @Transactional
    public MoveOrder create(MoveOrderInput i) {
        validate(i);
        MoveOrder m = new MoveOrder();
        m.setNumber(nextNumber(i.orgId()));
        m.setOrgId(i.orgId());
        m.setType(i.type());
        m.setDescription(i.description());
        m.setDateRequired(i.dateRequired());
        m.setRequestedBy(currentUser.getId());
        moRepo.save(m);
        setLines(m, i);
        return m;
    }

    @Transactional
    public MoveOrder update(long id, MoveOrderInput i) {
        MoveOrder m = get(id);
        if (m.getStatus() != MoveOrderStatus.Draft) throw new DomainException("Only draft move orders can be changed.");
        if (m.getOrgId() != i.orgId()) throw new DomainException("The organization of a move order cannot be changed.");
        validate(i);
        m.setType(i.type());
        m.setDescription(i.description());
        m.setDateRequired(i.dateRequired());
        moRepo.save(m);
        List<MoveOrderLine> oldLines = lineRepo.findByMoveOrderId(id);
        lineRepo.deleteAllInBatch(oldLines);
        setLines(m, i);
        return m;
    }

    @Transactional
    public MoveOrder submit(long id) {
        MoveOrder m = get(id);
        if (m.getStatus() != MoveOrderStatus.Draft) throw new DomainException("Only draft move orders can be submitted.");
        List<MoveOrderLine> lines = lineRepo.findByMoveOrderId(id);
        if (lines.isEmpty()) throw new DomainException("A move order needs at least one line.");
        if (!requireApproval) {
            m.setStatus(MoveOrderStatus.Approved);
            return moRepo.save(m);
        }
        InventoryOrg org = orgRepo.findById(m.getOrgId()).orElseThrow();
        String pool = CostingHelper.pool(org);
        Set<Long> itemIds = new HashSet<>();
        lines.forEach(l -> itemIds.add(l.getItemId()));
        Map<Long, BigDecimal> costs = new HashMap<>();
        costRepo.findByCostPoolAndItemIdIn(pool, itemIds).forEach(c -> costs.put(c.getItemId(), c.getUnitCost()));
        BigDecimal amount = lines.stream()
                .map(l -> l.getQuantity().multiply(costs.getOrDefault(l.getItemId(), BigDecimal.ZERO)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        m.setStatus(MoveOrderStatus.PendingApproval);
        moRepo.save(m);
        wf.submit(DOC_TYPE, id, amount, org.getOperatingUnitId(), false, null);
        return moRepo.findById(id).orElse(m);
    }

    @Transactional
    public List<Map<String, Object>> allocate(long id) {
        MoveOrder m = get(id);
        if (m.getStatus() != MoveOrderStatus.Approved && m.getStatus() != MoveOrderStatus.PartiallyTransacted) {
            throw new DomainException("Only approved move orders can be allocated.");
        }
        PickingRule rule = paramRepo.findById(m.getOrgId())
                .map(InventoryOrgParameter::getDefaultPickingRuleId)
                .flatMap(ruleRepo::findById)
                .orElse(null);
        PickingMethod method = rule != null ? rule.getMethod() : PickingMethod.Fifo;
        boolean locDesc = rule != null && rule.getLocatorOrder() == LocatorSortOrder.Desc;
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        Map<Long, String> locCodes = new HashMap<>();
        locatorRepo.findByOrgId(m.getOrgId()).forEach(l -> locCodes.put(l.getId(), l.getCode()));
        Set<Long> trackedSubs = new HashSet<>();
        subRepo.findByOrgIdAndQuantityTrackedTrue(m.getOrgId()).forEach(s -> trackedSubs.add(s.getId()));

        List<Map<String, Object>> shortages = new ArrayList<>();
        List<MoveOrderLine> lines = lineRepo.findByMoveOrderIdOrderByLineNumberAsc(id).stream()
                .filter(l -> l.getStatus() == MoveOrderLineStatus.Open || l.getStatus() == MoveOrderLineStatus.Allocated)
                .toList();

        for (MoveOrderLine line : lines) {
            BigDecimal need = line.getQuantity().subtract(line.getQuantityAllocated());
            if (need.compareTo(BigDecimal.ZERO) <= 0) continue;

            List<OnHandBalance> rows = onHandRepo.findByOrgIdAndItemId(m.getOrgId(), line.getItemId()).stream()
                    .filter(b -> b.getQuantity().compareTo(BigDecimal.ZERO) > 0)
                    .filter(b -> line.getFromSubInventoryId() == null || b.getSubInventoryId() == line.getFromSubInventoryId())
                    .filter(b -> trackedSubs.contains(b.getSubInventoryId()))
                    .toList();
            Map<String, Lot> lots = new HashMap<>();
            lotRepo.findByOrgIdAndItemId(m.getOrgId(), line.getItemId()).forEach(l -> lots.put(l.getLotNumber(), l));

            record Pick(OnHandBalance row, Lot lot) {}
            List<Pick> picks = new ArrayList<>();
            for (OnHandBalance b : rows) {
                Lot lt = lots.get(b.getLotNumber());
                if (lt == null || (lt.getStatus() == LotStatus.Active && (lt.getExpiryDate() == null || !lt.getExpiryDate().isBefore(today)))) {
                    picks.add(new Pick(b, lt));
                }
            }
            Comparator<Pick> cmp = switch (method) {
                case Fefo -> Comparator
                        .<Pick, Integer>comparing(x -> (x.lot() == null || x.lot().getExpiryDate() == null) ? 1 : 0)
                        .thenComparing(x -> x.lot() == null || x.lot().getExpiryDate() == null ? LocalDate.MAX : x.lot().getExpiryDate())
                        .thenComparing(x -> x.lot() == null || x.lot().getCreatedAt() == null ? Instant.MIN : x.lot().getCreatedAt());
                case Lifo -> Comparator.<Pick, Instant>comparing(
                        x -> x.lot() == null || x.lot().getCreatedAt() == null ? Instant.MIN : x.lot().getCreatedAt()).reversed();
                default -> Comparator.comparing(
                        x -> x.lot() == null || x.lot().getCreatedAt() == null ? Instant.MIN : x.lot().getCreatedAt());
            };
            cmp = cmp.thenComparingLong(x -> x.row().getSubInventoryId());
            cmp = locDesc
                    ? cmp.thenComparing(Comparator.<Pick, String>comparing(x -> locCodes.getOrDefault(x.row().getLocatorId(), "")).reversed())
                    : cmp.thenComparing(x -> locCodes.getOrDefault(x.row().getLocatorId(), ""));
            picks.sort(cmp);

            for (Pick p : picks) {
                if (need.compareTo(BigDecimal.ZERO) <= 0) break;
                OnHandBalance b = p.row();
                BigDecimal avail = reservations.available(m.getOrgId(), line.getItemId(), b.getSubInventoryId(), b.getLocatorId(), b.getLotNumber());
                BigDecimal take = avail.min(need);
                if (take.compareTo(BigDecimal.ZERO) <= 0) continue;
                Reservation res = reservations.create(m.getOrgId(), line.getItemId(), b.getSubInventoryId(), b.getLocatorId(),
                        b.getLotNumber(), take, "MOVE_ORDER", m.getId(), line.getId(), m.getDateRequired());
                MoveOrderAllocation alloc = new MoveOrderAllocation();
                alloc.setLineId(line.getId());
                alloc.setSubInventoryId(b.getSubInventoryId());
                alloc.setLocatorId(b.getLocatorId() == 0L ? null : b.getLocatorId());
                alloc.setLotNumber(b.getLotNumber().isEmpty() ? null : b.getLotNumber());
                alloc.setQuantity(take);
                alloc.setReservationId(res.getId());
                allocRepo.save(alloc);
                line.setQuantityAllocated(line.getQuantityAllocated().add(take));
                need = need.subtract(take);
            }
            if (line.getQuantityAllocated().compareTo(BigDecimal.ZERO) > 0) line.setStatus(MoveOrderLineStatus.Allocated);
            lineRepo.save(line);
            if (need.compareTo(BigDecimal.ZERO) > 0) {
                Map<String, Object> s = new LinkedHashMap<>();
                s.put("lineId", line.getId());
                s.put("lineNumber", line.getLineNumber());
                s.put("itemId", line.getItemId());
                s.put("requested", line.getQuantity());
                s.put("allocated", line.getQuantityAllocated());
                s.put("shortage", need);
                shortages.add(s);
            }
        }
        return shortages;
    }

    @Transactional
    public MoveOrder transact(long id, List<TransactLineInput> only) {
        MoveOrder m = moRepo.lockById(id).orElseThrow(() -> new DomainException("Move order not found."));
        if (m.getStatus() != MoveOrderStatus.Approved && m.getStatus() != MoveOrderStatus.PartiallyTransacted) {
            throw new DomainException("Only approved move orders can be transacted.");
        }
        List<MoveOrderLine> all = lineRepo.findByMoveOrderIdOrderByLineNumberAsc(id);
        List<TransactLineInput> wanted = (only != null && !only.isEmpty())
                ? only : all.stream().map(l -> new TransactLineInput(l.getId(), null)).toList();

        int done = 0;
        for (TransactLineInput w : wanted) {
            MoveOrderLine line = all.stream().filter(l -> l.getId() == w.lineId()).findFirst()
                    .orElseThrow(() -> new DomainException("Line " + w.lineId() + " does not belong to this move order."));
            BigDecimal open = line.getQuantityAllocated().subtract(line.getQuantityTransacted());
            if (line.getStatus() == MoveOrderLineStatus.Closed || line.getStatus() == MoveOrderLineStatus.Cancelled
                    || open.compareTo(BigDecimal.ZERO) <= 0) {
                if (only != null && !only.isEmpty()) {
                    throw new DomainException("Line " + line.getLineNumber() + " has nothing allocated to transact.");
                }
                continue;
            }
            BigDecimal want = w.quantity() != null ? w.quantity() : open;
            if (want.compareTo(BigDecimal.ZERO) <= 0 || want.compareTo(open) > 0) {
                throw new DomainException("Line " + line.getLineNumber() + ": quantity must be between 0 and "
                        + open.stripTrailingZeros().toPlainString() + ".");
            }
            List<MoveOrderAllocation> allocs = allocRepo.findByLineIdOrderByIdAsc(line.getId()).stream()
                    .filter(a -> a.getQuantityTransacted().compareTo(a.getQuantity()) < 0)
                    .toList();
            for (MoveOrderAllocation a : allocs) {
                if (want.compareTo(BigDecimal.ZERO) <= 0) break;
                BigDecimal take = a.getQuantity().subtract(a.getQuantityTransacted()).min(want);
                boolean issue = line.getToSubInventoryId() == null;
                engine.process(new InventoryEngine.TxnRequest(
                        m.getOrgId(), issue ? "MOVE_ORDER_ISSUE" : "MOVE_ORDER_TRANSFER", LocalDate.now(),
                        line.getItemId(), take, null, a.getSubInventoryId(), a.getLocatorId(),
                        a.getLotNumber() == null ? null : List.of(new InventoryEngine.TxnLotInput(a.getLotNumber(), null, take)),
                        a.getSerials(), null, line.getToSubInventoryId(), line.getToLocatorId(),
                        null, issue ? line.getToAccountId() : null, line.getReasonId(), m.getNumber(),
                        "MOVE_ORDER", m.getId(), line.getId(), null));
                reservations.consume(a.getReservationId(), take);
                a.setQuantityTransacted(a.getQuantityTransacted().add(take));
                allocRepo.save(a);
                line.setQuantityTransacted(line.getQuantityTransacted().add(take));
                want = want.subtract(take);
                done++;
            }
            if (line.getQuantityTransacted().compareTo(line.getQuantity()) >= 0) line.setStatus(MoveOrderLineStatus.Closed);
            lineRepo.save(line);
        }
        if (done == 0) throw new DomainException("Nothing allocated to transact.");
        List<MoveOrderLine> live = all.stream().filter(l -> l.getStatus() != MoveOrderLineStatus.Cancelled).toList();
        m.setStatus(live.stream().allMatch(l -> l.getStatus() == MoveOrderLineStatus.Closed)
                ? MoveOrderStatus.Closed : MoveOrderStatus.PartiallyTransacted);
        return moRepo.save(m);
    }

    @Transactional
    public MoveOrder cancel(long id) {
        MoveOrder m = get(id);
        if (m.getStatus() == MoveOrderStatus.Closed || m.getStatus() == MoveOrderStatus.Cancelled) {
            throw new DomainException("This move order is already finished.");
        }
        if (m.getStatus() == MoveOrderStatus.PendingApproval) throw new DomainException("A move order awaiting approval cannot be cancelled.");
        List<MoveOrderLine> lines = lineRepo.findByMoveOrderId(id);
        if (lines.stream().anyMatch(l -> l.getQuantityTransacted().compareTo(BigDecimal.ZERO) > 0)) {
            throw new DomainException("A partially transacted move order cannot be cancelled.");
        }
        Set<Long> lineIds = new HashSet<>();
        lines.forEach(l -> lineIds.add(l.getId()));
        Set<Long> resIds = new HashSet<>();
        if (!lineIds.isEmpty()) allocRepo.findByLineIdInOrderByIdAsc(lineIds).forEach(a -> resIds.add(a.getReservationId()));
        if (!resIds.isEmpty()) {
            for (Reservation r : resRepo.findByIdInAndStatus(resIds, ReservationStatus.Open)) {
                r.setStatus(ReservationStatus.Cancelled);
                resRepo.save(r);
            }
        }
        for (MoveOrderLine l : lines) {
            l.setStatus(MoveOrderLineStatus.Cancelled);
            lineRepo.save(l);
        }
        m.setStatus(MoveOrderStatus.Cancelled);
        return moRepo.save(m);
    }

    public Map<String, Object> detail(long id) {
        MoveOrder m = moRepo.findById(id).orElse(null);
        if (m == null) return null;
        List<MoveOrderLine> lines = lineRepo.findByMoveOrderIdOrderByLineNumberAsc(id);
        Set<Long> lineIds = new HashSet<>();
        lines.forEach(l -> lineIds.add(l.getId()));
        Map<Long, List<Map<String, Object>>> byLine = new HashMap<>();
        if (!lineIds.isEmpty()) {
            for (MoveOrderAllocation a : allocRepo.findByLineIdInOrderByIdAsc(lineIds)) {
                Map<String, Object> am = new LinkedHashMap<>();
                am.put("id", a.getId());
                am.put("subInventoryId", a.getSubInventoryId());
                am.put("locatorId", a.getLocatorId());
                am.put("lotNumber", a.getLotNumber());
                am.put("quantity", a.getQuantity());
                am.put("quantityTransacted", a.getQuantityTransacted());
                am.put("reservationId", a.getReservationId());
                am.put("serials", a.getSerials());
                byLine.computeIfAbsent(a.getLineId(), k -> new ArrayList<>()).add(am);
            }
        }
        List<Map<String, Object>> lineDtos = lines.stream().map(l -> {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("id", l.getId());
            lm.put("lineNumber", l.getLineNumber());
            lm.put("itemId", l.getItemId());
            lm.put("quantity", l.getQuantity());
            lm.put("uomId", l.getUomId());
            lm.put("fromSubInventoryId", l.getFromSubInventoryId());
            lm.put("toSubInventoryId", l.getToSubInventoryId());
            lm.put("toLocatorId", l.getToLocatorId());
            lm.put("toAccountId", l.getToAccountId());
            lm.put("reasonId", l.getReasonId());
            lm.put("quantityAllocated", l.getQuantityAllocated());
            lm.put("quantityTransacted", l.getQuantityTransacted());
            lm.put("status", l.getStatus().name());
            lm.put("allocations", byLine.getOrDefault(l.getId(), List.of()));
            return lm;
        }).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", m.getId());
        out.put("number", m.getNumber());
        out.put("orgId", m.getOrgId());
        out.put("type", m.getType().name());
        out.put("description", m.getDescription());
        out.put("requestedBy", m.getRequestedBy());
        out.put("status", m.getStatus().name());
        out.put("dateRequired", m.getDateRequired());
        out.put("lines", lineDtos);
        return out;
    }

    @Component
    public static class MoveOrderWorkflowListener implements WorkflowListener {
        private final MoveOrderRepository repo;

        public MoveOrderWorkflowListener(MoveOrderRepository repo) {
            this.repo = repo;
        }

        @Override
        public String documentType() { return DOC_TYPE; }

        @Override
        @Transactional
        public void onCompleted(long documentId, String outcome) {
            MoveOrder m = repo.findById(documentId).orElse(null);
            if (m == null || m.getStatus() != MoveOrderStatus.PendingApproval) return;
            MoveOrderStatus st = switch (outcome) {
                case "Approved" -> MoveOrderStatus.Approved;
                case "Rejected" -> MoveOrderStatus.Rejected;
                default -> MoveOrderStatus.Draft;
            };
            m.setStatus(st);
            repo.save(m);
        }
    }
}
