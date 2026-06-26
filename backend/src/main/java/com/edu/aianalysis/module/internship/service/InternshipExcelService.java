package com.edu.aianalysis.module.internship.service;

import com.edu.aianalysis.common.BusinessException;
import com.edu.aianalysis.module.internship.dto.InternshipImportResult;
import com.edu.aianalysis.module.internship.entity.InternshipRecord;
import com.edu.aianalysis.module.internship.util.GradeNormalizer;
import com.edu.aianalysis.module.internship.mapper.InternshipRecordMapper;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InternshipExcelService {

    private static final String[] HEADERS = {
            "学期", "学号", "姓名", "专业", "年级", "班级", "实习类型", "实习单位", "岗位",
            "开始日期", "结束日期", "指导教师", "备注"
    };

    private static final Map<String, Integer> HEADER_ALIASES = Map.ofEntries(
            Map.entry("学期", 0), Map.entry("学年学期", 0),
            Map.entry("学号", 1), Map.entry("学生学号", 1),
            Map.entry("姓名", 2), Map.entry("学生姓名", 2),
            Map.entry("专业", 3), Map.entry("所属专业", 3),
            Map.entry("年级", 4),
            Map.entry("班级", 5),
            Map.entry("实习类型", 6), Map.entry("类型", 6),
            Map.entry("实习单位", 7), Map.entry("单位", 7), Map.entry("企业名称", 7),
            Map.entry("岗位", 8), Map.entry("实习岗位", 8),
            Map.entry("开始日期", 9), Map.entry("实习开始", 9), Map.entry("开始时间", 9),
            Map.entry("结束日期", 10), Map.entry("实习结束", 10), Map.entry("结束时间", 10),
            Map.entry("指导教师", 11), Map.entry("导师", 11),
            Map.entry("备注", 12)
    );

    private final InternshipRecordMapper recordMapper;
    private final InternshipImportErrorService importErrorService;
    private final DataFormatter formatter = new DataFormatter();

    public byte[] buildTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("实习信息导入");
            Row headerRow = sheet.createRow(0);
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 16 * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    public InternshipImportResult importRecords(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择 Excel 文件");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!filename.endsWith(".xlsx") && !filename.endsWith(".xls")) {
            throw new BusinessException("仅支持 .xlsx 或 .xls 格式");
        }

        String batchId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        List<InternshipImportResult.ImportRowError> errors = new ArrayList<>();
        int successCount = 0;
        int totalRows = 0;

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            if (sheet == null) {
                throw new BusinessException("Excel 中没有工作表");
            }

            int[] columnMap = resolveColumnMap(sheet.getRow(0));
            int startRow = columnMap != null ? 1 : 0;
            if (columnMap == null) {
                columnMap = defaultColumnMap();
            }

            for (int rowIndex = startRow; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (isEmptyRow(row, columnMap)) {
                    continue;
                }
                totalRows++;
                int excelRowNum = rowIndex + 1;
                try {
                    InternshipRecord record = parseRow(row, columnMap);
                    record.setSourceFile(file.getOriginalFilename());
                    record.setImportBatchId(batchId);
                    recordMapper.insert(record);
                    successCount++;
                } catch (BusinessException ex) {
                    errors.add(buildError(row, columnMap, excelRowNum, ex.getMessage()));
                } catch (Exception ex) {
                    errors.add(buildError(row, columnMap, excelRowNum, "解析失败: " + ex.getMessage()));
                }
            }
        }

        if (totalRows == 0) {
            throw new BusinessException("未找到可导入的数据行，请使用模板填写后重试");
        }

        importErrorService.saveErrors(batchId, file.getOriginalFilename(), errors);

        return InternshipImportResult.builder()
                .batchId(batchId)
                .totalRows(totalRows)
                .successCount(successCount)
                .failCount(errors.size())
                .errors(errors)
                .build();
    }

    private int[] resolveColumnMap(Row headerRow) {
        if (headerRow == null) {
            return null;
        }
        int[] map = new int[HEADERS.length];
        for (int i = 0; i < map.length; i++) {
            map[i] = -1;
        }
        boolean matched = false;
        for (int col = 0; col < headerRow.getLastCellNum(); col++) {
            String header = getCellString(headerRow.getCell(col));
            if (header == null) {
                continue;
            }
            Integer index = HEADER_ALIASES.get(header.trim());
            if (index != null) {
                map[index] = col;
                matched = true;
            }
        }
        if (!matched) {
            return null;
        }
        for (int required : new int[]{0, 1, 2, 9, 10}) {
            if (map[required] < 0) {
                return null;
            }
        }
        return map;
    }

    private int[] defaultColumnMap() {
        int[] map = new int[HEADERS.length];
        for (int i = 0; i < map.length; i++) {
            map[i] = i;
        }
        return map;
    }

    private InternshipRecord parseRow(Row row, int[] columnMap) {
        String semester = required(row, columnMap, 0, "学期");
        String studentId = required(row, columnMap, 1, "学号");
        String studentName = required(row, columnMap, 2, "姓名");
        LocalDate startDate = parseDate(required(row, columnMap, 9, "开始日期"), row.getCell(columnMap[9]));
        LocalDate endDate = parseDate(required(row, columnMap, 10, "结束日期"), row.getCell(columnMap[10]));
        int durationDays = calculateDurationDays(startDate, endDate);

        InternshipRecord record = new InternshipRecord();
        record.setSemester(semester);
        record.setStudentId(studentId);
        record.setStudentName(studentName);
        record.setMajor(optional(row, columnMap, 3));
        record.setGrade(GradeNormalizer.normalizeOptional(optional(row, columnMap, 4)));
        record.setClassName(optional(row, columnMap, 5));
        record.setInternshipType(optional(row, columnMap, 6));
        record.setCompanyName(optional(row, columnMap, 7));
        record.setPosition(optional(row, columnMap, 8));
        record.setStartDate(startDate);
        record.setEndDate(endDate);
        record.setDurationDays(durationDays);
        record.setInstructor(optional(row, columnMap, 11));
        record.setRemark(optional(row, columnMap, 12));
        return record;
    }

    static int calculateDurationDays(LocalDate startDate, LocalDate endDate) {
        if (endDate.isBefore(startDate)) {
            throw new BusinessException("结束日期不能早于开始日期");
        }
        return (int) ChronoUnit.DAYS.between(startDate, endDate) + 1;
    }

    private String required(Row row, int[] columnMap, int fieldIndex, String label) {
        String value = optional(row, columnMap, fieldIndex);
        if (value == null || value.isBlank()) {
            throw new BusinessException(label + "不能为空");
        }
        return value.trim();
    }

    private String optional(Row row, int[] columnMap, int fieldIndex) {
        if (row == null || columnMap[fieldIndex] < 0) {
            return null;
        }
        return getCellString(row.getCell(columnMap[fieldIndex]));
    }

    private String getCellString(Cell cell) {
        if (cell == null) {
            return null;
        }
        String value = formatter.formatCellValue(cell).trim();
        return value.isEmpty() ? null : value;
    }

    private LocalDate parseDate(String textValue, Cell cell) {
        if (cell != null && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        if (textValue == null) {
            throw new BusinessException("日期不能为空");
        }
        List<DateTimeFormatter> formatters = List.of(
                DateTimeFormatter.ISO_LOCAL_DATE,
                DateTimeFormatter.ofPattern("yyyy/M/d"),
                DateTimeFormatter.ofPattern("yyyy-M-d")
        );
        for (DateTimeFormatter formatter : formatters) {
            try {
                return LocalDate.parse(textValue, formatter);
            } catch (DateTimeParseException ignored) {
                // try next
            }
        }
        throw new BusinessException("日期格式不正确: " + textValue);
    }

    private boolean isEmptyRow(Row row, int[] columnMap) {
        if (row == null) {
            return true;
        }
        for (int index : new int[]{0, 1, 2, 9, 10}) {
            String value = optional(row, columnMap, index);
            if (value != null && !value.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private InternshipImportResult.ImportRowError buildError(Row row, int[] columnMap, int rowNum, String message) {
        return InternshipImportResult.ImportRowError.builder()
                .rowNum(rowNum)
                .studentId(optional(row, columnMap, 1))
                .studentName(optional(row, columnMap, 2))
                .message(message)
                .build();
    }
}
