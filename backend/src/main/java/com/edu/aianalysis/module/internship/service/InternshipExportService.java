package com.edu.aianalysis.module.internship.service;

import com.edu.aianalysis.module.internship.dto.InternshipAnalyticsResponse;
import com.edu.aianalysis.module.internship.dto.InternshipQueryRequest;
import com.edu.aianalysis.module.internship.entity.InternshipRecord;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InternshipExportService {

    private final InternshipRecordService recordService;
    private final InternshipAnalyticsService analyticsService;

    public byte[] exportExcel(InternshipQueryRequest query) throws IOException {
        List<InternshipRecord> records = recordService.listEntities(query);
        InternshipAnalyticsResponse analytics = analyticsService.analyze(query);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writeRecordSheet(workbook, records);
            writeStatSheet(workbook, "按专业统计", analytics.getByMajor());
            writeStatSheet(workbook, "按实习类型统计", analytics.getByType());
            writeStatSheet(workbook, "按年级统计", analytics.getByGrade());
            writeStatSheet(workbook, "按学期统计", analytics.getBySemester());
            workbook.write(out);
            return out.toByteArray();
        }
    }

    public byte[] exportPdf(InternshipQueryRequest query) throws Exception {
        InternshipAnalyticsResponse analytics = analyticsService.analyze(query);
        List<InternshipRecord> records = recordService.listEntities(query);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
            PdfWriter.getInstance(document, out);
            document.open();

            BaseFont bf = BaseFont.createFont("STSong-Light", "UniGB-UCS2-H", BaseFont.NOT_EMBEDDED);
            com.lowagie.text.Font titleFont = new com.lowagie.text.Font(bf, 16, com.lowagie.text.Font.BOLD);
            com.lowagie.text.Font textFont = new com.lowagie.text.Font(bf, 10, com.lowagie.text.Font.NORMAL);
            com.lowagie.text.Font headerFont = new com.lowagie.text.Font(bf, 10, com.lowagie.text.Font.BOLD);

            Paragraph title = new Paragraph("实习数据分析报告", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("生成时间: " + LocalDateTime.now().format(
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")), textFont));
            document.add(new Paragraph(String.format(
                    "汇总: 共 %d 人，总实习天数 %d 天，平均 %.2f 天/人",
                    analytics.getTotalCount(), analytics.getTotalDays(), analytics.getAvgDays()), textFont));
            document.add(Chunk.NEWLINE);

            addStatTable(document, "按专业统计", analytics.getByMajor(), headerFont, textFont);
            addStatTable(document, "按实习类型统计", analytics.getByType(), headerFont, textFont);
            addStatTable(document, "按年级统计", analytics.getByGrade(), headerFont, textFont);

            document.add(new Paragraph("实习记录明细（前50条）", headerFont));
            PdfPTable table = new PdfPTable(8);
            table.setWidthPercentage(100);
            addHeader(table, headerFont, "学期", "学号", "姓名", "专业", "类型", "单位", "起止日期", "天数");
            records.stream().limit(50).forEach(r -> {
                table.addCell(cell(textFont, r.getSemester()));
                table.addCell(cell(textFont, r.getStudentId()));
                table.addCell(cell(textFont, r.getStudentName()));
                table.addCell(cell(textFont, nvl(r.getMajor())));
                table.addCell(cell(textFont, nvl(r.getInternshipType())));
                table.addCell(cell(textFont, nvl(r.getCompanyName())));
                table.addCell(cell(textFont, r.getStartDate() + " ~ " + r.getEndDate()));
                table.addCell(cell(textFont, String.valueOf(r.getDurationDays())));
            });
            document.add(table);
            document.close();
            return out.toByteArray();
        }
    }

    private void writeRecordSheet(Workbook workbook, List<InternshipRecord> records) {
        Sheet sheet = workbook.createSheet("实习记录");
        String[] headers = {"学期", "学号", "姓名", "专业", "年级", "班级", "实习类型", "实习单位", "岗位",
                "开始日期", "结束日期", "实习天数", "指导教师", "备注"};
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            headerRow.createCell(i).setCellValue(headers[i]);
        }
        int rowIdx = 1;
        for (InternshipRecord r : records) {
            Row row = sheet.createRow(rowIdx++);
            int c = 0;
            row.createCell(c++).setCellValue(nvl(r.getSemester()));
            row.createCell(c++).setCellValue(nvl(r.getStudentId()));
            row.createCell(c++).setCellValue(nvl(r.getStudentName()));
            row.createCell(c++).setCellValue(nvl(r.getMajor()));
            row.createCell(c++).setCellValue(nvl(r.getGrade()));
            row.createCell(c++).setCellValue(nvl(r.getClassName()));
            row.createCell(c++).setCellValue(nvl(r.getInternshipType()));
            row.createCell(c++).setCellValue(nvl(r.getCompanyName()));
            row.createCell(c++).setCellValue(nvl(r.getPosition()));
            row.createCell(c++).setCellValue(r.getStartDate() == null ? "" : r.getStartDate().toString());
            row.createCell(c++).setCellValue(r.getEndDate() == null ? "" : r.getEndDate().toString());
            row.createCell(c++).setCellValue(r.getDurationDays() == null ? 0 : r.getDurationDays());
            row.createCell(c++).setCellValue(nvl(r.getInstructor()));
            row.createCell(c).setCellValue(nvl(r.getRemark()));
        }
    }

    private void writeStatSheet(Workbook workbook, String sheetName,
                                List<InternshipAnalyticsResponse.DimensionStat> stats) {
        Sheet sheet = workbook.createSheet(sheetName);
        Row header = sheet.createRow(0);
        header.createCell(0).setCellValue("维度");
        header.createCell(1).setCellValue("人数");
        header.createCell(2).setCellValue("总天数");
        header.createCell(3).setCellValue("平均天数");
        int rowIdx = 1;
        for (InternshipAnalyticsResponse.DimensionStat stat : stats) {
            Row row = sheet.createRow(rowIdx++);
            row.createCell(0).setCellValue(stat.getName());
            row.createCell(1).setCellValue(stat.getCount());
            row.createCell(2).setCellValue(stat.getTotalDays());
            row.createCell(3).setCellValue(stat.getAvgDays());
        }
    }

    private void addStatTable(Document document, String title,
                              List<InternshipAnalyticsResponse.DimensionStat> stats,
                              com.lowagie.text.Font headerFont, com.lowagie.text.Font textFont) throws DocumentException {
        document.add(new Paragraph(title, headerFont));
        PdfPTable table = new PdfPTable(4);
        table.setWidthPercentage(100);
        addHeader(table, headerFont, "维度", "人数", "总天数", "平均天数");
        for (InternshipAnalyticsResponse.DimensionStat stat : stats) {
            table.addCell(cell(textFont, stat.getName()));
            table.addCell(cell(textFont, String.valueOf(stat.getCount())));
            table.addCell(cell(textFont, String.valueOf(stat.getTotalDays())));
            table.addCell(cell(textFont, String.format("%.2f", stat.getAvgDays())));
        }
        document.add(table);
        document.add(Chunk.NEWLINE);
    }

    private void addHeader(PdfPTable table, com.lowagie.text.Font font, String... headers) {
        for (String header : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(header, font));
            cell.setBackgroundColor(new java.awt.Color(230, 230, 230));
            table.addCell(cell);
        }
    }

    private PdfPCell cell(com.lowagie.text.Font font, String text) {
        return new PdfPCell(new Phrase(text == null ? "" : text, font));
    }

    private String nvl(String value) {
        return value == null ? "" : value;
    }
}
