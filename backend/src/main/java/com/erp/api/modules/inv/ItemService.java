package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class ItemService {
    private static final Pattern CODE_RX = Pattern.compile("^[A-Z0-9-]+$");
    private static final Pattern NON_ALNUM_SINGLE = Pattern.compile("^[^A-Za-z0-9]$");

    private final ItemRepository itemRepo;
    private final ItemCodeStructureRepository structureRepo;
    private final ItemStatusRepository statusRepo;
    private final UomRepository uomRepo;
    private final CategoryRepository catRepo;
    private final CategorySetRepository setRepo;
    private final ItemCategoryRepository itemCatRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ItemSubInventoryRepository itemSubRepo;
    private final AccessService access;

    public ItemService(
            ItemRepository itemRepo, ItemCodeStructureRepository structureRepo,
            ItemStatusRepository statusRepo, UomRepository uomRepo,
            CategoryRepository catRepo, CategorySetRepository setRepo,
            ItemCategoryRepository itemCatRepo, ItemOrgRepository itemOrgRepo,
            InventoryOrgRepository orgRepo, SubInventoryRepository subRepo,
            LocatorRepository locatorRepo, ItemSubInventoryRepository itemSubRepo,
            AccessService access) {
        this.itemRepo = itemRepo;
        this.structureRepo = structureRepo;
        this.statusRepo = statusRepo;
        this.uomRepo = uomRepo;
        this.catRepo = catRepo;
        this.setRepo = setRepo;
        this.itemCatRepo = itemCatRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.itemSubRepo = itemSubRepo;
        this.access = access;
    }

    public record ItemCodeStructureInput(String delimiter, int segmentCount, List<String> segmentNames, List<Integer> segmentLengths) {}
    public record CategoryAssignInput(long setId, long categoryId) {}
    public record ItemInput(
            List<String> segments, String description, String longDescription,
            ItemType itemType, String statusCode, long primaryUomId, Long purchasingUomId,
            Boolean stockable, Boolean purchasable, Boolean customerOrderable, Boolean transactable,
            BigDecimal unitWeight, String weightUom, BigDecimal length, BigDecimal width, BigDecimal height,
            BigDecimal unitVolume, String dimensionUom, String countryOfOrigin,
            String barcode, String supplierBarcode, boolean isTemplate, String taxCode,
            Long legalEntityId, List<CategoryAssignInput> categories) {}

    public record ItemOrgInput(
            Long orgId, String statusCode, Boolean lotControlled, SerialControl serialControl,
            Integer shelfLifeDays, BigDecimal minQty, BigDecimal maxQty, BigDecimal reorderQty,
            BigDecimal eoq, BigDecimal fixedLotMultiple, BigDecimal minOrderQty, BigDecimal maxOrderQty,
            Long defaultSubInventoryId, Long defaultLocatorId, Boolean isActive) {}

    public record ItemSubInventoryInput(
            long subInventoryId, BigDecimal minQty, BigDecimal maxQty,
            BigDecimal fixedLotMultiple, BigDecimal minOrderQty, BigDecimal maxOrderQty) {}

    public record EffectiveFlags(boolean purchasable, boolean stockable, boolean transactable, boolean customerOrderable) {}

    public static EffectiveFlags effective(Item i, ItemStatus s) {
        return new EffectiveFlags(
                i.isPurchasable() && s.isPurchasable(),
                i.isStockable() && s.isStockable(),
                i.isTransactable() && s.isTransactable(),
                i.isCustomerOrderable() && s.isCustomerOrderable()
        );
    }

    public ItemCodeStructure structure() {
        return structureRepo.findAll().stream().findFirst().orElseGet(ItemCodeStructure::new);
    }

    @Transactional
    public ItemCodeStructure saveStructure(ItemCodeStructureInput i) {
        if (i.segmentCount() < 1 || i.segmentCount() > 6) throw new DomainException("Segment count must be 1 to 6.");
        if (i.segmentNames() == null || i.segmentLengths() == null
                || i.segmentNames().size() != i.segmentCount() || i.segmentLengths().size() != i.segmentCount()) {
            throw new DomainException("Provide a name and a length for each segment.");
        }
        if (i.segmentNames().stream().anyMatch(s -> s == null || s.isBlank())) throw new DomainException("Segment names are required.");
        if (i.segmentLengths().stream().anyMatch(l -> l == null || l < 1 || l > 40)) {
            throw new DomainException("Segment lengths must be 1 to 40.");
        }
        int totalLen = i.segmentLengths().stream().mapToInt(Integer::intValue).sum() + (i.segmentCount() - 1);
        if (totalLen > 40) throw new DomainException("Total code length (including delimiters) cannot exceed 40.");
        String delim = i.delimiter() == null ? "-" : i.delimiter();
        if (i.segmentCount() > 1 && !NON_ALNUM_SINGLE.matcher(delim).matches()) {
            throw new DomainException("Delimiter must be a single non-alphanumeric character.");
        }
        ItemCodeStructure s = structureRepo.findAll().stream().findFirst().orElseGet(ItemCodeStructure::new);
        s.setDelimiter(delim);
        s.setSegmentCount(i.segmentCount());
        s.setSegmentNames(new ArrayList<>(i.segmentNames()));
        s.setSegmentLengths(new ArrayList<>(i.segmentLengths()));
        return structureRepo.save(s);
    }

    private record CodeBuilt(String code, List<String> segs) {}

    private CodeBuilt buildCode(List<String> input) {
        ItemCodeStructure st = structure();
        List<String> raw = input == null ? List.of() : input;
        List<String> segs = raw.stream().map(x -> x == null ? "" : x.trim().toUpperCase(Locale.ROOT)).toList();
        if (segs.size() != st.getSegmentCount()) {
            throw new DomainException("Item code needs " + st.getSegmentCount() + " segment(s).");
        }
        for (int n = 0; n < segs.size(); n++) {
            String seg = segs.get(n);
            if (seg.isEmpty() || !CODE_RX.matcher(seg).matches()) {
                throw new DomainException("Segment " + (n + 1) + " must be uppercase letters, digits or '-'.");
            }
            int maxLen = st.getSegmentLengths().get(n);
            if (seg.length() > maxLen) {
                throw new DomainException("Segment " + (n + 1) + " is longer than " + maxLen + " characters.");
            }
        }
        String code = String.join(st.getDelimiter(), segs);
        if (code.length() > 40) throw new DomainException("Item code cannot exceed 40 characters.");
        return new CodeBuilt(code, segs);
    }

    private void validateItem(ItemInput i, Item target) {
        ItemStatus st = statusRepo.findByCode(i.statusCode()).orElse(null);
        if (st == null || !st.isActive()) throw new DomainException("Item status '" + i.statusCode() + "' does not exist or is inactive.");
        List<Long> uoms = i.purchasingUomId() == null || Objects.equals(i.purchasingUomId(), i.primaryUomId())
                ? List.of(i.primaryUomId()) : List.of(i.primaryUomId(), i.purchasingUomId());
        if (uomRepo.countByIdIn(uoms) != uoms.size()) throw new DomainException("Primary or purchasing UOM does not exist.");
        if ((target.getItemType() == ItemType.NonInventory || target.getItemType() == ItemType.Service) && target.isStockable()) {
            throw new DomainException(target.getItemType() + " items cannot be stockable.");
        }
        if (target.getItemType() == ItemType.FixedAsset && target.isCustomerOrderable()) {
            throw new DomainException("Fixed asset items cannot be customer orderable.");
        }
    }

    private static void applyItem(Item t, ItemInput i) {
        t.setDescription(i.description());
        t.setLongDescription(i.longDescription());
        t.setItemType(i.itemType());
        t.setStatusCode(i.statusCode());
        t.setPrimaryUomId(i.primaryUomId());
        t.setPurchasingUomId(i.purchasingUomId());
        boolean physical = i.itemType() == ItemType.Inventory || i.itemType() == ItemType.FixedAsset;
        t.setStockable(i.stockable() != null ? i.stockable() : physical);
        t.setPurchasable(i.purchasable() != null ? i.purchasable() : true);
        t.setCustomerOrderable(i.customerOrderable() != null ? i.customerOrderable() : i.itemType() != ItemType.FixedAsset);
        t.setTransactable(i.transactable() != null ? i.transactable() : true);
        t.setUnitWeight(i.unitWeight());
        t.setWeightUom(i.weightUom());
        t.setLength(i.length());
        t.setWidth(i.width());
        t.setHeight(i.height());
        t.setUnitVolume(i.unitVolume());
        t.setDimensionUom(i.dimensionUom());
        t.setCountryOfOrigin(i.countryOfOrigin() == null ? null : i.countryOfOrigin().toUpperCase(Locale.ROOT));
        t.setBarcode(i.barcode() == null || i.barcode().isBlank() ? null : i.barcode().trim());
        t.setSupplierBarcode(i.supplierBarcode() == null || i.supplierBarcode().isBlank() ? null : i.supplierBarcode().trim());
        t.setTemplate(i.isTemplate());
        t.setTaxCode(i.taxCode());
    }

    private void checkCategories(List<CategoryAssignInput> cats) {
        Set<Long> setIds = new HashSet<>();
        for (CategoryAssignInput c : cats) {
            if (!setIds.add(c.setId())) throw new DomainException("Only one category per category set.");
            if (!catRepo.existsByIdAndCategorySetIdAndIsActiveTrue(c.categoryId(), c.setId())) {
                throw new DomainException("Category " + c.categoryId() + " is not an active category of set " + c.setId() + ".");
            }
        }
        List<String> missing = setRepo.findByIsMandatoryTrue().stream()
                .filter(s -> !setIds.contains(s.getId()))
                .map(CategorySet::getCode)
                .toList();
        if (!missing.isEmpty()) throw new DomainException("Mandatory category set(s) missing: " + String.join(", ", missing) + ".");
    }

    private void applyCategories(long itemId, List<CategoryAssignInput> cats) {
        List<ItemCategory> existing = itemCatRepo.findByItemId(itemId);
        Set<Long> wanted = new HashSet<>();
        cats.forEach(c -> wanted.add(c.setId()));
        for (ItemCategory h : existing) {
            if (!wanted.contains(h.getCategorySetId())) itemCatRepo.delete(h);
        }
        Map<Long, ItemCategory> bySet = new HashMap<>();
        existing.forEach(h -> bySet.put(h.getCategorySetId(), h));
        for (CategoryAssignInput c : cats) {
            ItemCategory h = bySet.get(c.setId());
            if (h == null) itemCatRepo.save(new ItemCategory(itemId, c.setId(), c.categoryId()));
            else {
                h.setCategoryId(c.categoryId());
                itemCatRepo.save(h);
            }
        }
    }

    private InventoryOrg masterOrg(Long legalEntityId) {
        List<InventoryOrg> orgs = legalEntityId == null
                ? orgRepo.findByIsItemMasterTrueAndIsActiveTrue()
                : orgRepo.findByLegalEntityIdAndIsItemMasterTrueAndIsActiveTrue(legalEntityId);
        if (orgs.isEmpty()) throw new DomainException("No item master organisation exists" + (legalEntityId == null ? "." : " for that legal entity."));
        if (orgs.size() > 1) throw new DomainException("Several item master organisations exist: pass legalEntityId.");
        return orgs.getFirst();
    }

    @Transactional
    public Item create(ItemInput i) {
        CodeBuilt built = buildCode(i.segments());
        Item item = new Item();
        item.setCode(built.code());
        item.setSegments(new ArrayList<>(built.segs()));
        applyItem(item, i);
        validateItem(i, item);
        List<CategoryAssignInput> cats = i.categories() == null ? List.of() : i.categories();
        checkCategories(cats);
        InventoryOrg master = masterOrg(i.legalEntityId());
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, master.getId());
        itemRepo.save(item);
        ItemOrg masterLink = new ItemOrg();
        masterLink.setItemId(item.getId());
        masterLink.setOrgId(master.getId());
        itemOrgRepo.save(masterLink);
        applyCategories(item.getId(), cats);
        return item;
    }

    @Transactional
    public Item update(long id, ItemInput i) {
        Item item = itemRepo.findById(id).orElse(null);
        if (item == null) return null;
        applyItem(item, i);
        validateItem(i, item);
        List<CategoryAssignInput> cats = i.categories() != null ? i.categories()
                : itemCatRepo.findByItemId(id).stream().map(c -> new CategoryAssignInput(c.getCategorySetId(), c.getCategoryId())).toList();
        checkCategories(cats);
        if (i.categories() != null) applyCategories(id, cats);
        return itemRepo.save(item);
    }

    @Transactional
    public void setCategories(long itemId, List<CategoryAssignInput> cats) {
        checkCategories(cats);
        applyCategories(itemId, cats);
    }

    private void applyItemOrg(ItemOrg io, ItemOrgInput i) {
        if (i.statusCode() != null && !statusRepo.existsByCodeAndIsActiveTrue(i.statusCode())) {
            throw new DomainException("Org item status does not exist or is inactive.");
        }
        if (i.statusCode() != null) io.setStatusCode(i.statusCode());
        if (i.lotControlled() != null) io.setLotControlled(i.lotControlled());
        if (i.serialControl() != null) io.setSerialControl(i.serialControl());
        io.setShelfLifeDays(i.shelfLifeDays());
        io.setMinQty(i.minQty());
        io.setMaxQty(i.maxQty());
        io.setReorderQty(i.reorderQty());
        io.setEoq(i.eoq());
        io.setFixedLotMultiple(i.fixedLotMultiple());
        io.setMinOrderQty(i.minOrderQty());
        io.setMaxOrderQty(i.maxOrderQty());
        io.setDefaultSubInventoryId(i.defaultSubInventoryId());
        io.setDefaultLocatorId(i.defaultLocatorId());
        if (i.isActive() != null) io.setActive(i.isActive());

        if (io.getShelfLifeDays() != null && io.getShelfLifeDays() <= 0) throw new DomainException("Shelf life must be positive.");
        if (io.getMinQty() != null && io.getMaxQty() != null && io.getMinQty().compareTo(io.getMaxQty()) > 0) {
            throw new DomainException("Min quantity cannot exceed max quantity.");
        }
        if (io.getMinOrderQty() != null && io.getMaxOrderQty() != null && io.getMinOrderQty().compareTo(io.getMaxOrderQty()) > 0) {
            throw new DomainException("Min order quantity cannot exceed max order quantity.");
        }
        if (io.getDefaultSubInventoryId() != null && !subRepo.existsByIdAndOrgIdAndIsActiveTrue(io.getDefaultSubInventoryId(), io.getOrgId())) {
            throw new DomainException("Default sub-inventory must be an active sub-inventory of this organisation.");
        }
        if (io.getDefaultLocatorId() != null) {
            if (io.getDefaultSubInventoryId() == null) throw new DomainException("Default locator needs a default sub-inventory.");
            if (!locatorRepo.existsByIdAndOrgIdAndSubInventoryIdAndIsActiveTrue(io.getDefaultLocatorId(), io.getOrgId(), io.getDefaultSubInventoryId())) {
                throw new DomainException("Default locator must be an active locator of the default sub-inventory.");
            }
        }
    }

    @Transactional
    public ItemOrg assignOrg(long itemId, ItemOrgInput i) {
        if (i.orgId() == null) throw new DomainException("orgId is required.");
        long orgId = i.orgId();
        if (!itemRepo.existsById(itemId)) throw new DomainException("Item not found.");
        InventoryOrg org = orgRepo.findById(orgId).orElse(null);
        if (org == null || !org.isActive()) throw new DomainException("Inventory organisation not found or inactive.");
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, orgId);
        if (itemOrgRepo.existsByItemIdAndOrgId(itemId, orgId)) throw new DomainException("Item is already assigned to this organisation.");

        Set<Long> masterIds = new HashSet<>();
        orgRepo.findByIsItemMasterTrueAndIsActiveTrue().forEach(o -> masterIds.add(o.getId()));
        ItemOrg master = itemOrgRepo.findByItemId(itemId).stream().filter(x -> masterIds.contains(x.getOrgId())).findFirst().orElse(null);

        ItemOrg io = new ItemOrg();
        io.setItemId(itemId);
        io.setOrgId(orgId);
        if (master != null) {
            io.setStatusCode(master.getStatusCode());
            io.setLotControlled(master.isLotControlled());
            io.setSerialControl(master.getSerialControl());
            io.setShelfLifeDays(master.getShelfLifeDays());
            io.setMinQty(master.getMinQty());
            io.setMaxQty(master.getMaxQty());
            io.setReorderQty(master.getReorderQty());
            io.setEoq(master.getEoq());
            io.setFixedLotMultiple(master.getFixedLotMultiple());
            io.setMinOrderQty(master.getMinOrderQty());
            io.setMaxOrderQty(master.getMaxOrderQty());
        }
        ItemOrgInput merged = new ItemOrgInput(
                i.orgId(), i.statusCode(), i.lotControlled(), i.serialControl(),
                i.shelfLifeDays() != null ? i.shelfLifeDays() : io.getShelfLifeDays(),
                i.minQty() != null ? i.minQty() : io.getMinQty(),
                i.maxQty() != null ? i.maxQty() : io.getMaxQty(),
                i.reorderQty() != null ? i.reorderQty() : io.getReorderQty(),
                i.eoq() != null ? i.eoq() : io.getEoq(),
                i.fixedLotMultiple() != null ? i.fixedLotMultiple() : io.getFixedLotMultiple(),
                i.minOrderQty() != null ? i.minOrderQty() : io.getMinOrderQty(),
                i.maxOrderQty() != null ? i.maxOrderQty() : io.getMaxOrderQty(),
                i.defaultSubInventoryId(), i.defaultLocatorId(), i.isActive()
        );
        applyItemOrg(io, merged);
        return itemOrgRepo.save(io);
    }

    @Transactional
    public ItemOrg updateOrg(long itemId, long orgId, ItemOrgInput i) {
        ItemOrg io = itemOrgRepo.findByItemIdAndOrgId(itemId, orgId).orElse(null);
        if (io == null) return null;
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, orgId);
        applyItemOrg(io, i);
        return itemOrgRepo.save(io);
    }

    @Transactional
    public boolean deactivateOrg(long itemId, long orgId) {
        ItemOrg io = itemOrgRepo.findByItemIdAndOrgId(itemId, orgId).orElse(null);
        if (io == null) return false;
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, orgId);
        io.setActive(false);
        itemOrgRepo.save(io);
        return true;
    }

    @Transactional
    public ItemSubInventory linkSubInventory(long itemId, long orgId, ItemSubInventoryInput i) {
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, orgId);
        if (!itemOrgRepo.existsByItemIdAndOrgIdAndIsActiveTrue(itemId, orgId)) throw new DomainException("Item is not assigned to this organisation.");
        if (!subRepo.existsByIdAndOrgIdAndIsActiveTrue(i.subInventoryId(), orgId)) {
            throw new DomainException("Sub-inventory is not an active sub-inventory of this organisation.");
        }
        if (i.minQty() != null && i.maxQty() != null && i.minQty().compareTo(i.maxQty()) > 0) {
            throw new DomainException("Min quantity cannot exceed max quantity.");
        }
        ItemSubInventory l = new ItemSubInventory();
        l.setItemId(itemId);
        l.setOrgId(orgId);
        l.setSubInventoryId(i.subInventoryId());
        l.setMinQty(i.minQty());
        l.setMaxQty(i.maxQty());
        l.setFixedLotMultiple(i.fixedLotMultiple());
        l.setMinOrderQty(i.minOrderQty());
        l.setMaxOrderQty(i.maxOrderQty());
        return itemSubRepo.save(l);
    }

    @Transactional
    public boolean unlinkSubInventory(long itemId, long orgId, long subInventoryId) {
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, orgId);
        ItemSubInventory l = itemSubRepo.findByItemIdAndOrgIdAndSubInventoryId(itemId, orgId, subInventoryId).orElse(null);
        if (l == null) return false;
        itemSubRepo.delete(l);
        return true;
    }

    public record VariantsResult(List<Item> created, int skipped) {}

    @Transactional
    public VariantsResult generateVariants(long templateId, Map<String, List<String>> attrs) {
        Item t = itemRepo.findById(templateId).orElseThrow(() -> new DomainException("Item not found."));
        if (!t.isTemplate()) throw new DomainException("Only template items can generate variants.");
        record Axis(String name, List<String> vals) {}
        List<Axis> axes = new ArrayList<>();
        if (attrs != null) {
            for (var e : attrs.entrySet()) {
                String name = e.getKey().trim().toUpperCase(Locale.ROOT);
                List<String> vals = (e.getValue() == null ? List.<String>of() : e.getValue()).stream()
                        .map(v -> v == null ? "" : v.trim().toUpperCase(Locale.ROOT))
                        .filter(v -> !v.isEmpty())
                        .distinct()
                        .toList();
                axes.add(new Axis(name, vals));
            }
        }
        if (axes.isEmpty() || axes.stream().anyMatch(a -> a.name().isEmpty() || a.vals().isEmpty())) {
            throw new DomainException("Provide at least one attribute with at least one value.");
        }
        if (axes.stream().flatMap(a -> a.vals().stream()).anyMatch(v -> !CODE_RX.matcher(v).matches())) {
            throw new DomainException("Attribute values must be uppercase letters, digits or '-'.");
        }
        List<List<String>> combos = new ArrayList<>();
        combos.add(List.of());
        for (Axis a : axes) {
            List<List<String>> next = new ArrayList<>();
            for (List<String> c : combos) {
                for (String v : a.vals()) {
                    List<String> copy = new ArrayList<>(c);
                    copy.add(v);
                    next.add(copy);
                }
            }
            combos = next;
        }
        if (combos.size() > 500) throw new DomainException("At most 500 variants can be generated at once.");

        List<String> codes = combos.stream().map(c -> t.getCode() + "-" + String.join("-", c)).toList();
        if (codes.stream().anyMatch(c -> c.length() > 40)) throw new DomainException("A generated variant code would exceed 40 characters.");
        Set<String> existing = new HashSet<>();
        itemRepo.findByCodeIn(codes).forEach(x -> existing.add(x.getCode()));

        List<ItemCategory> cats = itemCatRepo.findByItemId(templateId);
        Set<Long> masterOrgIds = new HashSet<>();
        orgRepo.findByIsItemMasterTrueAndIsActiveTrue().forEach(o -> masterOrgIds.add(o.getId()));
        List<ItemOrg> masters = itemOrgRepo.findByItemId(templateId).stream()
                .filter(io -> masterOrgIds.contains(io.getOrgId())).toList();

        List<Item> created = new ArrayList<>();
        for (int n = 0; n < combos.size(); n++) {
            String code = codes.get(n);
            if (existing.contains(code)) continue;
            List<String> combo = combos.get(n);
            String desc = t.getDescription() + " (" + String.join(", ", combo) + ")";
            Item v = new Item();
            v.setCode(code);
            v.setSegments(new ArrayList<>(List.of(code)));
            v.setDescription(desc.length() > 240 ? desc.substring(0, 240) : desc);
            v.setLongDescription(t.getLongDescription());
            v.setItemType(t.getItemType());
            v.setStatusCode(t.getStatusCode());
            v.setPrimaryUomId(t.getPrimaryUomId());
            v.setPurchasingUomId(t.getPurchasingUomId());
            v.setStockable(t.isStockable());
            v.setPurchasable(t.isPurchasable());
            v.setCustomerOrderable(t.isCustomerOrderable());
            v.setTransactable(t.isTransactable());
            v.setUnitWeight(t.getUnitWeight());
            v.setWeightUom(t.getWeightUom());
            v.setLength(t.getLength());
            v.setWidth(t.getWidth());
            v.setHeight(t.getHeight());
            v.setUnitVolume(t.getUnitVolume());
            v.setDimensionUom(t.getDimensionUom());
            v.setCountryOfOrigin(t.getCountryOfOrigin());
            v.setTaxCode(t.getTaxCode());
            v.setTemplate(false);
            v.setTemplateId(t.getId());
            List<String> va = new ArrayList<>();
            for (int k = 0; k < axes.size(); k++) va.add(axes.get(k).name() + "=" + combo.get(k));
            v.setVariantAttributes(String.join(";", va));
            itemRepo.save(v);
            for (ItemOrg m : masters) {
                ItemOrg io = new ItemOrg();
                io.setItemId(v.getId());
                io.setOrgId(m.getOrgId());
                itemOrgRepo.save(io);
            }
            for (ItemCategory c : cats) {
                itemCatRepo.save(new ItemCategory(v.getId(), c.getCategorySetId(), c.getCategoryId()));
            }
            created.add(v);
        }
        return new VariantsResult(created, combos.size() - created.size());
    }
}
