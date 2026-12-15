package com.erp.api.modules.inv;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/inv/items/{id}/planning")
public class InvPlanningController {
    private final ItemRepository itemRepo;
    private final ItemPlanningRepository planningRepo;

    public InvPlanningController(ItemRepository itemRepo, ItemPlanningRepository planningRepo) {
        this.itemRepo = itemRepo;
        this.planningRepo = planningRepo;
    }

    public record PlanningInput(@Size(max = 1) String evdClass, @Size(max = 20) String movementCode) {}

    @GetMapping
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public Map<String, Object> getPlanning(@PathVariable long id) {
        if (!itemRepo.existsById(id)) throw new NotFoundException();
        ItemPlanning p = planningRepo.findByItemId(id).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("evdClass", p == null ? null : p.getEvdClass());
        m.put("movementCode", p == null ? null : p.getMovementCode());
        return m;
    }

    @PutMapping
    @RequirePermission(InvPerm.ITEM_MANAGE)
    @Transactional
    public Map<String, Object> putPlanning(@PathVariable long id, @Valid @RequestBody PlanningInput i) {
        if (!itemRepo.existsById(id)) throw new NotFoundException();
        String evd = i.evdClass() == null || i.evdClass().isBlank() ? null : i.evdClass().trim().toUpperCase(Locale.ROOT);
        if (evd != null && !evd.equals("E") && !evd.equals("V") && !evd.equals("D")) {
            throw new DomainException("EVD class must be E, V or D.");
        }
        ItemPlanning p = planningRepo.findByItemId(id).orElseGet(() -> {
            ItemPlanning np = new ItemPlanning();
            np.setItemId(id);
            return np;
        });
        p.setEvdClass(evd);
        p.setMovementCode(i.movementCode() == null || i.movementCode().isBlank() ? null : i.movementCode().trim());
        planningRepo.save(p);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("evdClass", p.getEvdClass());
        m.put("movementCode", p.getMovementCode());
        return m;
    }
}
