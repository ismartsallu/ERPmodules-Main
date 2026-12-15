package com.erp.api.modules.hr;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class HrTimePunchService {
    public record PunchRow(int line, String employeeKey, LocalDateTime local, PunchDirection direction,
                           String deviceId, String error) {}

    public record HrTimeImportResult(AttendanceImport imp, LocalDate from, LocalDate to, List<Long> employeeIds) {
        @com.fasterxml.jackson.annotation.JsonProperty("import")
        public AttendanceImport getImp() { return imp; }
    }

    private static final List<String> EMP_NAMES = List.of(
            "employeenumber", "employeeno", "employeeid", "employee", "empno", "empnumber", "empid",
            "emp", "nationalid", "iqama", "iqamano", "badge", "badgeno", "userid", "id"
    );
    private static final List<String> TIME_NAMES = List.of(
            "timestamp", "datetime", "punchtime", "punchat", "checktime", "time", "datetimestamp", "date"
    );
    private static final List<String> DIR_NAMES = List.of(
            "direction", "dir", "inout", "type", "state", "status", "punchtype"
    );
    private static final List<String> DEV_NAMES = List.of(
            "deviceid", "device", "terminal", "terminalid", "machine", "machineid"
    );
    private static final List<DateTimeFormatter> FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"),
            DateTimeFormatter.ofPattern("d/M/yyyy H:mm"),
            DateTimeFormatter.ofPattern("d/M/yyyy H:mm:ss"),
            DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", Locale.US),
            DateTimeFormatter.ofPattern("M/d/yyyy h:mm a", Locale.US)
    );

    private final AttendancePunchRepository punches;
    private final AttendanceImportRepository imports;
    private final HrTimeScope scope;

    public HrTimePunchService(
            AttendancePunchRepository punches,
            AttendanceImportRepository imports,
            HrTimeScope scope
    ) {
        this.punches = punches;
        this.imports = imports;
        this.scope = scope;
    }

    @Transactional
    public AttendancePunch clock(Employee me, PunchDirection direction) {
        if (direction == null || direction == PunchDirection.Unknown) {
            throw new DomainException("Direction must be In or Out.");
        }
        Instant now = Instant.now();
        if (punches.existsByEmployeeIdAndPunchAtAfter(me.getId(), now.minusSeconds(60))) {
            throw new DomainException("You just punched; wait a minute before punching again.");
        }
        AttendancePunch p = new AttendancePunch();
        p.setEmployeeId(me.getId());
        p.setPunchAt(now);
        p.setDirection(direction);
        p.setSource(PunchSource.Web);
        return punches.save(p);
    }

    @Transactional
    public AttendancePunch manual(long employeeId, LocalDateTime localTime, PunchDirection direction, String note) {
        if (note == null || note.isBlank()) throw new DomainException("A note explaining the manual punch is required.");
        Employee e = scope.employee(employeeId);
        scope.ensure(HrPerm.TIME, e);
        Instant at = HrRules.fromLocalRiyadh(localTime);
        if (punches.existsByEmployeeIdAndPunchAt(e.getId(), at)) {
            throw new DomainException("There is already a punch at that time.");
        }
        AttendancePunch p = new AttendancePunch();
        p.setEmployeeId(e.getId());
        p.setPunchAt(at);
        p.setDirection(direction == null ? PunchDirection.Unknown : direction);
        p.setSource(PunchSource.Manual);
        p.setNote(note.trim());
        return punches.save(p);
    }

    @Transactional
    public Map<String, Object> importCsv(String fileName, InputStream content) {
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".csv") && !lower.endsWith(".txt")) {
            throw new DomainException("Unsupported file type; upload a .csv file.");
        }
        List<PunchRow> rows = parseCsv(content);
        List<Employee> allowed = scope.scoped(HrPerm.TIME);
        Map<String, Long> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Employee e : allowed) {
            byKey.put(e.getEmployeeNumber(), e.getId());
            if (e.getNationalId() != null && !e.getNationalId().isBlank()) byKey.putIfAbsent(e.getNationalId(), e.getId());
        }

        AttendanceImport imp = new AttendanceImport();
        String fn = fileName == null ? "punches.csv" : fileName;
        imp.setFileName(fn.length() > 255 ? fn.substring(fn.length() - 255) : fn);
        imp.setSource(PunchSource.Device);

        record PunchKey(long empId, Instant at) {}
        Map<PunchKey, PunchRow> staged = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        for (PunchRow r : rows) {
            if (r.error() != null) {
                imp.setErrorCount(imp.getErrorCount() + 1);
                errors.add("Line " + r.line() + ": " + r.error());
                continue;
            }
            Long empId = byKey.get(r.employeeKey());
            if (empId == null) {
                imp.setErrorCount(imp.getErrorCount() + 1);
                errors.add("Line " + r.line() + ": employee '" + r.employeeKey() + "' not found or outside your scope.");
                continue;
            }
            Instant at = HrRules.fromLocalRiyadh(r.local());
            if (staged.putIfAbsent(new PunchKey(empId, at), r) != null) {
                imp.setDuplicateCount(imp.getDuplicateCount() + 1);
            }
        }

        List<Long> empIds = staged.keySet().stream().map(PunchKey::empId).distinct().toList();
        Instant min = null, max = null;
        for (PunchKey k : staged.keySet()) {
            if (min == null || k.at().isBefore(min)) min = k.at();
            if (max == null || k.at().isAfter(max)) max = k.at();
        }
        Set<PunchKey> existing = new HashSet<>();
        if (!staged.isEmpty()) {
            for (AttendancePunch p : punches.findByEmployeeIdInAndPunchAtBetweenOrderByPunchAtAsc(
                    empIds, min, max)) {
                existing.add(new PunchKey(p.getEmployeeId(), p.getPunchAt()));
            }
        }

        imp = imports.saveAndFlush(imp);
        for (Map.Entry<PunchKey, PunchRow> e : staged.entrySet()) {
            if (existing.contains(e.getKey())) {
                imp.setDuplicateCount(imp.getDuplicateCount() + 1);
                continue;
            }
            PunchRow r = e.getValue();
            AttendancePunch p = new AttendancePunch();
            p.setEmployeeId(e.getKey().empId());
            p.setPunchAt(e.getKey().at());
            p.setDirection(r.direction());
            p.setSource(PunchSource.Device);
            if (r.deviceId() != null) p.setDeviceId(r.deviceId().length() > 50 ? r.deviceId().substring(0, 50) : r.deviceId());
            p.setImportId(imp.getId());
            punches.save(p);
            imp.setImportedCount(imp.getImportedCount() + 1);
        }
        imp.setRowCount(imp.getImportedCount() + imp.getDuplicateCount() + imp.getErrorCount());
        imp.setErrors(errors.isEmpty() ? null : String.join("\n", errors.stream().limit(50).toList()));
        imp = imports.save(imp);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("import", imp);
        out.put("from", min == null ? null : HrRules.localDateRiyadh(min));
        out.put("to", max == null ? null : HrRules.localDateRiyadh(max));
        out.put("employeeIds", empIds);
        return out;
    }

    private static List<PunchRow> parseCsv(InputStream in) {
        List<PunchRow> out = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String headerLine = br.readLine();
            if (headerLine == null) return out;
            if (headerLine.startsWith("\uFEFF")) headerLine = headerLine.substring(1);
            List<String> h = split(headerLine).stream().map(HrTimePunchService::norm).toList();
            int ie = findCol(h, EMP_NAMES), it = findCol(h, TIME_NAMES),
                    id = findCol(h, DIR_NAMES), iv = findCol(h, DEV_NAMES);
            if (ie < 0 || it < 0) {
                out.add(new PunchRow(1, null, null, PunchDirection.Unknown, null,
                        "Header not recognised: need an employee number / national id column and a timestamp column."));
                return out;
            }
            int lineNum = 1;
            String raw;
            while ((raw = br.readLine()) != null) {
                lineNum++;
                if (raw.isBlank()) continue;
                List<String> cols = split(raw);
                String key = cell(cols, ie), ts = cell(cols, it);
                if (key == null) {
                    out.add(new PunchRow(lineNum, null, null, PunchDirection.Unknown, null, "Missing employee number."));
                    continue;
                }
                LocalDateTime local = tryParseTime(ts);
                if (local == null) {
                    out.add(new PunchRow(lineNum, key, null, PunchDirection.Unknown, null, "Unreadable timestamp '" + ts + "'."));
                    continue;
                }
                out.add(new PunchRow(lineNum, key, local, parseDir(cell(cols, id)), cell(cols, iv), null));
            }
        } catch (Exception ex) {
            throw new DomainException("Could not parse punch CSV: " + ex.getMessage());
        }
        return out;
    }

    private static String norm(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : (s == null ? "" : s).toCharArray()) {
            if (Character.isLetterOrDigit(c)) sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    private static int findCol(List<String> hdr, List<String> names) {
        for (String n : names) {
            int idx = hdr.indexOf(n);
            if (idx >= 0) return idx;
        }
        return -1;
    }

    private static List<String> split(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') inQuotes = !inQuotes;
            else if (ch == ',' && !inQuotes) { cells.add(sb.toString().trim()); sb.setLength(0); }
            else sb.append(ch);
        }
        cells.add(sb.toString().trim());
        return cells;
    }

    private static String cell(List<String> c, int idx) {
        if (idx < 0 || idx >= c.size()) return null;
        String v = c.get(idx);
        return v == null || v.isEmpty() ? null : v;
    }

    private static PunchDirection parseDir(String s) {
        return switch (norm(s)) {
            case "in", "i", "checkin", "entry", "0", "clockin" -> PunchDirection.In;
            case "out", "o", "checkout", "exit", "1", "clockout" -> PunchDirection.Out;
            default -> PunchDirection.Unknown;
        };
    }

    private static LocalDateTime tryParseTime(String ts) {
        if (ts == null) return null;
        for (DateTimeFormatter fmt : FORMATS) {
            try { return LocalDateTime.parse(ts, fmt); } catch (Exception ignored) {}
        }
        if (ts.endsWith("Z") || (ts.contains("T") && ts.contains("+"))) {
            try { return OffsetDateTime.parse(ts).withOffsetSameInstant(HrRules.RIYADH).toLocalDateTime(); }
            catch (Exception ignored) {}
        }
        return null;
    }
}
