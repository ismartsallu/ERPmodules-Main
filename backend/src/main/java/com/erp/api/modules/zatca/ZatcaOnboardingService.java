package com.erp.api.modules.zatca;

import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.FieldProtector;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ZatcaOnboardingService {
    private final LegalEntityRepository entities;
    private final OperatingUnitRepository ous;
    private final ZatcaSetupRepository setups;
    private final ZatcaDeviceRepository devices;
    private final ZatcaApiClient api;

    public ZatcaOnboardingService(
            LegalEntityRepository entities,
            OperatingUnitRepository ous,
            ZatcaSetupRepository setups,
            ZatcaDeviceRepository devices,
            ZatcaApiClient api
    ) {
        this.entities = entities;
        this.ous = ous;
        this.setups = setups;
        this.devices = devices;
        this.api = api;
    }

    public record ZatcaSetupInput(
            @Min(1) long legalEntityId,
            @NotBlank @Size(max = 200) String sellerNameAr,
            @NotBlank @Size(max = 200) String streetName,
            @NotBlank @Pattern(regexp = "^\\d{4}$", message = "Building number must be 4 digits.") String buildingNumber,
            @Size(max = 10) String additionalNumber,
            @NotBlank @Size(max = 100) String district,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Pattern(regexp = "^\\d{5}$", message = "Postal code must be 5 digits.") String postalCode,
            @Size(max = 100) String region,
            @NotBlank @Size(max = 100) String businessCategory,
            @NotNull ZatcaEnvironment environment,
            boolean isEnabled
    ) {}

    public record ZatcaDeviceInput(
            @Min(1) long legalEntityId,
            Long operatingUnitId,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 200) String organizationUnit,
            @Pattern(regexp = "^[01]{4}$", message = "Invoice types are 4 digits of 0/1, e.g. 1100.") String invoiceTypes,
            @Size(max = 200) String commonName
    ) {}

    public record CheckResult(String document, String kind, int httpStatus, boolean passed, String warnings, String errors) {}
    public record ComplianceCheckResponse(ZatcaDevice device, List<CheckResult> results) {}

    public ZatcaSetup saveSetup(ZatcaSetupInput i) {
        LegalEntity le = entities.findById(i.legalEntityId()).orElseThrow(() -> new DomainException("Legal entity not found."));
        String v = le.getVatNumber();
        if (i.isEnabled() && (v == null || v.length() != 15 || v.charAt(0) != '3' || v.charAt(14) != '3' || !v.chars().allMatch(Character::isDigit))) {
            throw new DomainException("E-invoicing needs the legal entity's 15-digit VAT number (starts and ends with 3).");
        }
        if (i.isEnabled() && (le.getCrNumber() == null || le.getCrNumber().isBlank())) {
            throw new DomainException("E-invoicing needs the legal entity's CR number.");
        }
        ZatcaSetup s = setups.findByLegalEntityId(i.legalEntityId()).orElseGet(() -> {
            ZatcaSetup ns = new ZatcaSetup();
            ns.setLegalEntityId(i.legalEntityId());
            return ns;
        });
        s.setSellerNameAr(i.sellerNameAr().trim());
        s.setStreetName(i.streetName().trim());
        s.setBuildingNumber(i.buildingNumber());
        s.setAdditionalNumber(i.additionalNumber() == null ? null : i.additionalNumber().trim());
        s.setDistrict(i.district().trim());
        s.setCity(i.city().trim());
        s.setPostalCode(i.postalCode());
        s.setRegion(i.region() == null ? null : i.region().trim());
        s.setBusinessCategory(i.businessCategory().trim());
        s.setEnvironment(i.environment());
        s.setEnabled(i.isEnabled());
        return setups.save(s);
    }

    public ZatcaDevice createDevice(ZatcaDeviceInput i) {
        if (!entities.existsById(i.legalEntityId())) throw new DomainException("Legal entity not found.");
        if (i.operatingUnitId() != null) {
            boolean ok = ous.findById(i.operatingUnitId()).map(o -> o.getLegalEntityId() == i.legalEntityId()).orElse(false);
            if (!ok) throw new DomainException("Operating unit not found in this legal entity.");
        }
        ZatcaDevice d = new ZatcaDevice();
        d.setLegalEntityId(i.legalEntityId());
        d.setOperatingUnitId(i.operatingUnitId());
        d.setName(i.name().trim());
        d.setOrganizationUnit(i.organizationUnit().trim());
        d.setInvoiceTypes(i.invoiceTypes() != null ? i.invoiceTypes() : "1100");
        d.setSerialNumber("1-NBS|2-ERP|3-" + UUID.randomUUID());
        d.setCommonName(i.commonName() != null && !i.commonName().isBlank() ? i.commonName().trim() : i.name().trim());
        d.setStatus(ZatcaDeviceStatus.New);
        return devices.save(d);
    }

    private record DeviceBundle(ZatcaDevice d, ZatcaSetup s, LegalEntity le) {}

    private DeviceBundle load(long id) {
        ZatcaDevice d = devices.findById(id).orElseThrow(() -> new DomainException("Device not found."));
        ZatcaSetup s = setups.findByLegalEntityId(d.getLegalEntityId())
                .orElseThrow(() -> new DomainException("Save the ZATCA seller setup first."));
        LegalEntity le = entities.findById(d.getLegalEntityId()).orElseThrow();
        return new DeviceBundle(d, s, le);
    }

    public ZatcaDevice generateCsr(long id) {
        DeviceBundle b = load(id);
        if (b.d().getStatus() != ZatcaDeviceStatus.New && b.d().getStatus() != ZatcaDeviceStatus.CsrGenerated) {
            throw new DomainException("The CSR can only be (re)generated before the compliance CSID is issued.");
        }
        if (b.le().getVatNumber() == null || b.le().getVatNumber().length() != 15) {
            throw new DomainException("The legal entity needs a 15-digit VAT number.");
        }
        String pem = ZatcaCrypto.generatePrivateKeyPem();
        String addr = b.s().getBuildingNumber() + " " + b.s().getStreetName() + ", " + b.s().getDistrict() + ", " + b.s().getCity() + " " + b.s().getPostalCode();
        String csr = ZatcaCrypto.buildCsrPem(pem, b.d().getCommonName(), b.le().getName(), b.d().getOrganizationUnit(),
                b.d().getSerialNumber(), b.le().getVatNumber(), b.d().getInvoiceTypes(), addr, b.s().getBusinessCategory(), b.s().getEnvironment());
        b.d().setPrivateKeyEncrypted(FieldProtector.protect(pem));
        b.d().setCsr(Base64.getEncoder().encodeToString(csr.getBytes(StandardCharsets.UTF_8)));
        b.d().setStatus(ZatcaDeviceStatus.CsrGenerated);
        return devices.save(b.d());
    }

    public ZatcaDevice issueComplianceCsid(long id, String otp) {
        DeviceBundle b = load(id);
        if (b.d().getStatus() != ZatcaDeviceStatus.CsrGenerated || b.d().getCsr() == null) {
            throw new DomainException("Generate the CSR first.");
        }
        String csrPem = new String(Base64.getDecoder().decode(b.d().getCsr()), StandardCharsets.UTF_8);
        ZatcaApiClient.ZatcaResponse res = api.complianceCsid(b.s().getEnvironment(), csrPem, otp.trim());
        if (!res.ok()) throw new DomainException("ZATCA refused the compliance CSID request (" + res.status() + "): " + brief(res));
        String token = res.str("binarySecurityToken");
        if (token == null) throw new DomainException("ZATCA returned no certificate.");
        String secret = res.str("secret");
        if (secret == null) throw new DomainException("ZATCA returned no secret.");
        b.d().setComplianceCsid(token);
        b.d().setComplianceSecretEncrypted(FieldProtector.protect(secret));
        b.d().setComplianceRequestId(res.str("requestID"));
        b.d().setStatus(ZatcaDeviceStatus.ComplianceIssued);
        return devices.save(b.d());
    }

    public ComplianceCheckResponse runComplianceChecks(long id) {
        DeviceBundle b = load(id);
        if ((b.d().getStatus() != ZatcaDeviceStatus.ComplianceIssued && b.d().getStatus() != ZatcaDeviceStatus.ComplianceChecked)
                || b.d().getComplianceCsid() == null) {
            throw new DomainException("Issue the compliance CSID first.");
        }
        String pem = FieldProtector.unprotect(b.d().getPrivateKeyEncrypted());
        String secret = FieldProtector.unprotect(b.d().getComplianceSecretEncrypted());
        String cert = ZatcaCrypto.certificateBase64FromToken(b.d().getComplianceCsid());
        List<CheckResult> results = new ArrayList<>();
        String pih = ZatcaDevice.DEFAULT_PIH;
        long n = 0;
        var now = Instant.now().atOffset(ZoneOffset.ofHours(3));
        LocalDate dt = now.toLocalDate();
        LocalTime tm = now.toLocalTime();

        record Pair(ZatcaInvoiceKind kind, char flag) {}
        List<Pair> kinds = List.of(
                new Pair(ZatcaInvoiceKind.Standard, b.d().getInvoiceTypes().charAt(0)),
                new Pair(ZatcaInvoiceKind.Simplified, b.d().getInvoiceTypes().charAt(1))
        );
        for (Pair p : kinds) {
            if (p.flag() != '1') continue;
            for (int type : List.of(388, 381, 383)) {
                n++;
                UblBuilder.UblParty buyer = p.kind() == ZatcaInvoiceKind.Standard
                        ? new UblBuilder.UblParty("Sample Buyer Co.", "399999999800003", "CRN", "1010000000",
                        "Sample Street", "1111", "Sample District", "Riyadh", "12345", "SA", null)
                        : new UblBuilder.UblParty("Sample Customer", null, null, null, "", null, null, "", null, "SA", null);
                UblBuilder.UblLine line = new UblBuilder.UblLine(1, "Sample item", BigDecimal.valueOf(2), "PCE",
                        BigDecimal.valueOf(100), BigDecimal.valueOf(200), BigDecimal.valueOf(30), "S", BigDecimal.valueOf(15));
                UblBuilder.UblParty seller = new UblBuilder.UblParty(
                        b.le().getName(), b.le().getVatNumber(), "CRN", b.le().getCrNumber() != null ? b.le().getCrNumber() : "1010000000",
                        b.s().getStreetName(), b.s().getBuildingNumber(), b.s().getDistrict(), b.s().getCity(),
                        b.s().getPostalCode(), "SA", b.s().getAdditionalNumber());
                UblBuilder.UblInvoice inv = new UblBuilder.UblInvoice(
                        "SIM-" + p.kind().name().substring(0, 3).toUpperCase(Locale.ROOT) + "-" + type,
                        UUID.randomUUID(), dt, tm, type, p.kind(), "SAR", BigDecimal.ONE, n, pih,
                        type == 388 ? null : "SIM-REF-1", type == 388 ? null : "Compliance check sample",
                        null, "10", seller, buyer, List.of(line));
                String unsigned = UblBuilder.serialize(UblBuilder.build(inv));
                InvoiceSigner.SignedInvoice signed = InvoiceSigner.sign(inv, unsigned, pem, cert, Instant.now());
                pih = signed.invoiceHash();
                ZatcaApiClient.ZatcaResponse res = api.complianceInvoice(b.s().getEnvironment(), b.d().getComplianceCsid(), secret, signed.invoiceHash(), inv.uuid().toString(), signed.xml());
                String errs = res.ok() ? null : (res.messages("errorMessages") != null ? res.messages("errorMessages") : brief(res));
                results.add(new CheckResult(inv.id(), p.kind().name(), res.status(), res.ok(), res.messages("warningMessages"), errs));
            }
        }
        if (!results.isEmpty() && results.stream().allMatch(CheckResult::passed)) {
            b.d().setStatus(ZatcaDeviceStatus.ComplianceChecked);
            devices.save(b.d());
        }
        return new ComplianceCheckResponse(b.d(), results);
    }

    public ZatcaDevice issueProductionCsid(long id) {
        DeviceBundle b = load(id);
        if (b.d().getStatus() != ZatcaDeviceStatus.ComplianceChecked) {
            throw new DomainException("Run the compliance checks successfully first.");
        }
        ZatcaApiClient.ZatcaResponse res = api.productionCsid(b.s().getEnvironment(), b.d().getComplianceCsid(),
                FieldProtector.unprotect(b.d().getComplianceSecretEncrypted()), b.d().getComplianceRequestId());
        if (!res.ok()) throw new DomainException("ZATCA refused the production CSID request (" + res.status() + "): " + brief(res));
        String token = res.str("binarySecurityToken");
        if (token == null) throw new DomainException("ZATCA returned no certificate.");
        String secret = res.str("secret");
        if (secret == null) throw new DomainException("ZATCA returned no secret.");
        b.d().setProductionCsid(token);
        b.d().setProductionSecretEncrypted(FieldProtector.protect(secret));
        b.d().setCertificateExpiresAt(ZatcaCrypto.parseCertificate(ZatcaCrypto.certificateBase64FromToken(token)).getNotAfter().toInstant());
        b.d().setStatus(ZatcaDeviceStatus.Active);
        return devices.save(b.d());
    }

    public ZatcaDevice revoke(long id) {
        ZatcaDevice d = devices.findById(id).orElseThrow(() -> new DomainException("Device not found."));
        d.setStatus(ZatcaDeviceStatus.Revoked);
        d.setActive(false);
        return devices.save(d);
    }

    private static String brief(ZatcaApiClient.ZatcaResponse r) {
        return r.body().length() > 400 ? r.body().substring(0, 400) : r.body();
    }
}
