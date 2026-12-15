package com.erp.api.modules.inv;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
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
import java.util.stream.Collectors;

@Service
public class PhysicalInventoryService {
    public static final String DOC_TYPE = "PHYSICAL_INV";
    public static final String TXN_TYPE = "PHYSICAL_INV_ADJ";

    public record PhysicalInventoryInput(
            long orgId, String description, boolean allSubInventories, List<Long> subInventoryIds,
            boolean freezeTransactions, BigDecimal approvalTolerancePct, BigDecimal approvalToleranceValue) {}

    public record PhysicalGenerateInput(
            LocalDate snapshotDate, BigDecimal minQuantity, BigDecimal minUnitValue, Long categoryId,
            Long subInventoryId, Long locatorId, BigDecimal samplePct, Integer sampleCount, String sortBy) {}

    public record PhysicalBlankTagInput(long itemId, long subInventoryId, Long locatorId, String lotNumber, String serialNumber) {}
    public record PhysicalCountInput(BigDecimal quantity, Long uomId, PhysicalAdjustmentType adjustmentType) {}
    public record PhysicalCodeCountInput(String code, BigDecimal quantity, Long uomId, Long subInventoryId,
                                         Long locatorId, String lotNumber, PhysicalAdjustmentType adjustmentType) {}
    public record PhysicalBulkLine(Long tagId, String tagNumber, BigDecimal quantity, Long uomId, PhysicalAdjustmentType adjustmentType) {}
    public record PhysicalBulkCountInput(List<PhysicalBulkLine> lines) {}
    public record PhysicalApprovalInput(boolean approve, String comment) {}

    public record PhysicalTagRow(
            long id, String tagNumber, boolean isBlank, long itemId, String itemCode, String itemDescription,
            String uom, long subInventoryId, String subInventory, Long locatorId, String locator,
            String lotNumber, String serialNumber, BigDecimal systemQuantity, BigDecimal unitCost,
            BigDecimal countQuantity, BigDecimal countEnteredQuantity, Long countUomId, String status,
            String adjustmentType, String approvalStatus, String approvalComment, Long countedBy,
            Instant countedAt, Long approvedBy, Long adjustmentTransactionId, BigDecimal variance, BigDecimal varianceValue) {}

    public record PhysicalProgress(
            long subInventoryId, String subInventory, int total, int counted, int pending, int voidCount,
            int pendingApproval, BigDecimal percentComplete, BigDecimal systemValue,
            BigDecimal countValue, BigDecimal shortageValue, BigDecimal excessValue) {}

    private final PhysicalInventoryRepository physRepo;
    private final PhysicalInventorySubInventoryRepository physSubRepo;
    private final PhysicalTagRepository tagRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ItemRepository itemRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final ItemCategoryRepository itemCatRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final SerialNumberRepository serialRepo;
    private final UomRepository uomRepo;
    private final DocumentSequenceRepository seqRepo;
    private final CostingHelper costing;
    private final InventoryEngine engine;
    private final NumberingService numbering;
    private final UomService uoms;
    private final CurrentUser currentUser;

    public PhysicalInventoryService(
            PhysicalInventoryRepository physRepo, PhysicalInventorySubInventoryRepository physSubRepo,
            PhysicalTagRepository tagRepo, InventoryOrgRepository orgRepo, SubInventoryRepository subRepo,
            LocatorRepository locatorRepo, ItemRepository itemRepo, ItemOrgRepository itemOrgRepo,
            ItemCategoryRepository itemCatRepo, OnHandBalanceRepository onHandRepo,
            SerialNumberRepository serialRepo, UomRepository uomRepo, DocumentSequenceRepository seqRepo,
            CostingHelper costing, InventoryEngine engine, NumberingService numbering,
            UomService uoms, CurrentUser currentUser) {
        this.physRepo = physRepo;
        this.physSubRepo = physSubRepo;
        this.tagRepo = tagRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.itemRepo = itemRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.itemCatRepo = itemCatRepo;
        this.onHandRepo = onHandRepo;
        this.serialRepo = serialRepo;
        this.uomRepo = uomRepo;
        this.seqRepo = seqRepo;
        this.costing = costing;
        this.engine = engine;
        this.numbering = numbering;
        this.uoms = uoms;
        this.currentUser = currentUser;
    }

    public PhysicalInventory get(long id) {
        return physRepo.findById(id).orElseThrow(() -> new DomainException("Physical inventory not found."));
    }

    private PhysicalTag tag(long piId, long tagId) {
        return tagRepo.findByIdAndPhysicalInventoryId(tagId, piId).orElseThrow(() -> new DomainException("Tag not found."));
    }

    private static void require(PhysicalInventory p, PhysicalInventoryStatus s, String what) {
        if (p.getStatus() != s) throw new DomainException(what + " needs a physical inventory in status " + s + " (it is " + p.getStatus() + ").");
    }

    private List<Long> validate(PhysicalInventoryInput i) {
        if (!orgRepo.existsById(i.orgId())) throw new DomainException("Inventory organization not found.");
        List<Long> subs = i.subInventoryIds() == null ? List.of() : i.subInventoryIds().stream().distinct().toList();
        if (!i.allSubInventories() && subs.isEmpty()) throw new DomainException("Select at least one sub-inventory, or count all sub-inventories.");
        if (!i.allSubInventories()) {
            for (Long s : subs) {
                if (!subRepo.existsByIdAndOrgId(s, i.orgId())) throw new DomainException("A selected sub-inventory does not belong to the organization.");
            }
        }
        return i.allSubInventories() ? List.of() : subs;
    }

    @Transactional
    public PhysicalInventory create(PhysicalInventoryInput i) {
        List<Long> subs = validate(i);
        long ou = orgRepo.findById(i.orgId()).orElseThrow().getOperatingUnitId();
        if (seqRepo.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("PI");
            seq.setPadding(6);
            try { seqRepo.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        PhysicalInventory p = new PhysicalInventory();
        p.setNumber(numbering.next(DOC_TYPE, ou, InvInquiryHelper.today()));
        p.setOrgId(i.orgId());
        p.setDescription(i.description() == null ? "" : i.description());
        p.setAllSubInventories(i.allSubInventories());
        p.setFreezeTransactions(i.freezeTransactions());
        p.setApprovalTolerancePct(i.approvalTolerancePct());
        p.setApprovalToleranceValue(i.approvalToleranceValue());
        physRepo.save(p);
        for (Long s : subs) physSubRepo.save(new PhysicalInventorySubInventory(p.getId(), s));
        return p;
    }

    @Transactional
    public PhysicalInventory update(long id, PhysicalInventoryInput i) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Draft, "Changing the definition");
        if (p.getOrgId() != i.orgId()) throw new DomainException("The organization of a physical inventory cannot be changed.");
        List<Long> subs = validate(i);
        p.setDescription(i.description() == null ? "" : i.description());
        p.setAllSubInventories(i.allSubInventories());
        p.setFreezeTransactions(i.freezeTransactions());
        p.setApprovalTolerancePct(i.approvalTolerancePct());
        p.setApprovalToleranceValue(i.approvalToleranceValue());
        physRepo.save(p);
        physSubRepo.deleteAllInBatch(physSubRepo.findByPhysicalInventoryId(id));
        for (Long s : subs) physSubRepo.save(new PhysicalInventorySubInventory(id, s));
        return p;
    }

    public List<Long> subInventoryIds(PhysicalInventory p) {
        return p.isAllSubInventories()
                ? subRepo.findByOrgIdAndQuantityTrackedTrue(p.getOrgId()).stream().map(SubInventory::getId).toList()
                : physSubRepo.findByPhysicalInventoryId(p.getId()).stream().map(PhysicalInventorySubInventory::getSubInventoryId).toList();
    }

    private record Snap(long itemId, long subId, long locId, String lot, String serial, BigDecimal qty) {}

    @Transactional
    public int generate(long id, PhysicalGenerateInput g) {
        PhysicalInventory p = get(id);
        if (p.getStatus() != PhysicalInventoryStatus.Draft && p.getStatus() != PhysicalInventoryStatus.Frozen) {
            throw new DomainException("Tags cannot be generated for a " + p.getStatus() + " physical inventory.");
        }
        List<PhysicalTag> existing = tagRepo.findByPhysicalInventoryId(id);
        if (existing.stream().anyMatch(t -> t.getStatus() == PhysicalTagStatus.Counted)) {
            throw new DomainException("Tags cannot be regenerated once a count has been entered.");
        }
        if (g.sortBy() != null && !g.sortBy().isEmpty() && !g.sortBy().equals("item")
                && !g.sortBy().equals("subinventory") && !g.sortBy().equals("locator")) {
            throw new DomainException("SortBy must be item, subinventory or locator.");
        }
        List<Long> subIds = subInventoryIds(p);
        if (g.subInventoryId() != null) subIds = subIds.stream().filter(s -> s.equals(g.subInventoryId())).toList();
        ensureNoOverlap(p, subIds);

        Set<Long> serialItems = itemOrgRepo.findByOrgIdAndSerialControl(p.getOrgId(), SerialControl.AtReceipt)
                .stream().map(ItemOrg::getItemId).collect(Collectors.toSet());
        Set<Long> subSet = new HashSet<>(subIds);

        List<Snap> snaps = new ArrayList<>();
        for (OnHandBalance h : onHandRepo.findByOrgId(p.getOrgId())) {
            if (h.getQuantity().compareTo(BigDecimal.ZERO) > 0 && subSet.contains(h.getSubInventoryId()) && !serialItems.contains(h.getItemId())) {
                snaps.add(new Snap(h.getItemId(), h.getSubInventoryId(), h.getLocatorId(), h.getLotNumber(), null, h.getQuantity()));
            }
        }
        if (!subSet.isEmpty()) {
            for (SerialNumber s : serialRepo.findByOrgIdAndStatusAndSubInventoryIdIn(p.getOrgId(), SerialStatus.InStock, subSet)) {
                snaps.add(new Snap(s.getItemId(), s.getSubInventoryId(), s.getLocatorId() == null ? 0L : s.getLocatorId(),
                        s.getLotNumber() == null ? "" : s.getLotNumber(), s.getSerial(), BigDecimal.ONE));
            }
        }

        InventoryOrg org = orgRepo.findById(p.getOrgId()).orElseThrow();
        String pool = CostingHelper.pool(org);
        Map<Long, BigDecimal> costs = new HashMap<>();
        costing.avg(pool, 0L); // loaded cleanly below
        itemRepo.findAll(); // cached cleanly
        snaps.forEach(s -> costs.computeIfAbsent(s.itemId(), k -> costing.avg(pool, k)));

        if (g.locatorId() != null) snaps = snaps.stream().filter(s -> s.locId() == g.locatorId()).toList();
        if (g.minQuantity() != null) snaps = snaps.stream().filter(s -> s.qty().compareTo(g.minQuantity()) >= 0).toList();
        if (g.minUnitValue() != null) {
            snaps = snaps.stream().filter(s -> costs.getOrDefault(s.itemId(), BigDecimal.ZERO).compareTo(g.minUnitValue()) >= 0).toList();
        }
        if (g.categoryId() != null) {
            Set<Long> inCat = itemCatRepo.findByCategoryId(g.categoryId()).stream().map(ItemCategory::getItemId).collect(Collectors.toSet());
            snaps = snaps.stream().filter(s -> inCat.contains(s.itemId())).toList();
        }
        if (g.samplePct() != null || g.sampleCount() != null) {
            List<Long> items = new ArrayList<>(snaps.stream().map(Snap::itemId).distinct().toList());
            Collections.shuffle(items);
            int n = g.sampleCount() != null ? g.sampleCount()
                    : (int) Math.ceil(items.size() * g.samplePct().doubleValue() / 100.0);
            Set<Long> picked = new HashSet<>(items.subList(0, Math.min(n, items.size())));
            snaps = snaps.stream().filter(s -> picked.contains(s.itemId())).toList();
        }

        Map<Long, String> itemCodes = new HashMap<>();
        itemRepo.findAll().forEach(i -> itemCodes.put(i.getId(), i.getCode()));
        Map<Long, String> subCodes = new HashMap<>();
        subRepo.findByOrgId(p.getOrgId()).forEach(s -> subCodes.put(s.getId(), s.getCode()));
        Map<Long, String> locCodes = new HashMap<>();
        locatorRepo.findByOrgId(p.getOrgId()).forEach(l -> locCodes.put(l.getId(), l.getCode()));

        Comparator<Snap> cmp = switch (g.sortBy() == null ? "item" : g.sortBy()) {
            case "subinventory" -> Comparator
                    .<Snap, String>comparing(s -> subCodes.getOrDefault(s.subId(), ""))
                    .thenComparing(s -> locCodes.getOrDefault(s.locId(), ""))
                    .thenComparing(s -> itemCodes.getOrDefault(s.itemId(), ""));
            case "locator" -> Comparator
                    .<Snap, String>comparing(s -> locCodes.getOrDefault(s.locId(), ""))
                    .thenComparing(s -> subCodes.getOrDefault(s.subId(), ""))
                    .thenComparing(s -> itemCodes.getOrDefault(s.itemId(), ""));
            default -> Comparator
                    .<Snap, String>comparing(s -> itemCodes.getOrDefault(s.itemId(), ""))
                    .thenComparing(s -> subCodes.getOrDefault(s.subId(), ""))
                    .thenComparing(s -> locCodes.getOrDefault(s.locId(), ""));
        };
        cmp = cmp.thenComparing(Snap::lot).thenComparing(s -> s.serial() == null ? "" : s.serial());
        List<Snap> ordered = new ArrayList<>(snaps);
        ordered.sort(cmp);

        tagRepo.deleteAllInBatch(existing);
        int seq = 0;
        for (Snap s : ordered) {
            PhysicalTag t = new PhysicalTag();
            t.setPhysicalInventoryId(id);
            t.setTagNumber(String.format("%s-%04d", p.getNumber(), ++seq));
            t.setItemId(s.itemId());
            t.setSubInventoryId(s.subId());
            t.setLocatorId(s.locId() == 0L ? null : s.locId());
            t.setLotNumber(s.lot());
            t.setSerialNumber(s.serial());
            t.setSystemQuantity(s.qty());
            t.setUnitCost(costs.getOrDefault(s.itemId(), BigDecimal.ZERO));
            tagRepo.save(t);
        }
        p.setStatus(PhysicalInventoryStatus.Frozen);
        p.setSnapshotDate(g.snapshotDate() != null ? g.snapshotDate() : InvInquiryHelper.today());
        p.setSnapshotAt(Instant.now());
        physRepo.save(p);
        return ordered.size();
    }

    private void ensureNoOverlap(PhysicalInventory p, List<Long> subIds) {
        Set<Long> set = new HashSet<>(subIds);
        for (PhysicalInventory o : physRepo.findByOrgIdAndStatus(p.getOrgId(), PhysicalInventoryStatus.Frozen)) {
            if (o.getId() == p.getId()) continue;
            for (Long their : subInventoryIds(o)) {
                if (set.contains(their)) {
                    throw new DomainException("Physical inventory " + o.getNumber() + " already covers one of these sub-inventories.");
                }
            }
        }
    }

    @Transactional
    public PhysicalTag addBlankTag(long id, PhysicalBlankTagInput i) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Adding a blank tag");
        if (!subInventoryIds(p).contains(i.subInventoryId())) {
            throw new DomainException("The sub-inventory is not part of this physical inventory.");
        }
        ItemOrg io = itemOrgRepo.findByItemIdAndOrgIdAndIsActiveTrue(i.itemId(), p.getOrgId())
                .orElseThrow(() -> new DomainException("The item is not assigned to the organization."));
        SubInventory sub = subRepo.findById(i.subInventoryId()).orElseThrow();
        if (sub.getLocatorControl() != LocatorControl.None && i.locatorId() == null) {
            throw new DomainException("A locator is required for sub-inventory " + sub.getCode() + ".");
        }
        if (i.locatorId() != null && !locatorRepo.existsByIdAndSubInventoryId(i.locatorId(), i.subInventoryId())) {
            throw new DomainException("The locator does not belong to the sub-inventory.");
        }
        String lot = i.lotNumber() == null ? "" : i.lotNumber().trim();
        if (io.isLotControlled() && lot.isEmpty()) throw new DomainException("The item is lot-controlled: a lot number is required.");
        if (!io.isLotControlled() && !lot.isEmpty()) throw new DomainException("The item is not lot-controlled.");
        String serial = i.serialNumber() == null || i.serialNumber().isBlank() ? null : i.serialNumber().trim();
        if ((io.getSerialControl() == SerialControl.AtReceipt) != (serial != null)) {
            throw new DomainException(io.getSerialControl() == SerialControl.AtReceipt
                    ? "The item is serial-controlled: a serial number is required."
                    : "The item is not serial-controlled.");
        }
        InventoryOrg org = orgRepo.findById(p.getOrgId()).orElseThrow();
        long n = tagRepo.countByPhysicalInventoryId(id) + 1;
        PhysicalTag t = new PhysicalTag();
        t.setPhysicalInventoryId(id);
        t.setTagNumber(String.format("%s-%04d", p.getNumber(), n));
        t.setBlank(true);
        t.setItemId(i.itemId());
        t.setSubInventoryId(i.subInventoryId());
        t.setLocatorId(i.locatorId());
        t.setLotNumber(lot);
        t.setSerialNumber(serial);
        t.setUnitCost(costing.avg(CostingHelper.pool(org), i.itemId()));
        return tagRepo.save(t);
    }

    @Transactional
    public PhysicalTag count(long id, long tagId, PhysicalCountInput c) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Counting");
        PhysicalTag t = tag(id, tagId);
        applyCount(p, t, c.quantity(), c.uomId(), c.adjustmentType());
        return tagRepo.save(t);
    }

    @Transactional
    public List<PhysicalTag> bulkCount(long id, PhysicalBulkCountInput b) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Counting");
        List<PhysicalTag> tags = tagRepo.findByPhysicalInventoryId(id);
        List<PhysicalTag> done = new ArrayList<>();
        int n = 0;
        for (PhysicalBulkLine l : b.lines()) {
            n++;
            final int lineNum = n;
            PhysicalTag t = tags.stream()
                    .filter(x -> (l.tagId() != null && Objects.equals(x.getId(), l.tagId()))
                            || (l.tagId() == null && l.tagNumber() != null && x.getTagNumber().equals(l.tagNumber().trim())))
                    .findFirst()
                    .orElseThrow(() -> new DomainException("Line " + lineNum + ": tag not found."));
            try { applyCount(p, t, l.quantity(), l.uomId(), l.adjustmentType()); }
            catch (DomainException e) { throw new DomainException("Line " + lineNum + " (" + t.getTagNumber() + "): " + e.getMessage()); }
            tagRepo.save(t);
            done.add(t);
        }
        return done;
    }

    @Transactional
    public PhysicalTag countByCode(long id, PhysicalCodeCountInput c) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Counting");
        String code = c.code().trim();
        PhysicalTag t = tagRepo.findByPhysicalInventoryIdAndTagNumber(id, code).orElse(null);
        if (t == null) {
            Item item = itemRepo.findByBarcode(code)
                    .or(() -> itemRepo.findBySupplierBarcode(code))
                    .or(() -> itemRepo.findByCode(code))
                    .orElseThrow(() -> new DomainException("No tag or item matches '" + code + "'."));
            List<PhysicalTag> open = tagRepo.findByPhysicalInventoryId(id).stream()
                    .filter(x -> x.getItemId() == item.getId() && x.getStatus() == PhysicalTagStatus.Pending)
                    .filter(x -> c.subInventoryId() == null || x.getSubInventoryId() == c.subInventoryId())
                    .filter(x -> c.locatorId() == null || Objects.equals(x.getLocatorId(), c.locatorId()))
                    .filter(x -> c.lotNumber() == null || Objects.equals(x.getLotNumber(), c.lotNumber()))
                    .limit(2).toList();
            if (open.isEmpty()) throw new DomainException("Item " + item.getCode() + " has no open tag; use the tag number to recount.");
            if (open.size() > 1) throw new DomainException("Item " + item.getCode() + " has several open tags; give the sub-inventory, locator or lot, or use the tag number.");
            t = open.getFirst();
        }
        applyCount(p, t, c.quantity(), c.uomId(), c.adjustmentType());
        return tagRepo.save(t);
    }

    private void applyCount(PhysicalInventory p, PhysicalTag t, BigDecimal qty, Long uomId, PhysicalAdjustmentType type) {
        if (t.getStatus() == PhysicalTagStatus.Void) throw new DomainException("The tag is void.");
        if (qty == null || qty.compareTo(BigDecimal.ZERO) < 0) throw new DomainException("The counted quantity cannot be negative.");
        long primaryUom = itemRepo.findById(t.getItemId()).orElseThrow().getPrimaryUomId();
        long fromUom = uomId != null ? uomId : primaryUom;
        BigDecimal rate = uoms.convert(BigDecimal.ONE, fromUom, primaryUom, t.getItemId());
        BigDecimal prim = qty.multiply(rate).setScale(4, RoundingMode.HALF_UP);
        if (t.getSerialNumber() != null && prim.compareTo(BigDecimal.ZERO) != 0 && prim.compareTo(BigDecimal.ONE) != 0) {
            throw new DomainException("A serial tag is counted as 0 or 1.");
        }
        t.setCountEnteredQuantity(qty);
        t.setCountUomId(fromUom);
        t.setCountQuantity(prim);
        t.setCountedBy(currentUser.getId());
        t.setCountedAt(Instant.now());
        t.setStatus(PhysicalTagStatus.Counted);
        t.setApprovedBy(null);
        t.setApprovalComment(null);

        BigDecimal v = prim.subtract(t.getSystemQuantity());
        boolean writeOff = type == PhysicalAdjustmentType.Damaged || type == PhysicalAdjustmentType.Expired;
        if (v.compareTo(BigDecimal.ZERO) > 0 && writeOff) throw new DomainException("Damaged or expired applies to a shortage only.");
        t.setAdjustmentType(v.compareTo(BigDecimal.ZERO) == 0 ? PhysicalAdjustmentType.None
                : v.compareTo(BigDecimal.ZERO) > 0 ? PhysicalAdjustmentType.Excess
                : writeOff ? type : PhysicalAdjustmentType.Shortage);
        t.setApprovalStatus(needsApproval(p, t) ? PhysicalApprovalStatus.Pending : PhysicalApprovalStatus.NotRequired);
    }

    public static boolean needsApproval(PhysicalInventory p, PhysicalTag t) {
        BigDecimal v = (t.getCountQuantity() == null ? BigDecimal.ZERO : t.getCountQuantity()).subtract(t.getSystemQuantity());
        if (v.compareTo(BigDecimal.ZERO) == 0) return false;
        if (p.getApprovalTolerancePct() != null) {
            if (t.getSystemQuantity().compareTo(BigDecimal.ZERO) == 0) return true;
            BigDecimal pct = v.abs().multiply(BigDecimal.valueOf(100)).divide(t.getSystemQuantity(), 6, RoundingMode.HALF_UP);
            if (pct.compareTo(p.getApprovalTolerancePct()) > 0) return true;
        }
        return p.getApprovalToleranceValue() != null && v.multiply(t.getUnitCost()).abs().compareTo(p.getApprovalToleranceValue()) > 0;
    }

    @Transactional
    public PhysicalTag voidTag(long id, long tagId) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Voiding a tag");
        PhysicalTag t = tag(id, tagId);
        t.setStatus(PhysicalTagStatus.Void);
        t.setAdjustmentType(PhysicalAdjustmentType.None);
        t.setApprovalStatus(PhysicalApprovalStatus.NotRequired);
        return tagRepo.save(t);
    }

    @Transactional
    public PhysicalTag approve(long id, long tagId, PhysicalApprovalInput a) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Approving");
        PhysicalTag t = tag(id, tagId);
        if (t.getApprovalStatus() != PhysicalApprovalStatus.Pending) throw new DomainException("The tag is not waiting for approval.");
        if (t.getCountedBy() != null && Objects.equals(t.getCountedBy(), currentUser.getId())) {
            throw new DomainException("You cannot approve a count you entered yourself.");
        }
        if (!a.approve() && (a.comment() == null || a.comment().isBlank())) {
            throw new DomainException("A comment is required to reject a count.");
        }
        t.setApprovalStatus(a.approve() ? PhysicalApprovalStatus.Approved : PhysicalApprovalStatus.Rejected);
        t.setApprovedBy(currentUser.getId());
        t.setApprovalComment(a.comment() == null ? null : a.comment().trim());
        return tagRepo.save(t);
    }

    @Transactional
    public int post(long id) {
        PhysicalInventory p = get(id);
        require(p, PhysicalInventoryStatus.Frozen, "Posting");
        List<PhysicalTag> tags = tagRepo.findByPhysicalInventoryIdOrderByTagNumberAsc(id).stream()
                .filter(t -> t.getStatus() != PhysicalTagStatus.Void).toList();
        long open = tags.stream().filter(t -> t.getStatus() == PhysicalTagStatus.Pending).count();
        if (open > 0) throw new DomainException(open + " tag(s) are not counted yet.");
        long waiting = tags.stream().filter(t -> t.getApprovalStatus() == PhysicalApprovalStatus.Pending).count();
        if (waiting > 0) throw new DomainException(waiting + " tag(s) are waiting for approval.");
        LocalDate date = p.getSnapshotDate() != null ? p.getSnapshotDate() : InvInquiryHelper.today();
        Set<Long> lotControlled = itemOrgRepo.findByOrgIdAndLotControlledTrue(p.getOrgId()).stream()
                .map(ItemOrg::getItemId).collect(Collectors.toSet());
        int posted = 0;
        for (PhysicalTag t : tags) {
            if (t.getApprovalStatus() == PhysicalApprovalStatus.Rejected) continue;
            BigDecimal cnt = t.getCountQuantity() == null ? BigDecimal.ZERO : t.getCountQuantity();
            BigDecimal v = cnt.subtract(t.getSystemQuantity());
            if (v.compareTo(BigDecimal.ZERO) == 0) continue;
            List<MaterialTransaction> rows = engine.process(new InventoryEngine.TxnRequest(
                    p.getOrgId(), TXN_TYPE, date, t.getItemId(), v, null, t.getSubInventoryId(), t.getLocatorId(),
                    lotControlled.contains(t.getItemId()) ? List.of(new InventoryEngine.TxnLotInput(t.getLotNumber(), null, v.abs())) : null,
                    t.getSerialNumber() == null ? null : List.of(t.getSerialNumber()),
                    null, null, null, null, null, null, t.getTagNumber(), "PHYSICAL", p.getId(), t.getId(), null));
            t.setAdjustmentTransactionId(rows.getFirst().getId());
            tagRepo.save(t);
            posted++;
        }
        p.setStatus(PhysicalInventoryStatus.Completed);
        physRepo.save(p);
        return posted;
    }

    @Transactional
    public void cancel(long id) {
        PhysicalInventory p = get(id);
        if (p.getStatus() != PhysicalInventoryStatus.Draft && p.getStatus() != PhysicalInventoryStatus.Frozen) {
            throw new DomainException("A " + p.getStatus() + " physical inventory cannot be cancelled.");
        }
        p.setStatus(PhysicalInventoryStatus.Cancelled);
        physRepo.save(p);
    }

    public List<PhysicalTagRow> tags(long piId, String status, String approval, Long subInventoryId,
                                     String q, boolean discrepanciesOnly, String sortBy) {
        Map<Long, Item> items = new HashMap<>();
        itemRepo.findAll().forEach(i -> items.put(i.getId(), i));
        Map<Long, String> uoms = new HashMap<>();
        uomRepo.findAll().forEach(u -> uoms.put(u.getId(), u.getCode()));
        Map<Long, String> subs = new HashMap<>();
        subRepo.findAll().forEach(s -> subs.put(s.getId(), s.getCode()));
        Map<Long, String> locs = new HashMap<>();
        locatorRepo.findAll().forEach(l -> locs.put(l.getId(), l.getCode()));

        String qLower = q == null ? null : q.trim().toLowerCase(Locale.ROOT);
        List<PhysicalTagRow> list = new ArrayList<>();
        for (PhysicalTag t : tagRepo.findByPhysicalInventoryId(piId)) {
            if (status != null && !t.getStatus().name().equals(status)) continue;
            if (approval != null && !t.getApprovalStatus().name().equals(approval)) continue;
            if (subInventoryId != null && t.getSubInventoryId() != subInventoryId) continue;
            Item it = items.get(t.getItemId());
            if (it == null) continue;
            if (qLower != null && !qLower.isEmpty()
                    && !it.getCode().toLowerCase(Locale.ROOT).contains(qLower)
                    && !it.getDescription().toLowerCase(Locale.ROOT).contains(qLower)
                    && !t.getTagNumber().toLowerCase(Locale.ROOT).contains(qLower)) continue;
            if (discrepanciesOnly && (t.getStatus() != PhysicalTagStatus.Counted
                    || (t.getCountQuantity() != null && t.getCountQuantity().compareTo(t.getSystemQuantity()) == 0))) continue;

            BigDecimal variance = t.getStatus() == PhysicalTagStatus.Counted && t.getCountQuantity() != null
                    ? t.getCountQuantity().subtract(t.getSystemQuantity()) : null;
            BigDecimal varianceValue = variance == null ? null : variance.multiply(t.getUnitCost()).setScale(2, RoundingMode.HALF_UP);
            list.add(new PhysicalTagRow(
                    t.getId(), t.getTagNumber(), t.isBlank(), t.getItemId(), it.getCode(), it.getDescription(),
                    uoms.get(it.getPrimaryUomId()), t.getSubInventoryId(), subs.get(t.getSubInventoryId()),
                    t.getLocatorId(), t.getLocatorId() != null ? locs.get(t.getLocatorId()) : null,
                    t.getLotNumber(), t.getSerialNumber(), t.getSystemQuantity(), t.getUnitCost(),
                    t.getCountQuantity(), t.getCountEnteredQuantity(), t.getCountUomId(), t.getStatus().name(),
                    t.getAdjustmentType().name(), t.getApprovalStatus().name(), t.getApprovalComment(),
                    t.getCountedBy(), t.getCountedAt(), t.getApprovedBy(), t.getAdjustmentTransactionId(),
                    variance, varianceValue));
        }
        Comparator<PhysicalTagRow> cmp = switch (sortBy == null ? "" : sortBy) {
            case "subinventory" -> Comparator.comparing(PhysicalTagRow::subInventory)
                    .thenComparing(r -> r.locator() == null ? "" : r.locator()).thenComparing(PhysicalTagRow::itemCode);
            case "locator" -> Comparator.<PhysicalTagRow, String>comparing(r -> r.locator() == null ? "" : r.locator())
                    .thenComparing(PhysicalTagRow::subInventory).thenComparing(PhysicalTagRow::itemCode);
            case "item" -> Comparator.comparing(PhysicalTagRow::itemCode)
                    .thenComparing(PhysicalTagRow::subInventory).thenComparing(r -> r.locator() == null ? "" : r.locator());
            default -> Comparator.comparing(PhysicalTagRow::tagNumber);
        };
        list.sort(cmp);
        return list;
    }

    public List<PhysicalProgress> progress(long piId) {
        List<PhysicalTagRow> tags = tags(piId, null, null, null, null, false, null);
        Map<Long, List<PhysicalTagRow>> bySub = new LinkedHashMap<>();
        tags.forEach(t -> bySub.computeIfAbsent(t.subInventoryId(), k -> new ArrayList<>()).add(t));
        return bySub.values().stream()
                .sorted(Comparator.comparing(l -> l.getFirst().subInventory()))
                .map(g -> {
                    List<PhysicalTagRow> live = g.stream().filter(t -> !"Void".equals(t.status())).toList();
                    int counted = (int) live.stream().filter(t -> "Counted".equals(t.status())).count();
                    List<PhysicalTagRow> posting = live.stream()
                            .filter(t -> "Counted".equals(t.status()) && !"Rejected".equals(t.approvalStatus())).toList();
                    BigDecimal pct = live.isEmpty() ? BigDecimal.valueOf(100)
                            : BigDecimal.valueOf(counted * 100.0 / live.size()).setScale(1, RoundingMode.HALF_UP);
                    BigDecimal sysVal = live.stream().map(t -> t.systemQuantity().multiply(t.unitCost()).setScale(2, RoundingMode.HALF_UP))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal cntVal = posting.stream().map(t -> t.countQuantity().multiply(t.unitCost()).setScale(2, RoundingMode.HALF_UP))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal shortVal = posting.stream().filter(t -> t.variance().compareTo(BigDecimal.ZERO) < 0)
                            .map(PhysicalTagRow::varianceValue).reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal excVal = posting.stream().filter(t -> t.variance().compareTo(BigDecimal.ZERO) > 0)
                            .map(PhysicalTagRow::varianceValue).reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new PhysicalProgress(
                            g.getFirst().subInventoryId(), g.getFirst().subInventory(), g.size(), counted,
                            live.size() - counted, (int) g.stream().filter(t -> "Void".equals(t.status())).count(),
                            (int) live.stream().filter(t -> "Pending".equals(t.approvalStatus())).count(),
                            pct, sysVal, cntVal, shortVal, excVal);
                }).toList();
    }
}
