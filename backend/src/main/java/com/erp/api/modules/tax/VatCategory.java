package com.erp.api.modules.tax;

import java.util.List;

public final class VatCategory {
    private VatCategory() {}
    public static final String STANDARD = "Standard";
    public static final String ZERO_RATED = "ZeroRated";
    public static final String EXEMPT = "Exempt";
    public static final String OUT_OF_SCOPE = "OutOfScope";
    public static final List<String> ALL = List.of(STANDARD, ZERO_RATED, EXEMPT, OUT_OF_SCOPE);
}
