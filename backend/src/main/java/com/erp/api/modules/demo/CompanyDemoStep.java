package com.erp.api.modules.demo;

import com.erp.api.modules.org.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Component
public class CompanyDemoStep implements DemoStep {
    private final CurrencyRepository currencies;
    private final LegalEntityRepository legalEntities;
    private final FiscalCalendarRepository calendars;
    private final AccountingPeriodRepository periods;
    private final LocationRepository locations;
    private final ExchangeRateRepository rates;

    public CompanyDemoStep(
            CurrencyRepository currencies,
            LegalEntityRepository legalEntities,
            FiscalCalendarRepository calendars,
            AccountingPeriodRepository periods,
            LocationRepository locations,
            ExchangeRateRepository rates
    ) {
        this.currencies = currencies;
        this.legalEntities = legalEntities;
        this.calendars = calendars;
        this.periods = periods;
        this.locations = locations;
        this.rates = rates;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        ensureCurrency("SAR", "Saudi Riyal", "SAR");
        ensureCurrency("USD", "US Dollar", "$");
        ensureCurrency("EUR", "Euro", "€");

        LegalEntity le = new LegalEntity();
        le.setCode("ANT");
        le.setName("Al Noor Trading Co.");
        le.setCrNumber("1010123456");
        le.setVatNumber("300123456700003");
        le.setFunctionalCurrency("SAR");
        le = legalEntities.save(le);

        FiscalCalendar cal = new FiscalCalendar();
        cal.setName("ANT Calendar (Jan-Dec)");
        cal.setStartMonth(1);
        cal = calendars.save(cal);
        periods.saveAll(CalendarHelper.generate(cal, 2026, true));

        saveLoc("RUH-HQ", "Riyadh HQ", "King Fahd Road, Al Olaya District", "Riyadh");
        saveLoc("RUH-WH", "Riyadh Warehouse", "Second Industrial City", "Riyadh");
        saveLoc("JED-BR", "Jeddah Branch", "Prince Sultan Street, Al Rawdah District", "Jeddah");
        saveLoc("DMM-YD", "Dammam Yard", "First Industrial City", "Dammam");

        BigDecimal[] eur = {
                new BigDecimal("4.02"), new BigDecimal("4.05"), new BigDecimal("4.08"), new BigDecimal("4.11"),
                new BigDecimal("4.09"), new BigDecimal("4.06"), new BigDecimal("4.10"), new BigDecimal("4.13"),
                new BigDecimal("4.15"), new BigDecimal("4.12"), new BigDecimal("4.10")
        };
        for (int m = 0; m <= 10; m++) {
            LocalDate d = m == 0 ? LocalDate.of(2025, 12, 31) : LocalDate.of(2026, m, 1);
            ExchangeRate usdRate = new ExchangeRate();
            usdRate.setFromCurrency("USD");
            usdRate.setToCurrency("SAR");
            usdRate.setRateType("CORPORATE");
            usdRate.setRateDate(d);
            usdRate.setRate(new BigDecimal("3.75"));
            rates.save(usdRate);

            ExchangeRate eurRate = new ExchangeRate();
            eurRate.setFromCurrency("EUR");
            eurRate.setToCurrency("SAR");
            eurRate.setRateType("CORPORATE");
            eurRate.setRateDate(d);
            eurRate.setRate(eur[m]);
            rates.save(eurRate);
        }

        c.legalEntityId = le.getId();
        c.calendarId = cal.getId();
        for (Location l : locations.findAllByOrderByIdAsc()) {
            c.locations.put(l.getCode(), l.getId());
        }
    }

    private void ensureCurrency(String code, String name, String symbol) {
        if (currencies.existsById(code)) return;
        Currency cur = new Currency();
        cur.setCode(code);
        cur.setName(name);
        cur.setSymbol(symbol);
        currencies.save(cur);
    }

    private void saveLoc(String code, String name, String addr, String city) {
        Location l = new Location();
        l.setCode(code);
        l.setName(name);
        l.setAddressLine1(addr);
        l.setCity(city);
        l.setCountry("SA");
        locations.save(l);
    }
}
