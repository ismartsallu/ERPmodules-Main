package com.erp.api.modules.om;

import com.erp.api.security.RequirePermission;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/om")
public class OmPricingController {
    private final OmPricingService svc;

    public OmPricingController(OmPricingService svc) {
        this.svc = svc;
    }

    @GetMapping("/price-lists")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> listPriceLists(@RequestParam(required = false) Boolean active) {
        return svc.listPriceLists(active);
    }

    @PostMapping("/price-lists")
    @RequirePermission(OmPerm.PRICE_LIST)
    public ResponseEntity<PriceList> createPriceList(@RequestBody OmPricingService.PriceListInput i) {
        PriceList p = svc.createPriceList(i);
        return ResponseEntity.created(URI.create("/api/om/price-lists/" + p.getId())).body(p);
    }

    @GetMapping("/price-lists/{id}")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> detailPriceList(@PathVariable long id) { return svc.detailPriceList(id); }

    @PutMapping("/price-lists/{id}")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> updatePriceList(@PathVariable long id, @RequestBody OmPricingService.PriceListInput i) {
        return svc.updatePriceList(id, i);
    }

    @PostMapping("/price-lists/{id}/activate")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> activate(@PathVariable long id) { return svc.setPriceListActive(id, true); }

    @PostMapping("/price-lists/{id}/deactivate")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> deactivate(@PathVariable long id) { return svc.setPriceListActive(id, false); }

    @PostMapping("/price-lists/{id}/lines")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> addLine(@PathVariable long id, @RequestBody OmPricingService.PriceListLineInput i) {
        return svc.addLine(id, i);
    }

    @PutMapping("/price-lists/{id}/lines/{lineId}")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> updateLine(@PathVariable long id, @PathVariable long lineId, @RequestBody OmPricingService.PriceListLineInput i) {
        return svc.updateLine(id, lineId, i);
    }

    @PostMapping("/price-lists/{id}/lines/{lineId}/end-date")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> endDateLine(@PathVariable long id, @PathVariable long lineId, @RequestBody OmPricingService.EndDateInput i) {
        return svc.endDateLine(id, lineId, i.effectiveTo());
    }

    @PostMapping("/price-lists/{id}/copy")
    @RequirePermission(OmPerm.PRICE_LIST)
    public Map<String, Object> copyPriceList(@PathVariable long id, @RequestBody OmPricingService.CopyInput i) {
        return svc.copyPriceList(id, i);
    }

    @GetMapping("/discounts")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> listDiscounts() { return svc.listDiscounts(); }

    @PostMapping("/discounts")
    @RequirePermission(OmPerm.PRICE_LIST)
    public PriceDiscount createDiscount(@RequestBody OmPricingService.DiscountInput i) { return svc.createDiscount(i); }

    @PutMapping("/discounts/{id}")
    @RequirePermission(OmPerm.PRICE_LIST)
    public PriceDiscount updateDiscount(@PathVariable long id, @RequestBody OmPricingService.DiscountInput i) {
        return svc.updateDiscount(id, i);
    }

    @DeleteMapping("/discounts/{id}")
    @RequirePermission(OmPerm.PRICE_LIST)
    public ResponseEntity<Void> deleteDiscount(@PathVariable long id) {
        svc.deleteDiscount(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/pricing/quote")
    @RequirePermission(OmPerm.VIEW)
    public OmPricingService.PriceQuote quote(
            @RequestParam long customerId, @RequestParam long itemId, @RequestParam long uomId,
            @RequestParam BigDecimal quantity, @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) Long priceListId
    ) {
        return svc.quote(customerId, itemId, uomId, quantity, date, priceListId);
    }
}
