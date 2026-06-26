package com.edu.aianalysis.module.competition.service;

import com.edu.aianalysis.common.BusinessException;
import com.edu.aianalysis.module.competition.dto.AwardImportResult;
import com.edu.aianalysis.module.competition.entity.CompetitionAward;
import com.edu.aianalysis.module.competition.mapper.CompetitionAwardMapper;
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
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AwardExcelService {

  private static final int FIELD_COUNT = 21;

  private static final String[] HEADERS = {
      "年度", "竞赛名称", "竞赛级别", "学号", "姓名", "班级", "系所", "层次",
      "作品名称", "竞赛负责人", "指导教师", "是否组队", "组队名称", "是否主力",
      "获奖等级", "获奖学期", "获奖时间", "奖励等级", "创新实践学分", "备注", "证书文件名"
  };

  /** 按优先级匹配表头，兼容系统模板与学科竞赛获奖名单导出格式 */
  private static final String[][] FIELD_HEADERS = {
      {"年度"},
      {"竞赛名称"},
      {"竞赛级别"},
      {"学号"},
      {"姓名"},
      {"班级"},
      {"系所", "学院"},
      {"层次"},
      {"作品名称", "获奖作品名称"},
      {"竞赛负责人", "负责人"},
      {"指导教师1姓名", "指导教师1", "指导教师"},
      {"是否组队"},
      {"组队名称"},
      {"是否主力"},
      {"获奖等级"},
      {"获奖学期"},
      {"获奖时间"},
      {"奖励等级"},
      {"创新实践学分"},
      {"备注"},
      {"证书文件名", "证书文件", "证书文件，老师加的，原来没有这个字段"}
  };

  private final CompetitionAwardMapper awardMapper;
  private final DataFormatter formatter = new DataFormatter();

  public byte[] buildTemplate() throws IOException {
    try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = workbook.createSheet("获奖信息导入");
      Row headerRow = sheet.createRow(0);
      CellStyle headerStyle = workbook.createCellStyle();
      Font font = workbook.createFont();
      font.setBold(true);
      headerStyle.setFont(font);
      for (int i = 0; i < HEADERS.length - 1; i++) {
        Cell cell = headerRow.createCell(i);
        cell.setCellValue(HEADERS[i]);
        cell.setCellStyle(headerStyle);
        sheet.setColumnWidth(i, 18 * 256);
      }
      workbook.write(out);
      return out.toByteArray();
    }
  }

  public AwardImportResult importAwards(MultipartFile file) throws IOException {
    if (file == null || file.isEmpty()) {
      throw new BusinessException("请选择 Excel 文件");
    }
    String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
    if (!filename.endsWith(".xlsx") && !filename.endsWith(".xls")) {
      throw new BusinessException("仅支持 .xlsx 或 .xls 格式");
    }

    List<AwardImportResult.ImportRowError> errors = new ArrayList<>();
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
          CompetitionAward award = parseRow(row, columnMap);
          awardMapper.insert(award);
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

    return AwardImportResult.builder()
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
    int[] map = new int[FIELD_COUNT];
    for (int i = 0; i < map.length; i++) {
      map[i] = -1;
    }

    List<String> headers = new ArrayList<>();
    for (int col = 0; col < headerRow.getLastCellNum(); col++) {
      String header = getCellString(headerRow.getCell(col));
      headers.add(header == null ? "" : header.trim());
    }

    boolean matched = false;
    for (int field = 0; field < FIELD_HEADERS.length; field++) {
      for (String alias : FIELD_HEADERS[field]) {
        int colIndex = headers.indexOf(alias);
        if (colIndex >= 0) {
          map[field] = colIndex;
          matched = true;
          break;
        }
      }
      if (map[field] < 0 && field == 20) {
        for (int col = 0; col < headers.size(); col++) {
          String header = headers.get(col);
          if (header.startsWith("证书文件")) {
            map[field] = col;
            matched = true;
            break;
          }
        }
      }
    }

    if (!matched) {
      return null;
    }
    for (int required : new int[]{0, 1, 2, 3, 4}) {
      if (map[required] < 0) {
        return null;
      }
    }
    return map;
  }

  private int[] defaultColumnMap() {
    int[] map = new int[FIELD_COUNT];
    for (int i = 0; i < HEADERS.length - 1; i++) {
      map[i] = i;
    }
    map[20] = -1;
    return map;
  }

  private CompetitionAward parseRow(Row row, int[] columnMap) {
    String year = required(row, columnMap, 0, "年度");
    String competitionName = required(row, columnMap, 1, "竞赛名称");
    String competitionLevel = required(row, columnMap, 2, "竞赛级别");
    String studentId = required(row, columnMap, 3, "学号");
    String studentName = required(row, columnMap, 4, "姓名");

    CompetitionAward award = new CompetitionAward();
    award.setYear(year);
    award.setCompetitionName(competitionName);
    award.setCompetitionLevel(competitionLevel);
    award.setStudentId(studentId);
    award.setStudentName(studentName);
    award.setClassName(optional(row, columnMap, 5));
    award.setDepartment(optional(row, columnMap, 6));
    award.setEducationLevel(optional(row, columnMap, 7));
    award.setWorkName(optional(row, columnMap, 8));
    award.setCompetitionLeader(optional(row, columnMap, 9));
    award.setInstructor(optional(row, columnMap, 10));
    award.setIsTeam(parseBool(optional(row, columnMap, 11), false));
    award.setTeamName(optional(row, columnMap, 12));
    award.setIsMainMember(parseBool(optional(row, columnMap, 13), true));
    award.setAwardLevel(optional(row, columnMap, 14));
    award.setAwardSemester(optional(row, columnMap, 15));
    award.setAwardDate(parseDate(row, columnMap, 16));
    award.setRewardLevel(optional(row, columnMap, 17));
    award.setInnovationPractice(optional(row, columnMap, 18));
    award.setRemark(optional(row, columnMap, 19));
    award.setCertificateFileName(optional(row, columnMap, 20));
    award.setStatus("pending");
    return award;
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
    if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
      double numeric = cell.getNumericCellValue();
      if (numeric == Math.floor(numeric)) {
        return String.valueOf((long) numeric);
      }
    }
    String value = formatter.formatCellValue(cell).trim();
    return value.isEmpty() ? null : value;
  }

  private LocalDate parseDate(Row row, int[] columnMap, int fieldIndex) {
    if (row == null || columnMap[fieldIndex] < 0) {
      return null;
    }
    Cell cell = row.getCell(columnMap[fieldIndex]);
    if (cell == null) {
      return null;
    }
    if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue().toLocalDate();
    }
    String value = getCellString(cell);
    if (value == null) {
      return null;
    }
    List<DateTimeFormatter> formatters = List.of(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/M/d"),
        DateTimeFormatter.ofPattern("yyyy-M-d")
    );
    for (DateTimeFormatter dateFormatter : formatters) {
      try {
        return LocalDate.parse(value, dateFormatter);
      } catch (DateTimeParseException ignored) {
        // try next
      }
    }
    throw new BusinessException("获奖时间格式不正确: " + value);
  }

  private boolean parseBool(String value, boolean defaultValue) {
    if (value == null || value.isBlank()) {
      return defaultValue;
    }
    return switch (value.trim()) {
      case "是", "true", "TRUE", "1", "Y", "y", "yes", "YES" -> true;
      case "否", "false", "FALSE", "0", "N", "n", "no", "NO" -> false;
      default -> throw new BusinessException("布尔值格式不正确: " + value + "（请填 是/否）");
    };
  }

  private boolean isEmptyRow(Row row, int[] columnMap) {
    if (row == null) {
      return true;
    }
    for (int field = 0; field < FIELD_COUNT; field++) {
      if (columnMap[field] < 0) {
        continue;
      }
      String value = getCellString(row.getCell(columnMap[field]));
      if (value != null && !value.isBlank()) {
        return false;
      }
    }
    return true;
  }

  private AwardImportResult.ImportRowError buildError(Row row, int[] columnMap, int rowNum, String message) {
    return AwardImportResult.ImportRowError.builder()
        .rowNum(rowNum)
        .studentId(optional(row, columnMap, 3))
        .studentName(optional(row, columnMap, 4))
        .message(message)
        .build();
  }
}
