package com.erp.api.modules.org;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.Perm;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/org")
public class OrgController {
    private final CurrencyRepository currencies;
    private final ExchangeRateRepository rates;
    private final LegalEntityRepository legalEntities;
    private final FiscalCalendarRepository calendars;
    private final AccountingPeriodRepository periods;
    private final LedgerRepository ledgers;
    private final LedgerPeriodStatusRepository statuses;
    private final OperatingUnitRepository operatingUnits;
    private final LocationRepository locations;
    private final AccessService access;
    private final EntityManager em;

    public OrgController(
            CurrencyRepository currencies,
            ExchangeRateRepository rates,
            LegalEntityRepository legalEntities,
            FiscalCalendarRepository calendars,
            AccountingPeriodRepository periods,
            LedgerRepository ledgers,
            LedgerPeriodStatusRepository statuses,
            OperatingUnitRepository operatingUnits,
            LocationRepository locations,
            AccessService access,
            EntityManager em
    ) {
        this.currencies = currencies;
        this.rates = rates;
        this.legalEntities = legalEntities;
        this.calendars = calendars;
        this.periods = periods;
        this.ledgers = ledgers;
        this.statuses = statuses;
        this.operatingUnits = operatingUnits;
        this.locations = locations;
        this.access = access;
        this.em = em;
    }

    public record CurrencyInput(
            @NotBlank @Size(min = 3, max = 3) String code,
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Size(max = 5) String symbol,
            @Min(0) @Max(4) int precision,
            Boolean isActive
    ) {}

    public record RateInput(
            @NotBlank @Size(max = 3) String fromCurrency,
            @NotBlank @Size(max = 3) String toCurrency,
            @NotBlank @Size(max = 20) String rateType,
            @NotNull LocalDate rateDate,
            @NotNull @DecimalMin("0.00000001") BigDecimal rate
    ) {}

    public record LegalEntityInput(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 30) String crNumber,
            @Size(max = 30) String vatNumber,
            @NotBlank @Size(max = 3) String functionalCurrency,
            Boolean isActive
    ) {}

    public record CalendarInput(@NotBlank @Size(max = 50) String name, @Min(1) @Max(12) int startMonth) {}
    public record LedgerInput(@NotBlank @Size(max = 100) String name, @NotNull Long legalEntityId, @NotBlank @Size(max = 3) String currency, @NotNull Long calendarId, Long coaId) {}
    public record OperatingUnitInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 150) String name, @NotNull Long legalEntityId, @NotNull Long ledgerId, Boolean isActive) {}
    public record LocationInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 150) String name, String addressLine1, String addressLine2, String city, @NotBlank @Size(max = 2) String country, Boolean isActive) {}
    public record GeneratePeriodsInput(@Min(2000) @Max(2100) int fiscalYear, boolean adjustmentPeriod) {}
    public record PeriodStatusInput(@NotNull PeriodStatus status) {}

    // ---- Currencies ----
    @GetMapping("/currencies")
    @RequirePermission(Perm.ORG_VIEW)
    public List<Currency> listCurrencies() { return currencies.findAllByOrderByCodeAsc(); }

    @PostMapping("/currencies")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<Currency> createCurrency(@Valid @RequestBody CurrencyInput i) {
        Currency c = new Currency();
        c.setCode(i.code().toUpperCase(Locale.ROOT));
        c.setName(i.name());
        c.setSymbol(i.symbol());
        c.setPrecision(i.precision());
        c.setActive(i.isActive() == null || i.isActive());
        currencies.save(c);
        return ResponseEntity.created(URI.create("/api/org/currencies/" + c.getCode())).body(c);
    }

    @PutMapping("/currencies/{code}")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public Currency updateCurrency(@PathVariable String code, @Valid @RequestBody CurrencyInput i) {
        Currency c = currencies.findById(code.toUpperCase(Locale.ROOT)).orElseThrow(NotFoundException::new);
        c.setName(i.name());
        c.setSymbol(i.symbol());
        c.setPrecision(i.precision());
        c.setActive(i.isActive() == null || i.isActive());
        return currencies.save(c);
    }

    // ---- Exchange Rates ----
    @GetMapping("/exchange-rates")
    @RequirePermission(Perm.ORG_VIEW)
    public List<ExchangeRate> listRates(@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        return rates.search(from, to, PageRequest.of(0, 500));
    }

    @PostMapping("/exchange-rates")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<ExchangeRate> createRate(@Valid @RequestBody RateInput i) {
        if (i.fromCurrency().equals(i.toCurrency())) throw new DomainException("From and To currency must differ.");
        ExchangeRate r = new ExchangeRate();
        r.setFromCurrency(i.fromCurrency());
        r.setToCurrency(i.toCurrency());
        r.setRateType(i.rateType().toUpperCase(Locale.ROOT));
        r.setRateDate(i.rateDate());
        r.setRate(i.rate());
        ExchangeRate saved = rates.save(r);
        return ResponseEntity.created(URI.create("/api/org/exchange-rates/" + saved.getId())).body(saved);
    }

    // ---- Legal Entities ----
    @GetMapping("/legal-entities")
    @RequirePermission(Perm.ORG_VIEW)
    public List<LegalEntity> listLegalEntities() { return legalEntities.findAllByOrderByIdAsc(); }

    @GetMapping("/legal-entities/{id}")
    @RequirePermission(Perm.ORG_VIEW)
    public LegalEntity getLegalEntity(@PathVariable long id) { return legalEntities.findById(id).orElseThrow(NotFoundException::new); }

    @PostMapping("/legal-entities")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<LegalEntity> createLegalEntity(@Valid @RequestBody LegalEntityInput i) {
        LegalEntity e = new LegalEntity();
        applyLegalEntity(i, e);
        LegalEntity saved = legalEntities.save(e);
        return ResponseEntity.created(URI.create("/api/org/legal-entities/" + saved.getId())).body(saved);
    }

    @PutMapping("/legal-entities/{id}")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public LegalEntity updateLegalEntity(@PathVariable long id, @Valid @RequestBody LegalEntityInput i) {
        LegalEntity e = legalEntities.findById(id).orElseThrow(NotFoundException::new);
        applyLegalEntity(i, e);
        return legalEntities.save(e);
    }

    private static void applyLegalEntity(LegalEntityInput i, LegalEntity e) {
        e.setCode(i.code());
        e.setName(i.name());
        e.setCrNumber(i.crNumber());
        e.setVatNumber(i.vatNumber());
        e.setFunctionalCurrency(i.functionalCurrency());
        e.setActive(i.isActive() == null || i.isActive());
    }

    // ---- Calendars & Periods ----
    @GetMapping("/calendars")
    @RequirePermission(Perm.ORG_VIEW)
    public List<FiscalCalendar> listCalendars() { return calendars.findAllByOrderByIdAsc(); }

    @GetMapping("/calendars/{id}")
    @RequirePermission(Perm.ORG_VIEW)
    public FiscalCalendar getCalendar(@PathVariable long id) { return calendars.findById(id).orElseThrow(NotFoundException::new); }

    @PostMapping("/calendars")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<FiscalCalendar> createCalendar(@Valid @RequestBody CalendarInput i) {
        FiscalCalendar c = new FiscalCalendar();
        c.setName(i.name());
        c.setStartMonth(i.startMonth());
        FiscalCalendar saved = calendars.save(c);
        return ResponseEntity.created(URI.create("/api/org/calendars/" + saved.getId())).body(saved);
    }

    @PutMapping("/calendars/{id}")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public FiscalCalendar updateCalendar(@PathVariable long id, @Valid @RequestBody CalendarInput i) {
        FiscalCalendar c = calendars.findById(id).orElseThrow(NotFoundException::new);
        c.setName(i.name());
        c.setStartMonth(i.startMonth());
        return calendars.save(c);
    }

    @GetMapping("/calendars/{id}/periods")
    @RequirePermission(Perm.ORG_VIEW)
    public List<AccountingPeriod> calendarPeriods(@PathVariable long id, @RequestParam(required = false) Integer year) {
        return periods.findByCalendar(id, year);
    }

    @PostMapping("/calendars/{id}/periods")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public List<AccountingPeriod> generatePeriods(@PathVariable long id, @Valid @RequestBody GeneratePeriodsInput i) {
        FiscalCalendar cal = calendars.findById(id).orElseThrow(() -> new DomainException("Calendar not found."));
        if (periods.existsByCalendarIdAndFiscalYear(id, i.fiscalYear())) {
            throw new DomainException("Periods for " + i.fiscalYear() + " already exist.");
        }
        return periods.saveAll(CalendarHelper.generate(cal, i.fiscalYear(), i.adjustmentPeriod()));
    }

    // ---- Ledgers ----
    @GetMapping("/ledgers")
    @RequirePermission(Perm.ORG_VIEW)
    public List<Ledger> listLedgers() { return ledgers.findAllByOrderByIdAsc(); }

    @GetMapping("/ledgers/{id}")
    @RequirePermission(Perm.ORG_VIEW)
    public Ledger getLedger(@PathVariable long id) { return ledgers.findById(id).orElseThrow(NotFoundException::new); }

    @PostMapping("/ledgers")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<Ledger> createLedger(@Valid @RequestBody LedgerInput i) {
        validateLedger(i);
        Ledger l = new Ledger();
        applyLedger(i, l);
        Ledger saved = ledgers.save(l);
        return ResponseEntity.created(URI.create("/api/org/ledgers/" + saved.getId())).body(saved);
    }

    @PutMapping("/ledgers/{id}")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public Ledger updateLedger(@PathVariable long id, @Valid @RequestBody LedgerInput i) {
        validateLedger(i);
        Ledger l = ledgers.findById(id).orElseThrow(NotFoundException::new);
        applyLedger(i, l);
        return ledgers.save(l);
    }

    private void validateLedger(LedgerInput i) {
        LegalEntity le = legalEntities.findById(i.legalEntityId()).orElseThrow(() -> new DomainException("Legal entity not found."));
        if (!Objects.equals(le.getFunctionalCurrency(), i.currency())) {
            throw new DomainException("Ledger currency must equal the legal entity's functional currency.");
        }
    }

    private static void applyLedger(LedgerInput i, Ledger l) {
        l.setName(i.name());
        l.setLegalEntityId(i.legalEntityId());
        l.setCurrency(i.currency());
        l.setCalendarId(i.calendarId());
        l.setCoaId(i.coaId());
    }

    @GetMapping("/ledgers/{id}/periods")
    @RequirePermission(Perm.ORG_VIEW)
    public List<Map<String, Object>> ledgerPeriods(@PathVariable long id, @RequestParam(required = false) Integer year) {
        Ledger ledger = ledgers.findById(id).orElseThrow(NotFoundException::new);
        Map<Long, PeriodStatus> map = new HashMap<>();
        for (LedgerPeriodStatus s : statuses.findByLedgerId(id)) map.put(s.getPeriodId(), s.getStatus());
        return periods.findByCalendar(ledger.getCalendarId(), year).stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            m.put("fiscalYear", p.getFiscalYear());
            m.put("periodNum", p.getPeriodNum());
            m.put("startDate", p.getStartDate());
            m.put("endDate", p.getEndDate());
            m.put("isAdjustment", p.isAdjustment());
            m.put("status", map.getOrDefault(p.getId(), PeriodStatus.NeverOpened));
            return m;
        }).toList();
    }

    @PutMapping("/ledgers/{id}/periods/{periodId}/status")
    @RequirePermission(Perm.ORG_VIEW)
    @Transactional
    public Map<String, Object> updatePeriodStatus(@PathVariable long id, @PathVariable long periodId, @Valid @RequestBody PeriodStatusInput i) {
        Ledger ledger = ledgers.findById(id).orElseThrow(() -> new DomainException("Ledger not found."));
        AccountingPeriod period = periods.findById(periodId).orElse(null);
        if (period == null || !Objects.equals(period.getCalendarId(), ledger.getCalendarId())) {
            throw new DomainException("Period does not belong to this ledger's calendar.");
        }
        String perm = (i.status() == PeriodStatus.Open || i.status() == PeriodStatus.FutureEntry) ? Perm.OPEN_PERIOD : Perm.CLOSE_PERIOD;
        access.ensure(perm, ScopeType.LegalEntity, ledger.getLegalEntityId());

        LedgerPeriodStatus row = statuses.findByLedgerIdAndPeriodId(id, periodId).orElse(null);
        PeriodStatus current = row == null ? PeriodStatus.NeverOpened : row.getStatus();
        if (!CalendarHelper.canMove(current, i.status())) {
            throw new DomainException("Period status cannot change from " + current + " to " + i.status() + ".");
        }
        if (row == null) {
            row = new LedgerPeriodStatus();
            row.setLedgerId(id);
            row.setPeriodId(periodId);
        }
        row.setStatus(i.status());
        statuses.save(row);
        return Map.of("id", period.getId(), "name", period.getName(), "status", i.status());
    }

    // ---- Operating Units ----
    @GetMapping("/operating-units")
    @RequirePermission(Perm.ORG_VIEW)
    public List<OperatingUnit> listOperatingUnits() { return operatingUnits.findAllByOrderByIdAsc(); }

    @GetMapping("/operating-units/{id}")
    @RequirePermission(Perm.ORG_VIEW)
    public OperatingUnit getOperatingUnit(@PathVariable long id) { return operatingUnits.findById(id).orElseThrow(NotFoundException::new); }

    @PostMapping("/operating-units")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<OperatingUnit> createOperatingUnit(@Valid @RequestBody OperatingUnitInput i) {
        validateOu(i);
        OperatingUnit o = new OperatingUnit();
        applyOu(i, o);
        OperatingUnit saved = operatingUnits.save(o);
        return ResponseEntity.created(URI.create("/api/org/operating-units/" + saved.getId())).body(saved);
    }

    @PutMapping("/operating-units/{id}")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public OperatingUnit updateOperatingUnit(@PathVariable long id, @Valid @RequestBody OperatingUnitInput i) {
        validateOu(i);
        OperatingUnit o = operatingUnits.findById(id).orElseThrow(NotFoundException::new);
        applyOu(i, o);
        return operatingUnits.save(o);
    }

    private void validateOu(OperatingUnitInput i) {
        Ledger l = ledgers.findById(i.ledgerId()).orElseThrow(() -> new DomainException("Ledger not found."));
        if (!Objects.equals(l.getLegalEntityId(), i.legalEntityId())) {
            throw new DomainException("Ledger belongs to a different legal entity.");
        }
    }

    private static void applyOu(OperatingUnitInput i, OperatingUnit o) {
        o.setCode(i.code());
        o.setName(i.name());
        o.setLegalEntityId(i.legalEntityId());
        o.setLedgerId(i.ledgerId());
        o.setActive(i.isActive() == null || i.isActive());
    }

    @GetMapping("/operating-units/{id}/account-defaults")
    public Map<String, Object> accountDefaults(@PathVariable long id) {
        OperatingUnit ou = operatingUnits.findById(id).orElseThrow(NotFoundException::new);
        Long coaId = ledgers.findById(ou.getLedgerId()).map(Ledger::getCoaId).orElse(null);
        Long account = queryNullableLong("SELECT liability_account_id FROM ap_setups WHERE operating_unit_id = :id", id);
        if (account == null) account = queryNullableLong("SELECT receivable_account_id FROM ar_setups WHERE operating_unit_id = :id", id);
        if (account == null) account = queryNullableLong("SELECT inventory_account_id FROM inv_orgs WHERE operating_unit_id = :id AND inventory_account_id IS NOT NULL ORDER BY id LIMIT 1", id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coaId", coaId);
        out.put("accountId", account);
        return out;
    }

    private Long queryNullableLong(String sql, long id) {
        try {
            @SuppressWarnings("unchecked")
            List<Object> rows = em.createNativeQuery(sql).setParameter("id", id).getResultList();
            if (rows.isEmpty() || rows.get(0) == null) return null;
            return ((Number) rows.get(0)).longValue();
        } catch (Exception e) {
            return null;
        }
    }

    // ---- Locations ----
    @GetMapping("/locations")
    @RequirePermission(Perm.ORG_VIEW)
    public List<Location> listLocations() { return locations.findAllByOrderByIdAsc(); }

    @GetMapping("/locations/{id}")
    @RequirePermission(Perm.ORG_VIEW)
    public Location getLocation(@PathVariable long id) { return locations.findById(id).orElseThrow(NotFoundException::new); }

    @PostMapping("/locations")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public ResponseEntity<Location> createLocation(@Valid @RequestBody LocationInput i) {
        Location l = new Location();
        applyLocation(i, l);
        Location saved = locations.save(l);
        return ResponseEntity.created(URI.create("/api/org/locations/" + saved.getId())).body(saved);
    }

    @PutMapping("/locations/{id}")
    @RequirePermission(Perm.ORG_MANAGE)
    @Transactional
    public Location updateLocation(@PathVariable long id, @Valid @RequestBody LocationInput i) {
        Location l = locations.findById(id).orElseThrow(NotFoundException::new);
        applyLocation(i, l);
        return locations.save(l);
    }

    private static void applyLocation(LocationInput i, Location l) {
        l.setCode(i.code());
        l.setName(i.name());
        l.setAddressLine1(i.addressLine1());
        l.setAddressLine2(i.addressLine2());
        l.setCity(i.city());
        l.setCountry(i.country());
        l.setActive(i.isActive() == null || i.isActive());
    }
}
