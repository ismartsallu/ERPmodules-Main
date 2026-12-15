package com.erp.api.modules.tax;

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
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/tax")
public class TaxController {
    private final TaxCodeRepository codes;
    private final TaxRateRepository rates;
    private final WhtRateRepository whtRates;
    private final TaxLineRepository lines;
    private final TaxService taxService;

    public TaxController(
            TaxCodeRepository codes,
            TaxRateRepository rates,
            WhtRateRepository whtRates,
            TaxLineRepository lines,
            TaxService taxService
    ) {
        this.codes = codes;
        this.rates = rates;
        this.whtRates = whtRates;
        this.lines = lines;
        this.taxService = taxService;
    }

    public record TaxCodeInput(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 150) String name,
            @NotNull TaxKind taxType,
            @NotBlank @Size(max = 50) String category,
            @DecimalMin("0") @DecimalMax("100") BigDecimal recoverablePercent,
            Boolean isActive,
            Long inputAccountId,
            Long outputAccountId,
            Long whtPayableAccountId
    ) {}

    public record TaxRateInput(
            @Min(1) long taxCodeId,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal rate,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    public record WhtRateInput(
            @NotBlank @Size(max = 100) String serviceType,
            @NotNull Residency residency,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal rate,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    public record CalculateInput(@NotBlank @Size(max = 30) String taxCode, @NotNull LocalDate date, @NotNull BigDecimal amount, boolean inclusive) {}

    @GetMapping("/codes")
    @RequirePermission(TaxPerm.VIEW)
    public List<TaxCode> listCodes() {
        return codes.findAllByOrderByCodeAsc();
    }

    @GetMapping("/codes/{id}")
    @RequirePermission(TaxPerm.VIEW)
    public TaxCode getCode(@PathVariable long id) {
        return codes.findById(id).orElseThrow(NotFoundException::new);
    }

    @PostMapping("/codes")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<TaxCode> createCode(@Valid @RequestBody TaxCodeInput i) {
        TaxCode c = new TaxCode();
        applyCode(c, i);
        codes.save(c);
        return ResponseEntity.created(URI.create("/api/tax/codes/" + c.getId())).body(c);
    }

    @PutMapping("/codes/{id}")
    @RequirePermission(TaxPerm.MANAGE)
    public TaxCode updateCode(@PathVariable long id, @Valid @RequestBody TaxCodeInput i) {
        TaxCode c = codes.findById(id).orElseThrow(NotFoundException::new);
        if (!i.code().toUpperCase(Locale.ROOT).equals(c.getCode()) || i.taxType() != c.getTaxType()) {
            throw new DomainException("Tax code and type cannot be changed; create a new code instead.");
        }
        applyCode(c, i);
        return codes.save(c);
    }

    @DeleteMapping("/codes/{id}")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<Void> deleteCode(@PathVariable long id) {
        TaxCode c = codes.findById(id).orElseThrow(NotFoundException::new);
        codes.delete(c);
        return ResponseEntity.noContent().build();
    }

    private static void applyCode(TaxCode c, TaxCodeInput i) {
        if (i.taxType() == TaxKind.Vat && !VatCategory.ALL.contains(i.category())) {
            throw new DomainException("VAT category must be one of: " + String.join(", ", VatCategory.ALL) + ".");
        }
        c.setCode(i.code().toUpperCase(Locale.ROOT));
        c.setName(i.name());
        c.setTaxType(i.taxType());
        c.setCategory(i.category());
        c.setRecoverablePercent(i.recoverablePercent() != null ? i.recoverablePercent() : BigDecimal.valueOf(100));
        c.setActive(i.isActive() == null || i.isActive());
        c.setInputAccountId(i.inputAccountId());
        c.setOutputAccountId(i.outputAccountId());
        c.setWhtPayableAccountId(i.whtPayableAccountId());
    }

    @GetMapping("/rates")
    @RequirePermission(TaxPerm.VIEW)
    public List<TaxRate> listRates(@RequestParam(required = false) Long taxCodeId) {
        return taxCodeId == null
                ? rates.findAllByOrderByTaxCodeIdAscEffectiveFromAsc()
                : rates.findByTaxCodeIdOrderByEffectiveFromAsc(taxCodeId);
    }

    @PostMapping("/rates")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<TaxRate> createRate(@Valid @RequestBody TaxRateInput i) {
        ensureRate(0, i);
        TaxRate r = new TaxRate();
        r.setTaxCodeId(i.taxCodeId());
        r.setRate(i.rate());
        r.setEffectiveFrom(i.effectiveFrom());
        r.setEffectiveTo(i.effectiveTo());
        rates.save(r);
        return ResponseEntity.created(URI.create("/api/tax/rates/" + r.getId())).body(r);
    }

    @PutMapping("/rates/{id}")
    @RequirePermission(TaxPerm.MANAGE)
    public TaxRate updateRate(@PathVariable long id, @Valid @RequestBody TaxRateInput i) {
        TaxRate r = rates.findById(id).orElseThrow(NotFoundException::new);
        if (i.taxCodeId() != r.getTaxCodeId()) throw new DomainException("A rate cannot move to another tax code.");
        ensureRate(id, i);
        r.setRate(i.rate());
        r.setEffectiveFrom(i.effectiveFrom());
        r.setEffectiveTo(i.effectiveTo());
        return rates.save(r);
    }

    @DeleteMapping("/rates/{id}")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<Void> deleteRate(@PathVariable long id) {
        TaxRate r = rates.findById(id).orElseThrow(NotFoundException::new);
        rates.delete(r);
        return ResponseEntity.noContent().build();
    }

    private void ensureRate(long id, TaxRateInput i) {
        TaxService.ensureRange(i.effectiveFrom(), i.effectiveTo());
        boolean overlaps = rates.findByTaxCodeIdOrderByEffectiveFromAsc(i.taxCodeId()).stream()
                .filter(r -> r.getId() != id)
                .anyMatch(r -> TaxService.overlaps(i.effectiveFrom(), i.effectiveTo(), r.getEffectiveFrom(), r.getEffectiveTo()));
        if (overlaps) throw new DomainException("Rate dates overlap an existing rate for this tax code.");
    }

    @GetMapping("/wht-rates")
    @RequirePermission(TaxPerm.VIEW)
    public List<WhtRate> listWhtRates() {
        return whtRates.findAllByOrderByServiceTypeAscResidencyAscEffectiveFromAsc();
    }

    @PostMapping("/wht-rates")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<WhtRate> createWhtRate(@Valid @RequestBody WhtRateInput i) {
        ensureWht(0, i);
        WhtRate r = new WhtRate();
        r.setServiceType(i.serviceType().trim());
        r.setResidency(i.residency());
        r.setRate(i.rate());
        r.setEffectiveFrom(i.effectiveFrom());
        r.setEffectiveTo(i.effectiveTo());
        whtRates.save(r);
        return ResponseEntity.created(URI.create("/api/tax/wht-rates/" + r.getId())).body(r);
    }

    @PutMapping("/wht-rates/{id}")
    @RequirePermission(TaxPerm.MANAGE)
    public WhtRate updateWhtRate(@PathVariable long id, @Valid @RequestBody WhtRateInput i) {
        WhtRate r = whtRates.findById(id).orElseThrow(NotFoundException::new);
        ensureWht(id, i);
        r.setServiceType(i.serviceType().trim());
        r.setResidency(i.residency());
        r.setRate(i.rate());
        r.setEffectiveFrom(i.effectiveFrom());
        r.setEffectiveTo(i.effectiveTo());
        return whtRates.save(r);
    }

    @DeleteMapping("/wht-rates/{id}")
    @RequirePermission(TaxPerm.MANAGE)
    public ResponseEntity<Void> deleteWhtRate(@PathVariable long id) {
        WhtRate r = whtRates.findById(id).orElseThrow(NotFoundException::new);
        whtRates.delete(r);
        return ResponseEntity.noContent().build();
    }

    private void ensureWht(long id, WhtRateInput i) {
        TaxService.ensureRange(i.effectiveFrom(), i.effectiveTo());
        boolean overlaps = whtRates.findByServiceTypeAndResidency(i.serviceType().trim(), i.residency()).stream()
                .filter(r -> r.getId() != id)
                .anyMatch(r -> TaxService.overlaps(i.effectiveFrom(), i.effectiveTo(), r.getEffectiveFrom(), r.getEffectiveTo()));
        if (overlaps) throw new DomainException("WHT rate dates overlap an existing rate for this service type and residency.");
    }

    @PostMapping("/calculate")
    @RequirePermission(TaxPerm.VIEW)
    public TaxService.CalcResult calculate(@Valid @RequestBody CalculateInput i) {
        return taxService.calculate(i.taxCode(), i.date(), i.amount(), i.inclusive());
    }

    @GetMapping("/lines")
    @RequirePermission(TaxPerm.VIEW)
    public List<TaxLine> listLines(@RequestParam LocalDate from, @RequestParam LocalDate to, @RequestParam(required = false) String direction) {
        TaxService.ensureRange(from, to);
        TaxDirection dir = null;
        if (direction != null && !direction.isBlank()) {
            try { dir = TaxDirection.valueOf(capitalize(direction)); }
            catch (IllegalArgumentException e) { throw new DomainException("Direction must be Input, Output or Withheld."); }
        }
        TaxDirection finalDir = dir;
        return lines.findByTaxDateBetweenOrderByTaxDateAscIdAsc(from, to).stream()
                .filter(l -> finalDir == null || l.getDirection() == finalDir)
                .toList();
    }

    @PostMapping("/seed-ksa")
    @RequirePermission(TaxPerm.MANAGE)
    @Transactional
    public Map<String, Integer> seedKsa() {
        int codesCreated = 0, ratesCreated = 0, whtCreated = 0;
        LocalDate from2018 = LocalDate.of(2018, 1, 1);

        record RateSeed(BigDecimal rate, LocalDate from, LocalDate to) {}
        record VatSeed(String code, String name, String category, BigDecimal rec, List<RateSeed> rates) {}

        List<VatSeed> vat = List.of(
                new VatSeed("VAT15", "VAT 15% standard-rated", VatCategory.STANDARD, BigDecimal.valueOf(100), List.of(
                        new RateSeed(BigDecimal.valueOf(5), from2018, LocalDate.of(2020, 6, 30)),
                        new RateSeed(BigDecimal.valueOf(15), LocalDate.of(2020, 7, 1), null))),
                new VatSeed("VAT0", "VAT 0% zero-rated", VatCategory.ZERO_RATED, BigDecimal.valueOf(100), List.of(
                        new RateSeed(BigDecimal.ZERO, from2018, null))),
                new VatSeed("EXEMPT", "VAT exempt", VatCategory.EXEMPT, BigDecimal.ZERO, List.of(
                        new RateSeed(BigDecimal.ZERO, from2018, null))),
                new VatSeed("OOS", "Outside scope of VAT", VatCategory.OUT_OF_SCOPE, BigDecimal.ZERO, List.of(
                        new RateSeed(BigDecimal.ZERO, from2018, null)))
        );

        for (VatSeed s : vat) {
            TaxCode code = codes.findByCode(s.code()).orElse(null);
            if (code == null) {
                code = new TaxCode();
                code.setCode(s.code());
                code.setName(s.name());
                code.setTaxType(TaxKind.Vat);
                code.setCategory(s.category());
                code.setRecoverablePercent(s.rec());
                codes.saveAndFlush(code);
                codesCreated++;
            }
            for (RateSeed rs : s.rates()) {
                if (rates.existsByTaxCodeIdAndEffectiveFrom(code.getId(), rs.from())) continue;
                TaxRate r = new TaxRate();
                r.setTaxCodeId(code.getId());
                r.setRate(rs.rate());
                r.setEffectiveFrom(rs.from());
                r.setEffectiveTo(rs.to());
                rates.save(r);
                ratesCreated++;
            }
        }

        LocalDate wht2020 = LocalDate.of(2020, 1, 1);
        Map<String, BigDecimal> whts = Map.of(
                "Royalties", BigDecimal.valueOf(15),
                "Technical services", BigDecimal.valueOf(5),
                "Rent", BigDecimal.valueOf(5),
                "Management fees", BigDecimal.valueOf(20),
                "Related-party technical services", BigDecimal.valueOf(15)
        );
        for (Map.Entry<String, BigDecimal> e : whts.entrySet()) {
            if (whtRates.existsByServiceTypeAndResidencyAndEffectiveFrom(e.getKey(), Residency.NonResident, wht2020)) continue;
            WhtRate r = new WhtRate();
            r.setServiceType(e.getKey());
            r.setResidency(Residency.NonResident);
            r.setRate(e.getValue());
            r.setEffectiveFrom(wht2020);
            whtRates.save(r);
            whtCreated++;
        }
        return Map.of("codesCreated", codesCreated, "ratesCreated", ratesCreated, "whtRatesCreated", whtCreated);
    }

    private static String capitalize(String s) {
        String low = s.trim().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(low.charAt(0)) + low.substring(1);
    }
}
