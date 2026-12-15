package com.erp.api.modules.gl;

import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class CoaSheet {
    private static final int MAX_ROWS = 20_000;
    private static final String XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String[] VALUE_COLS = {"Segment", "Value", "Description", "Parent", "Summary", "Account type", "Allow budgeting", "Active"};
    private static final String[] COMBO_COLS = {"Code", "Enabled", "Allow posting", "Allow budgeting"};

    private final ChartOfAccountsRepository coas;
    private final CoaSegmentRepository segmentsRepo;
    private final SegmentValueRepository valuesRepo;
    private final CodeCombinationRepository combosRepo;
    private final CoaService coaService;
    private final PlatformTransactionManager txManager;

    public CoaSheet(
            ChartOfAccountsRepository coas,
            CoaSegmentRepository segmentsRepo,
            SegmentValueRepository valuesRepo,
            CodeCombinationRepository combosRepo,
            CoaService coaService,
            PlatformTransactionManager txManager
    ) {
        this.coas = coas;
        this.segmentsRepo = segmentsRepo;
        this.valuesRepo = valuesRepo;
        this.combosRepo = combosRepo;
        this.coaService = coaService;
        this.txManager = txManager;
    }

    public record SheetError(String sheet, int row, String message) {}

    public ResponseEntity<byte[]> exportSheet(long id) {
        ChartOfAccounts coa = coas.findById(id).orElseThrow(NotFoundException::new);
        List<CoaSegment> segs = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(id);
        List<SegmentValue> values = segs.stream()
                .flatMap(s -> valuesRepo.findBySegmentIdOrderByValueAsc(s.getId()).stream())
                .toList();
        Map<Long, SegmentValue> byId = new HashMap<>();
        values.forEach(v -> byId.put(v.getId(), v));
        List<CodeCombination> combos = combosRepo.findByCoaIdOrderByCodeAsc(id);

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet ws = createSheet(wb, "Values", VALUE_COLS);
            int n = 1;
            for (CoaSegment s : segs) {
                List<SegmentValue> segVals = values.stream()
                        .filter(v -> v.getSegmentId() == s.getId())
                        .sorted(Comparator.comparing((SegmentValue v) -> !v.isSummary()).thenComparing(SegmentValue::getValue))
                        .toList();
                for (SegmentValue v : segVals) {
                    String parentVal = v.getParentId() != null && byId.containsKey(v.getParentId())
                            ? byId.get(v.getParentId()).getValue() : "";
                    writeRow(ws, n++,
                            s.getCode(), v.getValue(), v.getDescription(), parentVal,
                            yn(v.isSummary()), v.getAccountType() != null ? v.getAccountType().name() : "",
                            yn(v.isAllowBudgeting()), yn(v.isActive()));
                }
            }
            for (int c = 0; c < VALUE_COLS.length; c++) ws.autoSizeColumn(c);

            Sheet wsCombos = createSheet(wb, "Combinations", COMBO_COLS);
            n = 1;
            for (CodeCombination c : combos) {
                writeRow(wsCombos, n++, c.getCode(), yn(c.isEnabled()), yn(c.isAllowPosting()), yn(c.isAllowBudgeting()));
            }
            for (int c = 0; c < COMBO_COLS.length; c++) wsCombos.autoSizeColumn(c);

            wb.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(coa.getCode() + "-chart-of-accounts.xlsx", StandardCharsets.UTF_8).build().toString())
                    .contentType(MediaType.parseMediaType(XLSX_MIME))
                    .body(out.toByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to export chart of accounts", ex);
        }
    }

    public ResponseEntity<?> importSheet(long id, MultipartFile file) {
        if (file == null || file.getSize() == 0 || file.getSize() > 10_000_000) {
            throw new DomainException("Upload an .xlsx file up to 10 MB.");
        }
        ChartOfAccounts coa = coas.findById(id).orElse(null);
        if (coa == null) return ResponseEntity.notFound().build();

        Workbook wb;
        try (InputStream is = file.getInputStream()) {
            wb = new XSSFWorkbook(is);
        } catch (Exception e) {
            throw new DomainException("The file is not a valid .xlsx workbook.");
        }

        try (wb) {
            Sheet valuesWs = findSheet(wb, "Values");
            Sheet combosWs = findSheet(wb, "Combinations");
            if (valuesWs == null && combosWs == null) {
                throw new DomainException("The workbook needs a 'Values' or a 'Combinations' sheet (use Export for the layout).");
            }

            List<SheetError> errors = new ArrayList<>();
            TransactionTemplate tt = new TransactionTemplate(txManager);
            Map<String, Object> result = tt.execute(status -> {
                int created = 0, updated = 0, combosCreated = 0, combosExisting = 0;
                DataFormatter fmt = new DataFormatter();

                if (valuesWs != null) {
                    ParsedSheet ps = readSheet(valuesWs, VALUE_COLS, "Values", fmt);
                    List<CoaSegment> segs = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(id);
                    record PendingParent(int rowNum, SegmentValue v, CoaSegment seg, String parent) {}
                    List<PendingParent> parents = new ArrayList<>();
                    Set<String> seen = new HashSet<>();

                    for (Row r : ps.rows()) {
                        int n = r.getRowNum() + 1;
                        try {
                            String segName = cellText(r, ps.cols().get("segment"), fmt);
                            CoaSegment seg = segs.stream()
                                    .filter(s -> s.getCode().equalsIgnoreCase(segName) || s.getName().equalsIgnoreCase(segName))
                                    .findFirst()
                                    .orElseThrow(() -> new DomainException("Unknown segment '" + segName + "'."));
                            String value = cellText(r, ps.cols().get("value"), fmt);
                            if (value.isEmpty()) throw new DomainException("Value is required.");
                            if (!seen.add(seg.getId() + ":" + value)) {
                                throw new DomainException("Value '" + value + "' appears twice for " + seg.getName() + ".");
                            }
                            String desc = cellText(r, ps.cols().get("description"), fmt);
                            if (desc.isEmpty()) throw new DomainException("Description is required.");
                            String typeText = cellText(r, ps.cols().get("account type"), fmt);
                            AccountType type = parseAccountType(typeText);
                            boolean isSum = flag(cellText(r, ps.cols().get("summary"), fmt), false);
                            boolean allowBud = flag(cellText(r, ps.cols().get("allow budgeting"), fmt), true);
                            boolean active = flag(cellText(r, ps.cols().get("active"), fmt), true);

                            SegmentValue v = valuesRepo.findBySegmentIdAndValue(seg.getId(), value).orElse(null);
                            if (v == null) {
                                v = new SegmentValue();
                                v.setSegmentId(seg.getId());
                                v.setValue(value);
                                GlCoaController.applyValue(valuesRepo, seg, v, desc, null, isSum, type, allowBud, active);
                                valuesRepo.saveAndFlush(v);
                                created++;
                            } else {
                                if (isSum && !v.isSummary() && GlCoaController.segmentValueInUse(combosRepo, seg, v)) {
                                    throw new DomainException("Value '" + v.getValue() + "' is used in account combinations and cannot become a summary value.");
                                }
                                if (!isSum && valuesRepo.existsByParentId(v.getId())) {
                                    throw new DomainException("Value '" + v.getValue() + "' has child values and must stay a summary value.");
                                }
                                GlCoaController.applyValue(valuesRepo, seg, v, desc, null, isSum, type, allowBud, active);
                                valuesRepo.saveAndFlush(v);
                                updated++;
                            }
                            String parent = cellText(r, ps.cols().get("parent"), fmt);
                            if (!parent.isEmpty()) parents.add(new PendingParent(n, v, seg, parent));
                        } catch (DomainException ex) {
                            errors.add(new SheetError("Values", n, ex.getMessage()));
                        }
                    }

                    for (PendingParent pp : parents) {
                        try {
                            SegmentValue p = valuesRepo.findBySegmentIdAndValue(pp.seg().getId(), pp.parent())
                                    .orElseThrow(() -> new DomainException("Parent '" + pp.parent() + "' does not exist in " + pp.seg().getName() + "."));
                            GlCoaController.applyValue(valuesRepo, pp.seg(), pp.v(), pp.v().getDescription(), p.getId(),
                                    pp.v().isSummary(), pp.v().getAccountType(), pp.v().isAllowBudgeting(), pp.v().isActive());
                            valuesRepo.saveAndFlush(pp.v());
                        } catch (DomainException ex) {
                            errors.add(new SheetError("Values", pp.rowNum(), ex.getMessage()));
                        }
                    }
                }

                if (combosWs != null && errors.isEmpty()) {
                    ParsedSheet ps = readSheet(combosWs, COMBO_COLS, "Combinations", fmt);
                    for (Row r : ps.rows()) {
                        int n = r.getRowNum() + 1;
                        try {
                            String code = cellText(r, ps.cols().get("code"), fmt);
                            if (code.isEmpty()) throw new DomainException("Code is required.");
                            boolean existed = combosRepo.findByCoaIdAndCode(id, code).isPresent();
                            CodeCombination cc = coaService.getOrCreateCombination(id, code);
                            if (existed) combosExisting++;
                            else combosCreated++;
                            cc.setEnabled(flag(cellText(r, ps.cols().get("enabled"), fmt), cc.isEnabled()));
                            cc.setAllowPosting(flag(cellText(r, ps.cols().get("allow posting"), fmt), cc.isAllowPosting()));
                            cc.setAllowBudgeting(flag(cellText(r, ps.cols().get("allow budgeting"), fmt), cc.isAllowBudgeting()));
                            combosRepo.saveAndFlush(cc);
                        } catch (DomainException ex) {
                            errors.add(new SheetError("Combinations", n, ex.getMessage()));
                        }
                    }
                }

                if (!errors.isEmpty()) {
                    status.setRollbackOnly();
                    return null;
                }
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("valuesCreated", created);
                summary.put("valuesUpdated", updated);
                summary.put("combinationsCreated", combosCreated);
                summary.put("combinationsExisting", combosExisting);
                return summary;
            });

            if (!errors.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                        "title", "Import rejected; nothing was saved.",
                        "errors", errors
                ));
            }
            return ResponseEntity.ok(result);
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Import failed", e);
        }
    }

    private record ParsedSheet(Map<String, Integer> cols, List<Row> rows) {}

    private static ParsedSheet readSheet(Sheet ws, String[] want, String name, DataFormatter fmt) {
        Row header = ws.getRow(0);
        Map<String, Integer> cols = new HashMap<>();
        if (header != null) {
            for (Cell cell : header) {
                String k = fmt.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
                if (!k.isEmpty() && !cols.containsKey(k)) cols.put(k, cell.getColumnIndex());
            }
        }
        if (!cols.containsKey(want[0].toLowerCase(Locale.ROOT))) {
            throw new DomainException("Sheet '" + name + "' is missing the '" + want[0] + "' column.");
        }
        List<Row> rows = new ArrayList<>();
        for (int i = 1; i <= ws.getLastRowNum(); i++) {
            Row r = ws.getRow(i);
            if (r == null || isRowEmpty(r, fmt)) continue;
            rows.add(r);
        }
        if (rows.size() > MAX_ROWS) {
            throw new DomainException("Sheet '" + name + "' has more than " + MAX_ROWS + " rows.");
        }
        return new ParsedSheet(cols, rows);
    }

    private static boolean isRowEmpty(Row r, DataFormatter fmt) {
        for (Cell c : r) {
            if (!fmt.formatCellValue(c).trim().isEmpty()) return false;
        }
        return true;
    }

    private static String cellText(Row r, Integer colIdx, DataFormatter fmt) {
        if (colIdx == null) return "";
        Cell c = r.getCell(colIdx);
        return c == null ? "" : fmt.formatCellValue(c).trim();
    }

    private static Sheet findSheet(Workbook wb, String name) {
        for (int i = 0; i < wb.getNumberOfSheets(); i++) {
            if (wb.getSheetName(i).equalsIgnoreCase(name)) return wb.getSheetAt(i);
        }
        return null;
    }

    private static AccountType parseAccountType(String s) {
        if (s == null || s.isEmpty()) return null;
        String clean = s.replace(" ", "");
        for (AccountType t : AccountType.values()) {
            if (t.name().equalsIgnoreCase(clean)) return t;
        }
        throw new DomainException("Unknown account type '" + s + "' (Asset, Liability, Equity, Revenue or Expense).");
    }

    private static boolean flag(String s, boolean dflt) {
        return switch (s.toUpperCase(Locale.ROOT)) {
            case "" -> dflt;
            case "Y", "YES", "TRUE", "1" -> true;
            case "N", "NO", "FALSE", "0" -> false;
            default -> throw new DomainException("'" + s + "' must be Y or N.");
        };
    }

    private static String yn(boolean b) { return b ? "Y" : "N"; }

    private static Sheet createSheet(Workbook wb, String name, String[] cols) {
        Sheet ws = wb.createSheet(name);
        CellStyle bold = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        bold.setFont(font);
        Row hdr = ws.createRow(0);
        for (int c = 0; c < cols.length; c++) {
            Cell cell = hdr.createCell(c);
            cell.setCellValue(cols[c]);
            cell.setCellStyle(bold);
        }
        return ws;
    }

    private static void writeRow(Sheet ws, int rowIdx, String... cells) {
        Row r = ws.createRow(rowIdx);
        for (int c = 0; c < cells.length; c++) {
            r.createCell(c).setCellValue(cells[c]);
        }
    }
}
