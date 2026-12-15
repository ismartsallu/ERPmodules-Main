package com.erp.api.modules.ap;

import com.erp.api.shared.DomainException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class PaymentFileHelper {
    private PaymentFileHelper() {}

    public record PaymentFileRow(String paymentNumber, String supplierName, String iban, String swift,
                                 BigDecimal amount, String currency, LocalDate valueDate, String reference) {}

    public static String extension(String format) {
        return "SARIE".equalsIgnoreCase(format) ? "sar" : "csv";
    }

    public static String render(String format, String debitAccount, String batchNumber, LocalDate valueDate, List<PaymentFileRow> rows) {
        if ("SARIE".equalsIgnoreCase(format)) return sarie(debitAccount, batchNumber, valueDate, rows);
        if ("CSV".equalsIgnoreCase(format)) return csv(rows);
        throw new DomainException("Unsupported payment file format '" + format + "'.");
    }

    public static String csv(List<PaymentFileRow> rows) {
        StringBuilder sb = new StringBuilder("PaymentNumber,SupplierName,IBAN,SWIFT,Amount,Currency,ValueDate,Reference\r\n");
        DateTimeFormatter df = DateTimeFormatter.ISO_LOCAL_DATE;
        for (PaymentFileRow r : rows) {
            sb.append(q(r.paymentNumber())).append(',')
                    .append(q(r.supplierName())).append(',')
                    .append(q(r.iban())).append(',')
                    .append(q(r.swift())).append(',')
                    .append(r.amount().setScale(2, RoundingMode.HALF_UP).toPlainString()).append(',')
                    .append(r.currency()).append(',')
                    .append(r.valueDate().format(df)).append(',')
                    .append(q(r.reference())).append("\r\n");
        }
        return sb.toString();
    }

    public static long halalas(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    public static String sarie(String debitAccount, String batchNumber, LocalDate valueDate, List<PaymentFileRow> rows) {
        StringBuilder sb = new StringBuilder();
        DateTimeFormatter ymd = DateTimeFormatter.BASIC_ISO_DATE;
        sb.append('H').append("SARIE01")
                .append(lpad(debitAccount, 34))
                .append(valueDate.format(ymd))
                .append(lpad(batchNumber, 20))
                .append("\r\n");
        long total = 0;
        for (PaymentFileRow r : rows) {
            long h = halalas(r.amount());
            total += h;
            sb.append('D')
                    .append(lpad(r.paymentNumber(), 20))
                    .append(lpad(r.supplierName(), 35))
                    .append(lpad(r.iban(), 34))
                    .append(lpad(r.swift(), 11))
                    .append(String.format("%015d", h))
                    .append(lpad(r.currency(), 3))
                    .append(lpad(r.reference(), 35))
                    .append("\r\n");
        }
        sb.append('T').append(String.format("%06d", rows.size())).append(String.format("%018d", total)).append("\r\n");
        return sb.toString();
    }

    private static String q(String s) {
        if (s == null) return "";
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static String lpad(String raw, int width) {
        StringBuilder clean = new StringBuilder();
        if (raw != null) {
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                clean.append(c < ' ' || c > '~' ? '?' : c);
            }
        }
        if (clean.length() > width) return clean.substring(0, width);
        while (clean.length() < width) clean.append(' ');
        return clean.toString();
    }
}
