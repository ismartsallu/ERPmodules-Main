package com.erp.api.modules.demo;

import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CoaService;
import com.erp.api.shared.CurrentUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DemoContext {
    private final CoaService coaService;
    private final String userPassword;

    public long adminUserId;
    public long legalEntityId;
    public long calendarId;
    public long coaId;
    public long ledgerId;
    public long budgetVersionId;

    public final Map<String, Long> operatingUnits = new HashMap<>();
    public final Map<String, Long> locations = new HashMap<>();
    public final Map<String, Long> roles = new HashMap<>();
    public final Map<String, Long> users = new HashMap<>();
    public final Map<String, Long> employees = new HashMap<>();
    public final Map<Integer, Long> periodByMonth = new HashMap<>();
    private final Map<String, Long> accounts = new HashMap<>();

    public DemoContext(CoaService coaService, String userPassword) {
        this.coaService = coaService;
        this.userPassword = userPassword;
    }

    public String getUserPassword() { return userPassword; }

    public LocalDate d(int month, int day) {
        return LocalDate.of(2026, month, day);
    }

    public void actAs(long userId) {
        CurrentUser.actAs(userId);
    }

    public long acc(String key) {
        Long cached = accounts.get(key);
        if (cached != null) return cached;
        String[] parts = key.split("\\.");
        String cc = parts.length == 2 ? parts[0] : "000";
        String acct = parts.length == 2 ? parts[1] : parts[0];
        CodeCombination cmb = coaService.getOrCreateCombination(coaId, List.of("01", cc, acct, "000", "0000", "00"));
        accounts.put(key, cmb.getId());
        return cmb.getId();
    }
}
