package com.erp.api.modules.inv;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/inv")
public class InvItemsController {
    private final ItemService itemService;
    private final ItemRepository itemRepo;
    private final ItemStatusRepository statusRepo;
    private final UomRepository uomRepo;
    private final ItemCategoryRepository itemCatRepo;
    private final CategorySetRepository setRepo;
    private final CategoryRepository catRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final InventoryOrgRepository orgRepo;
    private final ItemSubInventoryRepository itemSubRepo;
    private final SubInventoryRepository subRepo;

    public InvItemsController(
            ItemService itemService, ItemRepository itemRepo, ItemStatusRepository statusRepo,
            UomRepository uomRepo, ItemCategoryRepository itemCatRepo, CategorySetRepository setRepo,
            CategoryRepository catRepo, ItemOrgRepository itemOrgRepo, InventoryOrgRepository orgRepo,
            ItemSubInventoryRepository itemSubRepo, SubInventoryRepository subRepo) {
        this.itemService = itemService;
        this.itemRepo = itemRepo;
        this.statusRepo = statusRepo;
        this.uomRepo = uomRepo;
        this.itemCatRepo = itemCatRepo;
        this.setRepo = setRepo;
        this.catRepo = catRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.orgRepo = orgRepo;
        this.itemSubRepo = itemSubRepo;
        this.subRepo = subRepo;
    }

    @GetMapping("/item-code-structure")
    @RequirePermission(InvPerm.VIEW)
    public ItemCodeStructure getStructure() {
        return itemService.structure();
    }

    @PutMapping("/item-code-structure")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ItemCodeStructure saveStructure(@Valid @RequestBody ItemService.ItemCodeStructureInput i) {
        return itemService.saveStructure(i);
    }

    @GetMapping("/items")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> searchItems(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ItemType type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        List<Item> all = itemRepo.findAll();
        Set<Long> catFilter = categoryId == null ? null : itemCatRepo.findByCategoryId(categoryId).stream()
                .map(ItemCategory::getItemId).collect(Collectors.toSet());
        Set<Long> orgFilter = orgId == null ? null : itemOrgRepo.findByOrgIdAndIsActiveTrue(orgId).stream()
                .map(ItemOrg::getItemId).collect(Collectors.toSet());
        String qLower = q == null ? null : q.trim().toLowerCase(Locale.ROOT);
        List<Item> filtered = all.stream()
                .filter(x -> qLower == null || qLower.isEmpty()
                        || x.getCode().toLowerCase(Locale.ROOT).contains(qLower)
                        || x.getDescription().toLowerCase(Locale.ROOT).contains(qLower)
                        || (x.getBarcode() != null && x.getBarcode().toLowerCase(Locale.ROOT).contains(qLower))
                        || (x.getSupplierBarcode() != null && x.getSupplierBarcode().toLowerCase(Locale.ROOT).contains(qLower)))
                .filter(x -> type == null || x.getItemType() == type)
                .filter(x -> status == null || status.isBlank() || Objects.equals(x.getStatusCode(), status))
                .filter(x -> catFilter == null || catFilter.contains(x.getId()))
                .filter(x -> orgFilter == null || orgFilter.contains(x.getId()))
                .sorted(Comparator.comparing(Item::getCode))
                .toList();
        int size = Math.clamp(pageSize == null ? 50 : pageSize, 1, 200);
        int pg = Math.max(page == null ? 1 : page, 1);
        int skip = (pg - 1) * size;
        List<Item> paged = skip >= filtered.size() ? List.of() : filtered.subList(skip, Math.min(filtered.size(), skip + size));
        Map<Long, String> uomCodes = new HashMap<>();
        uomRepo.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        List<Map<String, Object>> rows = paged.stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", x.getId());
            m.put("code", x.getCode());
            m.put("description", x.getDescription());
            m.put("itemType", x.getItemType());
            m.put("statusCode", x.getStatusCode());
            m.put("primaryUomId", x.getPrimaryUomId());
            m.put("barcode", x.getBarcode());
            m.put("isTemplate", x.isTemplate());
            m.put("templateId", x.getTemplateId());
            m.put("variantAttributes", x.getVariantAttributes());
            m.put("uom", uomCodes.get(x.getPrimaryUomId()));
            return m;
        }).toList();
        return Map.of("total", filtered.size(), "rows", rows);
    }

    @GetMapping("/items/by-barcode/{code}")
    @RequirePermission(InvPerm.VIEW)
    public Item byBarcode(@PathVariable String code) {
        return itemRepo.findByBarcode(code)
                .or(() -> itemRepo.findBySupplierBarcode(code))
                .orElseThrow(NotFoundException::new);
    }

    @GetMapping("/items/{id}")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> getItem(@PathVariable long id) {
        Item item = itemRepo.findById(id).orElseThrow(NotFoundException::new);
        ItemStatus st = statusRepo.findByCode(item.getStatusCode()).orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", item);
        out.put("categories", categoriesFor(id));
        out.put("effective", st == null ? null : ItemService.effective(item, st));
        return out;
    }

    @PostMapping("/items")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ResponseEntity<Item> createItem(@Valid @RequestBody ItemService.ItemInput i) {
        Item item = itemService.create(i);
        return ResponseEntity.created(URI.create("/api/inv/items/" + item.getId())).body(item);
    }

    @PutMapping("/items/{id}")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public Item updateItem(@PathVariable long id, @Valid @RequestBody ItemService.ItemInput i) {
        Item item = itemService.update(id, i);
        if (item == null) throw new NotFoundException();
        return item;
    }

    @GetMapping("/items/{id}/categories")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> getItemCategories(@PathVariable long id) {
        return categoriesFor(id);
    }

    @PutMapping("/items/{id}/categories")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public List<Map<String, Object>> putItemCategories(@PathVariable long id, @RequestBody List<ItemService.CategoryAssignInput> cats) {
        if (!itemRepo.existsById(id)) throw new NotFoundException();
        itemService.setCategories(id, cats);
        return categoriesFor(id);
    }

    @GetMapping("/items/{id}/orgs")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> listItemOrgs(@PathVariable long id) {
        Map<Long, InventoryOrg> orgs = new HashMap<>();
        orgRepo.findAll().forEach(o -> orgs.put(o.getId(), o));
        return itemOrgRepo.findByItemId(id).stream()
                .filter(io -> orgs.containsKey(io.getOrgId()))
                .sorted(Comparator.comparing(io -> orgs.get(io.getOrgId()).getCode()))
                .map(io -> {
                    InventoryOrg o = orgs.get(io.getOrgId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", io.getId());
                    m.put("itemId", io.getItemId());
                    m.put("orgId", io.getOrgId());
                    m.put("orgCode", o.getCode());
                    m.put("orgName", o.getName());
                    m.put("isItemMaster", o.isItemMaster());
                    m.put("statusCode", io.getStatusCode());
                    m.put("lotControlled", io.isLotControlled());
                    m.put("serialControl", io.getSerialControl());
                    m.put("shelfLifeDays", io.getShelfLifeDays());
                    m.put("minQty", io.getMinQty());
                    m.put("maxQty", io.getMaxQty());
                    m.put("reorderQty", io.getReorderQty());
                    m.put("eoq", io.getEoq());
                    m.put("fixedLotMultiple", io.getFixedLotMultiple());
                    m.put("minOrderQty", io.getMinOrderQty());
                    m.put("maxOrderQty", io.getMaxOrderQty());
                    m.put("defaultSubInventoryId", io.getDefaultSubInventoryId());
                    m.put("defaultLocatorId", io.getDefaultLocatorId());
                    m.put("isActive", io.isActive());
                    return m;
                }).toList();
    }

    @PostMapping("/items/{id}/orgs")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ResponseEntity<ItemOrg> assignOrg(@PathVariable long id, @RequestBody ItemService.ItemOrgInput i) {
        ItemOrg io = itemService.assignOrg(id, i);
        return ResponseEntity.created(URI.create("/api/inv/items/" + id + "/orgs/" + io.getOrgId())).body(io);
    }

    @PutMapping("/items/{id}/orgs/{orgId}")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ItemOrg updateOrg(@PathVariable long id, @PathVariable long orgId, @RequestBody ItemService.ItemOrgInput i) {
        ItemOrg io = itemService.updateOrg(id, orgId, i);
        if (io == null) throw new NotFoundException();
        return io;
    }

    @DeleteMapping("/items/{id}/orgs/{orgId}")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ResponseEntity<Void> deactivateOrg(@PathVariable long id, @PathVariable long orgId) {
        if (!itemService.deactivateOrg(id, orgId)) throw new NotFoundException();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/items/{id}/orgs/{orgId}/sub-inventories")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> listItemSubInventories(@PathVariable long id, @PathVariable long orgId) {
        Map<Long, SubInventory> subs = new HashMap<>();
        subRepo.findByOrgId(orgId).forEach(s -> subs.put(s.getId(), s));
        return itemSubRepo.findByItemIdAndOrgId(id, orgId).stream()
                .filter(l -> subs.containsKey(l.getSubInventoryId()))
                .sorted(Comparator.comparing(l -> subs.get(l.getSubInventoryId()).getCode()))
                .map(l -> {
                    SubInventory s = subs.get(l.getSubInventoryId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId());
                    m.put("subInventoryId", l.getSubInventoryId());
                    m.put("subInventoryCode", s.getCode());
                    m.put("subInventoryName", s.getName());
                    m.put("minQty", l.getMinQty());
                    m.put("maxQty", l.getMaxQty());
                    m.put("fixedLotMultiple", l.getFixedLotMultiple());
                    m.put("minOrderQty", l.getMinOrderQty());
                    m.put("maxOrderQty", l.getMaxOrderQty());
                    return m;
                }).toList();
    }

    @PostMapping("/items/{id}/orgs/{orgId}/sub-inventories")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ResponseEntity<ItemSubInventory> linkSubInventory(
            @PathVariable long id, @PathVariable long orgId, @RequestBody ItemService.ItemSubInventoryInput i) {
        ItemSubInventory l = itemService.linkSubInventory(id, orgId, i);
        return ResponseEntity.created(URI.create("/api/inv/items/" + id + "/orgs/" + orgId + "/sub-inventories/" + l.getSubInventoryId())).body(l);
    }

    @DeleteMapping("/items/{id}/orgs/{orgId}/sub-inventories/{subInventoryId}")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ResponseEntity<Void> unlinkSubInventory(
            @PathVariable long id, @PathVariable long orgId, @PathVariable long subInventoryId) {
        if (!itemService.unlinkSubInventory(id, orgId, subInventoryId)) throw new NotFoundException();
        return ResponseEntity.noContent().build();
    }

    public record VariantsInput(Map<String, List<String>> attributes) {}

    @GetMapping("/items/{id}/variants")
    @RequirePermission(InvPerm.VIEW)
    public List<Map<String, Object>> listVariants(@PathVariable long id) {
        return itemRepo.findByTemplateIdOrderByCodeAsc(id).stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", x.getId());
            m.put("code", x.getCode());
            m.put("description", x.getDescription());
            m.put("statusCode", x.getStatusCode());
            m.put("variantAttributes", x.getVariantAttributes());
            m.put("barcode", x.getBarcode());
            return m;
        }).toList();
    }

    @PostMapping("/items/{id}/variants")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public Map<String, Object> generateVariants(@PathVariable long id, @RequestBody VariantsInput i) {
        ItemService.VariantsResult res = itemService.generateVariants(id, i.attributes());
        List<Map<String, Object>> created = res.created().stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", x.getId());
            m.put("code", x.getCode());
            m.put("description", x.getDescription());
            m.put("variantAttributes", x.getVariantAttributes());
            return m;
        }).toList();
        return Map.of("created", created, "skipped", res.skipped());
    }

    private List<Map<String, Object>> categoriesFor(long itemId) {
        Map<Long, CategorySet> sets = new HashMap<>();
        setRepo.findAll().forEach(s -> sets.put(s.getId(), s));
        Map<Long, Category> cats = new HashMap<>();
        catRepo.findAll().forEach(c -> cats.put(c.getId(), c));
        return itemCatRepo.findByItemId(itemId).stream()
                .filter(ic -> sets.containsKey(ic.getCategorySetId()) && cats.containsKey(ic.getCategoryId()))
                .sorted(Comparator.comparing(ic -> sets.get(ic.getCategorySetId()).getCode()))
                .map(ic -> {
                    CategorySet s = sets.get(ic.getCategorySetId());
                    Category c = cats.get(ic.getCategoryId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("setId", s.getId());
                    m.put("setCode", s.getCode());
                    m.put("categoryId", c.getId());
                    m.put("categoryCode", c.getCode());
                    m.put("categoryDescription", c.getDescription());
                    return m;
                }).toList();
    }
}
