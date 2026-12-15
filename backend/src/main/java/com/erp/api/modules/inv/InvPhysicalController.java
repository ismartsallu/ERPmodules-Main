package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/inv/physical")
public class InvPhysicalController {
    private final PhysicalInventoryService svc;
    private final PhysicalInventoryRepository physRepo;
    private final PhysicalTagRepository tagRepo;
    private final InvInquiryHelper inquiry;
    private final AccessService access;

    public InvPhysicalController(PhysicalInventoryService svc, PhysicalInventoryRepository physRepo,
                                 PhysicalTagRepository tagRepo, InvInquiryHelper inquiry, AccessService access) {
        this.svc = svc;
        this.physRepo = physRepo;
        this.tagRepo = tagRepo;
        this.inquiry = inquiry;
        this.access = access;
    }

    @GetMapping
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> list(@RequestParam long orgId, @RequestParam(required = false) String status) {
        inquiry.org(orgId, InvPerm.VIEW);
        List<PhysicalInventory> list = physRepo.findByOrgIdOrderByIdDesc(orgId).stream()
                .filter(p -> status == null || p.getStatus().name().equals(status))
                .limit(500).toList();
        Set<Long> ids = new HashSet<>();
        list.forEach(p -> ids.add(p.getId()));
        Map<Long, int[]> counts = new HashMap<>();
        if (!ids.isEmpty()) {
            for (PhysicalTag t : tagRepo.findByPhysicalInventoryIdIn(ids)) {
                if (t.getStatus() == PhysicalTagStatus.Void) continue;
                int[] c = counts.computeIfAbsent(t.getPhysicalInventoryId(), k -> new int[2]);
                c[0]++;
                if (t.getStatus() == PhysicalTagStatus.Counted) c[1]++;
            }
        }
        return list.stream().map(p -> {
            int[] c = counts.getOrDefault(p.getId(), new int[2]);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("number", p.getNumber());
            m.put("orgId", p.getOrgId());
            m.put("description", p.getDescription());
            m.put("allSubInventories", p.isAllSubInventories());
            m.put("freezeTransactions", p.isFreezeTransactions());
            m.put("snapshotDate", p.getSnapshotDate());
            m.put("approvalTolerancePct", p.getApprovalTolerancePct());
            m.put("approvalToleranceValue", p.getApprovalToleranceValue());
            m.put("status", p.getStatus().name());
            m.put("tags", c[0]);
            m.put("counted", c[1]);
            return m;
        }).toList();
    }

    @GetMapping("/options")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> options() {
        List<Long> orgs = inquiry.accessibleOrgIds();
        if (orgs.isEmpty()) return List.of();
        return physRepo.findByOrgIdInOrderByIdDesc(orgs).stream().limit(200)
                .map(p -> Map.<String, Object>of("id", p.getId(),
                        "name", p.getNumber() + " - " + p.getDescription() + " (" + p.getStatus() + ")"))
                .toList();
    }

    @GetMapping("/{id}")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) {
        PhysicalInventory p = guard(id, InvPerm.VIEW);
        List<Long> subs = p.isAllSubInventories() ? List.of() : svc.subInventoryIds(p);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("number", p.getNumber());
        m.put("orgId", p.getOrgId());
        m.put("description", p.getDescription());
        m.put("allSubInventories", p.isAllSubInventories());
        m.put("subInventoryIds", subs);
        m.put("freezeTransactions", p.isFreezeTransactions());
        m.put("snapshotDate", p.getSnapshotDate());
        m.put("snapshotAt", p.getSnapshotAt());
        m.put("approvalTolerancePct", p.getApprovalTolerancePct());
        m.put("approvalToleranceValue", p.getApprovalToleranceValue());
        m.put("status", p.getStatus().name());
        m.put("progress", svc.progress(id));
        return m;
    }

    @PostMapping
    @RequirePermission(InvPerm.PHYSICAL_SETUP)
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody PhysicalInventoryService.PhysicalInventoryInput i) {
        access.ensure(InvPerm.PHYSICAL_SETUP, ScopeType.InventoryOrg, i.orgId());
        PhysicalInventory p = svc.create(i);
        return ResponseEntity.created(URI.create("/api/inv/physical/" + p.getId()))
                .body(Map.of("id", p.getId(), "number", p.getNumber(), "status", p.getStatus().name()));
    }

    @PutMapping("/{id}")
    @RequirePermission(InvPerm.PHYSICAL_SETUP)
    public Map<String, Object> update(@PathVariable long id, @Valid @RequestBody PhysicalInventoryService.PhysicalInventoryInput i) {
        guard(id, InvPerm.PHYSICAL_SETUP);
        svc.update(id, i);
        return Map.of("id", id);
    }

    @PostMapping("/{id}/generate")
    @RequirePermission(InvPerm.PHYSICAL_SETUP)
    public Map<String, Object> generate(@PathVariable long id, @RequestBody(required = false) PhysicalInventoryService.PhysicalGenerateInput i) {
        guard(id, InvPerm.PHYSICAL_SETUP);
        var gen = i == null ? new PhysicalInventoryService.PhysicalGenerateInput(null, null, null, null, null, null, null, null, null) : i;
        return Map.of("tags", svc.generate(id, gen));
    }

    @PostMapping("/{id}/blank-tags")
    @RequirePermission(InvPerm.PHYSICAL_SETUP)
    public Map<String, Object> blankTag(@PathVariable long id, @RequestBody PhysicalInventoryService.PhysicalBlankTagInput i) {
        guard(id, InvPerm.PHYSICAL_SETUP);
        PhysicalTag t = svc.addBlankTag(id, i);
        return Map.of("id", t.getId(), "tagNumber", t.getTagNumber());
    }

    @GetMapping("/{id}/tags")
    @RequirePermission(InvPerm.VIEW)
    public List<PhysicalInventoryService.PhysicalTagRow> tags(
            @PathVariable long id, @RequestParam(required = false) String status,
            @RequestParam(required = false) String approval, @RequestParam(required = false) Long subInventoryId,
            @RequestParam(required = false) String q, @RequestParam(required = false) Boolean discrepanciesOnly,
            @RequestParam(required = false) String sortBy) {
        guard(id, InvPerm.VIEW);
        return svc.tags(id, status, approval, subInventoryId, q, Boolean.TRUE.equals(discrepanciesOnly), sortBy);
    }

    @PutMapping("/{id}/tags/{tagId}/count")
    @RequirePermission(InvPerm.PHYSICAL_COUNT)
    public Map<String, Object> count(@PathVariable long id, @PathVariable long tagId,
                                     @RequestBody PhysicalInventoryService.PhysicalCountInput i) {
        guard(id, InvPerm.PHYSICAL_COUNT);
        PhysicalTag t = svc.count(id, tagId, i);
        return countDto(t);
    }

    @PostMapping("/{id}/count-by-code")
    @RequirePermission(InvPerm.PHYSICAL_COUNT)
    public Map<String, Object> countByCode(@PathVariable long id, @RequestBody PhysicalInventoryService.PhysicalCodeCountInput i) {
        guard(id, InvPerm.PHYSICAL_COUNT);
        PhysicalTag t = svc.countByCode(id, i);
        return countDto(t);
    }

    @PostMapping("/{id}/count-bulk")
    @RequirePermission(InvPerm.PHYSICAL_COUNT)
    public Map<String, Object> countBulk(@PathVariable long id, @RequestBody PhysicalInventoryService.PhysicalBulkCountInput i) {
        guard(id, InvPerm.PHYSICAL_COUNT);
        return Map.of("counted", svc.bulkCount(id, i).size());
    }

    @PostMapping("/{id}/tags/{tagId}/void")
    @RequirePermission(InvPerm.PHYSICAL_COUNT)
    public Map<String, Object> voidTag(@PathVariable long id, @PathVariable long tagId) {
        guard(id, InvPerm.PHYSICAL_COUNT);
        svc.voidTag(id, tagId);
        return Map.of("tagId", tagId);
    }

    @PostMapping("/{id}/tags/{tagId}/approve")
    @RequirePermission(InvPerm.PHYSICAL_APPROVE)
    public Map<String, Object> approve(@PathVariable long id, @PathVariable long tagId,
                                       @RequestBody PhysicalInventoryService.PhysicalApprovalInput i) {
        guard(id, InvPerm.PHYSICAL_APPROVE);
        PhysicalTag t = svc.approve(id, tagId, i);
        return Map.of("id", t.getId(), "approvalStatus", t.getApprovalStatus().name());
    }

    @GetMapping("/{id}/summary")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> summary(@PathVariable long id) {
        guard(id, InvPerm.VIEW);
        List<PhysicalInventoryService.PhysicalProgress> rows = svc.progress(id);
        int live = rows.stream().mapToInt(r -> r.total() - r.voidCount()).sum();
        int counted = rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::counted).sum();
        BigDecimal shortVal = rows.stream().map(PhysicalInventoryService.PhysicalProgress::shortageValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal excVal = rows.stream().map(PhysicalInventoryService.PhysicalProgress::excessValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rows", rows);
        m.put("total", live);
        m.put("counted", counted);
        m.put("pending", live - counted);
        m.put("void", rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::voidCount).sum());
        m.put("pendingApproval", rows.stream().mapToInt(PhysicalInventoryService.PhysicalProgress::pendingApproval).sum());
        m.put("percentComplete", live == 0 ? BigDecimal.valueOf(100) : BigDecimal.valueOf(counted * 100.0 / live).setScale(1, RoundingMode.HALF_UP));
        m.put("systemValue", rows.stream().map(PhysicalInventoryService.PhysicalProgress::systemValue).reduce(BigDecimal.ZERO, BigDecimal::add));
        m.put("countValue", rows.stream().map(PhysicalInventoryService.PhysicalProgress::countValue).reduce(BigDecimal.ZERO, BigDecimal::add));
        m.put("shortageValue", shortVal);
        m.put("excessValue", excVal);
        m.put("netVarianceValue", shortVal.add(excVal));
        return m;
    }

    @PostMapping("/{id}/post")
    @RequirePermission(InvPerm.PHYSICAL_SETUP)
    public Map<String, Object> post(@PathVariable long id) {
        guard(id, InvPerm.PHYSICAL_SETUP);
        return Map.of("adjustments", svc.post(id));
    }

    @PostMapping("/{id}/cancel")
    @RequirePermission(InvPerm.PHYSICAL_SETUP)
    public Map<String, Object> cancel(@PathVariable long id) {
        guard(id, InvPerm.PHYSICAL_SETUP);
        svc.cancel(id);
        return Map.of("id", id);
    }

    private PhysicalInventory guard(long id, String perm) {
        PhysicalInventory p = svc.get(id);
        access.ensure(perm, ScopeType.InventoryOrg, p.getOrgId());
        return p;
    }

    private static Map<String, Object> countDto(PhysicalTag t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("tagNumber", t.getTagNumber());
        m.put("status", t.getStatus().name());
        m.put("adjustmentType", t.getAdjustmentType().name());
        m.put("approvalStatus", t.getApprovalStatus().name());
        m.put("countQuantity", t.getCountQuantity());
        return m;
    }
}
