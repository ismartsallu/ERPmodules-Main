package com.erp.api.modules.zatca;

import com.erp.api.modules.org.*;
import com.erp.api.modules.tax.TaxCode;
import com.erp.api.modules.tax.TaxCodeRepository;
import com.erp.api.modules.tax.VatCategory;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ZatcaDocumentFactory {
    private final ZatcaArProvider arProvider;
    private final OperatingUnitRepository ous;
    private final LegalEntityRepository entities;
    private final ZatcaSetupRepository setups;
    private final TaxCodeRepository taxCodes;

    public ZatcaDocumentFactory(
            ZatcaArProvider arProvider,
            OperatingUnitRepository ous,
            LegalEntityRepository entities,
            ZatcaSetupRepository setups,
            TaxCodeRepository taxCodes
    ) {
        this.arProvider = arProvider;
        this.ous = ous;
        this.entities = entities;
        this.setups = setups;
        this.taxCodes = taxCodes;
    }

    public record LoadedInvoice(UblBuilder.UblInvoice invoice, ZatcaSetup setup, long legalEntityId, long operatingUnitId) {}

    public LoadedInvoice load(long transactionId, long icv, String pih, UUID uuid) {
        ZatcaArProvider.ArTxnInfo t = arProvider.loadTransaction(transactionId)
                .orElseThrow(() -> new DomainException("Transaction not found."));
        OperatingUnit ou = ous.findById(t.operatingUnitId()).orElseThrow();
        LegalEntity le = entities.findById(ou.getLegalEntityId()).orElseThrow();
        ZatcaSetup setup = setups.findByLegalEntityId(le.getId())
                .orElseThrow(() -> new DomainException("ZATCA setup is missing."));

        Set<String> codes = new HashSet<>();
        t.lines().forEach(l -> codes.add(l.taxCode()));
        Map<String, String> cats = new HashMap<>();
        if (!codes.isEmpty()) taxCodes.findByCodeIn(codes).forEach(c -> cats.put(c.getCode(), c.getCategory()));

        int type = switch (t.txnClass()) {
            case "CreditMemo" -> 381;
            case "DebitMemo" -> 383;
            default -> 388;
        };
        Instant baseTime = t.completedAt() != null ? t.completedAt() : Instant.now();
        var ksaDateTime = baseTime.atOffset(ZoneOffset.ofHours(3)).toLocalDateTime();
        LocalTime issueTime = t.transactionDate().equals(ksaDateTime.toLocalDate())
                ? ksaDateTime.toLocalTime()
                : LocalTime.of(12, 0);

        List<UblBuilder.UblLine> ublLines = new ArrayList<>();
        for (ZatcaArProvider.ArLineInfo l : t.lines()) {
            String cat = cats.get(l.taxCode());
            if (cat == null) throw new DomainException("Tax code '" + l.taxCode() + "' not found.");
            ublLines.add(new UblBuilder.UblLine(
                    l.lineNumber(),
                    l.description(),
                    l.quantity().abs(),
                    unitCode(l.uomCode()),
                    l.unitPrice().abs(),
                    l.amount().abs(),
                    l.taxAmount().abs(),
                    UblBuilder.categoryCode(cat),
                    VatCategory.STANDARD.equals(cat) ? l.taxRate() : BigDecimal.ZERO
            ));
        }

        if (le.getCrNumber() == null || le.getCrNumber().isBlank()) {
            throw new DomainException("The legal entity needs a commercial registration (CR) number for e-invoicing.");
        }
        UblBuilder.UblParty seller = new UblBuilder.UblParty(
                le.getName(), le.getVatNumber(), "CRN", le.getCrNumber(),
                setup.getStreetName(), setup.getBuildingNumber(), setup.getDistrict(),
                setup.getCity(), setup.getPostalCode(), "SA", setup.getAdditionalNumber());

        String idScheme = null, idValue = null;
        if (t.customerCrNumber() != null && !t.customerCrNumber().isBlank()) {
            idScheme = "CRN"; idValue = t.customerCrNumber();
        } else if (t.customerNationalId() != null && !t.customerNationalId().isBlank()) {
            idScheme = "NAT"; idValue = t.customerNationalId();
        }
        UblBuilder.UblParty buyer = new UblBuilder.UblParty(
                t.customerName(),
                t.customerVatNumber() == null || t.customerVatNumber().isBlank() ? null : t.customerVatNumber(),
                idScheme, idValue,
                t.addressLine1(), t.buildingNumber(), t.district(), t.city(),
                t.postalCode(), t.countryCode(), t.additionalNumber());

        BigDecimal rate = t.rate() == null || t.rate().compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ONE : t.rate();
        UblBuilder.UblInvoice inv = new UblBuilder.UblInvoice(
                t.number(), uuid, t.transactionDate(), issueTime, type, t.zatcaKind(),
                t.currency(), rate, icv, pih, t.referenceNumber(), t.creditReason(), t.supplyDate(),
                t.zatcaKind() == ZatcaInvoiceKind.Standard ? "30" : "10", seller, buyer, ublLines);
        return new LoadedInvoice(inv, setup, le.getId(), t.operatingUnitId());
    }

    private static String unitCode(String uom) {
        if (uom != null && uom.length() >= 2 && uom.length() <= 3 && uom.chars().allMatch(Character::isLetter)) {
            return uom.toUpperCase(Locale.ROOT);
        }
        return "PCE";
    }
}
