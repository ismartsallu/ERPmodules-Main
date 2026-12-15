package com.erp.api.modules.inv;

import com.erp.api.shared.DomainException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.*;

@Service
public class InvItemSheet {
    public static final String CATEGORY_SET_CODE = "INV";
    public static final int MAX_ROWS = 5000;
    public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final List<String> COLUMNS = List.of(
            "Code", "Description", "ItemType", "StatusCode", "PrimaryUom", "PurchasingUom",
            "Stockable", "Purchasable", "CustomerOrderable", "Weight", "WeightUom", "CountryOfOrigin",
            "Barcode", "SupplierBarcode", "InvCategory", "LotControlled", "SerialControl",
            "ShelfLifeDays", "MinQty", "MaxQty"
    );

    public record ItemImportError(int row, String column, String message) {}
    public record ItemImportResult(int rows, List<ItemImportError> errors, int imported) {}
    public record StagedItem(Item item, ItemOrg org, Long categoryId) {}
    public record ParsedImport(int rows, List<ItemImportError> errors, List<StagedItem> staged, Long categorySetId) {}

    private final UomRepository uomRepo;
    private final ItemCodeStructureRepository structureRepo;
    private final ItemStatusRepository statusRepo;
    private final CategorySetRepository setRepo;
    private final CategoryRepository catRepo;
    private final ItemRepository itemRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final ItemCategoryRepository itemCatRepo;

    public InvItemSheet(UomRepository uomRepo, ItemCodeStructureRepository structureRepo,
                        ItemStatusRepository statusRepo, CategorySetRepository setRepo,
                        CategoryRepository catRepo, ItemRepository itemRepo,
                        ItemOrgRepository itemOrgRepo, ItemCategoryRepository itemCatRepo) {
        this.uomRepo = uomRepo;
        this.structureRepo = structureRepo;
        this.statusRepo = statusRepo;
        this.setRepo = setRepo;
        this.catRepo = catRepo;
        this.itemRepo = itemRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.itemCatRepo = itemCatRepo;
    }

    public static byte[] write(List<Object[]> rows) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet ws = wb.createSheet("Items");
            Font bold = wb.createFont();
            bold.setBold(true);
            CellStyle hdrStyle = wb.createCellStyle();
            hdrStyle.setFont(bold);
            Row hdr = ws.createRow(0);
            for (int c = 0; c < COLUMNS.size(); c++) {
                Cell cell = hdr.createCell(c);
                cell.setCellValue(COLUMNS.get(c));
                cell.setCellStyle(hdrStyle);
            }
            int r = 1;
            for (Object[] row : rows) {
                Row x = ws.createRow(r++);
                for (int c = 0; c < row.length; c++) {
                    Object v = row[c];
                    if (v == null) continue;
                    Cell cell = x.createCell(c);
                    if (v instanceof Number n) cell.setCellValue(n.doubleValue());
                    else cell.setCellValue(v.toString());
                }
            }
            for (int c = 0; c < COLUMNS.size(); c++) ws.autoSizeColumn(c);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed generating spreadsheet", e);
        }
    }

    public ParsedImport parse(InputStream stream, long masterOrgId) {
        XSSFWorkbook wb;
        try {
            wb = new XSSFWorkbook(stream);
        } catch (Exception e) {
            throw new DomainException("The file is not a valid .xlsx workbook.");
        }
        try (wb) {
            Sheet ws = wb.getSheetAt(0);
            List<ItemImportError> errors = new ArrayList<>();
            Map<String, Integer> cols = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            Row header = ws.getRow(0);
            if (header != null) {
                for (Cell c : header) {
                    String h = cellText(c);
                    if (!h.isEmpty() && !cols.containsKey(h)) cols.put(h, c.getColumnIndex());
                }
            }
            for (String col : COLUMNS) {
                if (!cols.containsKey(col)) errors.add(new ItemImportError(1, col, "Column is missing from the header row."));
            }
            if (!errors.isEmpty()) return new ParsedImport(0, errors, List.of(), null);

            List<Row> dataRows = new ArrayList<>();
            for (int r = 1; r <= ws.getLastRowNum(); r++) {
                Row row = ws.getRow(r);
                if (row != null && !isRowEmpty(row)) dataRows.add(row);
            }
            if (dataRows.isEmpty()) {
                return new ParsedImport(0, List.of(new ItemImportError(0, "", "The file has no data rows.")), List.of(), null);
            }
            if (dataRows.size() > MAX_ROWS) throw new DomainException("Import up to " + MAX_ROWS + " rows per file.");

            Map<String, Long> uoms = new HashMap<>();
            uomRepo.findByIsActiveTrue().forEach(u -> uoms.put(u.getCode(), u.getId()));
            String delimiter = structureRepo.findAll().stream().findFirst().map(ItemCodeStructure::getDelimiter).orElse(null);
            Set<String> statuses = new HashSet<>();
            statusRepo.findByIsActiveTrue().forEach(s -> statuses.add(s.getCode()));
            Long catSetId = setRepo.findByCode(CATEGORY_SET_CODE).map(CategorySet::getId).orElse(null);
            Map<String, Long> categories = new HashMap<>();
            if (catSetId != null) catRepo.findByCategorySetIdAndIsActiveTrue(catSetId).forEach(c -> categories.put(c.getCode(), c.getId()));

            Map<String, Integer> seenCode = new HashMap<>();
            Map<String, Integer> seenBarcode = new HashMap<>();
            record NumberedStaged(int rowNum, StagedItem staged) {}
            List<NumberedStaged> parsed = new ArrayList<>();

            for (Row r : dataRows) {
                int n = r.getRowNum() + 1;
                String code = cellText(r.getCell(cols.get("Code")));
                checkLen(errors, n, "Code", code, 40, true);
                if (!code.isEmpty() && code.length() <= 40) {
                    Integer first = seenCode.putIfAbsent(code, n);
                    if (first != null) errors.add(new ItemImportError(n, "Code", "Code is duplicated in row " + first + "."));
                }

                String desc = cellText(r.getCell(cols.get("Description")));
                checkLen(errors, n, "Description", desc, 240, true);

                ItemType itemType = parseEnum(ItemType.class, cellText(r.getCell(cols.get("ItemType"))));
                if (itemType == null) {
                    errors.add(new ItemImportError(n, "ItemType", "ItemType must be Inventory, NonInventory, FixedAsset or Service."));
                    itemType = ItemType.Inventory;
                }

                String status = cellText(r.getCell(cols.get("StatusCode")));
                if (status.isEmpty()) status = "ACTIVE";
                if (!statuses.contains(status)) errors.add(new ItemImportError(n, "StatusCode", "Unknown status '" + status + "'."));

                Long primaryUom = resolveUom(errors, uoms, n, "PrimaryUom", cellText(r.getCell(cols.get("PrimaryUom"))), true);
                Long purchasingUom = resolveUom(errors, uoms, n, "PurchasingUom", cellText(r.getCell(cols.get("PurchasingUom"))), false);

                Boolean stockable = parseFlag(errors, n, "Stockable", r.getCell(cols.get("Stockable")));
                Boolean purchasable = parseFlag(errors, n, "Purchasable", r.getCell(cols.get("Purchasable")));
                Boolean customerOrderable = parseFlag(errors, n, "CustomerOrderable", r.getCell(cols.get("CustomerOrderable")));
                if (Boolean.TRUE.equals(stockable) && (itemType == ItemType.NonInventory || itemType == ItemType.Service)) {
                    errors.add(new ItemImportError(n, "Stockable", "NonInventory and Service items cannot be stockable."));
                }

                BigDecimal weight = null;
                Cell wc = r.getCell(cols.get("Weight"));
                if (!isCellEmpty(wc)) {
                    weight = parseDecimal(wc);
                    if (weight == null || weight.compareTo(BigDecimal.ZERO) < 0) {
                        errors.add(new ItemImportError(n, "Weight", "Weight must be a number, zero or more."));
                        weight = null;
                    }
                }
                String weightUom = cellText(r.getCell(cols.get("WeightUom")));
                checkLen(errors, n, "WeightUom", weightUom, 10, false);

                String country = cellText(r.getCell(cols.get("CountryOfOrigin"))).toUpperCase(Locale.ROOT);
                if (!country.isEmpty() && !(country.length() == 2 && country.chars().allMatch(c -> c >= 'A' && c <= 'Z'))) {
                    errors.add(new ItemImportError(n, "CountryOfOrigin", "CountryOfOrigin must be a two-letter ISO country code."));
                }

                String barcode = cellText(r.getCell(cols.get("Barcode")));
                checkLen(errors, n, "Barcode", barcode, 60, false);
                if (!barcode.isEmpty() && barcode.length() <= 60) {
                    Integer first = seenBarcode.putIfAbsent(barcode, n);
                    if (first != null) errors.add(new ItemImportError(n, "Barcode", "Barcode is duplicated in row " + first + "."));
                }
                String supplierBarcode = cellText(r.getCell(cols.get("SupplierBarcode")));
                checkLen(errors, n, "SupplierBarcode", supplierBarcode, 60, false);

                Long categoryId = null;
                String cat = cellText(r.getCell(cols.get("InvCategory")));
                if (!cat.isEmpty()) {
                    if (catSetId == null) errors.add(new ItemImportError(n, "InvCategory", "Category set " + CATEGORY_SET_CODE + " is not set up."));
                    else if (categories.containsKey(cat)) categoryId = categories.get(cat);
                    else errors.add(new ItemImportError(n, "InvCategory", "Unknown category '" + cat + "'."));
                }

                boolean lot = Boolean.TRUE.equals(parseFlag(errors, n, "LotControlled", r.getCell(cols.get("LotControlled"))));
                String serialText = cellText(r.getCell(cols.get("SerialControl")));
                SerialControl serial = SerialControl.None;
                if (!serialText.isEmpty()) {
                    SerialControl sc = parseEnum(SerialControl.class, serialText);
                    if (sc == null) errors.add(new ItemImportError(n, "SerialControl", "SerialControl must be None, AtReceipt or AtIssue."));
                    else serial = sc;
                }

                Integer shelf = null;
                Cell scell = r.getCell(cols.get("ShelfLifeDays"));
                if (!isCellEmpty(scell)) {
                    BigDecimal d = parseDecimal(scell);
                    if (d != null && d.compareTo(BigDecimal.ONE) >= 0
                            && d.stripTrailingZeros().scale() <= 0
                            && d.compareTo(new BigDecimal("36500")) <= 0) {
                        shelf = d.intValue();
                    } else {
                        errors.add(new ItemImportError(n, "ShelfLifeDays", "ShelfLifeDays must be a whole number of days, 1 or more."));
                    }
                }
                BigDecimal min = parseQty(errors, n, "MinQty", r.getCell(cols.get("MinQty")));
                BigDecimal max = parseQty(errors, n, "MaxQty", r.getCell(cols.get("MaxQty")));
                if (min != null && max != null && min.compareTo(max) > 0) {
                    errors.add(new ItemImportError(n, "MaxQty", "MaxQty must be greater than or equal to MinQty."));
                }

                Item item = new Item();
                item.setCode(code);
                item.setSegments(delimiter == null ? List.of(code) : Arrays.asList(code.split(java.util.regex.Pattern.quote(delimiter))));
                item.setDescription(desc);
                item.setItemType(itemType);
                item.setStatusCode(status);
                item.setPrimaryUomId(primaryUom == null ? 0L : primaryUom);
                item.setPurchasingUomId(purchasingUom);
                item.setStockable(stockable != null ? stockable : (itemType == ItemType.Inventory || itemType == ItemType.FixedAsset));
                item.setPurchasable(purchasable == null || purchasable);
                item.setCustomerOrderable(customerOrderable == null || customerOrderable);
                item.setUnitWeight(weight);
                item.setWeightUom(opt(weightUom));
                item.setCountryOfOrigin(opt(country));
                item.setBarcode(opt(barcode));
                item.setSupplierBarcode(opt(supplierBarcode));

                ItemOrg io = new ItemOrg();
                io.setOrgId(masterOrgId);
                io.setLotControlled(lot);
                io.setSerialControl(serial);
                io.setShelfLifeDays(shelf);
                io.setMinQty(min);
                io.setMaxQty(max);
                parsed.add(new NumberedStaged(n, new StagedItem(item, io, categoryId)));
            }

            List<String> codes = parsed.stream().map(p -> p.staged().item().getCode())
                    .filter(c -> !c.isEmpty() && c.length() <= 40).distinct().toList();
            List<String> barcodes = parsed.stream().map(p -> p.staged().item().getBarcode())
                    .filter(Objects::nonNull).distinct().toList();
            Set<String> takenCodes = new HashSet<>();
            if (!codes.isEmpty()) itemRepo.findByCodeIn(codes).forEach(i -> takenCodes.add(i.getCode()));
            Set<String> takenBarcodes = new HashSet<>();
            if (!barcodes.isEmpty()) itemRepo.findByBarcodeIn(barcodes).forEach(i -> takenBarcodes.add(i.getBarcode()));

            for (NumberedStaged p : parsed) {
                if (takenCodes.contains(p.staged().item().getCode())) errors.add(new ItemImportError(p.rowNum(), "Code", "Code already exists."));
                String bc = p.staged().item().getBarcode();
                if (bc != null && takenBarcodes.contains(bc)) errors.add(new ItemImportError(p.rowNum(), "Barcode", "Barcode already exists."));
            }
            Set<Integer> failed = new HashSet<>();
            errors.forEach(e -> failed.add(e.row()));
            List<StagedItem> staged = parsed.stream().filter(p -> !failed.contains(p.rowNum())).map(NumberedStaged::staged).toList();
            errors.sort(Comparator.comparingInt(ItemImportError::row));
            return new ParsedImport(dataRows.size(), errors, staged, catSetId);
        } catch (IOException e) {
            throw new IllegalStateException("Failed parsing spreadsheet", e);
        }
    }

    @Transactional
    public int insert(List<StagedItem> staged, Long categorySetId) {
        for (StagedItem s : staged) {
            itemRepo.save(s.item());
            s.org().setItemId(s.item().getId());
            itemOrgRepo.save(s.org());
            if (categorySetId != null && s.categoryId() != null) {
                itemCatRepo.save(new ItemCategory(s.item().getId(), categorySetId, s.categoryId()));
            }
        }
        return staged.size();
    }

    public byte[] export(long orgId) {
        List<ItemOrg> orgLinks = itemOrgRepo.findByOrgId(orgId);
        Set<Long> itemIds = new HashSet<>();
        orgLinks.forEach(io -> itemIds.add(io.getItemId()));
        Map<Long, Item> items = new HashMap<>();
        if (!itemIds.isEmpty()) itemRepo.findByIdIn(itemIds).forEach(i -> items.put(i.getId(), i));
        Map<Long, String> uomCodes = new HashMap<>();
        uomRepo.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        Long catSetId = setRepo.findByCode(CATEGORY_SET_CODE).map(CategorySet::getId).orElse(null);
        Map<Long, String> catCodes = new HashMap<>();
        if (catSetId != null && !itemIds.isEmpty()) {
            Map<Long, String> cats = new HashMap<>();
            catRepo.findByCategorySetIdOrderByCodeAsc(catSetId).forEach(c -> cats.put(c.getId(), c.getCode()));
            for (ItemCategory ic : itemCatRepo.findByItemIdIn(itemIds)) {
                if (ic.getCategorySetId() == catSetId && cats.containsKey(ic.getCategoryId())) {
                    catCodes.put(ic.getItemId(), cats.get(ic.getCategoryId()));
                }
            }
        }
        List<Object[]> rows = orgLinks.stream()
                .filter(io -> items.containsKey(io.getItemId()))
                .sorted(Comparator.comparing(io -> items.get(io.getItemId()).getCode()))
                .map(io -> {
                    Item it = items.get(io.getItemId());
                    return new Object[]{
                            it.getCode(), it.getDescription(), it.getItemType().name(), it.getStatusCode(),
                            uomCodes.get(it.getPrimaryUomId()),
                            it.getPurchasingUomId() != null ? uomCodes.get(it.getPurchasingUomId()) : null,
                            boolStr(it.isStockable()), boolStr(it.isPurchasable()), boolStr(it.isCustomerOrderable()),
                            it.getUnitWeight(), it.getWeightUom(), it.getCountryOfOrigin(), it.getBarcode(), it.getSupplierBarcode(),
                            catCodes.get(it.getId()), boolStr(io.isLotControlled()), io.getSerialControl().name(),
                            io.getShelfLifeDays(), io.getMinQty(), io.getMaxQty()
                    };
                }).toList();
        return write(rows);
    }

    private static void checkLen(List<ItemImportError> errors, int n, String col, String v, int max, boolean required) {
        if (v.isEmpty() && required) errors.add(new ItemImportError(n, col, col + " is required."));
        else if (v.length() > max) errors.add(new ItemImportError(n, col, col + " must be " + max + " characters or fewer."));
    }

    private static Long resolveUom(List<ItemImportError> errors, Map<String, Long> uoms, int n, String col, String v, boolean required) {
        if (v.isEmpty()) {
            if (required) errors.add(new ItemImportError(n, col, col + " is required."));
            return null;
        }
        Long id = uoms.get(v);
        if (id == null) errors.add(new ItemImportError(n, col, "Unknown UOM '" + v + "'."));
        return id;
    }

    private static Boolean parseFlag(List<ItemImportError> errors, int n, String col, Cell c) {
        String s = cellText(c).toUpperCase(Locale.ROOT);
        if (s.isEmpty()) return null;
        if (s.equals("TRUE") || s.equals("Y") || s.equals("YES") || s.equals("1")) return true;
        if (s.equals("FALSE") || s.equals("N") || s.equals("NO") || s.equals("0")) return false;
        errors.add(new ItemImportError(n, col, col + " must be TRUE or FALSE."));
        return null;
    }

    private static BigDecimal parseQty(List<ItemImportError> errors, int n, String col, Cell c) {
        if (isCellEmpty(c)) return null;
        BigDecimal d = parseDecimal(c);
        if (d != null && d.compareTo(BigDecimal.ZERO) >= 0) return d;
        errors.add(new ItemImportError(n, col, col + " must be a number, zero or more."));
        return null;
    }

    private static BigDecimal parseDecimal(Cell c) {
        if (c == null) return null;
        if (c.getCellType() == CellType.NUMERIC) return BigDecimal.valueOf(c.getNumericCellValue());
        try { return new BigDecimal(cellText(c)); }
        catch (NumberFormatException e) { return null; }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String val) {
        if (val == null || val.isEmpty()) return null;
        for (E e : cls.getEnumConstants()) if (e.name().equalsIgnoreCase(val)) return e;
        return null;
    }

    private static boolean isRowEmpty(Row row) {
        for (Cell c : row) if (!isCellEmpty(c)) return false;
        return true;
    }

    private static boolean isCellEmpty(Cell c) {
        return c == null || c.getCellType() == CellType.BLANK || (c.getCellType() == CellType.STRING && c.getStringCellValue().isBlank());
    }

    private static String cellText(Cell c) {
        if (c == null || c.getCellType() == CellType.BLANK) return "";
        if (c.getCellType() == CellType.BOOLEAN) return c.getBooleanCellValue() ? "TRUE" : "FALSE";
        if (c.getCellType() == CellType.NUMERIC) {
            double v = c.getNumericCellValue();
            if (v == Math.floor(v) && !Double.isInfinite(v)) return String.valueOf((long) v);
            return BigDecimal.valueOf(v).toPlainString();
        }
        return c.getStringCellValue().trim();
    }

    private static String opt(String s) { return s.isEmpty() ? null : s; }
    private static String boolStr(boolean b) { return b ? "TRUE" : "FALSE"; }
}
