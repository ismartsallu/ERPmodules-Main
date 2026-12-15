package com.erp.api.modules.po;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.*;
import com.erp.api.modules.tax.TaxCode;
import com.erp.api.modules.tax.TaxCodeRepository;
import com.erp.api.modules.tax.TaxKind;
import com.erp.api.modules.workflow.WorkflowService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.FieldProtector;
import com.erp.api.shared.ForbiddenException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class SupplierService {
    public static final String SUPPLIER_DOC = "SUPPLIER";
    public static final String SUPPLIER_CHG_DOC = "SUPPLIER_CHANGE";
    public static final String BANK_DOC = "SUPPLIER_BANK";

    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final SupplierContactRepository contacts;
    private final SupplierBankAccountRepository banks;
    private final SupplierChangeRequestRepository changeReqs;
    private final ApprovedSupplierItemRepository asls;
    private final PaymentTermRepository terms;
    private final PurchaseOrderRepository pos;
    private final PoLineRepository poLines;
    private final ReceivingTransactionRepository recvTxns;
    private final ReceiptRepository receipts;
    private final TaxCodeRepository taxCodes;
    private final OperatingUnitRepository ous;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final WorkflowService wf;
    private final AccessService access;
    private final AuditLogRepository auditRepo;
    private final CurrentUser currentUser;
    private final ObjectMapper om;
    private final EntityManager em;

    public record SupplierInput(
            String name, String nameAr, SupplierType type, String crNumber, String vatNumber,
            String countryCode, String classification, Long paymentTermId, String currency,
            boolean whtApplicable, Long whtTaxCodeId
    ) {}

    public record SiteInput(
            String code, String name, long operatingUnitId, String addressLine1, String addressLine2,
            String city, String region, String postalCode, String countryCode,
            boolean isPurchasing, boolean isPay, Long liabilityAccountId, boolean payOnReceipt
    ) {}

    public record ContactInput(Long siteId, String name, String title, String email, String phone, boolean isPrimary) {}
    public record BankAccountInput(Long siteId, String bankName, String accountName, String accountNumber, String iban, String swiftCode, String currency, boolean isPrimary) {}
    public record AslInput(long supplierId, Long siteId, Long itemId, Long categoryId, Long orgId, AslStatus status, String notes) {}

    public SupplierService(
            SupplierRepository suppliers, SupplierSiteRepository sites,
            SupplierContactRepository contacts, SupplierBankAccountRepository banks,
            SupplierChangeRequestRepository changeReqs, ApprovedSupplierItemRepository asls,
            PaymentTermRepository terms, PurchaseOrderRepository pos, PoLineRepository poLines,
            ReceivingTransactionRepository recvTxns, ReceiptRepository receipts,
            TaxCodeRepository taxCodes, OperatingUnitRepository ous,
            NumberingService numbering, DocumentSequenceRepository seqs,
            WorkflowService wf, AccessService access, AuditLogRepository auditRepo,
            CurrentUser currentUser, ObjectMapper om, EntityManager em
    ) {
        this.suppliers = suppliers;
        this.sites = sites;
        this.contacts = contacts;
        this.banks = banks;
        this.changeReqs = changeReqs;
        this.asls = asls;
        this.terms = terms;
        this.pos = pos;
        this.poLines = poLines;
        this.recvTxns = recvTxns;
        this.receipts = receipts;
        this.taxCodes = taxCodes;
        this.ous = ous;
        this.numbering = numbering;
        this.seqs = seqs;
        this.wf = wf;
        this.access = access;
        this.auditRepo = auditRepo;
        this.currentUser = currentUser;
        this.om = om;
        this.em = em;
    }

    public String nextSupplierNumber() {
        if (seqs.findByDocumentType("SUPPLIER_NUM").isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType("SUPPLIER_NUM");
            seq.setPrefix("SUP");
            seq.setPadding(5);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next("SUPPLIER_NUM", null, LocalDate.now(ZoneOffset.UTC));
    }

    @Transactional
    public void seedStandardPaymentTerms() {
        record TermSeed(String code, String name, int due, BigDecimal pct, Integer discDays) {}
        List<TermSeed> seeds = List.of(
                new TermSeed("IMMEDIATE", "Immediate", 0, null, null),
                new TermSeed("NET30", "Net 30", 30, null, null),
                new TermSeed("NET45", "Net 45", 45, null, null),
                new TermSeed("NET60", "Net 60", 60, null, null),
                new TermSeed("NET90", "Net 90", 90, null, null),
                new TermSeed("2/10 NET30", "2% 10 days, net 30", 30, BigDecimal.valueOf(2), 10)
        );
        Set<String> existing = new HashSet<>();
        terms.findAll().forEach(t -> existing.add(t.getCode()));
        for (TermSeed s : seeds) {
            if (!existing.contains(s.code())) {
                PaymentTerm pt = new PaymentTerm();
                pt.setCode(s.code());
                pt.setName(s.name());
                pt.setDueDays(s.due());
                pt.setDiscountPercent(s.pct());
                pt.setDiscountDays(s.discDays());
                terms.save(pt);
            }
        }
    }

    private void validateSupplierFields(SupplierInput i, Long excludeId) {
        if (i.name() == null || i.name().isBlank()) throw new DomainException("Supplier name is required.");
        String cc = i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim().toUpperCase(Locale.ROOT);
        String vat = i.vatNumber() == null || i.vatNumber().isBlank() ? null : i.vatNumber().trim().toUpperCase(Locale.ROOT);
        if (vat != null) {
            if ("SA".equals(cc) && !SupplierRules.isValidKsaVat(vat)) {
                throw new DomainException("KSA VAT numbers must be 15 digits starting and ending with 3.");
            }
            suppliers.findByVatNumber(vat).ifPresent(existing -> {
                if (excludeId == null || !Objects.equals(existing.getId(), excludeId)) {
                    throw new DomainException("VAT number " + vat + " is already registered to supplier " + existing.getNumber() + ".");
                }
            });
        }
        if (i.whtTaxCodeId() != null) {
            TaxCode tc = taxCodes.findById(i.whtTaxCodeId()).orElseThrow(() -> new DomainException("WHT tax code not found."));
            if (tc.getTaxType() != TaxKind.Wht) throw new DomainException("Selected tax code is not a WHT tax code.");
        }
        if (i.paymentTermId() != null && !terms.existsById(i.paymentTermId())) {
            throw new DomainException("Payment term not found.");
        }
    }

    public Supplier getSupplier(long id) {
        return suppliers.findById(id).orElseThrow(() -> new DomainException("Supplier not found."));
    }

    public Map<String, Object> list(String q, SupplierStatus status, SupplierType type, Boolean onHold, int page, int pageSize) {
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Supplier> filtered = suppliers.findAll().stream()
                .filter(s -> status == null || s.getStatus() == status)
                .filter(s -> type == null || s.getType() == type)
                .filter(s -> onHold == null || s.isOnHold() == onHold)
                .filter(s -> search.isEmpty()
                        || s.getName().toLowerCase(Locale.ROOT).contains(search)
                        || s.getNumber().toLowerCase(Locale.ROOT).contains(search)
                        || (s.getVatNumber() != null && s.getVatNumber().toLowerCase(Locale.ROOT).contains(search))
                        || (s.getCrNumber() != null && s.getCrNumber().toLowerCase(Locale.ROOT).contains(search)))
                .sorted(Comparator.comparingLong(Supplier::getId).reversed())
                .toList();
        int size = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * size, filtered.size());
        int to = Math.min(from + size, filtered.size());
        return Map.of("total", filtered.size(), "rows", filtered.subList(from, to));
    }

    public List<Map<String, Object>> duplicates(String name, String vatNumber, String crNumber, Long excludeId) {
        String normName = SupplierRules.normaliseName(name);
        String vat = vatNumber == null ? "" : vatNumber.trim().toUpperCase(Locale.ROOT);
        String cr = crNumber == null ? "" : crNumber.trim().toUpperCase(Locale.ROOT);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Supplier s : suppliers.findAll()) {
            if (excludeId != null && Objects.equals(s.getId(), excludeId)) continue;
            List<String> reasons = new ArrayList<>();
            if (!vat.isEmpty() && s.getVatNumber() != null && s.getVatNumber().equalsIgnoreCase(vat)) reasons.add("VAT number matches");
            if (!cr.isEmpty() && s.getCrNumber() != null && s.getCrNumber().equalsIgnoreCase(cr)) reasons.add("CR number matches");
            if (!normName.isEmpty() && SupplierRules.normaliseName(s.getName()).equals(normName)) reasons.add("Name matches");
            if (!reasons.isEmpty()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", s.getId());
                m.put("number", s.getNumber());
                m.put("name", s.getName());
                m.put("status", s.getStatus());
                m.put("vatNumber", s.getVatNumber());
                m.put("crNumber", s.getCrNumber());
                m.put("reasons", reasons);
                out.add(m);
            }
        }
        return out;
    }

    public Map<String, Object> detail(long id) {
        Supplier s = getSupplier(id);
        List<SupplierSite> sSites = sites.findBySupplierIdOrderByCodeAsc(id);
        List<SupplierContact> sContacts = contacts.findBySupplierIdOrderByIsPrimaryDescNameAsc(id);
        List<SupplierBankAccount> sBanks = banks.findBySupplierIdOrderByIsPrimaryDescIdAsc(id).stream()
                .map(SupplierBankAccount::withLast4).toList();
        List<ApprovedSupplierItem> sAsl = asls.findBySupplierIdOrderByIdAsc(id);
        List<SupplierChangeRequest> pending = changeReqs.findBySupplierIdAndStatus(id, ChangeRequestStatus.Pending);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("supplier", s);
        out.put("sites", sSites);
        out.put("contacts", sContacts);
        out.put("bankAccounts", sBanks);
        out.put("asl", sAsl);
        out.put("pendingChanges", pending);
        return out;
    }

    @Transactional
    public Supplier create(SupplierInput i) {
        validateSupplierFields(i, null);
        Supplier s = new Supplier();
        s.setNumber(nextSupplierNumber());
        applyInput(s, i);
        s.setStatus(SupplierStatus.Draft);
        s.setActive(true);
        return suppliers.save(s);
    }

    @Transactional
    public Supplier update(long id, SupplierInput i) {
        Supplier s = getSupplier(id);
        validateSupplierFields(i, id);
        if (s.getStatus() == SupplierStatus.Draft) {
            applyInput(s, i);
            return suppliers.save(s);
        }
        if (s.getStatus() == SupplierStatus.Active) {
            Map<String, Map<String, String>> changes = new LinkedHashMap<>();
            track(changes, "Name", s.getName(), i.name().trim());
            track(changes, "NameAr", s.getNameAr(), trimOrNull(i.nameAr()));
            track(changes, "VatNumber", s.getVatNumber(), trimUpperOrNull(i.vatNumber()));
            track(changes, "CrNumber", s.getCrNumber(), trimOrNull(i.crNumber()));
            track(changes, "WhtApplicable", String.valueOf(s.isWhtApplicable()), String.valueOf(i.whtApplicable()));
            track(changes, "WhtTaxCodeId", s.getWhtTaxCodeId() == null ? null : String.valueOf(s.getWhtTaxCodeId()),
                    i.whtTaxCodeId() == null ? null : String.valueOf(i.whtTaxCodeId()));
            track(changes, "PaymentTermId", s.getPaymentTermId() == null ? null : String.valueOf(s.getPaymentTermId()),
                    i.paymentTermId() == null ? null : String.valueOf(i.paymentTermId()));

            // Non-sensitive fields update directly
            s.setType(i.type() == null ? SupplierType.Local : i.type());
            s.setCountryCode(i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim().toUpperCase(Locale.ROOT));
            s.setClassification(trimOrNull(i.classification()));
            s.setCurrency(i.currency() == null || i.currency().isBlank() ? "SAR" : i.currency().trim().toUpperCase(Locale.ROOT));
            suppliers.save(s);

            if (!changes.isEmpty()) {
                createChangeRequest(id, null, changes);
            }
            return s;
        }
        throw new DomainException("Suppliers in status " + s.getStatus() + " cannot be edited.");
    }

    private void applyInput(Supplier s, SupplierInput i) {
        s.setName(i.name().trim());
        s.setNameAr(trimOrNull(i.nameAr()));
        s.setType(i.type() == null ? SupplierType.Local : i.type());
        s.setCrNumber(trimOrNull(i.crNumber()));
        s.setVatNumber(trimUpperOrNull(i.vatNumber()));
        s.setCountryCode(i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim().toUpperCase(Locale.ROOT));
        s.setClassification(trimOrNull(i.classification()));
        s.setPaymentTermId(i.paymentTermId());
        s.setCurrency(i.currency() == null || i.currency().isBlank() ? "SAR" : i.currency().trim().toUpperCase(Locale.ROOT));
        s.setWhtApplicable(i.whtApplicable());
        s.setWhtTaxCodeId(i.whtTaxCodeId());
    }

    private void createChangeRequest(long supplierId, Long siteId, Map<String, Map<String, String>> changes) {
        SupplierChangeRequest req = new SupplierChangeRequest();
        req.setSupplierId(supplierId);
        req.setSiteId(siteId);
        try {
            req.setChangesJson(om.writeValueAsString(changes));
        } catch (Exception ex) {
            throw new DomainException("Could not serialise change request.");
        }
        req.setStatus(ChangeRequestStatus.Pending);
        req.setRequestedBy(currentUser.getId());
        req.setRequestedAt(Instant.now());
        changeReqs.saveAndFlush(req);
        wf.submit(SUPPLIER_CHG_DOC, req.getId(), BigDecimal.ZERO, null, false, null);
    }

    @Transactional
    public Supplier submit(long id) {
        Supplier s = getSupplier(id);
        if (s.getStatus() != SupplierStatus.Draft) throw new DomainException("Only draft suppliers can be submitted.");
        if (sites.findBySupplierIdOrderByCodeAsc(id).isEmpty()) throw new DomainException("Add at least one supplier site before submitting.");
        s.setStatus(SupplierStatus.PendingApproval);
        suppliers.saveAndFlush(s);
        wf.submit(SUPPLIER_DOC, id, BigDecimal.ZERO, null, false, null);
        em.refresh(s);
        return s;
    }

    @Transactional
    public Supplier blacklist(long id, String reason) {
        if (reason == null || reason.isBlank()) throw new DomainException("A reason is required to blacklist a supplier.");
        Supplier s = getSupplier(id);
        s.setStatus(SupplierStatus.Blacklisted);
        s.setActive(false);
        s.setOnHold(true);
        s.setHoldReason(reason.trim());
        return suppliers.save(s);
    }

    @Transactional
    public Supplier deactivate(long id) {
        Supplier s = getSupplier(id);
        s.setStatus(SupplierStatus.Inactive);
        s.setActive(false);
        return suppliers.save(s);
    }

    @Transactional
    public Supplier reactivate(long id) {
        Supplier s = getSupplier(id);
        if (s.getStatus() != SupplierStatus.Inactive && s.getStatus() != SupplierStatus.Blacklisted) {
            throw new DomainException("Supplier is not inactive or blacklisted.");
        }
        s.setStatus(SupplierStatus.Active);
        s.setActive(true);
        s.setOnHold(false);
        s.setHoldReason(null);
        return suppliers.save(s);
    }

    @Transactional
    public Supplier hold(long id, String reason) {
        if (reason == null || reason.isBlank()) throw new DomainException("A reason is required.");
        Supplier s = getSupplier(id);
        s.setOnHold(true);
        s.setHoldReason(reason.trim());
        return suppliers.save(s);
    }

    @Transactional
    public Supplier releaseHold(long id) {
        Supplier s = getSupplier(id);
        s.setOnHold(false);
        s.setHoldReason(null);
        return suppliers.save(s);
    }

    // ---- Sites
    @Transactional
    public SupplierSite addSite(long supplierId, SiteInput i) {
        getSupplier(supplierId);
        if (!ous.existsById(i.operatingUnitId())) throw new DomainException("Operating unit not found.");
        String code = i.code().trim().toUpperCase(Locale.ROOT);
        if (sites.findBySupplierIdAndCodeAndOperatingUnitId(supplierId, code, i.operatingUnitId()).isPresent()) {
            throw new DomainException("Site code " + code + " already exists in that operating unit.");
        }
        SupplierSite s = new SupplierSite();
        s.setSupplierId(supplierId);
        s.setCode(code);
        s.setName(i.name().trim());
        s.setOperatingUnitId(i.operatingUnitId());
        s.setAddressLine1(i.addressLine1().trim());
        s.setAddressLine2(trimOrNull(i.addressLine2()));
        s.setCity(i.city().trim());
        s.setRegion(trimOrNull(i.region()));
        s.setPostalCode(trimOrNull(i.postalCode()));
        s.setCountryCode(i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim().toUpperCase(Locale.ROOT));
        s.setPurchasing(i.isPurchasing());
        s.setPay(i.isPay());
        s.setLiabilityAccountId(i.liabilityAccountId());
        s.setPayOnReceipt(i.payOnReceipt());
        s.setActive(true);
        return sites.save(s);
    }

    @Transactional
    public SupplierSite updateSite(long supplierId, long siteId, SiteInput i) {
        Supplier sup = getSupplier(supplierId);
        SupplierSite site = sites.findById(siteId).orElseThrow(() -> new DomainException("Site not found."));
        if (site.getSupplierId() != supplierId) throw new DomainException("Site does not belong to supplier.");
        site.setName(i.name().trim());
        site.setPurchasing(i.isPurchasing());
        site.setPay(i.isPay());
        site.setLiabilityAccountId(i.liabilityAccountId());
        site.setPayOnReceipt(i.payOnReceipt());

        String a1 = i.addressLine1().trim();
        String a2 = trimOrNull(i.addressLine2());
        String city = i.city().trim();
        String reg = trimOrNull(i.region());
        String post = trimOrNull(i.postalCode());
        String cc = i.countryCode() == null || i.countryCode().isBlank() ? "SA" : i.countryCode().trim().toUpperCase(Locale.ROOT);

        if (sup.getStatus() == SupplierStatus.Active) {
            Map<String, Map<String, String>> changes = new LinkedHashMap<>();
            track(changes, "AddressLine1", site.getAddressLine1(), a1);
            track(changes, "AddressLine2", site.getAddressLine2(), a2);
            track(changes, "City", site.getCity(), city);
            track(changes, "Region", site.getRegion(), reg);
            track(changes, "PostalCode", site.getPostalCode(), post);
            track(changes, "CountryCode", site.getCountryCode(), cc);
            sites.save(site);
            if (!changes.isEmpty()) createChangeRequest(supplierId, siteId, changes);
        } else {
            site.setAddressLine1(a1);
            site.setAddressLine2(a2);
            site.setCity(city);
            site.setRegion(reg);
            site.setPostalCode(post);
            site.setCountryCode(cc);
            sites.save(site);
        }
        return site;
    }

    // ---- Contacts
    @Transactional
    public SupplierContact addContact(long supplierId, ContactInput i) {
        getSupplier(supplierId);
        SupplierContact c = new SupplierContact();
        c.setSupplierId(supplierId);
        applyContact(c, i);
        c.setActive(true);
        return contacts.save(c);
    }

    @Transactional
    public SupplierContact updateContact(long supplierId, long contactId, ContactInput i) {
        SupplierContact c = contacts.findById(contactId).orElseThrow(() -> new DomainException("Contact not found."));
        if (c.getSupplierId() != supplierId) throw new DomainException("Contact does not belong to supplier.");
        applyContact(c, i);
        return contacts.save(c);
    }

    private void applyContact(SupplierContact c, ContactInput i) {
        c.setSiteId(i.siteId());
        c.setName(i.name().trim());
        c.setTitle(trimOrNull(i.title()));
        c.setEmail(trimOrNull(i.email()));
        c.setPhone(trimOrNull(i.phone()));
        if (i.isPrimary()) {
            for (SupplierContact other : contacts.findBySupplierIdOrderByIsPrimaryDescNameAsc(c.getSupplierId())) {
                if (other.getId() != c.getId() && other.isPrimary()) {
                    other.setPrimary(false);
                    contacts.save(other);
                }
            }
        }
        c.setPrimary(i.isPrimary());
    }

    // ---- Bank accounts
    @Transactional
    public SupplierBankAccount addBankAccount(long supplierId, BankAccountInput i) {
        getSupplier(supplierId);
        String iban = SupplierRules.normaliseIban(i.iban());
        if (!SupplierRules.isValidIban(iban)) throw new DomainException("Invalid IBAN.");
        String hash = FieldProtector.blindIndex(iban);
        boolean dup = banks.findByIbanHashAndStatusNot(hash, BankAccountStatus.Inactive).stream()
                .anyMatch(b -> b.getSupplierId() != supplierId);
        if (dup) throw new DomainException("This IBAN is already registered to another supplier.");

        SupplierBankAccount b = new SupplierBankAccount();
        b.setSupplierId(supplierId);
        b.setSiteId(i.siteId());
        b.setBankName(i.bankName().trim());
        b.setAccountName(i.accountName().trim());
        b.setAccountNumber(i.accountNumber() == null ? "" : i.accountNumber().trim());
        b.setIban(iban);
        b.setSwiftCode(trimUpperOrNull(i.swiftCode()));
        b.setCurrency(i.currency() == null || i.currency().isBlank() ? "SAR" : i.currency().trim().toUpperCase(Locale.ROOT));
        b.setPrimary(i.isPrimary());
        b.setStatus(BankAccountStatus.PendingApproval);
        banks.saveAndFlush(b);
        wf.submit(BANK_DOC, b.getId(), BigDecimal.ZERO, null, false, null);
        em.refresh(b);
        return b.withLast4();
    }

    @Transactional
    public void deactivateBankAccount(long supplierId, long bankId) {
        SupplierBankAccount b = banks.findById(bankId).orElseThrow(() -> new DomainException("Bank account not found."));
        if (b.getSupplierId() != supplierId) throw new DomainException("Bank account does not belong to supplier.");
        b.setStatus(BankAccountStatus.Inactive);
        b.setPrimary(false);
        banks.save(b);
    }

    @Transactional
    public Map<String, Object> revealBankAccount(long supplierId, long bankId) {
        if (!access.can(PoPerm.SUPPLIER_MANAGE)) throw new ForbiddenException();
        SupplierBankAccount b = banks.findById(bankId).orElseThrow(() -> new DomainException("Bank account not found."));
        if (b.getSupplierId() != supplierId) throw new DomainException("Bank account does not belong to supplier.");
        AuditLog log = new AuditLog();
        log.setTableName("po_bank_accounts");
        log.setRecordId(String.valueOf(bankId));
        log.setAction("REVEAL");
        log.setUserId(currentUser.getId());
        log.setAt(Instant.now());
        auditRepo.save(log);
        return Map.of("id", b.getId(), "accountNumber", b.getAccountNumber(), "iban", b.getIban());
    }

    // ---- Approved Supplier List
    public List<ApprovedSupplierItem> listAsl(Long supplierId, Long itemId, Long categoryId) {
        return asls.findAll().stream()
                .filter(a -> supplierId == null || a.getSupplierId() == supplierId)
                .filter(a -> itemId == null || Objects.equals(a.getItemId(), itemId))
                .filter(a -> categoryId == null || Objects.equals(a.getCategoryId(), categoryId))
                .sorted(Comparator.comparingLong(ApprovedSupplierItem::getId))
                .toList();
    }

    @Transactional
    public ApprovedSupplierItem addAsl(AslInput i) {
        getSupplier(i.supplierId());
        if ((i.itemId() == null) == (i.categoryId() == null)) {
            throw new DomainException("Specify either an item or a category, not both.");
        }
        boolean exists = asls.findBySupplierIdOrderByIdAsc(i.supplierId()).stream().anyMatch(x ->
                Objects.equals(x.getSiteId(), i.siteId())
                        && Objects.equals(x.getItemId(), i.itemId())
                        && Objects.equals(x.getCategoryId(), i.categoryId())
                        && Objects.equals(x.getOrgId(), i.orgId()));
        if (exists) throw new DomainException("An ASL entry with the same supplier, item/category, site and org already exists.");
        ApprovedSupplierItem a = new ApprovedSupplierItem();
        a.setSupplierId(i.supplierId());
        a.setSiteId(i.siteId());
        a.setItemId(i.itemId());
        a.setCategoryId(i.categoryId());
        a.setOrgId(i.orgId());
        a.setStatus(i.status() == null ? AslStatus.Approved : i.status());
        a.setNotes(trimOrNull(i.notes()));
        return asls.save(a);
    }

    @Transactional
    public ApprovedSupplierItem updateAsl(long id, AslInput i) {
        ApprovedSupplierItem a = asls.findById(id).orElseThrow(() -> new DomainException("ASL entry not found."));
        a.setStatus(i.status() == null ? a.getStatus() : i.status());
        a.setNotes(trimOrNull(i.notes()));
        return asls.save(a);
    }

    @Transactional
    public void deleteAsl(long id) {
        if (!asls.existsById(id)) throw new DomainException("ASL entry not found.");
        asls.deleteById(id);
    }

    // ---- Supplier Performance (PO-004)
    public Map<String, Object> performance(long supplierId, LocalDate from, LocalDate to) {
        getSupplier(supplierId);
        List<PurchaseOrder> supPos = pos.findAll().stream().filter(p -> p.getSupplierId() == supplierId).toList();
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        for (PurchaseOrder p : supPos) poMap.put(p.getId(), p);
        List<PoLine> lines = poMap.isEmpty() ? List.of() : poLines.findByPoIdInOrderByPoIdAscLineNumberAsc(poMap.keySet());
        Map<Long, PoLine> lineMap = new HashMap<>();
        for (PoLine l : lines) lineMap.put(l.getId(), l);

        List<ReceivingTransaction> txns = lineMap.isEmpty() ? List.of()
                : recvTxns.findByPoLineIdInOrderByIdAsc(lineMap.keySet()).stream()
                .filter(t -> (from == null || !t.getTransactionDate().isBefore(from))
                        && (to == null || !t.getTransactionDate().isAfter(to)))
                .toList();

        BigDecimal received = BigDecimal.ZERO;
        BigDecimal rejected = BigDecimal.ZERO;
        int onTimeTotal = 0;
        int onTimeCount = 0;
        long leadDaysSum = 0;
        int leadCount = 0;

        for (ReceivingTransaction t : txns) {
            if (t.getType() == ReceivingTxnType.Receive) {
                received = received.add(t.getQuantity());
                PoLine l = lineMap.get(t.getPoLineId());
                if (l != null) {
                    if (l.getNeedByDate() != null) {
                        onTimeTotal++;
                        if (!t.getTransactionDate().isAfter(l.getNeedByDate())) onTimeCount++;
                    }
                    PurchaseOrder p = poMap.get(l.getPoId());
                    if (p != null) {
                        Instant start = p.getApprovedAt() != null ? p.getApprovedAt() : p.getCreatedAt();
                        LocalDate orderedDate = start.atZone(ZoneOffset.UTC).toLocalDate();
                        leadDaysSum += Math.max(0, ChronoUnit.DAYS.between(orderedDate, t.getTransactionDate()));
                        leadCount++;
                    }
                }
            } else if (t.getType() == ReceivingTxnType.Reject) {
                rejected = rejected.add(t.getQuantity());
            } else if (t.getType() == ReceivingTxnType.ReturnToVendor || t.getType() == ReceivingTxnType.Correct) {
                if (t.getType() == ReceivingTxnType.ReturnToVendor) {
                    // net received adjusts only if parent was Receive (already reflected in PoLine or raw)
                }
            }
        }

        BigDecimal onTimePct = onTimeTotal == 0 ? null
                : BigDecimal.valueOf(onTimeCount * 100.0 / onTimeTotal).setScale(1, RoundingMode.HALF_UP);
        BigDecimal rejPct = received.compareTo(BigDecimal.ZERO) == 0 ? null
                : rejected.multiply(BigDecimal.valueOf(100)).divide(received, 1, RoundingMode.HALF_UP);
        BigDecimal avgLead = leadCount == 0 ? null
                : BigDecimal.valueOf((double) leadDaysSum / leadCount).setScale(1, RoundingMode.HALF_UP);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("supplierId", supplierId);
        out.put("receivedQuantity", received);
        out.put("rejectedQuantity", rejected);
        out.put("onTimePercent", onTimePct);
        out.put("rejectionPercent", rejPct);
        out.put("avgLeadTimeDays", avgLead);
        return out;
    }

    private static void track(Map<String, Map<String, String>> m, String field, String oldV, String newV) {
        if (!Objects.equals(oldV, newV)) {
            Map<String, String> entry = new LinkedHashMap<>();
            entry.put("old", oldV);
            entry.put("new", newV);
            m.put(field, entry);
        }
    }

    private static String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String trimUpperOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim().toUpperCase(Locale.ROOT);
    }
}
