package com.erp.api.modules.ar;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/ar")
public class CustomerController {
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final CustomerContactRepository contacts;
    private final CustomerService svc;
    private final ArOpenService openSvc;
    private final StatementsService statements;
    private final DunningService dunning;
    private final CollectionService collections;

    public CustomerController(
            CustomerRepository customers,
            CustomerSiteRepository sites,
            CustomerContactRepository contacts,
            CustomerService svc,
            ArOpenService openSvc,
            StatementsService statements,
            DunningService dunning,
            CollectionService collections
    ) {
        this.customers = customers;
        this.sites = sites;
        this.contacts = contacts;
        this.svc = svc;
        this.openSvc = openSvc;
        this.statements = statements;
        this.dunning = dunning;
        this.collections = collections;
    }

    @GetMapping("/customers")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> listCustomers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String customerClass,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int pageSize
    ) {
        CustomerType tpFilter = null;
        if (type != null && !type.isBlank()) try { tpFilter = CustomerType.valueOf(type.trim()); } catch (IllegalArgumentException ignored) {}
        final CustomerType ft = tpFilter;
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        List<Customer> filtered = customers.findAllByOrderByNumberAsc().stream()
                .filter(c -> customerClass == null || customerClass.isBlank() || Objects.equals(c.getCustomerClass(), customerClass))
                .filter(c -> ft == null || c.getType() == ft)
                .filter(c -> active == null || c.isActive() == active)
                .filter(c -> needle.isEmpty()
                        || c.getName().toLowerCase(Locale.ROOT).contains(needle)
                        || c.getNumber().toLowerCase(Locale.ROOT).contains(needle)
                        || (c.getVatNumber() != null && c.getVatNumber().toLowerCase(Locale.ROOT).startsWith(needle)))
                .toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int fromIdx = Math.min((pg - 1) * ps, filtered.size());
        int toIdx = Math.min(fromIdx + ps, filtered.size());
        return Map.of("total", filtered.size(), "rows", filtered.subList(fromIdx, toIdx));
    }

    @GetMapping("/customers/options")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> customerOptions(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "50") int take
    ) {
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        int limit = Math.max(1, Math.min(200, take));
        return customers.findByIsActiveTrueOrderByNameAsc().stream()
                .filter(c -> needle.isEmpty()
                        || c.getName().toLowerCase(Locale.ROOT).contains(needle)
                        || c.getNumber().toLowerCase(Locale.ROOT).contains(needle))
                .limit(limit)
                .map(c -> Map.<String, Object>of("id", c.getId(), "number", c.getNumber(), "name", c.getName()))
                .toList();
    }

    @GetMapping("/customer-lookup")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> customerLookup(@RequestParam(required = false) String q) {
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return customers.findByIsActiveTrueOrderByNameAsc().stream()
                .filter(c -> needle.isEmpty()
                        || c.getName().toLowerCase(Locale.ROOT).contains(needle)
                        || c.getNumber().toLowerCase(Locale.ROOT).contains(needle))
                .limit(20)
                .map(c -> Map.<String, Object>of(
                        "id", c.getId(),
                        "number", c.getNumber(),
                        "name", c.getName(),
                        "label", c.getNumber() + " " + c.getName()
                ))
                .toList();
    }

    @GetMapping("/customers/{id}/sites/options")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> siteOptions(@PathVariable long id, @RequestParam(required = false) Long ouId) {
        return sites.findByCustomerIdAndIsActiveTrueOrderByCodeAsc(id).stream()
                .filter(s -> ouId == null || s.getOperatingUnitId() == ouId)
                .map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", s.getId());
                    m.put("code", s.getCode());
                    m.put("name", s.getName());
                    m.put("city", s.getCity());
                    m.put("isBillTo", s.isBillTo());
                    m.put("isShipTo", s.isShipTo());
                    m.put("isPrimary", s.isPrimary());
                    m.put("ouId", s.getOperatingUnitId());
                    return m;
                }).toList();
    }

    @GetMapping("/customers/{id}")
    @RequirePermission(ArPerm.VIEW)
    public ResponseEntity<Map<String, Object>> detail(@PathVariable long id) {
        Customer cu = customers.findById(id).orElse(null);
        if (cu == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        return ResponseEntity.ok(Map.of(
                "customer", cu,
                "sites", sites.findByCustomerIdOrderByCodeAsc(id),
                "contacts", contacts.findByCustomerIdOrderByIdAsc(id)
        ));
    }

    @PostMapping("/customers")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public ResponseEntity<Customer> create(@RequestBody CustomerService.CustomerInput i) {
        Customer c = svc.create(i);
        return ResponseEntity.created(URI.create("/api/ar/customers/" + c.getId())).body(c);
    }

    @PutMapping("/customers/{id}")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public Customer update(@PathVariable long id, @RequestBody CustomerService.CustomerInput i) {
        return svc.update(id, i);
    }

    @PostMapping("/customers/{id}/deactivate")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public Customer deactivate(@PathVariable long id) {
        return svc.setActive(id, false);
    }

    @PostMapping("/customers/{id}/reactivate")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public Customer reactivate(@PathVariable long id) {
        return svc.setActive(id, true);
    }

    @PostMapping("/customers/{id}/sites")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public ResponseEntity<CustomerSite> createSite(@PathVariable long id, @RequestBody CustomerService.CustomerSiteInput i) {
        CustomerSite s = svc.saveSite(id, i, null);
        return ResponseEntity.created(URI.create("/api/ar/customers/" + id + "/sites/" + s.getId())).body(s);
    }

    @PutMapping("/customers/{id}/sites/{siteId}")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public CustomerSite updateSite(@PathVariable long id, @PathVariable long siteId,
                                   @RequestBody CustomerService.CustomerSiteInput i) {
        return svc.saveSite(id, i, siteId);
    }

    @PostMapping("/customers/{id}/sites/{siteId}/deactivate")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public CustomerSite deactivateSite(@PathVariable long id, @PathVariable long siteId) {
        return svc.deactivateSite(id, siteId);
    }

    @PostMapping("/customers/{id}/contacts")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public ResponseEntity<CustomerContact> createContact(@PathVariable long id,
                                                         @RequestBody CustomerService.CustomerContactInput i) {
        CustomerContact c = svc.saveContact(id, i, null);
        return ResponseEntity.created(URI.create("/api/ar/customers/" + id + "/contacts/" + c.getId())).body(c);
    }

    @PutMapping("/customers/{id}/contacts/{contactId}")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public CustomerContact updateContact(@PathVariable long id, @PathVariable long contactId,
                                         @RequestBody CustomerService.CustomerContactInput i) {
        return svc.saveContact(id, i, contactId);
    }

    @PostMapping("/customers/{id}/contacts/{contactId}/deactivate")
    @RequirePermission(ArPerm.CUSTOMER_MANAGE)
    public CustomerContact deactivateContact(@PathVariable long id, @PathVariable long contactId) {
        return svc.deactivateContact(id, contactId);
    }

    @GetMapping("/customers/{id}/account")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> account(@PathVariable long id, @RequestParam(required = false) Long ouId) {
        return openSvc.customerAccount(id, ouId);
    }

    @GetMapping("/customers/{id}/statement")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> statement(@PathVariable long id,
                                         @RequestParam LocalDate from,
                                         @RequestParam LocalDate to,
                                         @RequestParam(required = false) Long ouId) {
        return statements.json(id, from, to, ouId);
    }

    @GetMapping("/customers/{id}/statement.pdf")
    @RequirePermission(ArPerm.VIEW)
    public ResponseEntity<byte[]> statementPdf(@PathVariable long id,
                                               @RequestParam LocalDate from,
                                               @RequestParam LocalDate to,
                                               @RequestParam(required = false) Long ouId) {
        StatementsService.PdfFile pf = statements.pdf(id, from, to, ouId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pf.fileName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pf.bytes());
    }

    @PostMapping("/statements/send")
    @RequirePermission(ArPerm.COLLECTIONS)
    public Map<String, Object> sendStatements(@RequestBody StatementsService.SendStatementsInput i) {
        return statements.send(i);
    }

    @GetMapping("/customers/{id}/dunning-history")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> dunningHistory(@PathVariable long id) {
        return dunning.customerHistory(id);
    }

    @PutMapping("/customers/{id}/collector")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ResponseEntity<Void> setCollector(@PathVariable long id, @RequestBody CollectionService.CollectorInput i) {
        collections.setCollector(id, i.collectorUserId());
        return ResponseEntity.ok().build();
    }
}
