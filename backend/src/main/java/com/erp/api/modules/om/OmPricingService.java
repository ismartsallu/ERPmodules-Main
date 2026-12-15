package com.erp.api.modules.om;

import com.erp.api.modules.inv.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class OmPricingService {
    private final PriceListRepository lists;
    private final PriceListLineRepository listLines;
    private final PriceDiscountRepository discounts;
    private final OmArBridge arBridge;
    private final ItemRepository items;
    private final ItemCategoryRepository itemCats;
    private final CategoryRepository categories;
    private final UomRepository uoms;
    private final UomService uomSvc;

    public record PriceListInput(String code, String name, String currency, Long customerId,
                                 LocalDate effectiveFrom, LocalDate effectiveTo, Boolean isActive) {}
    public record PriceListLineInput(long itemId, long uomId, BigDecimal minQuantity, BigDecimal unitPrice,
                                     LocalDate effectiveFrom, LocalDate effectiveTo) {}
    public record EndDateInput(LocalDate effectiveTo) {}
    public record CopyInput(String code, String name, BigDecimal upliftPercent, LocalDate effectiveFrom) {}
    public record DiscountInput(String code, String name, Long customerId, Long itemId, Long categoryId,
                                BigDecimal percent, LocalDate effectiveFrom, LocalDate effectiveTo, Boolean isActive) {}
    public record PriceQuote(BigDecimal listPrice, BigDecimal discountPercent, BigDecimal unitPrice, Long priceListId, String source) {}

    public OmPricingService(
            PriceListRepository lists, PriceListLineRepository listLines, PriceDiscountRepository discounts,
            OmArBridge arBridge, ItemRepository items, ItemCategoryRepository itemCats,
            CategoryRepository categories, UomRepository uoms, UomService uomSvc
    ) {
        this.lists = lists;
        this.listLines = listLines;
        this.discounts = discounts;
        this.arBridge = arBridge;
        this.items = items;
        this.itemCats = itemCats;
        this.categories = categories;
        this.uoms = uoms;
        this.uomSvc = uomSvc;
    }

    public List<Map<String, Object>> listPriceLists(Boolean active) {
        List<PriceList> all = Boolean.TRUE.equals(active)
                ? lists.findByIsActiveTrueOrderByCodeAsc()
                : lists.findAllByOrderByCodeAsc();
        Set<Long> custIds = new HashSet<>();
        for (PriceList p : all) if (p.getCustomerId() != null) custIds.add(p.getCustomerId());
        Map<Long, OmArBridge.CustomerInfo> custs = custIds.isEmpty() ? Map.of() : arBridge.customerMap(custIds);

        List<Map<String, Object>> out = new ArrayList<>();
        for (PriceList p : all) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("code", p.getCode());
            m.put("name", p.getName());
            m.put("currency", p.getCurrency());
            m.put("customerId", p.getCustomerId());
            OmArBridge.CustomerInfo c = p.getCustomerId() == null ? null : custs.get(p.getCustomerId());
            m.put("customer", c == null ? null : c.name());
            m.put("effectiveFrom", p.getEffectiveFrom());
            m.put("effectiveTo", p.getEffectiveTo());
            m.put("isActive", p.isActive());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public PriceList createPriceList(PriceListInput i) {
        String code = i.code().trim().toUpperCase(Locale.ROOT);
        if (lists.findByCode(code).isPresent()) throw new DomainException("Price list code " + code + " already exists.");
        PriceList p = new PriceList();
        p.setCode(code);
        p.setName(i.name().trim());
        p.setCurrency(i.currency() == null || i.currency().isBlank() ? "SAR" : i.currency().trim().toUpperCase(Locale.ROOT));
        p.setCustomerId(i.customerId());
        p.setEffectiveFrom(i.effectiveFrom() != null ? i.effectiveFrom() : LocalDate.now());
        p.setEffectiveTo(i.effectiveTo());
        p.setActive(i.isActive() == null || i.isActive());
        return lists.save(p);
    }

    @Transactional
    public Map<String, Object> updatePriceList(long id, PriceListInput i) {
        PriceList p = lists.findById(id).orElseThrow(() -> new DomainException("Price list not found."));
        p.setName(i.name().trim());
        if (i.currency() != null && !i.currency().isBlank()) p.setCurrency(i.currency().trim().toUpperCase(Locale.ROOT));
        p.setCustomerId(i.customerId());
        if (i.effectiveFrom() != null) p.setEffectiveFrom(i.effectiveFrom());
        p.setEffectiveTo(i.effectiveTo());
        if (i.isActive() != null) p.setActive(i.isActive());
        lists.save(p);
        return detailPriceList(id);
    }

    @Transactional
    public Map<String, Object> setPriceListActive(long id, boolean active) {
        PriceList p = lists.findById(id).orElseThrow(() -> new DomainException("Price list not found."));
        p.setActive(active);
        lists.save(p);
        return detailPriceList(id);
    }

    public Map<String, Object> detailPriceList(long id) {
        PriceList p = lists.findById(id).orElseThrow(() -> new DomainException("Price list not found."));
        List<PriceListLine> plines = listLines.findByPriceListIdOrderByItemIdAscMinQuantityAscEffectiveFromAsc(id);
        Set<Long> itemIds = new HashSet<>();
        Set<Long> uomIds = new HashSet<>();
        for (PriceListLine l : plines) { itemIds.add(l.getItemId()); uomIds.add(l.getUomId()); }
        Map<Long, Item> itemMap = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemMap.put(x.getId(), x));
        Map<Long, String> uomCodes = new HashMap<>();
        if (!uomIds.isEmpty()) uoms.findAllById(uomIds).forEach(x -> uomCodes.put(x.getId(), x.getCode()));

        List<Map<String, Object>> lDtos = new ArrayList<>();
        for (PriceListLine l : plines) {
            Item it = itemMap.get(l.getItemId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("itemId", l.getItemId());
            m.put("itemCode", it == null ? "" : it.getCode());
            m.put("itemDescription", it == null ? "" : it.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uom", uomCodes.getOrDefault(l.getUomId(), ""));
            m.put("minQuantity", l.getMinQuantity());
            m.put("unitPrice", l.getUnitPrice());
            m.put("effectiveFrom", l.getEffectiveFrom());
            m.put("effectiveTo", l.getEffectiveTo());
            lDtos.add(m);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", p.getId());
        out.put("code", p.getCode());
        out.put("name", p.getName());
        out.put("currency", p.getCurrency());
        out.put("customerId", p.getCustomerId());
        out.put("effectiveFrom", p.getEffectiveFrom());
        out.put("effectiveTo", p.getEffectiveTo());
        out.put("isActive", p.isActive());
        out.put("lines", lDtos);
        return out;
    }

    @Transactional
    public Map<String, Object> addLine(long listId, PriceListLineInput i) {
        if (!lists.existsById(listId)) throw new DomainException("Price list not found.");
        PriceListLine l = new PriceListLine();
        l.setPriceListId(listId);
        applyLine(l, i);
        listLines.save(l);
        return detailPriceList(listId);
    }

    @Transactional
    public Map<String, Object> updateLine(long listId, long lineId, PriceListLineInput i) {
        PriceListLine l = listLines.findById(lineId).orElseThrow(() -> new DomainException("Price list line not found."));
        if (l.getPriceListId() != listId) throw new DomainException("Line does not belong to this price list.");
        applyLine(l, i);
        listLines.save(l);
        return detailPriceList(listId);
    }

    @Transactional
    public Map<String, Object> endDateLine(long listId, long lineId, LocalDate effectiveTo) {
        PriceListLine l = listLines.findById(lineId).orElseThrow(() -> new DomainException("Price list line not found."));
        if (l.getPriceListId() != listId) throw new DomainException("Line does not belong to this price list.");
        l.setEffectiveTo(effectiveTo);
        listLines.save(l);
        return detailPriceList(listId);
    }

    @Transactional
    public Map<String, Object> copyPriceList(long sourceId, CopyInput i) {
        PriceList src = lists.findById(sourceId).orElseThrow(() -> new DomainException("Source price list not found."));
        PriceList created = createPriceList(new PriceListInput(i.code(), i.name(), src.getCurrency(), src.getCustomerId(),
                i.effectiveFrom(), src.getEffectiveTo(), true));
        BigDecimal mult = BigDecimal.ONE.add((i.upliftPercent() == null ? BigDecimal.ZERO : i.upliftPercent())
                .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
        for (PriceListLine l : listLines.findByPriceListIdOrderByItemIdAscMinQuantityAscEffectiveFromAsc(sourceId)) {
            if (l.getEffectiveTo() != null && l.getEffectiveTo().isBefore(i.effectiveFrom())) continue;
            PriceListLine nl = new PriceListLine();
            nl.setPriceListId(created.getId());
            nl.setItemId(l.getItemId());
            nl.setUomId(l.getUomId());
            nl.setMinQuantity(l.getMinQuantity());
            nl.setUnitPrice(l.getUnitPrice().multiply(mult).setScale(2, RoundingMode.HALF_UP));
            nl.setEffectiveFrom(i.effectiveFrom());
            nl.setEffectiveTo(l.getEffectiveTo());
            listLines.save(nl);
        }
        return detailPriceList(created.getId());
    }

    private void applyLine(PriceListLine l, PriceListLineInput i) {
        if (i.unitPrice() == null || i.unitPrice().compareTo(BigDecimal.ZERO) < 0) throw new DomainException("Unit price cannot be negative.");
        l.setItemId(i.itemId());
        l.setUomId(i.uomId());
        l.setMinQuantity(i.minQuantity() == null ? BigDecimal.ZERO : i.minQuantity());
        l.setUnitPrice(i.unitPrice());
        l.setEffectiveFrom(i.effectiveFrom() != null ? i.effectiveFrom() : LocalDate.now());
        l.setEffectiveTo(i.effectiveTo());
    }

    // ---- Discounts
    public List<Map<String, Object>> listDiscounts() {
        List<PriceDiscount> all = discounts.findAllByOrderByCodeAsc();
        Set<Long> custIds = new HashSet<>();
        Set<Long> itemIds = new HashSet<>();
        Set<Long> catIds = new HashSet<>();
        for (PriceDiscount d : all) {
            if (d.getCustomerId() != null) custIds.add(d.getCustomerId());
            if (d.getItemId() != null) itemIds.add(d.getItemId());
            if (d.getCategoryId() != null) catIds.add(d.getCategoryId());
        }
        Map<Long, OmArBridge.CustomerInfo> custs = custIds.isEmpty() ? Map.of() : arBridge.customerMap(custIds);
        Map<Long, Item> itemMap = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemMap.put(x.getId(), x));
        Map<Long, Category> catMap = new HashMap<>();
        if (!catIds.isEmpty()) categories.findAllById(catIds).forEach(x -> catMap.put(x.getId(), x));

        List<Map<String, Object>> out = new ArrayList<>();
        for (PriceDiscount d : all) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("code", d.getCode());
            m.put("name", d.getName());
            m.put("customerId", d.getCustomerId());
            m.put("customer", d.getCustomerId() == null ? null : Optional.ofNullable(custs.get(d.getCustomerId())).map(OmArBridge.CustomerInfo::name).orElse(null));
            m.put("itemId", d.getItemId());
            m.put("itemCode", d.getItemId() == null ? null : Optional.ofNullable(itemMap.get(d.getItemId())).map(Item::getCode).orElse(null));
            m.put("categoryId", d.getCategoryId());
            m.put("category", d.getCategoryId() == null ? null : Optional.ofNullable(catMap.get(d.getCategoryId())).map(Category::getDescription).orElse(null));
            m.put("percent", d.getPercent());
            m.put("effectiveFrom", d.getEffectiveFrom());
            m.put("effectiveTo", d.getEffectiveTo());
            m.put("isActive", d.isActive());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public PriceDiscount createDiscount(DiscountInput i) {
        String code = i.code().trim().toUpperCase(Locale.ROOT);
        if (discounts.findByCode(code).isPresent()) throw new DomainException("Discount code already exists.");
        PriceDiscount d = new PriceDiscount();
        d.setCode(code);
        applyDiscount(d, i);
        return discounts.save(d);
    }

    @Transactional
    public PriceDiscount updateDiscount(long id, DiscountInput i) {
        PriceDiscount d = discounts.findById(id).orElseThrow(() -> new DomainException("Discount not found."));
        applyDiscount(d, i);
        return discounts.save(d);
    }

    @Transactional
    public void deleteDiscount(long id) {
        discounts.deleteById(id);
    }

    private void applyDiscount(PriceDiscount d, DiscountInput i) {
        if (i.customerId() == null && i.itemId() == null && i.categoryId() == null) {
            throw new DomainException("Discount must target a customer, an item or a category.");
        }
        d.setName(i.name().trim());
        d.setCustomerId(i.customerId());
        d.setItemId(i.itemId());
        d.setCategoryId(i.categoryId());
        d.setPercent(i.percent());
        d.setEffectiveFrom(i.effectiveFrom() != null ? i.effectiveFrom() : LocalDate.now());
        d.setEffectiveTo(i.effectiveTo());
        d.setActive(i.isActive() == null || i.isActive());
    }

    public PriceQuote quote(long customerId, long itemId, long uomId, BigDecimal quantity, LocalDate date, Long priceListId) {
        LocalDate d = date != null ? date : LocalDate.now();
        OmArBridge.CustomerInfo cust = arBridge.findCustomer(customerId).orElse(null);

        List<Long> candidateListIds = new ArrayList<>();
        lists.findByCustomerIdAndIsActiveTrueOrderByIdAsc(customerId).stream()
                .filter(pl -> !pl.getEffectiveFrom().isAfter(d) && (pl.getEffectiveTo() == null || !pl.getEffectiveTo().isBefore(d)))
                .forEach(pl -> candidateListIds.add(pl.getId()));
        if (priceListId != null && !candidateListIds.contains(priceListId)) candidateListIds.add(priceListId);
        if (cust != null && cust.defaultPriceListId() != null && !candidateListIds.contains(cust.defaultPriceListId())) {
            candidateListIds.add(cust.defaultPriceListId());
        }

        BigDecimal listPrice = BigDecimal.ZERO;
        Long usedListId = null;
        String source = "None";

        for (Long plId : candidateListIds) {
            List<PriceListLine> matches = listLines.findByPriceListIdOrderByItemIdAscMinQuantityAscEffectiveFromAsc(plId).stream()
                    .filter(l -> l.getItemId() == itemId
                            && !l.getEffectiveFrom().isAfter(d)
                            && (l.getEffectiveTo() == null || !l.getEffectiveTo().isBefore(d)))
                    .toList();
            Optional<PriceListLine> exact = matches.stream()
                    .filter(l -> l.getUomId() == uomId && l.getMinQuantity().compareTo(quantity) <= 0)
                    .max(Comparator.comparing(PriceListLine::getMinQuantity));
            if (exact.isPresent()) {
                listPrice = exact.get().getUnitPrice();
                usedListId = plId;
                source = lists.findById(plId).map(PriceList::getCode).orElse("PriceList");
                break;
            }
            Optional<PriceListLine> otherUom = matches.stream()
                    .filter(l -> l.getMinQuantity().compareTo(BigDecimal.ZERO) == 0)
                    .findFirst();
            if (otherUom.isPresent()) {
                try {
                    BigDecimal rate = uomSvc.rate(uomId, otherUom.get().getUomId(), itemId);
                    listPrice = otherUom.get().getUnitPrice().multiply(rate).setScale(2, RoundingMode.HALF_UP);
                    usedListId = plId;
                    source = lists.findById(plId).map(PriceList::getCode).orElse("PriceList") + " (UOM conv)";
                    break;
                } catch (DomainException ignored) {}
            }
        }

        Set<Long> itemCategoryIds = new HashSet<>();
        itemCats.findByItemId(itemId).forEach(ic -> itemCategoryIds.add(ic.getCategoryId()));

        int bestRank = -1;
        BigDecimal bestPct = BigDecimal.ZERO;
        for (PriceDiscount disc : discounts.findByIsActiveTrue()) {
            if (disc.getEffectiveFrom().isAfter(d) || (disc.getEffectiveTo() != null && disc.getEffectiveTo().isBefore(d))) continue;
            if (disc.getCustomerId() != null && disc.getCustomerId() != customerId) continue;
            if (disc.getItemId() != null && disc.getItemId() != itemId) continue;
            if (disc.getCategoryId() != null && !itemCategoryIds.contains(disc.getCategoryId())) continue;

            int rank;
            if (disc.getCustomerId() != null && disc.getItemId() != null) rank = 5;
            else if (disc.getCustomerId() != null && disc.getCategoryId() != null) rank = 4;
            else if (disc.getCustomerId() != null) rank = 3;
            else if (disc.getItemId() != null) rank = 2;
            else rank = 1;

            if (rank > bestRank || (rank == bestRank && disc.getPercent().compareTo(bestPct) > 0)) {
                bestRank = rank;
                bestPct = disc.getPercent();
            }
        }

        BigDecimal unitPrice = listPrice.multiply(BigDecimal.ONE.subtract(bestPct.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)))
                .setScale(2, RoundingMode.HALF_UP);
        return new PriceQuote(listPrice, bestPct, unitPrice, usedListId, source);
    }
}
