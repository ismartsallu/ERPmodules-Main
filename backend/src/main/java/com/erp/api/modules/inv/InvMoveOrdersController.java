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
@RequestMapping("/api/inv/move-orders")
public class InvMoveOrdersController {
    private final MoveOrderService svc;
    private final MoveOrderRepository moRepo;
    private final AccessService access;

    public InvMoveOrdersController(MoveOrderService svc, MoveOrderRepository moRepo, AccessService access) {
        this.svc = svc;
        this.moRepo = moRepo;
        this.access = access;
    }

    @GetMapping
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> list(@RequestParam long orgId, @RequestParam(required = false) String status) {
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
        return moRepo.findByOrgIdOrderByIdDesc(orgId).stream()
                .filter(m -> status == null || m.getStatus().name().equals(status))
                .limit(500)
                .map(m -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", m.getId());
                    row.put("number", m.getNumber());
                    row.put("orgId", m.getOrgId());
                    row.put("type", m.getType().name());
                    row.put("description", m.getDescription());
                    row.put("status", m.getStatus().name());
                    row.put("dateRequired", m.getDateRequired());
                    return row;
                }).toList();
    }

    @GetMapping("/{id}")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> get(@PathVariable long id) {
        MoveOrder existing = moRepo.findById(id).orElseThrow(NotFoundException::new);
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, existing.getOrgId());
        Map<String, Object> d = svc.detail(id);
        if (d == null) throw new NotFoundException();
        return d;
    }

    @PostMapping
    @RequirePermission(InvPerm.MOVE_ORDER)
    public ResponseEntity<Map<String, Object>> create(@RequestBody MoveOrderService.MoveOrderInput i) {
        access.ensure(InvPerm.MOVE_ORDER, ScopeType.InventoryOrg, i.orgId());
        MoveOrder m = svc.create(i);
        return ResponseEntity.created(URI.create("/api/inv/move-orders/" + m.getId())).body(svc.detail(m.getId()));
    }

    @PutMapping("/{id}")
    @RequirePermission(InvPerm.MOVE_ORDER)
    public Map<String, Object> update(@PathVariable long id, @RequestBody MoveOrderService.MoveOrderInput i) {
        access.ensure(InvPerm.MOVE_ORDER, ScopeType.InventoryOrg, i.orgId());
        svc.update(id, i);
        return svc.detail(id);
    }

    @PostMapping("/{id}/submit")
    @RequirePermission(InvPerm.MOVE_ORDER)
    public Map<String, Object> submit(@PathVariable long id) {
        guard(id);
        svc.submit(id);
        return svc.detail(id);
    }

    @PostMapping("/{id}/cancel")
    @RequirePermission(InvPerm.MOVE_ORDER)
    public Map<String, Object> cancel(@PathVariable long id) {
        guard(id);
        svc.cancel(id);
        return svc.detail(id);
    }

    @PostMapping("/{id}/transact")
    @RequirePermission(InvPerm.MOVE_ORDER)
    public Map<String, Object> transact(@PathVariable long id, @RequestBody(required = false) MoveOrderService.TransactInput i) {
        guard(id);
        svc.transact(id, i == null ? null : i.lines());
        return svc.detail(id);
    }

    @PostMapping("/{id}/allocate")
    @RequirePermission(InvPerm.MOVE_ORDER)
    public Map<String, Object> allocate(@PathVariable long id) {
        guard(id);
        List<Map<String, Object>> shortages = svc.allocate(id);
        return Map.of("shortages", shortages, "moveOrder", svc.detail(id));
    }

    private void guard(long id) {
        MoveOrder m = moRepo.findById(id).orElseThrow(NotFoundException::new);
        access.ensure(InvPerm.MOVE_ORDER, ScopeType.InventoryOrg, m.getOrgId());
    }
}
