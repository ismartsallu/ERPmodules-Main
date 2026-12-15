package com.erp.api.modules.po;

import com.erp.api.modules.gl.EncumbranceEntry;
import com.erp.api.modules.gl.EncumbranceEntryRepository;
import com.erp.api.modules.gl.EncumbranceService;
import com.erp.api.modules.org.AccountingPeriod;
import com.erp.api.modules.org.AccountingPeriodRepository;
import com.erp.api.modules.workflow.WorkflowListener;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
class SupplierWorkflowListener implements WorkflowListener {
    private final SupplierRepository repo;

    SupplierWorkflowListener(SupplierRepository repo) {
        this.repo = repo;
    }

    @Override
    public String documentType() { return "SUPPLIER"; }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        Supplier s = repo.findById(documentId).orElse(null);
        if (s == null || s.getStatus() != SupplierStatus.PendingApproval) return;
        s.setStatus("Approved".equals(outcome) ? SupplierStatus.Active : SupplierStatus.Draft);
        repo.save(s);
    }
}

@Component
class SupplierChangeWorkflowListener implements WorkflowListener {
    private final SupplierChangeRequestRepository chgRepo;
    private final SupplierRepository supRepo;
    private final SupplierSiteRepository siteRepo;
    private final ObjectMapper om;

    SupplierChangeWorkflowListener(
            SupplierChangeRequestRepository chgRepo,
            SupplierRepository supRepo,
            SupplierSiteRepository siteRepo,
            ObjectMapper om
    ) {
        this.chgRepo = chgRepo;
        this.supRepo = supRepo;
        this.siteRepo = siteRepo;
        this.om = om;
    }

    @Override
    public String documentType() { return "SUPPLIER_CHANGE"; }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        SupplierChangeRequest req = chgRepo.findById(documentId).orElse(null);
        if (req == null || req.getStatus() != ChangeRequestStatus.Pending) return;
        req.setDecidedAt(Instant.now());
        if (!"Approved".equals(outcome)) {
            req.setStatus(ChangeRequestStatus.Rejected);
            chgRepo.save(req);
            return;
        }
        try {
            Map<String, Map<String, Object>> changes = om.readValue(req.getChangesJson(), new TypeReference<>() {});
            if (req.getSiteId() != null) {
                SupplierSite site = siteRepo.findById(req.getSiteId()).orElse(null);
                if (site != null) {
                    applySite(site, changes);
                    siteRepo.save(site);
                }
            } else {
                Supplier sup = supRepo.findById(req.getSupplierId()).orElse(null);
                if (sup != null) {
                    applySupplier(sup, changes);
                    supRepo.save(sup);
                }
            }
            req.setStatus(ChangeRequestStatus.Approved);
            chgRepo.save(req);
        } catch (Exception ex) {
            req.setStatus(ChangeRequestStatus.Rejected);
            chgRepo.save(req);
        }
    }

    private String str(Object o) { return o == null ? null : String.valueOf(o); }

    private void applySupplier(Supplier s, Map<String, Map<String, Object>> c) {
        if (c.containsKey("Name")) s.setName(Optional.ofNullable(str(c.get("Name").get("new"))).orElse(""));
        if (c.containsKey("NameAr")) s.setNameAr(str(c.get("NameAr").get("new")));
        if (c.containsKey("VatNumber")) s.setVatNumber(str(c.get("VatNumber").get("new")));
        if (c.containsKey("CrNumber")) s.setCrNumber(str(c.get("CrNumber").get("new")));
        if (c.containsKey("WhtApplicable")) s.setWhtApplicable(Boolean.parseBoolean(String.valueOf(c.get("WhtApplicable").get("new"))));
        if (c.containsKey("WhtTaxCodeId")) {
            String v = str(c.get("WhtTaxCodeId").get("new"));
            s.setWhtTaxCodeId(v == null || v.isBlank() ? null : Long.parseLong(v));
        }
        if (c.containsKey("PaymentTermId")) {
            String v = str(c.get("PaymentTermId").get("new"));
            s.setPaymentTermId(v == null || v.isBlank() ? null : Long.parseLong(v));
        }
    }

    private void applySite(SupplierSite site, Map<String, Map<String, Object>> c) {
        if (c.containsKey("AddressLine1")) site.setAddressLine1(Optional.ofNullable(str(c.get("AddressLine1").get("new"))).orElse(""));
        if (c.containsKey("AddressLine2")) site.setAddressLine2(str(c.get("AddressLine2").get("new")));
        if (c.containsKey("City")) site.setCity(Optional.ofNullable(str(c.get("City").get("new"))).orElse(""));
        if (c.containsKey("Region")) site.setRegion(str(c.get("Region").get("new")));
        if (c.containsKey("PostalCode")) site.setPostalCode(str(c.get("PostalCode").get("new")));
        if (c.containsKey("CountryCode")) site.setCountryCode(Optional.ofNullable(str(c.get("CountryCode").get("new"))).orElse("SA"));
    }
}

@Component
class SupplierBankWorkflowListener implements WorkflowListener {
    private final SupplierBankAccountRepository bankRepo;

    SupplierBankWorkflowListener(SupplierBankAccountRepository bankRepo) {
        this.bankRepo = bankRepo;
    }

    @Override
    public String documentType() { return "SUPPLIER_BANK"; }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        SupplierBankAccount b = bankRepo.findById(documentId).orElse(null);
        if (b == null || b.getStatus() != BankAccountStatus.PendingApproval) return;
        if ("Approved".equals(outcome)) {
            b.setStatus(BankAccountStatus.Active);
            if (b.isPrimary()) {
                for (SupplierBankAccount other : bankRepo.findBySupplierIdOrderByIsPrimaryDescIdAsc(b.getSupplierId())) {
                    if (other.getId() != b.getId() && other.isPrimary()) {
                        other.setPrimary(false);
                        bankRepo.save(other);
                    }
                }
            }
        } else {
            b.setStatus(BankAccountStatus.Inactive);
        }
        bankRepo.save(b);
    }
}

@Component
class RequisitionWorkflowListener implements WorkflowListener {
    private final RequisitionRepository reqRepo;
    private final EncumbranceEntryRepository encRepo;
    private final AccountingPeriodRepository periodRepo;
    private final EncumbranceService enc;

    RequisitionWorkflowListener(
            RequisitionRepository reqRepo,
            EncumbranceEntryRepository encRepo,
            AccountingPeriodRepository periodRepo,
            EncumbranceService enc
    ) {
        this.reqRepo = reqRepo;
        this.encRepo = encRepo;
        this.periodRepo = periodRepo;
        this.enc = enc;
    }

    @Override
    public String documentType() { return "REQUISITION"; }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        Requisition r = reqRepo.findById(documentId).orElse(null);
        if (r == null || r.getStatus() != RequisitionStatus.PendingApproval) return;
        if ("Approved".equals(outcome)) {
            r.setStatus(RequisitionStatus.Approved);
            r.setApprovedAt(Instant.now());
        } else {
            r.setStatus("Rejected".equals(outcome) ? RequisitionStatus.Rejected : RequisitionStatus.Draft);
            LocalDate start = encRepo.findByDocumentTypeAndDocumentIdOrderByIdAsc("PR", documentId).stream()
                    .map(EncumbranceEntry::getPeriodId)
                    .distinct()
                    .map(pid -> periodRepo.findById(pid).map(AccountingPeriod::getStartDate).orElse(null))
                    .filter(Objects::nonNull)
                    .min(LocalDate::compareTo)
                    .orElse(LocalDate.now(ZoneOffset.UTC));
            enc.release("PR", documentId, start);
        }
        reqRepo.save(r);
    }
}
