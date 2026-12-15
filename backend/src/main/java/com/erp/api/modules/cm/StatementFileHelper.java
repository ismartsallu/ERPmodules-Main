package com.erp.api.modules.cm;

import com.erp.api.shared.DomainException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class StatementFileHelper {
    private StatementFileHelper() {}

    public static final int MAX_ROWS = 5000;
    public static final long MAX_BYTES = 5_000_000L;
    public static final String XLSX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    public record StatementLineInput(LocalDate transactionDate, BigDecimal amount, String description, String reference) {}
    public record StatementRowError(int row, String column, String message) {}
    public record ParsedStatement(List<StatementLineInput> lines, List<StatementRowError> errors) {}

    public static byte[] template() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Sheet ws = wb.createSheet("Statement");
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle hdrStyle = wb.createCellStyle();
            hdrStyle.setFont(bold);

            Row h = ws.createRow(0);
            String[] headers = {"Date", "Description", "Reference", "Debit", "Credit"};
            for (int c = 0; c < headers.length; c++) {
                Cell cell = h.createCell(c);
                cell.setCellValue(headers[c]);
                cell.setCellStyle(hdrStyle);
            }
            Row r1 = ws.createRow(1);
            r1.createCell(0).setCellValue("2026-09-03");
            r1.createCell(1).setCellValue("Supplier transfer");
            r1.createCell(2).setCellValue("PAY-000001");
            r1.createCell(3).setCellValue(1500.0);

            Row r2 = ws.createRow(2);
            r2.createCell(0).setCellValue("2026-09-05");
            r2.createCell(1).setCellValue("Customer receipt");
            r2.createCell(2).setCellValue("ARINV-2026-000001");
            r2.createCell(4).setCellValue(2500.0);

            for (int c = 0; c < headers.length; c++) ws.autoSizeColumn(c);
            wb.write(baos);
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new DomainException("Could not create Excel template.");
        }
    }

    public static ParsedStatement parse(InputStream stream, String fileName) {
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        List<String[]> table;
        try {
            if (lower.endsWith(".xlsx")) table = readXlsx(stream);
            else if (lower.endsWith(".csv")) table = readCsv(stream);
            else throw new DomainException("Upload a .csv or .xlsx statement file.");
        } catch (DomainException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DomainException("The file could not be read as a statement.");
        }

        if (table.isEmpty()) throw new DomainException("The file is empty.");
        String[] header = table.get(0);
        int dateC = col(header, "Date");
        int descC = col(header, "Description");
        int refC = col(header, "Reference");
        int amountC = col(header, "Amount");
        int debitC = col(header, "Debit");
        int creditC = col(header, "Credit");

        List<StatementRowError> errors = new ArrayList<>();
        if (dateC < 0) errors.add(new StatementRowError(1, "Date", "Column is missing from the header row."));
        if (amountC < 0 && (debitC < 0 || creditC < 0)) {
            errors.add(new StatementRowError(1, "Amount", "Provide an Amount column, or both Debit and Credit."));
        }
        if (!errors.isEmpty()) return new ParsedStatement(List.of(), errors);

        List<StatementLineInput> lines = new ArrayList<>();
        int nonEmpty = 0;
        for (int idx = 1; idx < table.size(); idx++) {
            String[] cells = table.get(idx);
            if (Arrays.stream(cells).allMatch(c -> c == null || c.isBlank())) continue;
            nonEmpty++;
            if (nonEmpty > MAX_ROWS) throw new DomainException("Upload up to " + MAX_ROWS + " rows per statement.");
            int rowNum = idx + 1;
            LocalDate date = parseDate(cell(cells, dateC));
            if (date == null) {
                errors.add(new StatementRowError(rowNum, "Date", "Date must be yyyy-MM-dd or dd/MM/yyyy."));
                continue;
            }
            BigDecimal amount = null;
            boolean ok = true;
            if (amountC >= 0 && !cell(cells, amountC).isEmpty()) {
                amount = parseMoney(cell(cells, amountC), rowNum, "Amount", errors);
                ok = amount != null;
            } else {
                String drS = debitC >= 0 ? cell(cells, debitC) : "";
                String crS = creditC >= 0 ? cell(cells, creditC) : "";
                BigDecimal dr = drS.isEmpty() ? BigDecimal.ZERO : parseMoney(drS, rowNum, "Debit", errors);
                BigDecimal cr = crS.isEmpty() ? BigDecimal.ZERO : parseMoney(crS, rowNum, "Credit", errors);
                if (dr == null || cr == null) ok = false;
                if (ok && dr.compareTo(BigDecimal.ZERO) < 0) { errors.add(new StatementRowError(rowNum, "Debit", "Debit must not be negative.")); ok = false; }
                if (ok && cr.compareTo(BigDecimal.ZERO) < 0) { errors.add(new StatementRowError(rowNum, "Credit", "Credit must not be negative.")); ok = false; }
                if (ok && dr.compareTo(BigDecimal.ZERO) != 0 && cr.compareTo(BigDecimal.ZERO) != 0) {
                    errors.add(new StatementRowError(rowNum, "Debit", "A row cannot have both a debit and a credit."));
                    ok = false;
                }
                if (ok) amount = cr.subtract(dr);
            }
            if (!ok || amount == null) continue;
            if (amount.compareTo(BigDecimal.ZERO) == 0) {
                errors.add(new StatementRowError(rowNum, amountC >= 0 ? "Amount" : "Debit", "Amount must not be zero."));
                continue;
            }
            String desc = cell(cells, descC);
            String ref = cell(cells, refC);
            lines.add(new StatementLineInput(date, amount, desc.isEmpty() ? null : desc, ref.isEmpty() ? null : ref));
        }
        if (nonEmpty == 0) throw new DomainException("The file has no data rows.");
        return errors.isEmpty() ? new ParsedStatement(lines, List.of()) : new ParsedStatement(List.of(), errors);
    }

    private static int col(String[] hdr, String name) {
        for (int i = 0; i < hdr.length; i++) {
            if (hdr[i] != null && hdr[i].trim().equalsIgnoreCase(name)) return i;
        }
        return -1;
    }

    private static String cell(String[] cells, int idx) {
        return idx < 0 || idx >= cells.length || cells[idx] == null ? "" : cells[idx].trim();
    }

    private static LocalDate parseDate(String s) {
        if (s.isEmpty()) return null;
        for (DateTimeFormatter f : DATE_FORMATS) {
            try { return LocalDate.parse(s, f); } catch (Exception ignored) {}
        }
        return null;
    }

    private static BigDecimal parseMoney(String s, int row, String col, List<StatementRowError> errors) {
        try {
            BigDecimal v = new BigDecimal(s.replace(",", "").trim());
            if (v.scale() > 2 && v.stripTrailingZeros().scale() > 2) {
                errors.add(new StatementRowError(row, col, col + " has more than 2 decimal places."));
                return null;
            }
            return v;
        } catch (NumberFormatException ex) {
            errors.add(new StatementRowError(row, col, col + " must be a number."));
            return null;
        }
    }

    private static List<String[]> readXlsx(InputStream stream) throws IOException {
        try (Workbook wb = WorkbookFactory.create(stream)) {
            Sheet ws = wb.getSheetAt(0);
            int lastRow = ws.getLastRowNum();
            int width = ws.getRow(0) == null ? 1 : Math.max(1, (int) ws.getRow(0).getLastCellNum());
            DataFormatter fmt = new DataFormatter();
            List<String[]> rows = new ArrayList<>();
            for (int r = 0; r <= lastRow; r++) {
                Row row = ws.getRow(r);
                String[] cells = new String[width];
                for (int c = 0; c < width; c++) {
                    Cell cell = row == null ? null : row.getCell(c);
                    if (cell == null) cells[c] = null;
                    else if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                        cells[c] = cell.getLocalDateTimeCellValue().toLocalDate().toString();
                    } else {
                        cells[c] = fmt.formatCellValue(cell);
                    }
                }
                rows.add(cells);
            }
            return rows;
        }
    }

    private static List<String[]> readCsv(InputStream stream) throws IOException {
        List<String[]> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            int n = 0;
            while ((line = br.readLine()) != null) {
                n++;
                if (n == 1 && !line.isEmpty() && line.charAt(0) == '\uFEFF') line = line.substring(1);
                list.add(splitCsv(line));
            }
        }
        return list;
    }

    private static String[] splitCsv(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else if (ch == '"') quoted = false;
                else cur.append(ch);
            } else if (ch == '"') quoted = true;
            else if (ch == ',') { cells.add(cur.toString()); cur.setLength(0); }
            else cur.append(ch);
        }
        cells.add(cur.toString());
        return cells.toArray(String[]::new);
    }
}
