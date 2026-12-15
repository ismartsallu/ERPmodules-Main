package com.erp.api.modules.ar;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

public final class ArRules {
    private ArRules() {}

    public static final String INVOICE_DOC_TYPE = "AR_INVOICE";
    public static final String CREDIT_MEMO_DOC_TYPE = "AR_CREDIT_MEMO";
    public static final String DEBIT_MEMO_DOC_TYPE = "AR_DEBIT_MEMO";
    public static final String STANDARD_VAT_CODE = "VAT15";
    public static final String MANUAL = "MANUAL";
    public static final String SOURCE_MODULE = "AR";

    public static BigDecimal round2(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static boolean isMemo(ArTransactionClass c) {
        return c == ArTransactionClass.CreditMemo || c == ArTransactionClass.DebitMemo;
    }

    public static String docType(ArTransactionClass c) {
        return switch (c) {
            case Invoice -> INVOICE_DOC_TYPE;
            case CreditMemo -> CREDIT_MEMO_DOC_TYPE;
            case DebitMemo -> DEBIT_MEMO_DOC_TYPE;
        };
    }

    public static String prefix(ArTransactionClass c) {
        return switch (c) {
            case Invoice -> "INV";
            case CreditMemo -> "CM";
            case DebitMemo -> "DM";
        };
    }

    public static void refreshBalance(ArTransaction t) {
        int sign = t.getTxnClass() == ArTransactionClass.CreditMemo ? -1 : 1;
        BigDecimal settled = t.getAmountApplied().add(t.getAmountAdjusted());
        if (sign < 0) settled = settled.negate();
        t.setAmountDue(t.getAmount().subtract(settled));
        if (t.getAmountDue().compareTo(BigDecimal.ZERO) == 0) {
            t.setDueStatus(ArDueStatus.Closed);
        } else if (t.getAmountApplied().add(t.getAmountAdjusted()).compareTo(BigDecimal.ZERO) == 0) {
            t.setDueStatus(ArDueStatus.Open);
        } else {
            t.setDueStatus(ArDueStatus.PartiallyPaid);
        }
    }

    public static BigDecimal functionalDue(ArTransaction t) {
        return round2(t.getAmountDue().multiply(t.getRate()));
    }

    public static BigDecimal unapplied(ArReceipt r) {
        return r.getAmount().subtract(r.getAmountApplied());
    }

    public static int daysOverdue(ArTransaction t, LocalDate asOf) {
        LocalDate base = t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate();
        return (int) Math.max(0L, ChronoUnit.DAYS.between(base, asOf));
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
