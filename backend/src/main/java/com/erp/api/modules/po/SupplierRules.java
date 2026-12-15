package com.erp.api.modules.po;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Pattern;

public final class SupplierRules {
    private SupplierRules() {}

    private static final Pattern KSA_VAT = Pattern.compile("^3[0-9]{13}3$");
    private static final Pattern IBAN_BASIC = Pattern.compile("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$");

    public static String normaliseIban(String v) {
        return v == null ? "" : v.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
    }

    public static boolean isValidKsaVat(String v) {
        if (v == null || v.isBlank()) return false;
        return KSA_VAT.matcher(v.trim().toUpperCase(Locale.ROOT)).matches();
    }

    public static boolean isValidIban(String raw) {
        String s = normaliseIban(raw);
        if (!IBAN_BASIC.matcher(s).matches()) return false;
        if (s.startsWith("SA") && s.length() != 24) return false;
        String moved = s.substring(4) + s.substring(0, 4);
        StringBuilder numeric = new StringBuilder();
        for (int i = 0; i < moved.length(); i++) {
            char c = moved.charAt(i);
            if (c >= '0' && c <= '9') numeric.append(c);
            else if (c >= 'A' && c <= 'Z') numeric.append((c - 'A') + 10);
            else return false;
        }
        return new BigInteger(numeric.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
    }

    public static String normaliseName(String s) {
        if (s == null) return "";
        return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
    }
}
