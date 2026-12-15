package com.erp.api.modules.inv;

import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvSetupController {
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ShippingNetworkRepository networkRepo;
    private final TransactionTypeRepository txnTypeRepo;
    private final TransactionReasonRepository reasonRepo;
    private final PickingRuleRepository ruleRepo;
    private final InventoryOrgParameterRepository paramRepo;
    private final OperatingUnitRepository ouRepo;
    private final LedgerRepository ledgerRepo;
    private final LocationRepository locationRepo;
    private final FiscalCalendarRepository calendarRepo;
    private final CodeCombinationRepository ccRepo;
    private final AccessService access;

    public InvSetupController(
            InventoryOrgRepository orgRepo, SubInventoryRepository subRepo, LocatorRepository locatorRepo,
            ShippingNetworkRepository networkRepo, TransactionTypeRepository txnTypeRepo,
            TransactionReasonRepository reasonRepo, PickingRuleRepository ruleRepo,
            InventoryOrgParameterRepository paramRepo, OperatingUnitRepository ouRepo,
            LedgerRepository ledgerRepo, LocationRepository locationRepo,
            FiscalCalendarRepository calendarRepo, CodeCombinationRepository ccRepo, AccessService access) {
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.networkRepo = networkRepo;
        this.txnTypeRepo = txnTypeRepo;
        this.reasonRepo = reasonRepo;
        this.ruleRepo = ruleRepo;
        this.paramRepo = paramRepo;
        this.ouRepo = ouRepo;
        this.ledgerRepo = ledgerRepo;
        this.locationRepo = locationRepo;
        this.calendarRepo = calendarRepo;
        this.ccRepo = ccRepo;
        this.access = access;
    }

    public record InvOrgInput(
            @NotBlank @Size(max = 10) String code, @NotBlank @Size(max = 150) String name,
            long legalEntityId, long operatingUnitId, long ledgerId, Long locationId,
            boolean isItemMaster, @Size(max = 30) String costGroup, boolean allowNegativeStock,
            Long inventoryAccountId, Long receivingAccountId, Long cogsAccountId,
            Long adjustmentAccountId, Long inTransitAccountId, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record SubInventoryInput(
            @NotBlank @Size(max = 10) String code, @NotBlank @Size(max = 100) String name,
            @NotNull SubInventoryType type, boolean isTemporary, Boolean quantityTracked,
            Boolean assetInventory, LocatorControl locatorControl, Long inventoryAccountId, Boolean isActive) {
        boolean qtyTracked() { return quantityTracked == null || quantityTracked; }
        boolean assetInv() { return assetInventory == null || assetInventory; }
        LocatorControl locCtrl() { return locatorControl == null ? LocatorControl.None : locatorControl; }
        boolean active() { return isActive == null || isActive; }
    }

    public record LocatorInput(@NotBlank @Size(max = 40) String code, @Size(max = 150) String description, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record ShippingNetworkInput(
            long fromOrgId, long toOrgId, @NotNull ShippingTransferType transferType,
            @NotNull ShippingFob fob, Long inTransitAccountId,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal transferChargePercent,
            @Min(0) @Max(365) int intransitLeadDays, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record TransactionTypeInput(
            @NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name,
            @NotNull TxnAction action,
            @Pattern(regexp = "^(INVENTORY|PO|SO|MOVE_ORDER|PHYSICAL)$") String sourceType,
            Boolean isActive, Long distributionAccountId) {
        String source() { return sourceType == null ? "INVENTORY" : sourceType; }
        boolean active() { return isActive == null || isActive; }
    }

    public record TransactionReasonInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record PickingRuleInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name,
                                   @NotNull PickingMethod method, @NotNull LocatorSortOrder locatorOrder, Boolean isActive) {
        boolean active() { return isActive == null || isActive; }
    }

    public record OrgParametersInput(Long defaultPickingRuleId, @Size(max = 20) String lotNumberPrefix,
                                     @Size(max = 20) String serialNumberPrefix,
                                     @NotNull LotUniqueness lotUniqueness, Long inventoryCalendarId) {}

    record SystemTxnSeed(String code, String name, TxnAction action, String source) {}
    private static final List<SystemTxnSeed> SYSTEM_TYPES = List.of(
            new SystemTxnSeed("MISC_RECEIPT", "Miscellaneous receipt", TxnAction.Receipt, "INVENTORY"),
            new SystemTxnSeed("MISC_ISSUE", "Miscellaneous issue", TxnAction.Issue, "INVENTORY"),
            new SystemTxnSeed("SUBINV_TRANSFER", "Sub-inventory transfer", TxnAction.SubInventoryTransfer, "INVENTORY"),
            new SystemTxnSeed("INTERORG_SHIP", "Inter-organisation transfer shipment", TxnAction.OrgTransferShip, "INVENTORY"),
            new SystemTxnSeed("INTERORG_RECEIPT", "Inter-organisation transfer receipt", TxnAction.OrgTransferReceive, "INVENTORY"),
            new SystemTxnSeed("DIRECT_ORG_TRANSFER", "Direct organisation transfer", TxnAction.DirectOrgTransfer, "INVENTORY"),
            new SystemTxnSeed("PO_RECEIPT", "Receipt against purchase order", TxnAction.Receipt, "PO"),
            new SystemTxnSeed("RETURN_TO_VENDOR", "Return to supplier", TxnAction.Issue, "PO"),
            new SystemTxnSeed("SO_ISSUE", "Issue against sales order", TxnAction.Issue, "SO"),
            new SystemTxnSeed("RMA_RECEIPT", "Customer return receipt (RMA)", TxnAction.Receipt, "SO"),
            new SystemTxnSeed("MOVE_ORDER_ISSUE", "Move order issue", TxnAction.Issue, "MOVE_ORDER"),
            new SystemTxnSeed("MOVE_ORDER_TRANSFER", "Move order transfer", TxnAction.SubInventoryTransfer, "MOVE_ORDER"),
            new SystemTxnSeed("CYCLE_COUNT_ADJ", "Cycle count adjustment", TxnAction.Adjustment, "PHYSICAL"),
            new SystemTxnSeed("PHYSICAL_INV_ADJ", "Physical inventory adjustment", TxnAction.Adjustment, "PHYSICAL"),
            new SystemTxnSeed("AVG_COST_UPDATE", "Average cost update", TxnAction.CostUpdate, "INVENTORY")
    );

    @Transactional
    public Map<String, Object> seedTransactionTypes() {
        Set<String> existing = new HashSet<>();
        txnTypeRepo.findAll().forEach(t -> existing.add(t.getCode()));
        List<String> addedCodes = new ArrayList<>();
        for (SystemTxnSeed s : SYSTEM_TYPES) {
            if (!existing.contains(s.code())) {
                TransactionType t = new TransactionType();
                t.setCode(s.code());
                t.setName(s.name());
                t.setAction(s.action());
                t.setSourceType(s.source());
                t.setSystem(true);
                txnTypeRepo.save(t);
                addedCodes.add(s.code());
            }
        }
        return Map.of("inserted", addedCodes.size(), "codes", addedCodes);
    }

    // ---- inventory orgs ----

    @GetMapping("/orgs")
    @RequirePermission(InvPerm.VIEW)
    public List<InventoryOrg> listOrgs(@RequestParam(required = false) Long legalEntityId) {
        return legalEntityId == null ? orgRepo.findAllByOrderByCodeAsc() : orgRepo.findByLegalEntityIdOrderByCodeAsc(legalEntityId);
    }

    @GetMapping("/orgs/{id}")
    @RequirePermission(InvPerm.VIEW)
    public InventoryOrg getOrg(@PathVariable long id) {
        return orgRepo.findById(id).orElseThrow(NotFoundException::new);
    }

    @PostMapping("/orgs")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<InventoryOrg> createOrg(@Valid @RequestBody InvOrgInput i) {
        checkOrg(i, null);
        InventoryOrg o = new InventoryOrg();
        applyOrg(i, o);
        orgRepo.save(o);
        return ResponseEntity.created(URI.create("/api/inv/orgs/" + o.getId())).body(o);
    }

    @PutMapping("/orgs/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public InventoryOrg updateOrg(@PathVariable long id, @Valid @RequestBody InvOrgInput i) {
        InventoryOrg o = orgRepo.findById(id).orElseThrow(NotFoundException::new);
        checkOrg(i, o);
        applyOrg(i, o);
        return orgRepo.save(o);
    }

    // ---- sub-inventories and locators ----

    @GetMapping("/orgs/{orgId}/sub-inventories")
    @RequirePermission(InvPerm.VIEW)
    public List<SubInventory> listSubInventories(@PathVariable long orgId) {
        return subRepo.findByOrgIdOrderByCodeAsc(orgId);
    }

    @PostMapping("/orgs/{orgId}/sub-inventories")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<SubInventory> createSubInventory(@PathVariable long orgId, @Valid @RequestBody SubInventoryInput i) {
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, orgId);
        InventoryOrg org = findOrg(orgId);
        ensureAccounts(coaOfOrg(org), i.inventoryAccountId());
        SubInventory s = new SubInventory();
        s.setOrgId(orgId);
        applySubInventory(i, s);
        subRepo.save(s);
        return ResponseEntity.created(URI.create("/api/inv/orgs/" + orgId + "/sub-inventories/" + s.getId())).body(s);
    }

    @PutMapping("/orgs/{orgId}/sub-inventories/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public SubInventory updateSubInventory(@PathVariable long orgId, @PathVariable long id, @Valid @RequestBody SubInventoryInput i) {
        SubInventory s = subRepo.findByIdAndOrgId(id, orgId).orElseThrow(NotFoundException::new);
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, orgId);
        InventoryOrg org = findOrg(orgId);
        ensureAccounts(coaOfOrg(org), i.inventoryAccountId());
        if (i.locCtrl() == LocatorControl.None && s.getLocatorControl() != LocatorControl.None
                && locatorRepo.existsBySubInventoryIdAndIsActiveTrue(id)) {
            throw new DomainException("Deactivate the sub-inventory's locators before setting locator control to None.");
        }
        applySubInventory(i, s);
        return subRepo.save(s);
    }

    @GetMapping("/sub-inventories/{id}/locators")
    @RequirePermission(InvPerm.VIEW)
    public List<Locator> listLocators(@PathVariable long id) {
        return locatorRepo.findBySubInventoryIdOrderByCodeAsc(id);
    }

    @PostMapping("/sub-inventories/{id}/locators")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<Locator> createLocator(@PathVariable long id, @Valid @RequestBody LocatorInput i) {
        SubInventory s = findSub(id);
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, s.getOrgId());
        if (s.getLocatorControl() == LocatorControl.None) {
            throw new DomainException("Locators are not allowed: the sub-inventory has locator control None.");
        }
        Locator l = new Locator();
        l.setOrgId(s.getOrgId());
        l.setSubInventoryId(id);
        applyLocator(i, l);
        locatorRepo.save(l);
        return ResponseEntity.created(URI.create("/api/inv/sub-inventories/" + id + "/locators/" + l.getId())).body(l);
    }

    @PutMapping("/sub-inventories/{id}/locators/{locatorId}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public Locator updateLocator(@PathVariable long id, @PathVariable long locatorId, @Valid @RequestBody LocatorInput i) {
        Locator l = locatorRepo.findByIdAndSubInventoryId(locatorId, id).orElseThrow(NotFoundException::new);
        SubInventory s = findSub(id);
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, s.getOrgId());
        if (s.getLocatorControl() == LocatorControl.None) {
            throw new DomainException("Locators are not allowed: the sub-inventory has locator control None.");
        }
        applyLocator(i, l);
        return locatorRepo.save(l);
    }

    // ---- shipping networks ----

    @GetMapping("/shipping-networks")
    @RequirePermission(InvPerm.VIEW)
    public List<ShippingNetwork> listShippingNetworks() {
        return networkRepo.findAllByOrderByIdAsc();
    }

    @GetMapping("/shipping-networks/{id}")
    @RequirePermission(InvPerm.VIEW)
    public ShippingNetwork getShippingNetwork(@PathVariable long id) {
        return networkRepo.findById(id).orElseThrow(NotFoundException::new);
    }

    @PostMapping("/shipping-networks")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<ShippingNetwork> createShippingNetwork(@Valid @RequestBody ShippingNetworkInput i) {
        checkShippingNetwork(i, null);
        ShippingNetwork n = new ShippingNetwork();
        applyShippingNetwork(i, n);
        networkRepo.save(n);
        return ResponseEntity.created(URI.create("/api/inv/shipping-networks/" + n.getId())).body(n);
    }

    @PutMapping("/shipping-networks/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ShippingNetwork updateShippingNetwork(@PathVariable long id, @Valid @RequestBody ShippingNetworkInput i) {
        ShippingNetwork n = networkRepo.findById(id).orElseThrow(NotFoundException::new);
        checkShippingNetwork(i, n);
        applyShippingNetwork(i, n);
        return networkRepo.save(n);
    }

    // ---- transaction types, reasons, picking rules ----

    @GetMapping("/transaction-types")
    @RequirePermission(InvPerm.VIEW)
    public List<TransactionType> listTransactionTypes() {
        return txnTypeRepo.findAllByOrderByIdAsc();
    }

    @GetMapping("/transaction-types/{id}")
    @RequirePermission(InvPerm.VIEW)
    public TransactionType getTransactionType(@PathVariable long id) {
        return txnTypeRepo.findById(id).orElseThrow(NotFoundException::new);
    }

    @PostMapping("/transaction-types")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<TransactionType> createTransactionType(@Valid @RequestBody TransactionTypeInput i) {
        checkTxnType(i, null);
        TransactionType t = new TransactionType();
        applyTxnType(i, t);
        txnTypeRepo.save(t);
        return ResponseEntity.created(URI.create("/api/inv/transaction-types/" + t.getId())).body(t);
    }

    @PutMapping("/transaction-types/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public TransactionType updateTransactionType(@PathVariable long id, @Valid @RequestBody TransactionTypeInput i) {
        TransactionType t = txnTypeRepo.findById(id).orElseThrow(NotFoundException::new);
        checkTxnType(i, t);
        applyTxnType(i, t);
        return txnTypeRepo.save(t);
    }

    @PostMapping("/transaction-types/seed")
    @RequirePermission(InvPerm.SETUP)
    public Map<String, Object> seedTypes() {
        return seedTransactionTypes();
    }

    @GetMapping("/transaction-reasons")
    @RequirePermission(InvPerm.VIEW)
    public List<TransactionReason> listReasons() {
        return reasonRepo.findAllByOrderByIdAsc();
    }

    @GetMapping("/transaction-reasons/{id}")
    @RequirePermission(InvPerm.VIEW)
    public TransactionReason getReason(@PathVariable long id) {
        return reasonRepo.findById(id).orElseThrow(NotFoundException::new);
    }

    @PostMapping("/transaction-reasons")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<TransactionReason> createReason(@Valid @RequestBody TransactionReasonInput i) {
        TransactionReason r = new TransactionReason();
        r.setCode(i.code());
        r.setName(i.name());
        r.setActive(i.active());
        reasonRepo.save(r);
        return ResponseEntity.created(URI.create("/api/inv/transaction-reasons/" + r.getId())).body(r);
    }

    @PutMapping("/transaction-reasons/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public TransactionReason updateReason(@PathVariable long id, @Valid @RequestBody TransactionReasonInput i) {
        TransactionReason r = reasonRepo.findById(id).orElseThrow(NotFoundException::new);
        r.setCode(i.code());
        r.setName(i.name());
        r.setActive(i.active());
        return reasonRepo.save(r);
    }

    @GetMapping("/picking-rules")
    @RequirePermission(InvPerm.VIEW)
    public List<PickingRule> listPickingRules() {
        return ruleRepo.findAllByOrderByIdAsc();
    }

    @GetMapping("/picking-rules/{id}")
    @RequirePermission(InvPerm.VIEW)
    public PickingRule getPickingRule(@PathVariable long id) {
        return ruleRepo.findById(id).orElseThrow(NotFoundException::new);
    }

    @PostMapping("/picking-rules")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<PickingRule> createPickingRule(@Valid @RequestBody PickingRuleInput i) {
        PickingRule r = new PickingRule();
        r.setCode(i.code());
        r.setName(i.name());
        r.setMethod(i.method());
        r.setLocatorOrder(i.locatorOrder());
        r.setActive(i.active());
        ruleRepo.save(r);
        return ResponseEntity.created(URI.create("/api/inv/picking-rules/" + r.getId())).body(r);
    }

    @PutMapping("/picking-rules/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public PickingRule updatePickingRule(@PathVariable long id, @Valid @RequestBody PickingRuleInput i) {
        PickingRule r = ruleRepo.findById(id).orElseThrow(NotFoundException::new);
        r.setCode(i.code());
        r.setName(i.name());
        r.setMethod(i.method());
        r.setLocatorOrder(i.locatorOrder());
        r.setActive(i.active());
        return ruleRepo.save(r);
    }

    // ---- inventory org parameters ----

    @GetMapping("/orgs/{id}/parameters")
    @RequirePermission(InvPerm.VIEW)
    public InventoryOrgParameter getParameters(@PathVariable long id) {
        findOrg(id);
        return paramRepo.findById(id).orElseGet(() -> {
            InventoryOrgParameter p = new InventoryOrgParameter();
            p.setOrgId(id);
            return p;
        });
    }

    @PutMapping("/orgs/{id}/parameters")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public InventoryOrgParameter putParameters(@PathVariable long id, @Valid @RequestBody OrgParametersInput i) {
        findOrg(id);
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, id);
        if (i.defaultPickingRuleId() != null && !ruleRepo.existsById(i.defaultPickingRuleId())) {
            throw new DomainException("Picking rule not found.");
        }
        if (i.inventoryCalendarId() != null && !calendarRepo.existsById(i.inventoryCalendarId())) {
            throw new DomainException("Calendar not found.");
        }
        InventoryOrgParameter p = paramRepo.findById(id).orElseGet(() -> {
            InventoryOrgParameter np = new InventoryOrgParameter();
            np.setOrgId(id);
            return np;
        });
        p.setDefaultPickingRuleId(i.defaultPickingRuleId());
        p.setLotNumberPrefix(i.lotNumberPrefix());
        p.setSerialNumberPrefix(i.serialNumberPrefix());
        p.setLotUniqueness(i.lotUniqueness());
        p.setInventoryCalendarId(i.inventoryCalendarId());
        return paramRepo.save(p);
    }

    // ---- helpers ----

    private void checkOrg(InvOrgInput i, InventoryOrg existing) {
        if (existing == null) access.ensure(InvPerm.SETUP, ScopeType.OperatingUnit, i.operatingUnitId());
        else {
            access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, existing.getId());
            if (i.operatingUnitId() != existing.getOperatingUnitId()) {
                access.ensure(InvPerm.SETUP, ScopeType.OperatingUnit, i.operatingUnitId());
            }
        }
        OperatingUnit ou = ouRepo.findById(i.operatingUnitId()).orElseThrow(() -> new DomainException("Operating unit not found."));
        if (ou.getLegalEntityId() != i.legalEntityId()) throw new DomainException("The operating unit belongs to a different legal entity.");
        Ledger ledger = ledgerRepo.findById(i.ledgerId()).orElseThrow(() -> new DomainException("Ledger not found."));
        if (!Objects.equals(ledger.getId(), ou.getLedgerId())) throw new DomainException("The ledger must be the operating unit's ledger.");
        if (i.locationId() != null && !locationRepo.existsById(i.locationId())) throw new DomainException("Location not found.");
        long existingId = existing == null ? 0L : existing.getId();
        if (i.isItemMaster() && orgRepo.existsByLegalEntityIdAndIsItemMasterTrueAndIdNot(i.legalEntityId(), existingId)) {
            throw new DomainException("This legal entity already has an item master organisation.");
        }
        ensureAccounts(ledger.getCoaId(), i.inventoryAccountId(), i.receivingAccountId(), i.cogsAccountId(),
                i.adjustmentAccountId(), i.inTransitAccountId());
    }

    private void checkShippingNetwork(ShippingNetworkInput i, ShippingNetwork existing) {
        if (i.fromOrgId() == i.toOrgId()) throw new DomainException("From and to organisations must differ.");
        if (existing != null) access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, existing.getFromOrgId());
        access.ensure(InvPerm.SETUP, ScopeType.InventoryOrg, i.fromOrgId());
        InventoryOrg from = findOrg(i.fromOrgId());
        findOrg(i.toOrgId());
        if (i.transferType() == ShippingTransferType.InTransit && i.inTransitAccountId() == null && from.getInTransitAccountId() == null) {
            throw new DomainException("In-transit transfers need an in-transit account on the network or on the from organisation.");
        }
        ensureAccounts(coaOfOrg(from), i.inTransitAccountId());
    }

    private void checkTxnType(TransactionTypeInput i, TransactionType existing) {
        if (existing != null && existing.isSystem() && (!Objects.equals(i.code(), existing.getCode())
                || !Objects.equals(i.name(), existing.getName()) || i.action() != existing.getAction()
                || !Objects.equals(i.source(), existing.getSourceType()) || i.active() != existing.isActive())) {
            throw new DomainException("System transaction types cannot be changed, except for their GL account.");
        }
        if (i.distributionAccountId() != null) {
            CodeCombination cc = ccRepo.findById(i.distributionAccountId()).orElse(null);
            if (cc == null || !cc.isEnabled()) throw new DomainException("GL account not found or inactive.");
        }
    }

    private void applyTxnType(TransactionTypeInput i, TransactionType t) {
        t.setCode(i.code());
        t.setName(i.name());
        t.setAction(i.action());
        t.setSourceType(i.source());
        t.setActive(i.active());
        t.setDistributionAccountId(i.distributionAccountId());
    }

    private static void applyOrg(InvOrgInput i, InventoryOrg o) {
        o.setCode(i.code());
        o.setName(i.name());
        o.setLegalEntityId(i.legalEntityId());
        o.setOperatingUnitId(i.operatingUnitId());
        o.setLedgerId(i.ledgerId());
        o.setLocationId(i.locationId());
        o.setItemMaster(i.isItemMaster());
        o.setCostGroup(i.costGroup());
        o.setAllowNegativeStock(i.allowNegativeStock());
        o.setInventoryAccountId(i.inventoryAccountId());
        o.setReceivingAccountId(i.receivingAccountId());
        o.setCogsAccountId(i.cogsAccountId());
        o.setAdjustmentAccountId(i.adjustmentAccountId());
        o.setInTransitAccountId(i.inTransitAccountId());
        o.setActive(i.active());
    }

    private static void applySubInventory(SubInventoryInput i, SubInventory s) {
        s.setCode(i.code());
        s.setName(i.name());
        s.setType(i.type());
        s.setTemporary(i.isTemporary());
        s.setQuantityTracked(i.qtyTracked());
        s.setAssetInventory(i.assetInv());
        s.setLocatorControl(i.locCtrl());
        s.setInventoryAccountId(i.inventoryAccountId());
        s.setActive(i.active());
    }

    private static void applyLocator(LocatorInput i, Locator l) {
        l.setCode(i.code());
        l.setDescription(i.description());
        l.setActive(i.active());
    }

    private static void applyShippingNetwork(ShippingNetworkInput i, ShippingNetwork n) {
        n.setFromOrgId(i.fromOrgId());
        n.setToOrgId(i.toOrgId());
        n.setTransferType(i.transferType());
        n.setFob(i.fob());
        n.setInTransitAccountId(i.inTransitAccountId());
        n.setTransferChargePercent(i.transferChargePercent());
        n.setIntransitLeadDays(i.intransitLeadDays());
        n.setActive(i.active());
    }

    private InventoryOrg findOrg(long id) {
        return orgRepo.findById(id).orElseThrow(() -> new DomainException("Inventory org not found."));
    }

    private SubInventory findSub(long id) {
        return subRepo.findById(id).orElseThrow(() -> new DomainException("Sub-inventory not found."));
    }

    private Long coaOfOrg(InventoryOrg org) {
        return ledgerRepo.findById(org.getLedgerId()).map(Ledger::getCoaId).orElse(null);
    }

    private void ensureAccounts(Long coaId, Long... ids) {
        Set<Long> unique = new HashSet<>();
        for (Long x : ids) if (x != null) unique.add(x);
        if (unique.isEmpty()) return;
        if (coaId == null) throw new DomainException("The ledger has no chart of accounts, so accounts cannot be assigned.");
        long valid = ccRepo.findByIdIn(unique).stream()
                .filter(c -> c.getCoaId() == coaId && c.isEnabled()).count();
        if (valid != unique.size()) {
            throw new DomainException("Accounts must be enabled account combinations of the ledger's chart of accounts.");
        }
    }
}
