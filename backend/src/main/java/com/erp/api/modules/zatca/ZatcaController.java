package com.erp.api.modules.zatca;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
@RequestMapping("/api/zatca")
public class ZatcaController {
    private final LegalEntityRepository entities;
    private final OperatingUnitRepository ous;
    private final ZatcaSetupRepository setups;
    private final ZatcaDeviceRepository devices;
    private final ZatcaDocumentRepository docs;
    private final ZatcaArProvider arProvider;
    private final ZatcaOnboardingService onboarding;
    private final ZatcaSubmitter submitter;
    private final ZatcaPdfService pdfService;
    private final AccessService access;

    public ZatcaController(
            LegalEntityRepository entities,
            OperatingUnitRepository ous,
            ZatcaSetupRepository setups,
            ZatcaDeviceRepository devices,
            ZatcaDocumentRepository docs,
            ZatcaArProvider arProvider,
            ZatcaOnboardingService onboarding,
            ZatcaSubmitter submitter,
            ZatcaPdfService pdfService,
            AccessService access
    ) {
        this.entities = entities;
        this.ous = ous;
        this.setups = setups;
        this.devices = devices;
        this.docs = docs;
        this.arProvider = arProvider;
        this.onboarding = onboarding;
        this.submitter = submitter;
        this.pdfService = pdfService;
        this.access = access;
    }

    public record ZatcaOtpInput(@NotBlank @Size(max = 20) String otp) {}

    public record DeviceDto(
            long id, long legalEntityId, Long operatingUnitId, String name, String serialNumber,
            String commonName, String organizationUnit, String invoiceTypes, String status, boolean isActive,
            boolean hasPrivateKey, String csr, String complianceRequestId, boolean hasComplianceCsid,
            boolean hasProductionCsid, Instant certificateExpiresAt, long lastIcv, String lastInvoiceHash
    ) {}

    public record DocDto(
            long id, long transactionId, String transactionNumber, long deviceId, String uuid, long icv,
            String invoiceHash, String previousInvoiceHash, String qrCode, String kind, String status,
            int attempts, Instant lastAttemptAt, Instant nextAttemptAt, Instant submittedAt,
            String warnings, String errors, Instant createdAt, String signedXml, String clearedXml, String responseJson
    ) {}

    private static DeviceDto deviceDto(ZatcaDevice d) {
        return new DeviceDto(
                d.getId(), d.getLegalEntityId(), d.getOperatingUnitId(), d.getName(), d.getSerialNumber(),
                d.getCommonName(), d.getOrganizationUnit(), d.getInvoiceTypes(), d.getStatus().name(), d.isActive(),
                d.getPrivateKeyEncrypted() != null, d.getCsr(), d.getComplianceRequestId(),
                d.getComplianceCsid() != null, d.getProductionCsid() != null, d.getCertificateExpiresAt(),
                d.getLastIcv(), d.getLastInvoiceHash());
    }

    private static DocDto docDto(ZatcaDocument d, String number, boolean withXml) {
        return new DocDto(
                d.getId(), d.getTransactionId(), number, d.getDeviceId(), d.getUuid(), d.getIcv(),
                d.getInvoiceHash(), d.getPreviousInvoiceHash(), d.getQrCode(), d.getKind().name(), d.getStatus().name(),
                d.getAttempts(), d.getLastAttemptAt(), d.getNextAttemptAt(), d.getSubmittedAt(),
                d.getWarnings(), d.getErrors(), d.getCreatedAt(),
                withXml ? d.getSignedXml() : null,
                withXml ? d.getClearedXml() : null,
                withXml ? d.getResponseJson() : null);
    }

    @GetMapping("/setup")
    @RequirePermission(ZatcaPerm.VIEW)
    public Map<String, Object> getSetup(@RequestParam long legalEntityId) {
        LegalEntity le = entities.findById(legalEntityId).orElseThrow(() -> new DomainException("Legal entity not found."));
        ZatcaSetup s = setups.findByLegalEntityId(legalEntityId).orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("legalEntityId", le.getId());
        out.put("legalEntityName", le.getName());
        out.put("vatNumber", le.getVatNumber());
        out.put("crNumber", le.getCrNumber());
        out.put("exists", s != null);
        out.put("sellerNameAr", s != null ? s.getSellerNameAr() : "");
        out.put("streetName", s != null ? s.getStreetName() : "");
        out.put("buildingNumber", s != null ? s.getBuildingNumber() : "");
        out.put("additionalNumber", s != null ? s.getAdditionalNumber() : null);
        out.put("district", s != null ? s.getDistrict() : "");
        out.put("city", s != null ? s.getCity() : "");
        out.put("postalCode", s != null ? s.getPostalCode() : "");
        out.put("region", s != null ? s.getRegion() : null);
        out.put("businessCategory", s != null ? s.getBusinessCategory() : "");
        out.put("environment", (s != null ? s.getEnvironment() : ZatcaEnvironment.Sandbox).name());
        out.put("isEnabled", s != null && s.isEnabled());
        return out;
    }

    @PutMapping("/setup")
    @RequirePermission(ZatcaPerm.MANAGE)
    public ResponseEntity<Void> saveSetup(@Valid @RequestBody ZatcaOnboardingService.ZatcaSetupInput i) {
        onboarding.saveSetup(i);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/devices")
    @RequirePermission(ZatcaPerm.VIEW)
    public List<DeviceDto> listDevices(@RequestParam(required = false) Long legalEntityId) {
        List<Long> les = access.visibleLegalEntities(ZatcaPerm.VIEW);
        List<Long> visOus = access.visibleOus(ZatcaPerm.VIEW);
        return devices.findAllByOrderByIdAsc().stream()
                .filter(d -> legalEntityId == null || d.getLegalEntityId() == legalEntityId)
                .filter(d -> les == null || les.contains(d.getLegalEntityId())
                        || (d.getOperatingUnitId() != null && visOus != null && visOus.contains(d.getOperatingUnitId())))
                .map(ZatcaController::deviceDto)
                .toList();
    }

    @GetMapping("/devices/{id}")
    @RequirePermission(ZatcaPerm.VIEW)
    public DeviceDto getDevice(@PathVariable long id) {
        return deviceDto(devices.findById(id).orElseThrow(() -> new DomainException("Device not found.")));
    }

    @PostMapping("/devices")
    @RequirePermission(ZatcaPerm.MANAGE)
    public ResponseEntity<DeviceDto> createDevice(@Valid @RequestBody ZatcaOnboardingService.ZatcaDeviceInput i) {
        ZatcaDevice d = onboarding.createDevice(i);
        return ResponseEntity.created(URI.create("/api/zatca/devices/" + d.getId())).body(deviceDto(d));
    }

    @PostMapping("/devices/{id}/csr")
    @RequirePermission(ZatcaPerm.MANAGE)
    public DeviceDto generateCsr(@PathVariable long id) {
        return deviceDto(onboarding.generateCsr(id));
    }

    @PostMapping("/devices/{id}/compliance")
    @RequirePermission(ZatcaPerm.MANAGE)
    public DeviceDto compliance(@PathVariable long id, @Valid @RequestBody ZatcaOtpInput i) {
        return deviceDto(onboarding.issueComplianceCsid(id, i.otp()));
    }

    @PostMapping("/devices/{id}/compliance-check")
    @RequirePermission(ZatcaPerm.MANAGE)
    public Map<String, Object> complianceCheck(@PathVariable long id) {
        ZatcaOnboardingService.ComplianceCheckResponse res = onboarding.runComplianceChecks(id);
        return Map.of("device", deviceDto(res.device()), "results", res.results());
    }

    @PostMapping("/devices/{id}/production")
    @RequirePermission(ZatcaPerm.MANAGE)
    public DeviceDto production(@PathVariable long id) {
        return deviceDto(onboarding.issueProductionCsid(id));
    }

    @PostMapping("/devices/{id}/revoke")
    @RequirePermission(ZatcaPerm.MANAGE)
    public DeviceDto revoke(@PathVariable long id) {
        return deviceDto(onboarding.revoke(id));
    }

    @GetMapping("/documents")
    @RequirePermission(ZatcaPerm.VIEW)
    public Map<String, Object> listDocuments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String number,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize
    ) {
        Set<Long> allowedOus = new HashSet<>();
        for (OperatingUnit ou : ous.findAll()) {
            if (access.can(ZatcaPerm.VIEW, ScopeType.OperatingUnit, ou.getId())) allowedOus.add(ou.getId());
        }
        List<ZatcaDocument> allDocs = docs.findAllByOrderByIdDesc();
        List<Long> txnIds = allDocs.stream().map(ZatcaDocument::getTransactionId).toList();
        Map<Long, ZatcaArProvider.ArTxnSummary> txns = arProvider.loadSummaries(txnIds);

        List<ZatcaDocument> filtered = allDocs.stream().filter(d -> {
            ZatcaArProvider.ArTxnSummary t = txns.get(d.getTransactionId());
            if (t == null || !allowedOus.contains(t.operatingUnitId())) return false;
            if (status != null && !status.isBlank() && !d.getStatus().name().equalsIgnoreCase(status.trim())) return false;
            if (kind != null && !kind.isBlank() && !d.getKind().name().equalsIgnoreCase(kind.trim())) return false;
            if (from != null && t.transactionDate().isBefore(from)) return false;
            if (to != null && t.transactionDate().isAfter(to)) return false;
            if (number != null && !number.isBlank() && !t.number().toLowerCase(Locale.ROOT).contains(number.trim().toLowerCase(Locale.ROOT))) return false;
            return true;
        }).toList();

        int size = Math.clamp(pageSize != null ? pageSize : 20, 1, 200);
        int pg = Math.max(page != null ? page : 1, 1);
        int total = filtered.size();
        List<Map<String, Object>> rows = filtered.stream()
                .skip((long) (pg - 1) * size)
                .limit(size)
                .map(d -> {
                    ZatcaArProvider.ArTxnSummary t = txns.get(d.getTransactionId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("transactionId", d.getTransactionId());
                    m.put("transactionNumber", t.number());
                    m.put("class", t.txnClass());
                    m.put("transactionDate", t.transactionDate());
                    m.put("amount", t.amount());
                    m.put("currency", t.currency());
                    m.put("kind", d.getKind().name());
                    m.put("status", d.getStatus().name());
                    m.put("icv", d.getIcv());
                    m.put("attempts", d.getAttempts());
                    m.put("nextAttemptAt", d.getNextAttemptAt());
                    m.put("submittedAt", d.getSubmittedAt());
                    m.put("warnings", d.getWarnings());
                    m.put("errors", d.getErrors());
                    m.put("createdAt", d.getCreatedAt());
                    return m;
                }).toList();

        Instant cutoff = Instant.now().minus(20, ChronoUnit.HOURS);
        long overdue = docs.countByKindAndStatusInAndCreatedAtBefore(
                ZatcaInvoiceKind.Simplified, List.of(ZatcaDocumentStatus.Pending, ZatcaDocumentStatus.Failed), cutoff);

        return Map.of("total", total, "overdueSimplified", overdue, "rows", rows);
    }

    private DocDto detail(ZatcaDocument d) {
        ZatcaArProvider.ArTxnSummary t = arProvider.loadSummary(d.getTransactionId())
                .orElseThrow(() -> new DomainException("E-invoice document not found."));
        access.ensure(ZatcaPerm.VIEW, ScopeType.OperatingUnit, t.operatingUnitId());
        return docDto(d, t.number(), true);
    }

    @GetMapping("/documents/{id}")
    @RequirePermission(ZatcaPerm.VIEW)
    public DocDto getDocument(@PathVariable long id) {
        ZatcaDocument d = docs.findById(id).orElseThrow(() -> new DomainException("E-invoice document not found."));
        return detail(d);
    }

    @GetMapping("/documents/by-transaction/{transactionId}")
    @RequirePermission(ZatcaPerm.VIEW)
    public DocDto byTransaction(@PathVariable long transactionId) {
        ZatcaDocument d = docs.findByTransactionId(transactionId).orElseThrow(() -> new DomainException("E-invoice document not found."));
        return detail(d);
    }

    @GetMapping("/documents/by-transaction/{transactionId}/pdf")
    @RequirePermission(ZatcaPerm.VIEW)
    public ResponseEntity<byte[]> pdf(@PathVariable long transactionId) {
        ZatcaPdfService.PdfFile f = pdfService.renderPdf(transactionId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(f.fileName(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(f.bytes());
    }

    @PostMapping("/documents/{id}/retry")
    @RequirePermission(ZatcaPerm.SUBMIT)
    public DocDto retry(@PathVariable long id) {
        ZatcaDocument d = docs.findById(id).orElseThrow(() -> new DomainException("E-invoice document not found."));
        ZatcaArProvider.ArTxnSummary t = arProvider.loadSummary(d.getTransactionId()).orElseThrow();
        access.ensure(ZatcaPerm.SUBMIT, ScopeType.OperatingUnit, t.operatingUnitId());
        if (d.getStatus() == ZatcaDocumentStatus.Cleared || d.getStatus() == ZatcaDocumentStatus.Reported) {
            throw new DomainException("This document is already accepted by ZATCA.");
        }
        if (d.getStatus() == ZatcaDocumentStatus.Rejected) {
            throw new DomainException("ZATCA rejected this document. Fix it with a credit or debit note; a rejected document cannot be resubmitted.");
        }
        submitter.submit(id);
        ZatcaDocument after = docs.findById(id).orElseThrow();
        return docDto(after, t.number(), true);
    }
}
