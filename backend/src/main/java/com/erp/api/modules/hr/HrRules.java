package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.SupplierRules;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

public final class HrRules {
    private HrRules() {}

    public static final String RUN_DOC = "PAYROLL_RUN";
    public static final String LOAN_DOC = "EMP_LOAN";
    public static final String SETTLEMENT_DOC = "FINAL_SETTLEMENT";
    public static final String LEAVE_DOC = "LEAVE_REQUEST";
    public static final ZoneOffset RIYADH = ZoneOffset.ofHours(3);
    private static final Pattern ALPHA2 = Pattern.compile("^[A-Z]{2}$");
    private static final Pattern TEN_DIGITS = Pattern.compile("^\\d{10}$");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record VisibleScope(List<Long> ous, boolean includeNone) {
        public boolean canSee(Employee e) {
            return e.getOperatingUnitId() != null ? ous.contains(e.getOperatingUnitId()) : includeNone;
        }
    }

    public static LocalDate todayUtc() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    public static LocalDate todayRiyadh() {
        return LocalDate.now(RIYADH);
    }

    public static Instant atRiyadh(LocalDate d, LocalTime t) {
        return ZonedDateTime.of(d, t, RIYADH).toInstant();
    }

    public static Instant fromLocalRiyadh(LocalDateTime local) {
        return ZonedDateTime.of(local, RIYADH).toInstant();
    }

    public static LocalDate localDateRiyadh(Instant p) {
        return p.atOffset(RIYADH).toLocalDate();
    }

    public static LocalDate monthEnd(int year, int month) {
        return LocalDate.of(year, month, 1).plusMonths(1).minusDays(1);
    }

    public static BigDecimal round2(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static String nationality(String v) {
        String n = (v == null || v.isBlank() ? "SA" : v.trim()).toUpperCase(Locale.ROOT);
        if (!ALPHA2.matcher(n).matches()) {
            throw new DomainException("Nationality must be an ISO 3166 two-letter country code.");
        }
        return n;
    }

    public static void checkNationalId(String id, String nat) {
        if (id == null || id.isBlank()) return;
        String s = id.trim();
        if (!TEN_DIGITS.matcher(s).matches()) {
            throw new DomainException("National ID / Iqama number must be exactly 10 digits.");
        }
        if ("SA".equals(nat) && s.charAt(0) != '1') {
            throw new DomainException("A Saudi national ID must start with 1.");
        }
        if (!"SA".equals(nat) && s.charAt(0) != '2') {
            throw new DomainException("An Iqama number must start with 2.");
        }
    }

    public static String normalizeIban(String iban) {
        return SupplierRules.normaliseIban(iban);
    }

    public static boolean isValidKsaIban(String iban) {
        String s = normalizeIban(iban);
        return s.startsWith("SA") && s.length() == 24 && SupplierRules.isValidIban(s);
    }

    public static String maskIban(String last4) {
        return "SA" + "*".repeat(18) + (last4 == null ? "" : last4);
    }

    public static VisibleScope visibleCore(OperatingUnitRepository ousRepo, AccessService access, String perm) {
        boolean global = access.can(perm, ScopeType.Global, null);
        List<Long> ok = new ArrayList<>();
        for (OperatingUnit o : ousRepo.findAll()) {
            if (global || access.can(perm, ScopeType.OperatingUnit, o.getId())) ok.add(o.getId());
        }
        if (!global && ok.isEmpty()) throw new ForbiddenException();
        return new VisibleScope(ok, global);
    }

    public static VisibleScope visiblePayroll(OperatingUnitRepository ousRepo, AccessService access, String perm) {
        List<Long> all = ousRepo.findAll().stream().map(OperatingUnit::getId).toList();
        List<Long> ok = new ArrayList<>();
        for (Long id : all) {
            if (access.can(perm, ScopeType.OperatingUnit, id)) ok.add(id);
        }
        boolean includeNone = (ok.size() == all.size()) || access.can(perm, ScopeType.Global, null);
        if (ok.isEmpty() && !includeNone) throw new ForbiddenException();
        return new VisibleScope(ok, includeNone);
    }

    public static void ensureEmployeeCore(AccessService access, String perm, Employee e) {
        boolean ok = e.getOperatingUnitId() != null
                ? access.can(perm, ScopeType.OperatingUnit, e.getOperatingUnitId())
                : access.can(perm, ScopeType.Global, null);
        if (!ok) throw new ForbiddenException();
    }

    public static void ensureEmployeePayroll(AccessService access, String perm, Employee e) {
        if (e.getOperatingUnitId() != null) access.ensure(perm, ScopeType.OperatingUnit, e.getOperatingUnitId());
        else if (!access.can(perm)) throw new ForbiddenException();
    }

    public static void ensureOuPayroll(AccessService access, OperatingUnitRepository ousRepo, String perm, Long ouId) {
        if (ouId != null) {
            access.ensure(perm, ScopeType.OperatingUnit, ouId);
            return;
        }
        for (OperatingUnit o : ousRepo.findAll()) {
            access.ensure(perm, ScopeType.OperatingUnit, o.getId());
        }
    }

    public static BigDecimal serviceYears(LocalDate hire, LocalDate to) {
        if (hire == null || to.isBefore(hire)) return BigDecimal.ZERO;
        long days = ChronoUnit.DAYS.between(hire, to) + 1;
        return BigDecimal.valueOf(days).divide(BigDecimal.valueOf(365), 8, RoundingMode.HALF_UP);
    }

    public static BigDecimal eosbFullAmount(BigDecimal wage, BigDecimal years) {
        BigDecimal first5 = years.min(BigDecimal.valueOf(5));
        BigDecimal rest = years.subtract(BigDecimal.valueOf(5)).max(BigDecimal.ZERO);
        return round2(wage.multiply(new BigDecimal("0.5")).multiply(first5).add(wage.multiply(rest)));
    }

    public static BigDecimal eosbFactor(TerminationReason reason, BigDecimal years) {
        if (reason == TerminationReason.Resignation) {
            if (years.compareTo(BigDecimal.valueOf(2)) < 0) return BigDecimal.ZERO;
            if (years.compareTo(BigDecimal.valueOf(5)) < 0) return BigDecimal.ONE.divide(BigDecimal.valueOf(3), MathContext.DECIMAL64);
            if (years.compareTo(BigDecimal.valueOf(10)) < 0) return BigDecimal.valueOf(2).divide(BigDecimal.valueOf(3), MathContext.DECIMAL64);
            return BigDecimal.ONE;
        }
        if (reason == TerminationReason.Article80) return BigDecimal.ZERO;
        return BigDecimal.ONE;
    }

    public record EosbCalcResult(BigDecimal serviceYears, BigDecimal wage, BigDecimal fullAmount,
                                 BigDecimal factor, BigDecimal amount) {}

    public static EosbCalcResult calculateEosb(BigDecimal wage, LocalDate hire, LocalDate end, TerminationReason reason) {
        BigDecimal years = serviceYears(hire, end);
        BigDecimal full = eosbFullAmount(wage, years);
        BigDecimal f = eosbFactor(reason, years);
        return new EosbCalcResult(years, wage, full, f, round2(full.multiply(f)));
    }

    public record EmploymentSpan(LocalDate from, LocalDate to, int days) {}

    public static EmploymentSpan employment(LocalDate pStart, LocalDate pEnd, LocalDate hire, LocalDate term) {
        LocalDate from = hire != null && hire.isAfter(pStart) ? hire : pStart;
        LocalDate to = term != null && term.isBefore(pEnd) ? term : pEnd;
        int days = to.isBefore(from) ? 0 : (int) ChronoUnit.DAYS.between(from, to) + 1;
        return new EmploymentSpan(from, to, days);
    }

    public static BigDecimal prorationFactor(int employedDays, int periodDays, int basis) {
        if (employedDays >= periodDays) return BigDecimal.ONE;
        return BigDecimal.ONE.min(BigDecimal.valueOf(employedDays)
                .divide(BigDecimal.valueOf(Math.max(1, basis)), 8, RoundingMode.HALF_UP));
    }

    public static BigDecimal gosiBase(BigDecimal raw, HrSetup s) {
        if (raw.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;
        return raw.max(s.getGosiMinBase()).min(s.getGosiMaxBase());
    }

    public static BigDecimal[] gosi(GosiType type, BigDecimal base, HrSetup s) {
        if (type == GosiType.Saudi) {
            return new BigDecimal[]{
                    round2(base.multiply(s.getGosiSaudiEmployeePercent()).divide(HUNDRED, 4, RoundingMode.HALF_UP)),
                    round2(base.multiply(s.getGosiSaudiEmployerPercent()).divide(HUNDRED, 4, RoundingMode.HALF_UP))
            };
        }
        if (type == GosiType.NonSaudi) {
            return new BigDecimal[]{
                    round2(base.multiply(s.getGosiNonSaudiEmployeePercent()).divide(HUNDRED, 4, RoundingMode.HALF_UP)),
                    round2(base.multiply(s.getGosiNonSaudiEmployerPercent()).divide(HUNDRED, 4, RoundingMode.HALF_UP))
            };
        }
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
    }

    public static BigDecimal overtimeMultiplier(AttendanceDayType t, HrSetup s) {
        return switch (t) {
            case Weekend -> s.getWeekendOvertimeMultiplier();
            case Holiday -> s.getHolidayOvertimeMultiplier();
            default -> s.getWorkdayOvertimeMultiplier();
        };
    }

    public static BigDecimal eosbMonthlyAccrual(BigDecimal eosbWage, BigDecimal serviceYears, BigDecimal factor) {
        BigDecimal mult = serviceYears.compareTo(BigDecimal.valueOf(5)) <= 0 ? new BigDecimal("0.5") : BigDecimal.ONE;
        return round2(eosbWage.multiply(mult)
                .divide(BigDecimal.valueOf(12), 8, RoundingMode.HALF_UP)
                .multiply(factor));
    }

    public static BigDecimal leaveDaysIn(LeaveRequest r, LocalDate from, LocalDate to) {
        LocalDate s = r.getStartDate().isAfter(from) ? r.getStartDate() : from;
        LocalDate e = r.getEndDate().isBefore(to) ? r.getEndDate() : to;
        if (e.isBefore(s)) return BigDecimal.ZERO;
        if (s.equals(r.getStartDate()) && e.equals(r.getEndDate())) return r.getDays();
        long overlap = ChronoUnit.DAYS.between(s, e) + 1;
        long total = ChronoUnit.DAYS.between(r.getStartDate(), r.getEndDate()) + 1;
        return round2(r.getDays().multiply(BigDecimal.valueOf(overlap))
                .divide(BigDecimal.valueOf(Math.max(1, total)), 4, RoundingMode.HALF_UP));
    }
}
