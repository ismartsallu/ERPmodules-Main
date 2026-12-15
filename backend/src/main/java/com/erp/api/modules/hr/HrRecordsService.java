package com.erp.api.modules.hr;

import com.erp.api.modules.files.AttachmentRepository;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.FieldProtector;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class HrRecordsService {
    public record DocumentInput(EmployeeDocType docType, String number, LocalDate issueDate, LocalDate expiryDate,
                                String issuePlace, Integer alertDaysBefore, Long attachmentId, String notes) {}

    public record BankAccountInput(String bankCode, String bankName, String iban,
                                   @JsonProperty("isPrimary") Boolean isPrimary) {}

    public record AssetInput(String description, String serialNumber, LocalDate assignedOn, String condition) {}
    public record AssetReturnInput(LocalDate returnedOn, String condition) {}
    public record ExpiringRow(EmployeeDocument doc, Employee emp) {}

    private final EmployeeDocumentRepository docs;
    private final EmployeeBankAccountRepository bankAccounts;
    private final EmployeeAssetRepository assets;
    private final EmployeeRepository employees;
    private final AttachmentRepository attachments;
    private final OperatingUnitRepository ous;
    private final AccessService access;

    public HrRecordsService(
            EmployeeDocumentRepository docs,
            EmployeeBankAccountRepository bankAccounts,
            EmployeeAssetRepository assets,
            EmployeeRepository employees,
            AttachmentRepository attachments,
            OperatingUnitRepository ous,
            AccessService access
    ) {
        this.docs = docs;
        this.bankAccounts = bankAccounts;
        this.assets = assets;
        this.employees = employees;
        this.attachments = attachments;
        this.ous = ous;
        this.access = access;
    }

    @Transactional
    public EmployeeDocument saveDocument(Employee e, DocumentInput i, Long id) {
        if (i.issueDate() != null && i.expiryDate() != null && i.expiryDate().isBefore(i.issueDate())) {
            throw new DomainException("Expiry date cannot be before the issue date.");
        }
        if (i.attachmentId() != null && attachments.findByIdAndIsDeletedFalse(i.attachmentId()).isEmpty()) {
            throw new DomainException("Attachment not found.");
        }
        EmployeeDocument d = id == null ? new EmployeeDocument()
                : docs.findById(id).orElseThrow(() -> new DomainException("Document not found."));
        if (id == null) d.setEmployeeId(e.getId());
        if (!Objects.equals(d.getExpiryDate(), i.expiryDate())) d.setLastAlertedOn(null);
        d.setDocType(i.docType() == null ? EmployeeDocType.Other : i.docType());
        d.setNumber(i.number().trim());
        d.setIssueDate(i.issueDate());
        d.setExpiryDate(i.expiryDate());
        d.setIssuePlace(clean(i.issuePlace()));
        d.setAlertDaysBefore(i.alertDaysBefore() == null ? 60 : i.alertDaysBefore());
        d.setAttachmentId(i.attachmentId());
        d.setNotes(clean(i.notes()));
        return docs.save(d);
    }

    public List<EmployeeDocument> documents(long employeeId) {
        return docs.findByEmployeeId(employeeId).stream()
                .sorted(Comparator.comparing(EmployeeDocument::getExpiryDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<Map<String, Object>> expiring(int days) {
        HrRules.VisibleScope vis = HrRules.visibleCore(ous, access, HrPerm.VIEW);
        LocalDate today = HrRules.todayUtc();
        LocalDate limit = today.plusDays(Math.max(0, Math.min(3650, days)));
        return expiringRows(vis, limit).stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.doc().getId());
            m.put("employeeId", r.doc().getEmployeeId());
            m.put("employeeNumber", r.emp().getEmployeeNumber());
            m.put("fullName", r.emp().getFullName());
            m.put("docType", r.doc().getDocType().name());
            m.put("number", r.doc().getNumber());
            m.put("expiryDate", r.doc().getExpiryDate());
            m.put("daysLeft", ChronoUnit.DAYS.between(today, r.doc().getExpiryDate()));
            return m;
        }).toList();
    }

    public List<ExpiringRow> expiringRows(HrRules.VisibleScope vis, LocalDate limit) {
        Map<Long, Employee> empMap = new HashMap<>();
        employees.findAll().forEach(e -> {
            if (vis.canSee(e) && e.getStatus() != EmployeeStatus.Terminated) empMap.put(e.getId(), e);
        });
        List<ExpiringRow> out = new ArrayList<>();
        for (EmployeeDocument d : docs.findByExpiryDateIsNotNullAndExpiryDateLessThanEqualOrderByExpiryDateAsc(limit)) {
            Employee e = empMap.get(d.getEmployeeId());
            if (e != null) out.add(new ExpiringRow(d, e));
        }
        return out;
    }

    public List<Map<String, Object>> bankAccounts(long employeeId) {
        return bankAccounts.findByEmployeeIdOrderByIsActiveDescIsPrimaryDescIdAsc(employeeId).stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("bankCode", b.getBankCode());
            m.put("bankName", b.getBankName());
            m.put("ibanMasked", HrRules.maskIban(b.getIbanLast4()));
            m.put("ibanLast4", b.getIbanLast4());
            m.put("isPrimary", b.isPrimary());
            m.put("isActive", b.isActive());
            return m;
        }).toList();
    }

    @Transactional
    public EmployeeBankAccount addBankAccount(long employeeId, BankAccountInput i) {
        String iban = HrRules.normalizeIban(i.iban());
        if (!HrRules.isValidKsaIban(iban)) {
            throw new DomainException("IBAN must be a valid Saudi IBAN: SA followed by 22 digits with a correct check digit.");
        }
        String hash = FieldProtector.blindIndex(iban);
        if (bankAccounts.existsByIsActiveTrueAndIbanHashAndEmployeeIdNot(hash, employeeId)) {
            throw new DomainException("This IBAN is already registered to another employee.");
        }
        List<EmployeeBankAccount> active = bankAccounts.findByEmployeeIdAndIsActiveTrue(employeeId);
        if (active.stream().anyMatch(b -> hash.equals(b.getIbanHash()))) {
            throw new DomainException("This IBAN is already on the employee.");
        }
        boolean primary = (i.isPrimary() == null || i.isPrimary()) || active.isEmpty();
        if (primary) {
            for (EmployeeBankAccount b : active) {
                if (b.isPrimary()) {
                    b.setPrimary(false);
                    bankAccounts.save(b);
                }
            }
        }
        EmployeeBankAccount acc = new EmployeeBankAccount();
        acc.setEmployeeId(employeeId);
        acc.setBankCode(i.bankCode().trim().toUpperCase(Locale.ROOT));
        acc.setBankName(i.bankName().trim());
        acc.setIban(iban);
        acc.setPrimary(primary);
        return bankAccounts.save(acc);
    }

    @Transactional
    public EmployeeBankAccount deactivateBankAccount(long employeeId, long bankId) {
        EmployeeBankAccount b = bankAccounts.findByIdAndEmployeeId(bankId, employeeId).orElse(null);
        if (b == null) return null;
        b.setActive(false);
        b.setPrimary(false);
        return bankAccounts.save(b);
    }

    public String revealIban(long employeeId, long bankId) {
        return bankAccounts.findByIdAndEmployeeId(bankId, employeeId)
                .map(EmployeeBankAccount::getIban).orElse(null);
    }

    public List<EmployeeAsset> assets(long employeeId) {
        return assets.findByEmployeeIdOrderByAssignedOnDesc(employeeId).stream()
                .sorted(Comparator.comparing((EmployeeAsset a) -> a.getReturnedOn() != null)
                        .thenComparing(EmployeeAsset::getAssignedOn, Comparator.reverseOrder()))
                .toList();
    }

    @Transactional
    public EmployeeAsset assignAsset(long employeeId, AssetInput i) {
        EmployeeAsset a = new EmployeeAsset();
        a.setEmployeeId(employeeId);
        a.setDescription(i.description().trim());
        a.setSerialNumber(clean(i.serialNumber()));
        a.setAssignedOn(i.assignedOn() != null ? i.assignedOn() : HrRules.todayUtc());
        a.setCondition(clean(i.condition()));
        return assets.save(a);
    }

    @Transactional
    public EmployeeAsset returnAsset(EmployeeAsset a, AssetReturnInput i) {
        if (a.getReturnedOn() != null) throw new DomainException("Asset already returned.");
        LocalDate on = i != null && i.returnedOn() != null ? i.returnedOn() : HrRules.todayUtc();
        if (on.isBefore(a.getAssignedOn())) throw new DomainException("Return date cannot be before the assignment date.");
        a.setReturnedOn(on);
        if (i != null && i.condition() != null) a.setCondition(i.condition());
        return assets.save(a);
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
