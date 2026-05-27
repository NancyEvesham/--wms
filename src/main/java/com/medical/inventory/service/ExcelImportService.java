package com.medical.inventory.service;

import com.medical.inventory.entity.Category;
import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.entity.StockRecord;
import com.medical.inventory.entity.StockRecord.StockType;
import com.medical.inventory.repository.CategoryRepository;
import com.medical.inventory.repository.MedicalItemRepository;
import com.medical.inventory.repository.StockRecordRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class ExcelImportService {

    private static final Map<String, String> HEADER_MAPPING = new LinkedHashMap<>();
    static {
        // 物品标识
        HEADER_MAPPING.put("捏合码", "compositeCode");
        HEADER_MAPPING.put("物品编号", "itemCode");
        HEADER_MAPPING.put("编号", "itemCode");
        // 名称
        HEADER_MAPPING.put("产品名称", "name");
        HEADER_MAPPING.put("物品名称", "name");
        HEADER_MAPPING.put("名称", "name");
        // 规格
        HEADER_MAPPING.put("规格", "specification");
        HEADER_MAPPING.put("规格型号", "specification");
        // 其他
        HEADER_MAPPING.put("品牌", "brand");
        HEADER_MAPPING.put("生产厂家", "manufacturer");
        HEADER_MAPPING.put("厂家", "manufacturer");
        HEADER_MAPPING.put("单位", "unit");
        HEADER_MAPPING.put("注册证号", "registrationCertNo");
        HEADER_MAPPING.put("品类", "categoryName");
        HEADER_MAPPING.put("分类", "categoryName");
        HEADER_MAPPING.put("单价", "price");
        HEADER_MAPPING.put("价格", "price");
        // 库存/数量（多义词，在物品区和记录区含义不同）
        HEADER_MAPPING.put("数量", "stock");
        HEADER_MAPPING.put("库存", "stock");
        HEADER_MAPPING.put("预警阈值", "minStockThreshold");
        HEADER_MAPPING.put("最低库存", "minStockThreshold");
        // 批次
        HEADER_MAPPING.put("批号", "batchNo");
        HEADER_MAPPING.put("效期", "expirationDate");
        HEADER_MAPPING.put("有效期", "expirationDate");
        HEADER_MAPPING.put("失效日期", "expirationDate");
        // 出库专用
        HEADER_MAPPING.put("出库数", "outQty");
        HEADER_MAPPING.put("出库之前数", "beforeQty");
        // 日期
        HEADER_MAPPING.put("日期", "recordDate");
    }

    // 用于识别该列是否属于表头（匹配到至少一个已知字段）
    private static final Set<String> KNOWN_HEADERS = HEADER_MAPPING.keySet();

    private static final DateTimeFormatter[] DATE_FORMATS = {
        DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        DateTimeFormatter.ofPattern("yyyy.MM.dd"),
        DateTimeFormatter.ofPattern("yyyyMMdd"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy")
    };

    private final MedicalItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final StockRecordRepository recordRepository;

    public ExcelImportService(MedicalItemRepository itemRepository,
                              CategoryRepository categoryRepository,
                              StockRecordRepository recordRepository) {
        this.itemRepository = itemRepository;
        this.categoryRepository = categoryRepository;
        this.recordRepository = recordRepository;
    }

    public Map<String, Object> importFromExcel(MultipartFile file) {
        Map<String, Object> result = new LinkedHashMap<>();
        int importedItems = 0;
        int importedInRecords = 0;
        int importedOutRecords = 0;
        List<String> unmatchedHeaders = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        List<SkippedRowInfo> skippedRows = new ArrayList<>();

        try (InputStream is = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(is)) {

            // 预加载品类
            Map<String, Category> categoryMap = new HashMap<>();
            for (Category c : categoryRepository.findAll()) {
                categoryMap.put(c.getName(), c);
            }

            // 加载现有物品，建立查找表
            Map<String, MedicalItem> existingByCode = new HashMap<>();
            Map<String, MedicalItem> existingByName = new LinkedHashMap<>();
            for (MedicalItem item : itemRepository.findAll()) {
                if (item.getItemCode() != null) existingByCode.put(item.getItemCode(), item);
                existingByName.put(item.getName(), item);
            }

            // ==== 按顺序处理 Sheet ====
            // 1. 入库 sheet（含总库存区 + 入库记录区）
            // 2. 出库 sheet（出库记录区）

            for (String sheetName : Arrays.asList("入库", "出库")) {
                Sheet sheet = workbook.getSheet(sheetName);
                if (sheet == null) continue;

                List<Section> sections = detectSections(sheet, unmatchedHeaders);
                for (Section sec : sections) {
                    if (sec.type == SectionType.ITEM) {
                        int count = importItems(sheet, sec, existingByCode, existingByName, categoryMap, errors, skippedRows);
                        importedItems += count;
                    } else if (sec.type == SectionType.STOCK_IN) {
                        int count = importRecords(sheet, sec, StockType.IN, existingByName, errors, skippedRows);
                        importedInRecords += count;
                    } else if (sec.type == SectionType.STOCK_OUT) {
                        int count = importRecords(sheet, sec, StockType.OUT, existingByName, errors, skippedRows);
                        importedOutRecords += count;
                    }
                }
            }

            result.put("success", true);
            result.put("importedItems", importedItems);
            result.put("importedInRecords", importedInRecords);
            result.put("importedOutRecords", importedOutRecords);
            result.put("unmatchedHeaders", unmatchedHeaders);
            result.put("skippedRows", skippedRows);
            result.put("errors", errors);
            return result;

        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "文件读取失败: " + e.getMessage());
            return result;
        }
    }

    // ============================================================
    //  区段检测：扫描 Sheet，找到所有表头行及其数据范围
    // ============================================================
    private List<Section> detectSections(Sheet sheet, List<String> unmatchedHeaders) {
        List<Section> sections = new ArrayList<>();
        int lastRow = sheet.getLastRowNum();
        if (lastRow < 0) return sections;

        for (int rowIdx = 0; rowIdx <= lastRow; rowIdx++) {
            Row row = sheet.getRow(rowIdx);
            if (row == null) continue;

            // 跳过合并单元格 / 单列标记行（如 "总库存"、"入库"、"出库数（本部）"）
            if (isMergedOrDivider(sheet, rowIdx)) continue;

            String[] headers = readRowAsHeaders(row);
            if (!isHeaderRow(headers)) continue;

            // 确定区段类型
            SectionType type = classifySection(headers);

            // 收集该区段的数据行范围（直到下一个表头/空区/末尾）
            int dataStart = rowIdx + 1;
            // 跳过紧接表头的标记行（如"总库存"、"出库数（本部）"）
            while (dataStart <= lastRow && isMergedOrDivider(sheet, dataStart)) {
                dataStart++;
            }
            int dataEnd = dataStart;
            for (int r = dataStart; r <= lastRow; r++) {
                Row dataRow = sheet.getRow(r);
                if (dataRow == null) { dataEnd = r; break; }
                if (isMergedOrDivider(sheet, r)) continue; // 跳过标记行（如"总库存"、"入库"）
                String[] testHeaders = readRowAsHeaders(dataRow);
                if (isHeaderRow(testHeaders)) { dataEnd = r; break; }
                dataEnd = r + 1;
            }

            if (dataEnd > dataStart) {
                sections.add(new Section(type, rowIdx, headers, dataStart, dataEnd));
            }

            rowIdx = dataEnd - 1; // 跳过已处理的数据行
        }
        return sections;
    }

    private boolean isMergedOrDivider(Sheet sheet, int rowIdx) {
        Row row = sheet.getRow(rowIdx);
        if (row == null) return true;

        for (CellRangeAddress range : sheet.getMergedRegions()) {
            // 单行多列合并的标记行（如"总库存"、"入库"、"出库数（本部）"）
            if (range.getFirstRow() == rowIdx && range.getFirstColumn() == 0
                    && range.getLastColumn() > 0) {
                return true;
            }
            // 合并区域内的非左上角单元格
            if (range.containsRow(rowIdx)
                    && !(range.getFirstRow() == rowIdx && range.getFirstColumn() == 0)) {
                return true;
            }
        }

        // 单列有值其余全空的标记行
        int nonEmpty = 0;
        int lastCol = row.getLastCellNum();
        for (int c = 0; c < lastCol; c++) {
            if (!getCellString(row.getCell(c)).isEmpty()) nonEmpty++;
        }
        // 至少2列宽度但只有一个非空值 → 标题分隔行
        if (nonEmpty == 1 && lastCol >= 1) {
            // 检查该行的第一个非空值是否简短（标题类文字）
            String firstVal = getCellString(row.getCell(0));
            if (!firstVal.isEmpty() && firstVal.length() <= 20) return true;
        }
        return false;
    }

    private String[] readRowAsHeaders(Row row) {
        int colCount = row.getLastCellNum();
        String[] headers = new String[colCount];
        for (int i = 0; i < colCount; i++) {
            headers[i] = getCellString(row.getCell(i));
        }
        return headers;
    }

    // 一行中 ≥ 2 个单元格命中已知表头 → 判定为表头行
    private boolean isHeaderRow(String[] row) {
        int hits = 0;
        for (String cell : row) {
            if (!cell.isEmpty() && KNOWN_HEADERS.contains(cell)) hits++;
        }
        return hits >= 2;
    }

    private SectionType classifySection(String[] headers) {
        boolean hasRecordDate = false;
        boolean hasOutQty = false;
        boolean hasCompositeCode = false;
        boolean hasName = false;

        for (String h : headers) {
            String mapped = HEADER_MAPPING.get(h);
            if ("recordDate".equals(mapped)) hasRecordDate = true;
            if ("outQty".equals(mapped)) hasOutQty = true;
            if ("compositeCode".equals(mapped)) hasCompositeCode = true;
            if ("name".equals(mapped)) hasName = true;
        }

        if (hasRecordDate) {
            return hasOutQty ? SectionType.STOCK_OUT : SectionType.STOCK_IN;
        }
        if (hasName || hasCompositeCode) {
            return SectionType.ITEM;
        }
        return SectionType.ITEM; // 默认按物品处理
    }

    // ============================================================
    //  导入物品（总库存区）
    // ============================================================
    private int importItems(Sheet sheet, Section section,
                            Map<String, MedicalItem> existingByCode,
                            Map<String, MedicalItem> existingByName,
                            Map<String, Category> categoryMap,
                            List<String> errors,
                            List<SkippedRowInfo> skippedRows) {
        int count = 0;
        int colCount = section.headers.length;
        String[] fieldMap = buildFieldMap(section.headers);
        String sheetName = sheet.getSheetName();

        // 按捏合码聚合（同一物品可能多行、不同批次）
        Map<String, ItemAggregate> aggregates = new LinkedHashMap<>();

        for (int rowIdx = section.dataStart; rowIdx < section.dataEnd; rowIdx++) {
            Row row = sheet.getRow(rowIdx);
            if (row == null || isRowEmpty(row, colCount)) continue;

            ItemRowData rowData = readItemRow(row, colCount, fieldMap);
            if (rowData == null) {
                skippedRows.add(new SkippedRowInfo(sheetName, rowIdx + 1,
                    "捏合码或产品名称为空，无法识别为物品", readRowAsMap(row, colCount, fieldMap)));
                continue;
            }

            ItemAggregate agg = aggregates.get(rowData.compositeCode);
            if (agg == null) {
                agg = new ItemAggregate();
                agg.compositeCode = rowData.compositeCode;
                agg.name = rowData.name;
                agg.specification = rowData.specification;
                agg.unit = rowData.unit;
                agg.manufacturer = rowData.manufacturer;
                agg.registrationCertNo = rowData.registrationCertNo;
                aggregates.put(rowData.compositeCode, agg);
            }
            agg.totalStock += rowData.stock;
            if (rowData.batchNo != null && rowData.stock >= agg.maxBatchStock) {
                agg.batchNo = rowData.batchNo;
                agg.expirationDate = rowData.expirationDate;
                agg.maxBatchStock = rowData.stock;
            }
        }

        for (ItemAggregate agg : aggregates.values()) {
            try {
                if (existingByCode.containsKey(agg.compositeCode)) {
                    // 已存在，跳过
                    skippedRows.add(new SkippedRowInfo(sheetName, -1,
                        "捏合码 '" + agg.compositeCode + "' 物品 '" + agg.name + "' 已存在系统中，跳过导入"));
                    continue;
                }
                MedicalItem item = new MedicalItem();
                item.setItemCode(agg.compositeCode);
                item.setCompositeCode(agg.compositeCode);
                item.setName(agg.name);
                item.setSpecification(agg.specification != null ? agg.specification : "");
                item.setUnit(agg.unit != null ? agg.unit : "");
                item.setManufacturer(agg.manufacturer != null ? agg.manufacturer : "");
                item.setRegistrationCertNo(agg.registrationCertNo != null ? agg.registrationCertNo : "");
                item.setStock(agg.totalStock);
                item.setBatchNo(agg.batchNo);
                item.setExpirationDate(agg.expirationDate);
                item.setMinStockThreshold(1L);
                item.setPrice(BigDecimal.ZERO);

                itemRepository.save(item);
                existingByName.put(agg.name, item);
                existingByCode.put(agg.compositeCode, item);
                count++;
            } catch (Exception e) {
                errors.add("物品 '" + agg.compositeCode + " " + agg.name + "' 导入失败: " + e.getMessage());
            }
        }
        return count;
    }

    // ============================================================
    //  导入出入库记录
    // ============================================================
    private int importRecords(Sheet sheet, Section section, StockType type,
                              Map<String, MedicalItem> existingByName,
                              List<String> errors,
                              List<SkippedRowInfo> skippedRows) {
        int count = 0;
        int colCount = section.headers.length;
        String[] fieldMap = buildFieldMap(section.headers);
        String sheetName = sheet.getSheetName();

        for (int rowIdx = section.dataStart; rowIdx < section.dataEnd; rowIdx++) {
            Row row = sheet.getRow(rowIdx);
            if (row == null || isRowEmpty(row, colCount)) continue;

            String name = null;
            String batchNo = null;
            LocalDate expDate = null;
            LocalDate recordDate = null;
            long quantity = 0;
            String unit = null;
            String spec = null;

            for (int col = 0; col < colCount; col++) {
                String field = fieldMap[col];
                if (field == null) continue;
                String value = getCellString(row.getCell(col));
                if (value.isEmpty()) continue;

                switch (field) {
                    case "name" -> name = value;
                    case "batchNo" -> batchNo = value;
                    case "expirationDate" -> expDate = parseDate(value);
                    case "recordDate" -> recordDate = parseDate(value);
                    case "stock" -> {
                        if (type == StockType.IN) {
                            try { quantity = Long.parseLong(value); } catch (Exception ignored) {}
                        }
                    }
                    case "outQty" -> {
                        if (type == StockType.OUT) {
                            try { quantity = Long.parseLong(value); } catch (Exception ignored) {}
                        }
                    }
                    case "unit" -> unit = value;
                    case "specification" -> spec = value;
                }
            }

            if (name == null || name.isBlank()) {
                skippedRows.add(new SkippedRowInfo(sheetName, rowIdx + 1,
                    "产品名称为空，无法关联物品", readRowAsMap(row, colCount, fieldMap)));
                continue;
            }
            if (quantity <= 0) {
                skippedRows.add(new SkippedRowInfo(sheetName, rowIdx + 1,
                    "数量为0或未填写，跳过此行", readRowAsMap(row, colCount, fieldMap)));
                continue;
            }

            MedicalItem item = existingByName.get(name);
            if (item == null) {
                // 尝试模糊匹配
                for (Map.Entry<String, MedicalItem> e : existingByName.entrySet()) {
                    if (e.getKey().contains(name) || name.contains(e.getKey())) {
                        item = e.getValue();
                        break;
                    }
                }
            }
            if (item == null) {
                errors.add("第" + (rowIdx + 1) + "行：物品 '" + name + "' 未在物品库中找到，跳过");
                skippedRows.add(new SkippedRowInfo(sheetName, rowIdx + 1,
                    "物品 '" + name + "' 未在物品库中找到", readRowAsMap(row, colCount, fieldMap)));
                continue;
            }

            try {
                StockRecord record = new StockRecord();
                record.setItem(item);
                record.setType(type);
                record.setQuantity(quantity);
                record.setRecordTime(recordDate != null ? recordDate.atStartOfDay() : LocalDateTime.now());
                record.setOperator("Excel导入");
                record.setRemark("从Excel " + (type == StockType.IN ? "入库" : "出库") + " 表导入");
                record.setBatchNo(batchNo != null ? batchNo : "");
                record.setExpirationDate(expDate);
                recordRepository.save(record);
                count++;
            } catch (Exception e) {
                errors.add("第" + (rowIdx + 1) + "行记录导入失败: " + e.getMessage());
            }
        }
        return count;
    }

    // ============================================================
    //  辅助方法
    // ============================================================
    private String[] buildFieldMap(String[] headers) {
        String[] map = new String[headers.length];
        for (int i = 0; i < headers.length; i++) {
            String h = headers[i].trim();
            map[i] = HEADER_MAPPING.get(h);
        }
        return map;
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        // 处理Excel日期单元格返回的格式 (yyyy-MM-dd)
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try { return LocalDate.parse(value, fmt); }
            catch (DateTimeParseException ignored) {}
        }
        // 尝试只解析前8位数字（yyyyMMdd）
        if (value.length() >= 8) {
            String d = value.substring(0, 8);
            if (d.matches("\\d{8}")) {
                try { return LocalDate.parse(d, DATE_FORMATS[3]); }
                catch (DateTimeParseException ignored) {}
            }
        }
        return null;
    }

    private String getCellString(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                double v = cell.getNumericCellValue();
                if (v == Math.floor(v) && v < Long.MAX_VALUE) {
                    yield String.valueOf((long) v);
                }
                yield new BigDecimal(v).stripTrailingZeros().toPlainString();
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    private boolean isRowEmpty(Row row, int colCount) {
        for (int i = 0; i < colCount; i++) {
            Cell cell = row.getCell(i);
            if (cell != null && cell.getCellType() != CellType.BLANK
                    && !getCellString(cell).isEmpty()) return false;
        }
        return true;
    }

    private Map<String, String> readRowAsMap(Row row, int colCount, String[] fieldMap) {
        Map<String, String> data = new LinkedHashMap<>();
        for (int col = 0; col < colCount; col++) {
            String value = getCellString(row.getCell(col));
            if (!value.isEmpty()) {
                String field = fieldMap[col];
                String label = field != null ? getFieldLabel(field) : ("列" + (col + 1));
                data.put(label, value);
            }
        }
        return data;
    }

    private String getFieldLabel(String field) {
        return switch (field) {
            case "compositeCode" -> "捏合码";
            case "itemCode" -> "物品编号";
            case "name" -> "产品名称";
            case "specification" -> "规格";
            case "brand" -> "品牌";
            case "manufacturer" -> "生产厂家";
            case "unit" -> "单位";
            case "registrationCertNo" -> "注册证号";
            case "categoryName" -> "品类";
            case "price" -> "单价";
            case "stock" -> "数量/库存";
            case "minStockThreshold" -> "预警阈值";
            case "batchNo" -> "批号";
            case "expirationDate" -> "有效期";
            case "outQty" -> "出库数";
            case "beforeQty" -> "出库之前数";
            case "recordDate" -> "日期";
            default -> field;
        };
    }

    // ============================================================
    //  跳过行信息（返回前端展示）
    // ============================================================
    public static class SkippedRowInfo {
        private String sheet;
        private int row;
        private String reason;
        private Map<String, String> rowData;

        SkippedRowInfo(String sheet, int row, String reason) {
            this.sheet = sheet;
            this.row = row;
            this.reason = reason;
            this.rowData = new LinkedHashMap<>();
        }

        SkippedRowInfo(String sheet, int row, String reason, Map<String, String> rowData) {
            this.sheet = sheet;
            this.row = row;
            this.reason = reason;
            this.rowData = rowData;
        }

        public String getSheet() { return sheet; }
        public int getRow() { return row; }
        public String getReason() { return reason; }
        public Map<String, String> getRowData() { return rowData; }
    }

    // ============================================================
    //  内部类
    // ============================================================
    private enum SectionType { ITEM, STOCK_IN, STOCK_OUT }

    private static class Section {
        final SectionType type;
        final int headerRow;
        final String[] headers;
        final int dataStart;
        final int dataEnd;

        Section(SectionType type, int headerRow, String[] headers, int dataStart, int dataEnd) {
            this.type = type;
            this.headerRow = headerRow;
            this.headers = headers;
            this.dataStart = dataStart;
            this.dataEnd = dataEnd;
        }
    }

    private static class ItemAggregate {
        String compositeCode;
        String name;
        String specification;
        String unit;
        String manufacturer;
        String registrationCertNo;
        String batchNo;
        LocalDate expirationDate;
        long totalStock = 0;
        long maxBatchStock = 0;
    }

    private static class ItemRowData {
        final String compositeCode;
        final String name;
        final String specification;
        final String unit;
        final String manufacturer;
        final String registrationCertNo;
        final String batchNo;
        final LocalDate expirationDate;
        final long stock;

        ItemRowData(String compositeCode, String name, String specification, String unit,
                    String manufacturer, String registrationCertNo, String batchNo,
                    LocalDate expirationDate, long stock) {
            this.compositeCode = compositeCode;
            this.name = name;
            this.specification = specification;
            this.unit = unit;
            this.manufacturer = manufacturer;
            this.registrationCertNo = registrationCertNo;
            this.batchNo = batchNo;
            this.expirationDate = expirationDate;
            this.stock = stock;
        }
    }

    private ItemRowData readItemRow(Row row, int colCount, String[] fieldMap) {
        String compositeCode = null, name = null, spec = null, unit = null;
        String manufacturer = null, regCert = null, batchNo = null;
        LocalDate expDate = null;
        long stock = 0;

        for (int col = 0; col < colCount; col++) {
            String field = fieldMap[col];
            if (field == null) continue;
            String value = getCellString(row.getCell(col));
            if (value.isEmpty()) continue;

            switch (field) {
                case "compositeCode" -> compositeCode = value;
                case "name" -> name = value;
                case "specification" -> spec = value;
                case "unit" -> unit = value;
                case "manufacturer" -> manufacturer = value;
                case "registrationCertNo" -> regCert = value;
                case "batchNo" -> batchNo = value;
                case "expirationDate" -> expDate = parseDate(value);
                case "stock" -> {
                    try { stock = Long.parseLong(value); } catch (Exception ignored) {}
                }
            }
        }

        if (compositeCode == null || compositeCode.isBlank()) return null;
        if (name == null || name.isBlank()) return null;

        return new ItemRowData(compositeCode, name, spec, unit, manufacturer, regCert, batchNo, expDate, stock);
    }
}
