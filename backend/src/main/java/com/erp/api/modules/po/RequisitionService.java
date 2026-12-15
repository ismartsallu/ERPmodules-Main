package com.erp.api.modules.po;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.gl.EncumbranceEntry;
import com.erp.api.modules.gl.EncumbranceEntryRepository;
import com.erp.api.modules.gl.EncumbranceService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.platform.UserEmployeeLookup;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class RequisitionService {
    public static final String DOC_TYPE = "REQUISITION";
    public static final String ENC_DOC_TYPE = "PR";

    private final RequisitionRepository reqs;
    private final RequisitionLineRepository reqLines;
    private final PoDistributionRepository poDists;
    private final PoLineRepository poLines;
    private final PurchaseOrderRepository pos;
    private final SupplierRepository suppliers;
    private final ItemRepository items;
    private final ItemStatusRepository itemStatuses;
    private final UomRepository uoms;
    private final InventoryOrgRepository invOrgs;
    private final SubInventoryRepository subs;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final AccountingPeriodRepository periods;
    private final EncumbranceEntryRepository encEntries;
    private final InvPoBridge poBridge;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final WorkflowService wf;
    private final WorkflowInstanceRepository wfInstances;
    private final WorkflowStepRepository wfSteps;
    private final AppUserRepository users;
    private final EncumbranceService enc;
    private final AccessService access;
    private final UserEmployeeLookup employees;
    private final CurrentUser currentUser;
    private final EntityManager em;

    public record RequisitionLineInput(
            Long itemId, Long categoryId, String description, Long uomId,
            BigDecimal quantity, BigDecimal unitPrice, LocalDate needByDate,
            DestinationType destinationType, Long destinationOrgId, Long subInventoryId,
            Long chargeAccountId, Long suggestedSupplierId,
            Long sourceOrgId, Long sourceSubInventoryId
    ) {}

    public record RequisitionInput(
            long operatingUnitId, RequisitionType type, String description,
            Long requesterEmployeeId, List<RequisitionLineInput> lines
    ) {}

    public RequisitionService(
            RequisitionRepository reqs, RequisitionLineRepository reqLines,
            PoDistributionRepository poDists, PoLineRepository poLines,
            PurchaseOrderRepository pos, SupplierRepository suppliers,
            ItemRepository items, ItemStatusRepository itemStatuses,
            UomRepository uoms, InventoryOrgRepository invOrgs,
            SubInventoryRepository subs, OperatingUnitRepository ous,
            LedgerRepository ledgers, CodeCombinationRepository combos,
            AccountingPeriodRepository periods, EncumbranceEntryRepository encEntries,
            InvPoBridge poBridge, NumberingService numbering,
            DocumentSequenceRepository seqs, WorkflowService wf,
            WorkflowInstanceRepository wfInstances, WorkflowStepRepository wfSteps,
            AppUserRepository users,
            EncumbranceService enc, AccessService access,
            UserEmployeeLookup employees, CurrentUser currentUser, EntityManager em
    ) {
        this.reqs = reqs;
        this.reqLines = reqLines;
        this.poDists = poDists;
        this.poLines = poLines;
        this.pos = pos;
        this.suppliers = suppliers;
        this.items = items;
        this.itemStatuses = itemStatuses;
        this.uoms = uoms;
        this.invOrgs = invOrgs;
        this.subs = subs;
        this.ous = ous;
        this.ledgers = ledgers;
        this.combos = combos;
        this.periods = periods;
        this.encEntries = encEntries;
        this.poBridge = poBridge;
        this.numbering = numbering;
        this.seqs = seqs;
        this.wf = wf;
        this.wfInstances = wfInstances;
        this.wfSteps = wfSteps;
        this.users = users;
        this.enc = enc;
        this.access = access;
        this.employees = employees;
        this.currentUser = currentUser;
        this.em = em;
    }

    public Requisition get(long id) {
        return reqs.findById(id).orElseThrow(() -> new DomainException("Requisition not found."));
    }

    private String nextNumber(long ouId, LocalDate date) {
        if (seqs.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("REQ");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DOC_TYPE, ouId, date);
    }

    private List<RequisitionLine> buildLines(RequisitionInput i) {
        OperatingUnit ou = ous.findById(i.operatingUnitId())
                .orElseThrow(() -> new DomainException("Operating unit not found."));
        Long coaId = ledgers.findById(ou.getLedgerId()).map(Ledger::getCoaId).orElse(null);
        List<RequisitionLine> result = new ArrayList<>();
        int n = 0;
        for (RequisitionLineInput l : i.lines()) {
            n++;
            final int lineNum = n;
            if (l.quantity() == null || l.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Line " + lineNum + ": quantity must be positive.");
            }
            if (i.type() == RequisitionType.Internal) {
                result.add(buildInternalLine(i, l, lineNum));
                continue;
            }
            Item item = null;
            BigDecimal price = l.unitPrice();
            Long uomId = l.uomId();
            String desc = l.description() == null ? null : l.description().trim();
            if (l.itemId() != null) {
                item = items.findById(l.itemId()).orElseThrow(() -> new DomainException("Line " + lineNum + ": item not found."));
                ItemStatus st = itemStatuses.findByCode(item.getStatusCode())
                        .orElseThrow(() -> new DomainException("Line " + lineNum + ": item status not found."));
                if (!ItemService.effective(item, st).purchasable()) {
                    throw new DomainException("Line " + lineNum + ": item " + item.getCode() + " is not purchasable.");
                }
                if (desc == null || desc.isEmpty()) desc = item.getDescription();
                if (uomId == null) uomId = item.getPurchasingUomId() != null ? item.getPurchasingUomId() : item.getPrimaryUomId();
                if (price == null) price = poBridge.latestPoUnitPrice(l.itemId()).orElse(BigDecimal.ZERO);
            } else if (desc == null || desc.isEmpty() || uomId == null) {
                throw new DomainException("Line " + lineNum + ": a description and UOM are required when no item is given.");
            }
            if (!uoms.existsById(uomId)) throw new DomainException("Line " + lineNum + ": UOM not found.");
            if (l.suggestedSupplierId() != null && !suppliers.existsById(l.suggestedSupplierId())) {
                throw new DomainException("Line " + lineNum + ": suggested supplier not found.");
            }

            DestinationType dest = l.destinationType() == null ? DestinationType.Inventory : l.destinationType();
            Long charge = l.chargeAccountId();
            if (dest == DestinationType.Inventory) {
                if (item == null) throw new DomainException("Line " + lineNum + ": inventory destination needs an item.");
                if (l.destinationOrgId() == null) throw new DomainException("Line " + lineNum + ": inventory destination needs a destination organization.");
                InventoryOrg org = invOrgs.findById(l.destinationOrgId())
                        .orElseThrow(() -> new DomainException("Line " + lineNum + ": destination organization not found."));
                if (org.getOperatingUnitId() != i.operatingUnitId()) {
                    throw new DomainException("Line " + lineNum + ": the organization belongs to another operating unit.");
                }
                ItemStatus st = itemStatuses.findByCode(item.getStatusCode())
                        .orElseThrow(() -> new DomainException("Line " + lineNum + ": item status not found."));
                if (!ItemService.effective(item, st).stockable()) {
                    throw new DomainException("Line " + lineNum + ": item " + item.getCode() + " is not stockable.");
                }
                if (l.subInventoryId() != null && !subs.existsByIdAndOrgId(l.subInventoryId(), org.getId())) {
                    throw new DomainException("Line " + lineNum + ": sub-inventory does not belong to destination organization.");
                }
                if (charge == null) charge = org.getInventoryAccountId();
                if (charge == null) {
                    throw new DomainException("Line " + lineNum + ": set an inventory account on " + org.getCode() + " or provide a charge account.");
                }
            } else {
                if (charge == null) throw new DomainException("Line " + lineNum + ": an expense line needs a charge account.");
            }

            CodeCombination cc = combos.findById(charge)
                    .orElseThrow(() -> new DomainException("Line " + lineNum + ": charge account not found."));
            if (coaId != null && !Objects.equals(cc.getCoaId(), coaId)) {
                throw new DomainException("Line " + n + ": charge account belongs to a different chart of accounts.");
            }
            if (!cc.isEnabled() || !cc.isAllowPosting()) {
                throw new DomainException("Line " + n + ": charge account " + cc.getCode() + " is disabled or does not allow posting.");
            }

            BigDecimal p = price == null ? BigDecimal.ZERO : price;
            BigDecimal amt = PoRules.round2(l.quantity().multiply(p));
            RequisitionLine row = new RequisitionLine();
            row.setLineNumber(n);
            row.setItemId(l.itemId());
            row.setCategoryId(l.categoryId());
            row.setDescription(desc);
            row.setUomId(uomId);
            row.setQuantity(l.quantity());
            row.setUnitPrice(p);
            row.setAmount(amt);
            row.setNeedByDate(l.needByDate());
            row.setDestinationType(dest);
            row.setDestinationOrgId(dest == DestinationType.Inventory ? l.destinationOrgId() : null);
            row.setSubInventoryId(dest == DestinationType.Inventory ? l.subInventoryId() : null);
            row.setChargeAccountId(charge);
            row.setSuggestedSupplierId(l.suggestedSupplierId());
            row.setStatus(RequisitionLineStatus.Open);
            result.add(row);
        }
        return result;
    }

    private RequisitionLine buildInternalLine(RequisitionInput i, RequisitionLineInput l, int n) {
        if (l.itemId() == null) throw new DomainException("Line " + n + ": an internal requisition line needs an item.");
        if (l.destinationOrgId() == null) throw new DomainException("Line " + n + ": a destination organization is required.");
        if (l.sourceOrgId() == null) throw new DomainException("Line " + n + ": a source organization is required.");
        if (Objects.equals(l.sourceOrgId(), l.destinationOrgId())) {
            throw new DomainException("Line " + n + ": source and destination organizations must be different.");
        }
        Item item = items.findById(l.itemId()).orElseThrow(() -> new DomainException("Line " + n + ": item not found."));
        InventoryOrg dst = invOrgs.findById(l.destinationOrgId())
                .orElseThrow(() -> new DomainException("Line " + n + ": destination organization not found."));
        if (dst.getOperatingUnitId() != i.operatingUnitId()) {
            throw new DomainException("Line " + n + ": destination organization belongs to another operating unit.");
        }
        if (!invOrgs.existsById(l.sourceOrgId())) throw new DomainException("Line " + n + ": source organization not found.");
        Long uomId = l.uomId() != null ? l.uomId() : item.getPrimaryUomId();
        Long charge = dst.getInventoryAccountId();
        if (charge == null) throw new DomainException("Line " + n + ": set an inventory account on " + dst.getCode() + ".");

        RequisitionLine row = new RequisitionLine();
        row.setLineNumber(n);
        row.setItemId(l.itemId());
        row.setDescription(l.description() == null || l.description().isBlank() ? item.getDescription() : l.description().trim());
        row.setUomId(uomId);
        row.setQuantity(l.quantity());
        row.setUnitPrice(BigDecimal.ZERO);
        row.setAmount(BigDecimal.ZERO);
        row.setNeedByDate(l.needByDate());
        row.setDestinationType(DestinationType.Inventory);
        row.setDestinationOrgId(dst.getId());
        row.setSubInventoryId(l.subInventoryId());
        row.setChargeAccountId(charge);
        row.setSourceOrgId(l.sourceOrgId());
        row.setSourceSubInventoryId(l.sourceSubInventoryId());
        row.setStatus(RequisitionLineStatus.Open);
        return row;
    }

    @Transactional
    public Requisition create(RequisitionInput i) {
        access.ensure(PoPerm.REQ_ENTER, ScopeType.OperatingUnit, i.operatingUnitId());
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("At least one line is required.");
        OperatingUnit ou = ous.findById(i.operatingUnitId()).orElseThrow(() -> new DomainException("Operating unit not found."));
        String cur = ledgers.findById(ou.getLedgerId()).map(Ledger::getCurrency).orElse("SAR");
        List<RequisitionLine> built = buildLines(i);

        Requisition r = new Requisition();
        r.setNumber(nextNumber(i.operatingUnitId(), LocalDate.now(ZoneOffset.UTC)));
        r.setOperatingUnitId(i.operatingUnitId());
        r.setType(i.type() == null ? RequisitionType.Item : i.type());
        r.setDescription(i.description() == null ? "" : i.description().trim());
        Long uid = currentUser.getId();
        r.setPreparerUserId(uid == null ? 0L : uid);
        Long empId = i.requesterEmployeeId();
        if (empId == null && uid != null) {
            UserEmployeeLookup.EmployeeSummary sum = employees.byUserIds().get(uid);
            if (sum != null) empId = sum.id();
        }
        r.setRequesterEmployeeId(empId);
        r.setCurrency(cur);
        r.setTotal(built.stream().map(RequisitionLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        r.setStatus(RequisitionStatus.Draft);

        reqs.saveAndFlush(r);
        for (RequisitionLine line : built) line.setRequisitionId(r.getId());
        reqLines.saveAll(built);
        return r;
    }

    @Transactional
    public Requisition update(long id, RequisitionInput i) {
        Requisition r = get(id);
        access.ensure(PoPerm.REQ_ENTER, ScopeType.OperatingUnit, r.getOperatingUnitId());
        if (r.getStatus() != RequisitionStatus.Draft && r.getStatus() != RequisitionStatus.Rejected) {
            throw new DomainException("Only draft or rejected requisitions can be edited.");
        }
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("At least one line is required.");
        List<RequisitionLine> built = buildLines(i);

        r.setType(i.type() == null ? r.getType() : i.type());
        r.setDescription(i.description() == null ? "" : i.description().trim());
        r.setTotal(built.stream().map(RequisitionLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        r.setStatus(RequisitionStatus.Draft);
        reqs.saveAndFlush(r);

        List<RequisitionLine> oldLines = reqLines.findByRequisitionIdOrderByLineNumberAsc(id);
        reqLines.deleteAll(oldLines);
        reqLines.flush();
        for (RequisitionLine line : built) line.setRequisitionId(id);
        reqLines.saveAll(built);
        return r;
    }

    @Transactional
    public Requisition submit(long id, boolean emergency, String reason) {
        return submit(id, emergency, reason, null);
    }

    @Transactional
    public Requisition submit(long id, boolean emergency, String reason, LocalDate encDate) {
        Requisition r = get(id);
        access.ensure(PoPerm.REQ_ENTER, ScopeType.OperatingUnit, r.getOperatingUnitId());
        if (emergency) access.ensure(PoPerm.EMERGENCY, ScopeType.OperatingUnit, r.getOperatingUnitId());
        if (r.getStatus() != RequisitionStatus.Draft && r.getStatus() != RequisitionStatus.Rejected) {
            throw new DomainException("Requisition is not in Draft status.");
        }
        if (emergency && (reason == null || reason.isBlank())) {
            throw new DomainException("Emergency submission requires a reason.");
        }

        List<RequisitionLine> lines = reqLines.findByRequisitionIdOrderByLineNumberAsc(id);
        if (lines.isEmpty()) throw new DomainException("Add at least one line before submitting.");

        if (r.getType() != RequisitionType.Internal) {
            OperatingUnit ou = ous.findById(r.getOperatingUnitId()).orElseThrow();
            LocalDate today = encDate != null ? encDate : LocalDate.now(ZoneOffset.UTC);
            List<EncumbranceService.EncLine> encLines = lines.stream()
                    .filter(l -> l.getAmount().compareTo(BigDecimal.ZERO) > 0)
                    .map(l -> new EncumbranceService.EncLine(String.valueOf(l.getId()), l.getChargeAccountId(), l.getAmount()))
                    .toList();
            if (!encLines.isEmpty()) {
                enc.reserve(ou.getLedgerId(), ENC_DOC_TYPE, id, today, encLines);
            }
        }

        r.setStatus(RequisitionStatus.PendingApproval);
        r.setEmergency(emergency);
        r.setEmergencyReason(emergency ? reason.trim() : null);
        reqs.saveAndFlush(r);

        wf.submit(DOC_TYPE, id, r.getTotal(), r.getOperatingUnitId(), emergency, r.getEmergencyReason());
        em.refresh(r);
        return r;
    }

    @Transactional
    public Requisition cancel(long id) {
        return cancel(id, null);
    }

    @Transactional
    public Requisition cancel(long id, LocalDate relDate) {
        Requisition r = get(id);
        access.ensure(PoPerm.REQ_ENTER, ScopeType.OperatingUnit, r.getOperatingUnitId());
        if (r.getStatus() == RequisitionStatus.Cancelled) throw new DomainException("Requisition is already cancelled.");
        List<RequisitionLine> lines = reqLines.findByRequisitionIdOrderByLineNumberAsc(id);
        boolean anyOrdered = lines.stream().anyMatch(l -> l.getQuantityOrdered().compareTo(BigDecimal.ZERO) > 0);
        if (anyOrdered) throw new DomainException("Requisition has lines already placed on purchase orders.");
        if (r.getType() != RequisitionType.Internal && !encEntries.findByDocumentTypeAndDocumentIdOrderByIdAsc(ENC_DOC_TYPE, id).isEmpty()) {
            enc.release(ENC_DOC_TYPE, id, relDate != null ? relDate : LocalDate.now(ZoneOffset.UTC));
        }
        r.setStatus(RequisitionStatus.Cancelled);
        for (RequisitionLine l : lines) {
            l.setStatus(RequisitionLineStatus.Cancelled);
        }
        reqLines.saveAll(lines);
        return reqs.save(r);
    }

    @Transactional
    public Requisition cancelLine(long lineId) {
        RequisitionLine line = reqLines.findById(lineId).orElseThrow(() -> new DomainException("Requisition line not found."));
        Requisition r = get(line.getRequisitionId());
        access.ensure(PoPerm.REQ_ENTER, ScopeType.OperatingUnit, r.getOperatingUnitId());
        if (line.getStatus() == RequisitionLineStatus.Cancelled) throw new DomainException("Line is already cancelled.");
        if (line.getQuantityOrdered().compareTo(BigDecimal.ZERO) > 0) throw new DomainException("Line has already been ordered.");

        if (r.getType() != RequisitionType.Internal && line.getAmount().compareTo(BigDecimal.ZERO) > 0) {
            encEntries.findByDocumentTypeAndDocumentIdOrderByIdAsc(ENC_DOC_TYPE, r.getId()).stream()
                    .filter(e -> String.valueOf(lineId).equals(e.getLineRef()))
                    .map(EncumbranceEntry::getAmount)
                    .reduce(BigDecimal::add)
                    .filter(amt -> amt.compareTo(BigDecimal.ZERO) > 0)
                    .ifPresent(amt -> enc.relieve(ENC_DOC_TYPE, r.getId(), String.valueOf(lineId), line.getChargeAccountId(), amt, LocalDate.now(ZoneOffset.UTC)));
        }
        line.setStatus(RequisitionLineStatus.Cancelled);
        reqLines.save(line);

        List<RequisitionLine> all = reqLines.findByRequisitionIdOrderByLineNumberAsc(r.getId());
        if (all.stream().allMatch(l -> l.getStatus() == RequisitionLineStatus.Cancelled)) {
            r.setStatus(RequisitionStatus.Cancelled);
            reqs.save(r);
        }
        return r;
    }

    public Map<String, Object> list(RequisitionStatus status, RequisitionType type, Long ouId, String q, int page, int pageSize) {
        List<Long> allowed = access.visibleOus(PoPerm.VIEW);
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Requisition> all = reqs.findAll().stream()
                .filter(r -> allowed == null || allowed.contains(r.getOperatingUnitId()))
                .filter(r -> ouId == null || r.getOperatingUnitId() == ouId)
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> type == null || r.getType() == type)
                .filter(r -> search.isEmpty() || r.getNumber().toLowerCase(Locale.ROOT).contains(search)
                        || r.getDescription().toLowerCase(Locale.ROOT).contains(search))
                .sorted(Comparator.comparingLong(Requisition::getId).reversed())
                .toList();

        Map<Long, UserEmployeeLookup.EmployeeSummary> empById = employees.byEmployeeIds();
        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * sz, all.size());
        int to = Math.min(from + sz, all.size());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Requisition r : all.subList(from, to)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("operatingUnitId", r.getOperatingUnitId());
            m.put("type", r.getType());
            m.put("description", r.getDescription());
            m.put("currency", r.getCurrency());
            m.put("total", r.getTotal());
            m.put("status", r.getStatus());
            m.put("isEmergency", r.isEmergency());
            m.put("requesterName", r.getRequesterEmployeeId() != null && empById.containsKey(r.getRequesterEmployeeId())
                    ? empById.get(r.getRequesterEmployeeId()).fullName() : null);
            m.put("createdAt", r.getCreatedAt());
            rows.add(m);
        }
        return Map.of("total", all.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        Requisition r = get(id);
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, r.getOperatingUnitId());
        List<RequisitionLine> lines = reqLines.findByRequisitionIdOrderByLineNumberAsc(id);

        Set<Long> itemIds = new HashSet<>();
        Set<Long> uomIds = new HashSet<>();
        Set<Long> ccIds = new HashSet<>();
        Set<Long> orgIds = new HashSet<>();
        List<Long> lineIds = new ArrayList<>();
        for (RequisitionLine l : lines) {
            lineIds.add(l.getId());
            if (l.getItemId() != null) itemIds.add(l.getItemId());
            uomIds.add(l.getUomId());
            ccIds.add(l.getChargeAccountId());
            if (l.getDestinationOrgId() != null) orgIds.add(l.getDestinationOrgId());
            if (l.getSourceOrgId() != null) orgIds.add(l.getSourceOrgId());
        }

        Map<Long, String> itemCodes = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        if (!uomIds.isEmpty()) uoms.findAllById(uomIds).forEach(x -> uomCodes.put(x.getId(), x.getCode()));
        Map<Long, String> ccCodes = new HashMap<>();
        if (!ccIds.isEmpty()) combos.findByIdIn(ccIds).forEach(x -> ccCodes.put(x.getId(), x.getCode()));
        Map<Long, String> orgCodes = new HashMap<>();
        if (!orgIds.isEmpty()) invOrgs.findAllById(orgIds).forEach(x -> orgCodes.put(x.getId(), x.getCode()));

        Map<Long, List<Map<String, Object>>> linePos = new HashMap<>();
        if (!lineIds.isEmpty()) {
            List<PoDistribution> dists = poDists.findByRequisitionLineIdIn(lineIds);
            Set<Long> poLineIds = new HashSet<>();
            for (PoDistribution d : dists) poLineIds.add(d.getPoLineId());
            Map<Long, PoLine> plMap = new HashMap<>();
            if (!poLineIds.isEmpty()) poLines.findAllById(poLineIds).forEach(pl -> plMap.put(pl.getId(), pl));
            Set<Long> poIds = new HashSet<>();
            for (PoLine pl : plMap.values()) poIds.add(pl.getPoId());
            Map<Long, PurchaseOrder> poMap = new HashMap<>();
            if (!poIds.isEmpty()) pos.findAllById(poIds).forEach(p -> poMap.put(p.getId(), p));
            for (PoDistribution d : dists) {
                PoLine pl = plMap.get(d.getPoLineId());
                if (pl == null) continue;
                PurchaseOrder p = poMap.get(pl.getPoId());
                if (p == null) continue;
                linePos.computeIfAbsent(d.getRequisitionLineId(), k -> new ArrayList<>())
                        .add(Map.of("id", p.getId(), "number", p.getNumber(), "status", p.getStatus().name()));
            }
        }

        List<Map<String, Object>> lineDtos = new ArrayList<>();
        for (RequisitionLine l : lines) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", l.getItemId() == null ? null : itemCodes.get(l.getItemId()));
            m.put("description", l.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uomCode", uomCodes.get(l.getUomId()));
            m.put("quantity", l.getQuantity());
            m.put("unitPrice", l.getUnitPrice());
            m.put("amount", l.getAmount());
            m.put("needByDate", l.getNeedByDate());
            m.put("destinationType", l.getDestinationType());
            m.put("destinationOrgId", l.getDestinationOrgId());
            m.put("destinationOrgCode", l.getDestinationOrgId() == null ? null : orgCodes.get(l.getDestinationOrgId()));
            m.put("subInventoryId", l.getSubInventoryId());
            m.put("chargeAccountId", l.getChargeAccountId());
            m.put("chargeAccountCode", ccCodes.get(l.getChargeAccountId()));
            m.put("suggestedSupplierId", l.getSuggestedSupplierId());
            m.put("sourceOrgId", l.getSourceOrgId());
            m.put("sourceOrgCode", l.getSourceOrgId() == null ? null : orgCodes.get(l.getSourceOrgId()));
            m.put("sourceSubInventoryId", l.getSourceSubInventoryId());
            m.put("quantityOrdered", l.getQuantityOrdered());
            m.put("quantityReceived", l.getQuantityReceived());
            m.put("status", l.getStatus());
            m.put("purchaseOrders", linePos.getOrDefault(l.getId(), List.of()));
            lineDtos.add(m);
        }

        Map<Long, String> userNames = new HashMap<>();
        users.findAll().forEach(u -> userNames.put(u.getId(), u.getFullName()));
        List<Map<String, Object>> approvals = new ArrayList<>();
        for (WorkflowInstance inst : wfInstances.findByDocumentTypeAndDocumentIdOrderByIdDesc(DOC_TYPE, id)) {
            List<Map<String, Object>> stepDtos = wfSteps.findByInstanceIdOrderBySeqAsc(inst.getId()).stream().map(st -> {
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("id", st.getId());
                sm.put("seq", st.getSeq());
                sm.put("approverUserId", st.getApproverUserId());
                sm.put("approverName", userNames.getOrDefault(st.getApproverUserId(), "#" + st.getApproverUserId()));
                sm.put("status", st.getStatus().name());
                sm.put("comment", st.getComment());
                sm.put("actedAt", st.getActedAt());
                return sm;
            }).toList();
            Map<String, Object> am = new LinkedHashMap<>();
            am.put("id", inst.getId());
            am.put("status", inst.getStatus().name());
            am.put("emergency", inst.isEmergency());
            am.put("reason", inst.getReason());
            am.put("createdAt", inst.getCreatedAt());
            am.put("steps", stepDtos);
            approvals.add(am);
        }

        Map<Long, String> uniquePos = new LinkedHashMap<>();
        for (List<Map<String, Object>> plist : linePos.values()) {
            for (Map<String, Object> pm : plist) {
                uniquePos.put(((Number) pm.get("id")).longValue(), (String) pm.get("number"));
            }
        }
        List<Map<String, Object>> poSummaries = uniquePos.entrySet().stream()
                .map(e -> Map.<String, Object>of("poId", e.getKey(), "number", e.getValue()))
                .toList();

        Map<Long, UserEmployeeLookup.EmployeeSummary> empById = employees.byEmployeeIds();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", r.getId());
        out.put("number", r.getNumber());
        out.put("operatingUnitId", r.getOperatingUnitId());
        out.put("type", r.getType());
        out.put("description", r.getDescription());
        out.put("preparerUserId", r.getPreparerUserId());
        out.put("requesterEmployeeId", r.getRequesterEmployeeId());
        out.put("requesterName", r.getRequesterEmployeeId() != null && empById.containsKey(r.getRequesterEmployeeId())
                ? empById.get(r.getRequesterEmployeeId()).fullName() : null);
        out.put("currency", r.getCurrency());
        out.put("total", r.getTotal());
        out.put("status", r.getStatus());
        out.put("isEmergency", r.isEmergency());
        out.put("emergencyReason", r.getEmergencyReason());
        out.put("approvedAt", r.getApprovedAt());
        out.put("createdAt", r.getCreatedAt());
        out.put("approvals", approvals);
        out.put("purchaseOrders", poSummaries);
        out.put("lines", lineDtos);
        return out;
    }

    public List<Map<String, Object>> approvedOpen(Long ouId, Long itemId, String q) {
        List<Long> allowed = access.visibleOus(PoPerm.VIEW);
        List<Requisition> approvedReqs = reqs.findAll().stream()
                .filter(r -> r.getStatus() == RequisitionStatus.Approved && r.getType() != RequisitionType.Internal)
                .filter(r -> allowed == null || allowed.contains(r.getOperatingUnitId()))
                .filter(r -> ouId == null || r.getOperatingUnitId() == ouId)
                .toList();
        if (approvedReqs.isEmpty()) return List.of();
        Map<Long, Requisition> reqMap = new HashMap<>();
        for (Requisition r : approvedReqs) reqMap.put(r.getId(), r);
        List<RequisitionLine> openLines = reqLines.findByRequisitionIdIn(reqMap.keySet()).stream()
                .filter(l -> l.getStatus() == RequisitionLineStatus.Open
                        && l.getQuantity().compareTo(l.getQuantityOrdered()) > 0
                        && (itemId == null || Objects.equals(l.getItemId(), itemId)))
                .toList();

        Set<Long> itemIds = new HashSet<>();
        Set<Long> uomIds = new HashSet<>();
        for (RequisitionLine l : openLines) {
            if (l.getItemId() != null) itemIds.add(l.getItemId());
            uomIds.add(l.getUomId());
        }
        Map<Long, String> itemCodes = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        if (!uomIds.isEmpty()) uoms.findAllById(uomIds).forEach(x -> uomCodes.put(x.getId(), x.getCode()));
        Map<Long, UserEmployeeLookup.EmployeeSummary> empById = employees.byEmployeeIds();
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        List<Map<String, Object>> out = new ArrayList<>();
        for (RequisitionLine l : openLines) {
            Requisition r = reqMap.get(l.getRequisitionId());
            String code = l.getItemId() == null ? null : itemCodes.get(l.getItemId());
            if (!search.isEmpty() && !r.getNumber().toLowerCase(Locale.ROOT).contains(search)
                    && (code == null || !code.toLowerCase(Locale.ROOT).contains(search))
                    && !l.getDescription().toLowerCase(Locale.ROOT).contains(search)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("requisitionLineId", l.getId());
            m.put("id", l.getId());
            m.put("requisitionId", r.getId());
            m.put("requisitionNumber", r.getNumber());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", code);
            m.put("description", l.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uomCode", uomCodes.get(l.getUomId()));
            m.put("quantity", l.getQuantity());
            m.put("quantityOrdered", l.getQuantityOrdered());
            m.put("remainingQuantity", l.getQuantity().subtract(l.getQuantityOrdered()));
            m.put("unitPrice", l.getUnitPrice());
            m.put("needByDate", l.getNeedByDate());
            m.put("destinationType", l.getDestinationType());
            m.put("destinationOrgId", l.getDestinationOrgId());
            m.put("subInventoryId", l.getSubInventoryId());
            m.put("chargeAccountId", l.getChargeAccountId());
            m.put("suggestedSupplierId", l.getSuggestedSupplierId());
            m.put("requesterName", r.getRequesterEmployeeId() != null && empById.containsKey(r.getRequesterEmployeeId())
                    ? empById.get(r.getRequesterEmployeeId()).fullName() : null);
            out.add(m);
        }
        return out;
    }
}
