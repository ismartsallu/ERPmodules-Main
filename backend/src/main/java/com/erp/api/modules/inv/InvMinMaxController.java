package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.NotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/inv/min-max")
public class InvMinMaxController {
    private final MinMaxService svc;
    private final ReplenishmentSourceRepository srcRepo;
    private final MinMaxRunRepository runRepo;
    private final MinMaxRunLineRepository lineRepo;
    private final ItemRepository itemRepo;
    private final SubInventoryRepository subRepo;
    private final InventoryOrgRepository orgRepo;
    private final MoveOrderRepository moRepo;
    private final InvPoBridge poBridge;
    private final AccessService access;

    public InvMinMaxController(
            MinMaxService svc, ReplenishmentSourceRepository srcRepo, MinMaxRunRepository runRepo,
            MinMaxRunLineRepository lineRepo, ItemRepository itemRepo, SubInventoryRepository subRepo,
            InventoryOrgRepository orgRepo, MoveOrderRepository moRepo, InvPoBridge poBridge, AccessService access) {
        this.svc = svc;
        this.srcRepo = srcRepo;
        this.runRepo = runRepo;
        this.lineRepo = lineRepo;
        this.itemRepo = itemRepo;
        this.subRepo = subRepo;
        this.orgRepo = orgRepo;
        this.moRepo = moRepo;
        this.poBridge = poBridge;
        this.access = access;
    }

    @GetMapping("/sources")
    @RequirePermission(InvPerm.MIN_MAX)
    public List<Map<String, Object>> sources(@RequestParam long orgId) {
        access.ensure(InvPerm.MIN_MAX, ScopeType.InventoryOrg, orgId);
        Map<Long, String> items = new HashMap<>();
        itemRepo.findAll().forEach(i -> items.put(i.getId(), i.getCode()));
        Map<Long, String> subs = new HashMap<>();
        subRepo.findAll().forEach(s -> subs.put(s.getId(), s.getCode()));
        Map<Long, String> orgs = new HashMap<>();
        orgRepo.findAll().forEach(o -> orgs.put(o.getId(), o.getCode()));
        return srcRepo.findByOrgIdOrderByIdAsc(orgId).stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("orgId", r.getOrgId());
            m.put("subInventoryId", r.getSubInventoryId());
            m.put("subInventoryCode", r.getSubInventoryId() != null ? subs.get(r.getSubInventoryId()) : null);
            m.put("itemId", r.getItemId());
            m.put("itemCode", r.getItemId() != null ? items.get(r.getItemId()) : null);
            m.put("sourceType", r.getSourceType().name());
            m.put("sourceOrgId", r.getSourceOrgId());
            m.put("sourceOrgCode", r.getSourceOrgId() != null ? orgs.get(r.getSourceOrgId()) : null);
            m.put("sourceSubInventoryId", r.getSourceSubInventoryId());
            m.put("sourceSubInventoryCode", r.getSourceSubInventoryId() != null ? subs.get(r.getSourceSubInventoryId()) : null);
            m.put("supplierId", r.getSupplierId());
            m.put("supplierName", null);
            m.put("isActive", r.isActive());
            return m;
        }).toList();
    }

    @PostMapping("/sources")
    @RequirePermission(InvPerm.MIN_MAX)
    public ResponseEntity<ReplenishmentSource> createSource(@RequestBody MinMaxService.SourceInput i) {
        access.ensure(InvPerm.MIN_MAX, ScopeType.InventoryOrg, i.orgId());
        ReplenishmentSource r = svc.saveSource(null, i);
        return ResponseEntity.created(URI.create("/api/inv/min-max/sources/" + r.getId())).body(r);
    }

    @PutMapping("/sources/{id}")
    @RequirePermission(InvPerm.MIN_MAX)
    public ReplenishmentSource updateSource(@PathVariable long id, @RequestBody MinMaxService.SourceInput i) {
        access.ensure(InvPerm.MIN_MAX, ScopeType.InventoryOrg, i.orgId());
        return svc.saveSource(id, i);
    }

    @PostMapping("/runs")
    @RequirePermission(InvPerm.MIN_MAX)
    public Map<String, Object> run(@RequestBody MinMaxService.MinMaxRunInput i) {
        access.ensure(InvPerm.MIN_MAX, ScopeType.InventoryOrg, i.orgId());
        return detail(svc.run(i));
    }

    @GetMapping("/runs")
    @RequirePermission(InvPerm.MIN_MAX)
    public List<Map<String, Object>> runs(@RequestParam long orgId) {
        access.ensure(InvPerm.MIN_MAX, ScopeType.InventoryOrg, orgId);
        return runRepo.findByOrgIdOrderByIdDesc(orgId).stream().limit(200).map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("orgId", r.getOrgId());
            m.put("level", r.getLevel().name());
            m.put("subInventoryId", r.getSubInventoryId());
            m.put("runDate", r.getRunDate());
            m.put("netDemand", r.isNetDemand());
            m.put("createSupply", r.isCreateSupply());
            m.put("lineCount", r.getLineCount());
            return m;
        }).toList();
    }

    @GetMapping("/runs/{id}")
    @RequirePermission(InvPerm.MIN_MAX)
    public Map<String, Object> getRun(@PathVariable long id) {
        MinMaxRun run = runRepo.findById(id).orElseThrow(NotFoundException::new);
        access.ensure(InvPerm.MIN_MAX, ScopeType.InventoryOrg, run.getOrgId());
        return detail(run);
    }

    private Map<String, Object> detail(MinMaxRun run) {
        List<MinMaxRunLine> lines = lineRepo.findByRunId(run.getId());
        Map<Long, Item> items = new HashMap<>();
        itemRepo.findAll().forEach(i -> items.put(i.getId(), i));
        Map<Long, String> subs = new HashMap<>();
        subRepo.findAll().forEach(s -> subs.put(s.getId(), s.getCode()));
        Map<Long, String> orgs = new HashMap<>();
        orgRepo.findAll().forEach(o -> orgs.put(o.getId(), o.getCode()));
        Set<Long> reqIds = new HashSet<>();
        Set<Long> moIds = new HashSet<>();
        for (MinMaxRunLine l : lines) {
            if (l.getResultDocumentId() != null) {
                if (l.getResult() == MinMaxResult.Requisition) reqIds.add(l.getResultDocumentId());
                else if (l.getResult() == MinMaxResult.MoveOrder) moIds.add(l.getResultDocumentId());
            }
        }
        Map<Long, String> reqNo = reqIds.isEmpty() ? Map.of() : poBridge.requisitionNumbers(reqIds);
        Map<Long, String> moNo = new HashMap<>();
        if (!moIds.isEmpty()) moRepo.findAllById(moIds).forEach(m -> moNo.put(m.getId(), m.getNumber()));

        List<Map<String, Object>> lineDtos = lines.stream()
                .sorted(Comparator.comparing(l -> items.get(l.getItemId()).getCode()))
                .map(l -> {
                    Item it = items.get(l.getItemId());
                    String docNum = null;
                    if (l.getResultDocumentId() != null) {
                        if (l.getResult() == MinMaxResult.Requisition) docNum = reqNo.get(l.getResultDocumentId());
                        else if (l.getResult() == MinMaxResult.MoveOrder) docNum = moNo.get(l.getResultDocumentId());
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId());
                    m.put("itemId", l.getItemId());
                    m.put("itemCode", it.getCode());
                    m.put("description", it.getDescription());
                    m.put("subInventoryId", l.getSubInventoryId());
                    m.put("subInventoryCode", l.getSubInventoryId() != null ? subs.get(l.getSubInventoryId()) : null);
                    m.put("onHand", l.getOnHand());
                    m.put("onOrder", l.getOnOrder());
                    m.put("openDemand", l.getOpenDemand());
                    m.put("available", l.getAvailable());
                    m.put("minQty", l.getMinQty());
                    m.put("maxQty", l.getMaxQty());
                    m.put("orderQty", l.getOrderQty());
                    m.put("sourceType", l.getSourceType() != null ? l.getSourceType().name() : null);
                    m.put("sourceOrgCode", l.getSourceOrgId() != null ? orgs.get(l.getSourceOrgId()) : null);
                    m.put("sourceSubInventoryCode", l.getSourceSubInventoryId() != null ? subs.get(l.getSourceSubInventoryId()) : null);
                    m.put("result", l.getResult().name());
                    m.put("resultDocumentId", l.getResultDocumentId());
                    m.put("message", l.getMessage());
                    m.put("resultNumber", docNum);
                    return m;
                }).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", run.getId());
        out.put("number", run.getNumber());
        out.put("orgId", run.getOrgId());
        out.put("level", run.getLevel().name());
        out.put("subInventoryId", run.getSubInventoryId());
        out.put("runDate", run.getRunDate());
        out.put("netDemand", run.isNetDemand());
        out.put("createSupply", run.isCreateSupply());
        out.put("lineCount", run.getLineCount());
        out.put("lines", lineDtos);
        return out;
    }
}
