package com.erp.api.modules.gl;

import java.util.List;

public final class JournalSources {
    private JournalSources() {}
    public static final String MANUAL = "MANUAL";
    public static final String SPREADSHEET = "SPREADSHEET";
    public static final String RECURRING = "RECURRING";
    public static final String REVERSAL = "REVERSAL";
    public static final String OPENING = "OPENING";
    public static final String PAYABLES = "PAYABLES";
    public static final String RECEIVABLES = "RECEIVABLES";
    public static final String INVENTORY = "INVENTORY";
    public static final String PAYROLL = "PAYROLL";
    public static final List<String> ALL = List.of(MANUAL, SPREADSHEET, RECURRING, REVERSAL, OPENING, PAYABLES, RECEIVABLES, INVENTORY, PAYROLL);
}
