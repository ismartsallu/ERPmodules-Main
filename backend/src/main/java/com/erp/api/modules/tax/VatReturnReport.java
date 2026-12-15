package com.erp.api.modules.tax;

import com.erp.api.modules.reports.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class VatReturnReport implements ErpReport {
    private final TaxLineRepository lines;
    private final TaxCodeRepository codes;

    public VatReturnReport(TaxLineRepository lines, TaxCodeRepository codes) {
        this.lines = lines;
        this.codes = codes;
    }

    @Override public String code() { return "vat-return"; }
    @Override public String title() { return "VAT return"; }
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

        Map<String, BigDecimal[]> outByCat = new HashMap<>(); // [taxable, tax]
        BigDecimal inTaxable = BigDecimal.ZERO, inTax = BigDecimal.ZERO, inRecoverable = BigDecimal.ZERO;

        for (TaxLine l : lines.findByTaxDateBetweenOrderByTaxDateAscIdAsc(start, end)) {
            TaxCode c = codeMap.get(l.getTaxCodeId());
            if (c == null || c.getTaxType() != TaxKind.Vat || l.getDirection() == TaxDirection.Withheld) continue;
            if (l.getDirection() == TaxDirection.Output) {
                BigDecimal[] arr = outByCat.computeIfAbsent(c.getCategory(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                arr[0] = arr[0].add(l.getTaxableAmount());
                arr[1] = arr[1].add(l.getTaxAmount());
            } else if (l.getDirection() == TaxDirection.Input) {
                inTaxable = inTaxable.add(l.getTaxableAmount());
                inTax = inTax.add(l.getTaxAmount());
                inRecoverable = inRecoverable.add(l.getRecoverableAmount());
            }
        }

        List<Object[]> rows = new ArrayList<>();
        BigDecimal outTaxableSum = BigDecimal.ZERO, outTaxSum = BigDecimal.ZERO;
        for (String cat : VatCategory.ALL) {
            BigDecimal[] a = outByCat.get(cat);
            BigDecimal taxable = a == null ? BigDecimal.ZERO : a[0];
            BigDecimal tax = a == null ? BigDecimal.ZERO : a[1];
            rows.add(new Object[]{"Output", cat, taxable, tax});
            outTaxableSum = outTaxableSum.add(taxable);
            outTaxSum = outTaxSum.add(tax);
        }
        rows.add(new Object[]{"Output", "Total output VAT", outTaxableSum, outTaxSum});
        rows.add(new Object[]{"Input", "Input VAT (as incurred)", inTaxable, inTax});
        rows.add(new Object[]{"Input", "Input VAT not recoverable", null, inTax.subtract(inRecoverable)});
        rows.add(new Object[]{"Input", "Input VAT recoverable", null, inRecoverable});
        rows.add(new Object[]{"Net", "VAT payable / (refundable)", null, outTaxSum.subtract(inRecoverable)});

        return new ReportResult(
                List.of(
                        new ReportColumn("section", "Section"),
                        new ReportColumn("item", "Item"),
                        new ReportColumn("taxable", "Taxable amount", "number"),
                        new ReportColumn("vat", "VAT", "number")
                ),
                rows
        );
    }
}
