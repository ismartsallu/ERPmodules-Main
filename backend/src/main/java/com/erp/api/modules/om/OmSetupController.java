package com.erp.api.modules.om;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/om")
public class OmSetupController {
    private final OrderTypeRepository orderTypes;

    public OmSetupController(OrderTypeRepository orderTypes) {
        this.orderTypes = orderTypes;
    }

    public record OrderTypeInput(String code, String name, OrderCategory category, Long defaultWarehouseId,
                                 Boolean reserveOnBooking, Boolean creditCheck, Boolean isActive) {}

    @GetMapping("/order-types")
    @RequirePermission(OmPerm.VIEW)
    public List<OrderType> listOrderTypes(@RequestParam(required = false) Boolean active) {
        return Boolean.TRUE.equals(active)
                ? orderTypes.findByIsActiveTrueOrderByCodeAsc()
                : orderTypes.findAllByOrderByCodeAsc();
    }

    @PostMapping("/order-types")
    @RequirePermission(OmPerm.SETUP)
    public ResponseEntity<OrderType> createOrderType(@RequestBody OrderTypeInput i) {
        String code = i.code().trim().toUpperCase(Locale.ROOT);
        if (orderTypes.findByCode(code).isPresent()) throw new DomainException("Order type code already exists.");
        OrderType t = new OrderType();
        t.setCode(code);
        t.setName(i.name().trim());
        t.setCategory(i.category() == null ? OrderCategory.Order : i.category());
        t.setDefaultWarehouseId(i.defaultWarehouseId());
        t.setReserveOnBooking(i.reserveOnBooking() == null || i.reserveOnBooking());
        t.setCreditCheck(i.creditCheck() == null || i.creditCheck());
        t.setActive(i.isActive() == null || i.isActive());
        orderTypes.save(t);
        return ResponseEntity.created(URI.create("/api/om/order-types/" + t.getId())).body(t);
    }

    @PutMapping("/order-types/{id}")
    @RequirePermission(OmPerm.SETUP)
    public OrderType updateOrderType(@PathVariable long id, @RequestBody OrderTypeInput i) {
        OrderType t = orderTypes.findById(id).orElseThrow(() -> new DomainException("Order type not found."));
        t.setName(i.name().trim());
        t.setDefaultWarehouseId(i.defaultWarehouseId());
        if (i.reserveOnBooking() != null) t.setReserveOnBooking(i.reserveOnBooking());
        if (i.creditCheck() != null) t.setCreditCheck(i.creditCheck());
        if (i.isActive() != null) t.setActive(i.isActive());
        return orderTypes.save(t);
    }
}
