package com.erp.api.modules.inv;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvItemExtrasController {
    private final ItemRepository itemRepo;
    private final ItemCrossReferenceRepository xrefRepo;
    private final ItemSubstituteRepository subRepo;

    public InvItemExtrasController(ItemRepository itemRepo, ItemCrossReferenceRepository xrefRepo, ItemSubstituteRepository subRepo) {
        this.itemRepo = itemRepo;
        this.xrefRepo = xrefRepo;
        this.subRepo = subRepo;
    }

    public record CrossReferenceInput(@NotNull CrossRefType type, @NotBlank @Size(max = 60) String value,
                                      @Size(max = 150) String partyName, @Size(max = 240) String description, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record SubstituteInput(long substituteItemId, @Min(1) @Max(999) Integer priority, boolean reciprocal,
                                  @Size(max = 300) String notes) {
        int prio() { return priority == null ? 1 : priority; }
    }

    @GetMapping("/items/{id}/cross-references")
    @RequirePermission(InvPerm.VIEW)
    public List<ItemCrossReference> listXrefs(@PathVariable long id) {
        return xrefRepo.findByItemIdOrderByTypeAscValueAsc(id);
    }

    @PostMapping("/items/{id}/cross-references")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    @Transactional
    public ResponseEntity<ItemCrossReference> createXref(@PathVariable long id, @Valid @RequestBody CrossReferenceInput i) {
        if (!itemRepo.existsById(id)) throw new NotFoundException();
        ItemCrossReference x = new ItemCrossReference();
        x.setItemId(id);
        applyXref(x, i);
        xrefRepo.save(x);
        return ResponseEntity.created(URI.create("/api/inv/cross-references/" + x.getId())).body(x);
    }

    @PutMapping("/cross-references/{id}")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    @Transactional
    public ItemCrossReference updateXref(@PathVariable long id, @Valid @RequestBody CrossReferenceInput i) {
        ItemCrossReference x = xrefRepo.findById(id).orElseThrow(NotFoundException::new);
        applyXref(x, i);
        return xrefRepo.save(x);
    }

    @GetMapping("/cross-references/lookup")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> lookupXref(@RequestParam CrossRefType type, @RequestParam String value) {
        if (value == null || value.isBlank()) throw new DomainException("Value is required.");
        ItemCrossReference x = xrefRepo.findByTypeAndValueAndIsActiveTrue(type, value.trim()).orElseThrow(NotFoundException::new);
        Item it = itemRepo.findById(x.getItemId()).orElseThrow(NotFoundException::new);
        return Map.of("itemId", it.getId(), "code", it.getCode(), "description", it.getDescription());
    }

    @GetMapping("/items/{id}/substitutes")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> listSubstitutes(@PathVariable long id) {
        List<ItemSubstitute> rows = subRepo.findByItemIdOrReciprocalTrueAndSubstituteItemId(id, id);
        Set<Long> otherIds = new HashSet<>();
        rows.forEach(r -> otherIds.add(r.getItemId() == id ? r.getSubstituteItemId() : r.getItemId()));
        Map<Long, Item> items = new HashMap<>();
        itemRepo.findByIdIn(otherIds).forEach(it -> items.put(it.getId(), it));
        return rows.stream()
                .sorted(Comparator.comparingInt(ItemSubstitute::getPriority).thenComparingLong(ItemSubstitute::getId))
                .map(r -> {
                    boolean incoming = r.getItemId() != id;
                    Item other = items.get(incoming ? r.getItemId() : r.getSubstituteItemId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", r.getId());
                    m.put("relatedItemId", other.getId());
                    m.put("relatedCode", other.getCode());
                    m.put("relatedDescription", other.getDescription());
                    m.put("priority", r.getPriority());
                    m.put("reciprocal", r.isReciprocal());
                    m.put("notes", r.getNotes());
                    m.put("incoming", incoming);
                    return m;
                }).toList();
    }

    @PostMapping("/items/{id}/substitutes")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    @Transactional
    public ResponseEntity<ItemSubstitute> addSubstitute(@PathVariable long id, @Valid @RequestBody SubstituteInput i) {
        if (i.substituteItemId() == id) throw new DomainException("An item cannot be its own substitute.");
        if (!itemRepo.existsById(id) || !itemRepo.existsById(i.substituteItemId())) {
            throw new DomainException("Item or substitute item not found.");
        }
        ItemSubstitute s = new ItemSubstitute();
        s.setItemId(id);
        s.setSubstituteItemId(i.substituteItemId());
        s.setPriority(i.prio());
        s.setReciprocal(i.reciprocal());
        s.setNotes(i.notes());
        subRepo.save(s);
        return ResponseEntity.created(URI.create("/api/inv/items/" + id + "/substitutes/" + s.getId())).body(s);
    }

    @DeleteMapping("/items/{id}/substitutes/{linkId}")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    @Transactional
    public ResponseEntity<Void> deleteSubstitute(@PathVariable long id, @PathVariable long linkId) {
        ItemSubstitute s = subRepo.findById(linkId).orElse(null);
        if (s == null || (s.getItemId() != id && !(s.isReciprocal() && s.getSubstituteItemId() == id))) {
            throw new NotFoundException();
        }
        subRepo.delete(s);
        return ResponseEntity.noContent().build();
    }

    private static void applyXref(ItemCrossReference x, CrossReferenceInput i) {
        x.setType(i.type());
        x.setValue(i.value().trim());
        x.setPartyName(i.partyName() == null ? null : i.partyName().trim());
        x.setDescription(i.description() == null ? null : i.description().trim());
        x.setActive(i.active());
    }
}
