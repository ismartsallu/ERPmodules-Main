package com.erp.api.modules.tax;

import com.erp.api.modules.reports.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class WhtMonthlyReport implements ErpReport {
    private final TaxLineRepository lines;
    private final TaxCodeRepository codes;

    public WhtMonthlyReport(TaxLineRepository lines, TaxCodeRepository codes) {
        this.lines = lines;
        this.codes = codes;
    }

    @Override public String code() { return "wht-monthly"; }
    @Override public String title() { return "WHT monthly"; }
    @Override public String module() { return "Tax"; }
    @Override public String permission() { return TaxPerm.VIEW; }

    @Override
    public List<ReportParameter> parameters() {
        return List.of(
                new ReportParameter("from", "From date", ParamType.Date, true),
                new ReportParameter("to", "To date", ParamType.Date, true)
        );
    }

    @Override
    public ReportResult run(Map<String, String> args) {
        LocalDate start = LocalDate.parse(args.get("from"));
        LocalDate end = LocalDate.parse(args.get("to"));

        Map<Long, TaxCode> codeMap = new HashMap<>();
        codes.findAll().forEach(c -> codeMap.put(c.getId(), c));

        record Key(String month, String service) {}
        Map<Key, BigDecimal[]> grp = new TreeMap<>(Comparator.comparing(Key::month).thenComparing(Key::service));
        BigDecimal totalTaxable = BigDecimal.ZERO, totalTax = BigDecimal.ZERO;

        for (TaxLine l : lines.findByTaxDateBetweenOrderByTaxDateAscIdAsc(start, end)) {
            TaxCode c = codeMap.get(l.getTaxCodeId());
            if (c == null || c.getTaxType() != TaxKind.Wht || l.getDirection() != TaxDirection.Withheld) continue;
            String month = String.format("%04d-%02d", l.getTaxDate().getYear(), l.getTaxDate().getMonthValue());
            BigDecimal[] a = grp.computeIfAbsent(new Key(month, c.getCategory()), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            a[0] = a[0].add(l.getTaxableAmount());
            a[1] = a[1].add(l.getTaxAmount());
            totalTaxable = totalTaxable.add(l.getTaxableAmount());
            totalTax = totalTax.add(l.getTaxAmount());
        }

        List<Object[]> rows = new ArrayList<>();
        grp.forEach((k, v) -> rows.add(new Object[]{k.month(), k.service(), v[0], v[1]}));
        rows.add(new Object[]{"Total", "All service types", totalTaxable, totalTax});

        return new ReportResult(
                List.of(
                        new ReportColumn("month", "Month"),
                        new ReportColumn("service", "Service type"),
                        new ReportColumn("taxable", "Taxable amount", "number"),
                        new ReportColumn("withheld", "Withheld", "number")
                ),
                rows
        );
    }
}
