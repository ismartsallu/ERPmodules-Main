package com.erp.api.modules.inv;

import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvCategoryController {
    private final CategorySetRepository setRepo;
    private final CategoryRepository catRepo;
    private final CategoryAccountRepository acctRepo;
    private final ItemStatusRepository statusRepo;
    private final InventoryOrgRepository orgRepo;
    private final LedgerRepository ledgerRepo;
    private final CodeCombinationRepository ccRepo;
    private final AccessService access;

    public InvCategoryController(CategorySetRepository setRepo, CategoryRepository catRepo, CategoryAccountRepository acctRepo,
                                 ItemStatusRepository statusRepo, InventoryOrgRepository orgRepo, LedgerRepository ledgerRepo,
                                 CodeCombinationRepository ccRepo, AccessService access) {
        this.setRepo = setRepo;
        this.catRepo = catRepo;
        this.acctRepo = acctRepo;
        this.statusRepo = statusRepo;
        this.orgRepo = orgRepo;
        this.ledgerRepo = ledgerRepo;
        this.ccRepo = ccRepo;
        this.access = access;
    }

    public record CategorySetInput(@NotBlank @Size(max = 30) String code,
                                   @NotBlank @Size(max = 100) String name,
                                   boolean isMandatory) {}

    public record CategoryInput(@NotBlank @Size(max = 60) String code,
                                @NotBlank @Size(max = 150) String description,
                                Boolean isActive) {
        boolean effectiveActive() { return isActive == null || isActive; }
    }

    public record CategoryAccountInput(long orgId, Long inventoryAccountId, Long expenseAccountId, Long cogsAccountId) {}

    public record ItemStatusInput(@NotBlank @Size(max = 20) String code,
                                  @NotBlank @Size(max = 100) String name,
                                  Boolean purchasable, Boolean stockable, Boolean transactable, Boolean customerOrderable, Boolean isActive) {}

    @GetMapping("/category-sets")
    @RequirePermission(InvPerm.VIEW)
    public List<CategorySet> listSets() {
        return setRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/category-sets")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<CategorySet> createSet(@Valid @RequestBody CategorySetInput i) {
        CategorySet s = new CategorySet();
        s.setCode(i.code());
        s.setName(i.name());
        s.setMandatory(i.isMandatory());
        setRepo.save(s);
        return ResponseEntity.created(URI.create("/api/inv/category-sets/" + s.getId())).body(s);
    }

    @PutMapping("/category-sets/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public CategorySet updateSet(@PathVariable long id, @Valid @RequestBody CategorySetInput i) {
        CategorySet s = setRepo.findById(id).orElseThrow(NotFoundException::new);
        s.setCode(i.code());
        s.setName(i.name());
        s.setMandatory(i.isMandatory());
        return setRepo.save(s);
    }

    @GetMapping("/category-sets/{id}/categories")
    @RequirePermission(InvPerm.VIEW)
    public List<Category> listCategories(@PathVariable long id) {
        return catRepo.findByCategorySetIdOrderByCodeAsc(id);
    }

    @PostMapping("/category-sets/{id}/categories")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<Category> createCategory(@PathVariable long id, @Valid @RequestBody CategoryInput i) {
        if (!setRepo.existsById(id)) throw new NotFoundException();
        Category c = new Category();
        c.setCategorySetId(id);
        c.setCode(i.code());
        c.setDescription(i.description());
        c.setActive(i.effectiveActive());
        catRepo.save(c);
        return ResponseEntity.created(URI.create("/api/inv/category-sets/" + id + "/categories/" + c.getId())).body(c);
    }

    @PutMapping("/categories/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public Category updateCategory(@PathVariable long id, @Valid @RequestBody CategoryInput i) {
        Category c = catRepo.findById(id).orElseThrow(NotFoundException::new);
        c.setCode(i.code());
        c.setDescription(i.description());
        c.setActive(i.effectiveActive());
        return catRepo.save(c);
    }

    @GetMapping("/categories/{id}/accounts")
    @RequirePermission(InvPerm.VIEW)
    public List<CategoryAccount> listCategoryAccounts(@PathVariable long id) {
        return acctRepo.findByCategoryIdOrderByOrgIdAsc(id);
    }

    @PutMapping("/categories/{id}/accounts")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public CategoryAccount putCategoryAccounts(@PathVariable long id, @Valid @RequestBody CategoryAccountInput i) {
        if (!catRepo.existsById(id)) throw new DomainException("Category not found.");
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, i.orgId());
        InventoryOrg org = orgRepo.findById(i.orgId()).orElseThrow(() -> new DomainException("Inventory org not found."));
        Long coaId = ledgerRepo.findById(org.getLedgerId()).map(Ledger::getCoaId).orElse(null);
        checkAccounts(coaId, i.inventoryAccountId(), i.expenseAccountId(), i.cogsAccountId());
        CategoryAccount row = acctRepo.findByCategoryIdAndOrgId(id, i.orgId()).orElseGet(() -> {
            CategoryAccount a = new CategoryAccount();
            a.setCategoryId(id);
            a.setOrgId(i.orgId());
            return a;
        });
        row.setInventoryAccountId(i.inventoryAccountId());
        row.setExpenseAccountId(i.expenseAccountId());
        row.setCogsAccountId(i.cogsAccountId());
        return acctRepo.save(row);
    }

    private void checkAccounts(Long coaId, Long... ids) {
        Set<Long> set = new HashSet<>();
        for (Long x : ids) if (x != null) set.add(x);
        if (set.isEmpty()) return;
        if (coaId == null) throw new DomainException("The ledger has no chart of accounts, so accounts cannot be assigned.");
        long valid = ccRepo.findByIdIn(set).stream()
                .filter(c -> c.getCoaId() == coaId && c.isEnabled()).count();
        if (valid != set.size()) throw new DomainException("Accounts must be enabled account combinations of the ledger's chart of accounts.");
    }

    @PostMapping("/category-sets/seed")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public Map<String, Object> seedCategorySets() {
        record SeedSet(String code, String name, boolean mandatory) {}
        List<SeedSet> defs = List.of(
                new SeedSet("INV", "Inventory Valuation", true),
                new SeedSet("PO", "Purchasing", false),
                new SeedSet("SALES", "Sales", false)
        );
        Set<String> existing = new HashSet<>();
        setRepo.findAll().forEach(s -> existing.add(s.getCode()));
        int inserted = 0;
        for (SeedSet s : defs) {
            if (!existing.contains(s.code())) {
                CategorySet e = new CategorySet();
                e.setCode(s.code());
                e.setName(s.name());
                e.setMandatory(s.mandatory());
                setRepo.save(e);
                inserted++;
            }
        }
        return Map.of("inserted", inserted);
    }

    @GetMapping("/item-statuses")
    @RequirePermission(InvPerm.VIEW)
    public List<ItemStatus> listStatuses() {
        return statusRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/item-statuses")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<ItemStatus> createStatus(@Valid @RequestBody ItemStatusInput i) {
        ItemStatus s = new ItemStatus();
        applyStatus(i, s);
        statusRepo.save(s);
        return ResponseEntity.created(URI.create("/api/inv/item-statuses/" + s.getId())).body(s);
    }

    @PutMapping("/item-statuses/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ItemStatus updateStatus(@PathVariable long id, @Valid @RequestBody ItemStatusInput i) {
        ItemStatus s = statusRepo.findById(id).orElseThrow(NotFoundException::new);
        applyStatus(i, s);
        return statusRepo.save(s);
    }

    @PostMapping("/item-statuses/seed")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public Map<String, Object> seedStatuses() {
        record SeedStatus(String code, String name, boolean purch, boolean stock, boolean tx, boolean co) {}
        List<SeedStatus> defs = List.of(
                new SeedStatus("ACTIVE", "Active", true, true, true, true),
                new SeedStatus("PHASE_OUT", "Phase Out", false, true, true, true),
                new SeedStatus("HOLD", "On Hold", false, true, false, false),
                new SeedStatus("OBSOLETE", "Obsolete", false, false, false, false)
        );
        Set<String> have = new HashSet<>();
        statusRepo.findAll().forEach(s -> have.add(s.getCode()));
        int inserted = 0;
        for (SeedStatus s : defs) {
            if (!have.contains(s.code())) {
                ItemStatus e = new ItemStatus();
                e.setCode(s.code());
                e.setName(s.name());
                e.setPurchasable(s.purch());
                e.setStockable(s.stock());
                e.setTransactable(s.tx());
                e.setCustomerOrderable(s.co());
                e.setActive(true);
                statusRepo.save(e);
                inserted++;
            }
        }
        return Map.of("inserted", inserted);
    }

    private static void applyStatus(ItemStatusInput i, ItemStatus s) {
        s.setCode(i.code());
        s.setName(i.name());
        s.setPurchasable(i.purchasable() == null || i.purchasable());
        s.setStockable(i.stockable() == null || i.stockable());
        s.setTransactable(i.transactable() == null || i.transactable());
        s.setCustomerOrderable(i.customerOrderable() == null || i.customerOrderable());
        s.setActive(i.isActive() == null || i.isActive());
    }
}
