package com.erp.api.modules.po;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/po")
public class SupplierController {
    private final SupplierService svc;
    private final PaymentTermRepository terms;

    public SupplierController(SupplierService svc, PaymentTermRepository terms) {
        this.svc = svc;
        this.terms = terms;
    }

    public record PaymentTermInput(String code, String name, int dueDays, BigDecimal discountPercent, Integer discountDays, Boolean isActive) {}
    public record ReasonInput(String reason) {}

    @GetMapping("/payment-terms")
    @RequirePermission(PoPerm.VIEW)
    public List<PaymentTerm> listTerms() {
        return terms.findAllByOrderByCodeAsc();
    }

    @PostMapping("/payment-terms")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public ResponseEntity<PaymentTerm> createTerm(@RequestBody PaymentTermInput i) {
        String code = i.code().trim().toUpperCase(Locale.ROOT);
        if (terms.findByCode(code).isPresent()) throw new DomainException("Payment term code " + code + " already exists.");
        PaymentTerm t = new PaymentTerm();
        t.setCode(code);
        t.setName(i.name().trim());
        t.setDueDays(i.dueDays());
        t.setDiscountPercent(i.discountPercent());
        t.setDiscountDays(i.discountDays());
        t.setActive(i.isActive() == null || i.isActive());
        terms.save(t);
        return ResponseEntity.created(URI.create("/api/po/payment-terms/" + t.getId())).body(t);
    }

    @PutMapping("/payment-terms/{id}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public PaymentTerm updateTerm(@PathVariable long id, @RequestBody PaymentTermInput i) {
        PaymentTerm t = terms.findById(id).orElseThrow(() -> new DomainException("Payment term not found."));
        t.setName(i.name().trim());
        t.setDueDays(i.dueDays());
        t.setDiscountPercent(i.discountPercent());
        t.setDiscountDays(i.discountDays());
        if (i.isActive() != null) t.setActive(i.isActive());
        return terms.save(t);
    }

    @GetMapping("/suppliers")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> listSuppliers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) SupplierStatus status,
            @RequestParam(required = false) SupplierType type,
            @RequestParam(required = false) Boolean onHold,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) Integer take
    ) {
        int sz = pageSize != null ? pageSize : (take != null ? take : 20);
        return svc.list(q, status, type, onHold, page, sz);
    }

    @GetMapping("/suppliers/duplicates")
    @RequirePermission(PoPerm.VIEW)
    public List<Map<String, Object>> duplicates(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String vatNumber,
            @RequestParam(required = false) String crNumber,
            @RequestParam(required = false) Long excludeId
    ) {
        return svc.duplicates(name, vatNumber, crNumber, excludeId);
    }

    @GetMapping("/suppliers/{id}")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) {
        return svc.detail(id);
    }

    @PostMapping("/suppliers")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public ResponseEntity<Supplier> createSupplier(@RequestBody SupplierService.SupplierInput i) {
        Supplier s = svc.create(i);
        return ResponseEntity.created(URI.create("/api/po/suppliers/" + s.getId())).body(s);
    }

    @PutMapping("/suppliers/{id}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier updateSupplier(@PathVariable long id, @RequestBody SupplierService.SupplierInput i) {
        return svc.update(id, i);
    }

    @PostMapping("/suppliers/{id}/submit")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier submit(@PathVariable long id) { return svc.submit(id); }

    @PostMapping("/suppliers/{id}/blacklist")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier blacklist(@PathVariable long id, @RequestBody ReasonInput i) { return svc.blacklist(id, i.reason()); }

    @PostMapping("/suppliers/{id}/deactivate")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier deactivate(@PathVariable long id) { return svc.deactivate(id); }

    @PostMapping("/suppliers/{id}/reactivate")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier reactivate(@PathVariable long id) { return svc.reactivate(id); }

    @PostMapping("/suppliers/{id}/hold")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier hold(@PathVariable long id, @RequestBody ReasonInput i) { return svc.hold(id, i.reason()); }

    @PostMapping("/suppliers/{id}/release")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Supplier releaseHold(@PathVariable long id) { return svc.releaseHold(id); }

    @GetMapping("/suppliers/{id}/change-requests")
    @RequirePermission(PoPerm.VIEW)
    public List<SupplierChangeRequest> changeRequests(@PathVariable long id, SupplierChangeRequestRepository repo) {
        return repo.findBySupplierIdOrderByIdDesc(id);
    }

    @PostMapping("/suppliers/{id}/sites")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public SupplierSite addSite(@PathVariable long id, @RequestBody SupplierService.SiteInput i) {
        return svc.addSite(id, i);
    }

    @PutMapping("/suppliers/{id}/sites/{siteId}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public SupplierSite updateSite(@PathVariable long id, @PathVariable long siteId, @RequestBody SupplierService.SiteInput i) {
        return svc.updateSite(id, siteId, i);
    }

    @PostMapping("/suppliers/{id}/contacts")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public SupplierContact addContact(@PathVariable long id, @RequestBody SupplierService.ContactInput i) {
        return svc.addContact(id, i);
    }

    @PutMapping("/suppliers/{id}/contacts/{contactId}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public SupplierContact updateContact(@PathVariable long id, @PathVariable long contactId, @RequestBody SupplierService.ContactInput i) {
        return svc.updateContact(id, contactId, i);
    }

    @PostMapping("/suppliers/{id}/bank-accounts")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public SupplierBankAccount addBank(@PathVariable long id, @RequestBody SupplierService.BankAccountInput i) {
        return svc.addBankAccount(id, i);
    }

    @DeleteMapping("/suppliers/{id}/bank-accounts/{bankId}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public ResponseEntity<Void> deactivateBank(@PathVariable long id, @PathVariable long bankId) {
        svc.deactivateBankAccount(id, bankId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/suppliers/{id}/bank-accounts/{bankId}/reveal")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public Map<String, Object> revealBank(@PathVariable long id, @PathVariable long bankId) {
        return svc.revealBankAccount(id, bankId);
    }

    @GetMapping("/asl")
    @RequirePermission(PoPerm.VIEW)
    public List<ApprovedSupplierItem> listAsl(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) Long categoryId
    ) {
        return svc.listAsl(supplierId, itemId, categoryId);
    }

    @PostMapping("/asl")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public ApprovedSupplierItem addAsl(@RequestBody SupplierService.AslInput i) { return svc.addAsl(i); }

    @PutMapping("/asl/{id}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public ApprovedSupplierItem updateAsl(@PathVariable long id, @RequestBody SupplierService.AslInput i) {
        return svc.updateAsl(id, i);
    }

    @DeleteMapping("/asl/{id}")
    @RequirePermission(PoPerm.SUPPLIER_MANAGE)
    public ResponseEntity<Void> deleteAsl(@PathVariable long id) {
        svc.deleteAsl(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/suppliers/{id}/performance")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> performance(
            @PathVariable long id,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return svc.performance(id, from, to);
    }
}
