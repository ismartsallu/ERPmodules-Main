package com.erp.api.modules.tax;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;

@Service
public class TaxService {
    private final TaxCodeRepository codes;
    private final TaxRateRepository rates;
    private final WhtRateRepository whtRates;
    private final TaxLineRepository lines;

    public TaxService(
            TaxCodeRepository codes,
            TaxRateRepository rates,
            WhtRateRepository whtRates,
            TaxLineRepository lines
    ) {
        this.codes = codes;
        this.rates = rates;
        this.whtRates = whtRates;
        this.lines = lines;
    }

    public record CalcResult(BigDecimal rate, BigDecimal taxable, BigDecimal tax, BigDecimal recoverable) {}
    public record WhtResult(BigDecimal rate, BigDecimal withheld) {}

    public record TaxLineRecord(
            String sourceModule,
            String documentType,
            long documentId,
            String lineRef,
            String taxCode,
            TaxDirection direction,
            LocalDate taxDate,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal recoverableAmount,
            String currency,
            String partyName,
            String partyVatNumber
    ) {}

    public CalcResult calculate(String taxCode, LocalDate date, BigDecimal amount, boolean inclusive) {
        TaxCode code = activeCode(taxCode);
        BigDecimal rate = vatRate(code, date);
        BigDecimal hundred = BigDecimal.valueOf(100);
        BigDecimal taxable = inclusive
                ? round(amount.multiply(hundred).divide(hundred.add(rate), 8, RoundingMode.HALF_UP))
                : round(amount);
        BigDecimal tax = inclusive
                ? round(amount).subtract(taxable)
                : round(taxable.multiply(rate).divide(hundred, 8, RoundingMode.HALF_UP));
        BigDecimal recoverable = round(tax.multiply(code.getRecoverablePercent()).divide(hundred, 8, RoundingMode.HALF_UP));
        return new CalcResult(rate, taxable, tax, recoverable);
    }

    public WhtResult wht(String serviceType, Residency residency, LocalDate date, BigDecimal amount) {
        BigDecimal rate = whtRates.findByServiceTypeAndResidency(serviceType, residency).stream()
                .filter(r -> !r.getEffectiveFrom().isAfter(date) && (r.getEffectiveTo() == null || !r.getEffectiveTo().isBefore(date)))
                .map(WhtRate::getRate)
                .findFirst()
                .orElseThrow(() -> new DomainException("No WHT rate for " + serviceType + " (" + residency + ") on " + date + "."));
        BigDecimal withheld = round(amount.multiply(rate).divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP));
        return new WhtResult(rate, withheld);
    }

    @Transactional
    public long record(TaxLineRecord r) {
        if (!"AP".equals(r.sourceModule()) && !"AR".equals(r.sourceModule())) {
            throw new DomainException("Source module must be AP or AR.");
        }
        TaxCode code = activeCode(r.taxCode());
        TaxKind wantKind = r.direction() == TaxDirection.Withheld ? TaxKind.Wht : TaxKind.Vat;
        if (code.getTaxType() != wantKind) {
            throw new DomainException(wantKind == TaxKind.Wht ? "Withheld lines need a WHT tax code." : "VAT lines need a VAT tax code.");
        }
        if (r.direction() != TaxDirection.Input && r.recoverableAmount().compareTo(BigDecimal.ZERO) != 0) {
            throw new DomainException("Only input VAT can be recoverable.");
        }
        if (r.recoverableAmount().abs().compareTo(r.taxAmount().abs()) > 0) {
            throw new DomainException("Recoverable amount cannot exceed the tax amount.");
        }

        TaxLine line = new TaxLine();
        line.setSourceModule(r.sourceModule());
        line.setDocumentType(r.documentType().toUpperCase(Locale.ROOT));
        line.setDocumentId(r.documentId());
        line.setLineRef(r.lineRef());
        line.setTaxCodeId(code.getId());
        line.setDirection(r.direction());
        line.setTaxDate(r.taxDate());
        line.setTaxableAmount(r.taxableAmount());
        line.setTaxAmount(r.taxAmount());
        line.setRecoverableAmount(r.recoverableAmount());
        line.setCurrency(r.currency().toUpperCase(Locale.ROOT));
        line.setPartyName(r.partyName());
        line.setPartyVatNumber(r.partyVatNumber());
        lines.save(line);
        return line.getId();
    }

    public static void ensureRange(LocalDate from, LocalDate to) {
        if (to != null && to.isBefore(from)) {
            throw new DomainException("Effective end must be on or after the effective start.");
        }
    }

    public static boolean overlaps(LocalDate from, LocalDate to, LocalDate otherFrom, LocalDate otherTo) {
        LocalDate end = to == null ? LocalDate.MAX : to;
        LocalDate otherEnd = otherTo == null ? LocalDate.MAX : otherTo;
        return !from.isAfter(otherEnd) && !otherFrom.isAfter(end);
    }

    public static BigDecimal round(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private TaxCode activeCode(String code) {
        return codes.findByCodeAndIsActiveTrue(code.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new DomainException("Unknown or inactive tax code " + code + "."));
    }

    private BigDecimal vatRate(TaxCode code, LocalDate date) {
        return rates.findByTaxCodeIdOrderByEffectiveFromAsc(code.getId()).stream()
                .filter(r -> !r.getEffectiveFrom().isAfter(date) && (r.getEffectiveTo() == null || !r.getEffectiveTo().isBefore(date)))
                .map(TaxRate::getRate)
                .findFirst()
                .orElseThrow(() -> new DomainException("No rate for tax code " + code.getCode() + " on " + date + "."));
    }
}
