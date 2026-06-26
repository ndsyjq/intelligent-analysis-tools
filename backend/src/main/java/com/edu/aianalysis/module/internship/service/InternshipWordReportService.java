package com.edu.aianalysis.module.internship.service;

import com.edu.aianalysis.common.BusinessException;
import com.edu.aianalysis.module.internship.dto.InternshipAnalyticsResponse;
import com.edu.aianalysis.module.internship.dto.InternshipQueryRequest;
import com.edu.aianalysis.module.internship.entity.InternshipRecord;
import com.edu.aianalysis.module.internship.util.WordTemplateUtils;
import lombok.RequiredArgsConstructor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InternshipWordReportService {

    private static final String TEMPLATE_PATH = "templates/internship-quality-report-template.docx";

    private final InternshipRecordService recordService;
    private final InternshipAnalyticsService analyticsService;

    public byte[] exportWordReport(InternshipQueryRequest query) throws IOException {
        List<InternshipRecord> records = recordService.listEntities(query);
        InternshipAnalyticsResponse analytics = analyticsService.analyze(query);

        try (InputStream in = new ClassPathResource(TEMPLATE_PATH).getInputStream();
             XWPFDocument document = new XWPFDocument(in);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            fillDocument(document, query, records, analytics);
            document.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new BusinessException("Word 模板读取失败，请确认模板文件已配置");
        }
    }

    private void fillDocument(XWPFDocument document,
                              InternshipQueryRequest query,
                              List<InternshipRecord> records,
                              InternshipAnalyticsResponse analytics) {
        long instructorCount = records.stream()
                .map(InternshipRecord::getInstructor)
                .filter(v -> v != null && !v.isBlank())
                .distinct()
                .count();
        String studentTeacherRatio = instructorCount == 0
                ? "待统计"
                : String.format("1:%.1f", (double) analytics.getTotalCount() / instructorCount);

        String semesterLabel = buildSemesterLabel(query, analytics);
        String reportTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        Map<String, String> replacements = new LinkedHashMap<>();
        replacements.put("2.学年学期：", "2.学年学期：" + semesterLabel);
        replacements.put("专业对口实习岗位____人，占比____%",
                String.format("专业对口实习岗位%d人，占比100%%", analytics.getTotalCount()));
        replacements.put("校内指导教师：____", "校内指导教师：" + instructorCount);
        replacements.put("企业指导教师：____", "企业指导教师：待统计");
        replacements.put("生师比：____", "生师比：" + studentTeacherRatio);
        replacements.put("签订实习协议比例：____%", "签订实习协议比例：待统计%");
        replacements.put("购买实习意外险比例：____%", "购买实习意外险比例：待统计%");
        replacements.put("前、中、后期检查执行率：____%", "前、中、后期检查执行率：待统计%");
        replacements.put("学生满意度调研参与率：____%", "学生满意度调研参与率：待统计%");
        replacements.put("实习报告/成果完成情况：",
                String.format("实习报告/成果完成情况：共 %d 人参与实习，平均实习 %.2f 天（报告生成时间：%s）",
                        analytics.getTotalCount(), analytics.getAvgDays(), reportTime));
        replacements.put("实习转就业人数：", "实习转就业人数：待统计");

        WordTemplateUtils.replaceAll(document, replacements);
        fillBasicInfoTable(document.getTables().get(0), analytics.getByMajor());
        fillCompanyTable(document.getTables().get(1), records);
    }

    private String buildSemesterLabel(InternshipQueryRequest query, InternshipAnalyticsResponse analytics) {
        if (query.getSemester() != null && !query.getSemester().isBlank()) {
            return query.getSemester();
        }
        if (analytics.getBySemester() == null || analytics.getBySemester().isEmpty()) {
            return "全部学期";
        }
        return analytics.getBySemester().stream()
                .map(InternshipAnalyticsResponse.DimensionStat::getName)
                .collect(Collectors.joining("、"));
    }

    private void fillBasicInfoTable(XWPFTable table, List<InternshipAnalyticsResponse.DimensionStat> byMajor) {
        List<String[]> rows = new ArrayList<>();
        int limit = Math.min(byMajor.size(), 30);
        for (int i = 0; i < limit; i++) {
            InternshipAnalyticsResponse.DimensionStat stat = byMajor.get(i);
            rows.add(new String[]{
                    "—",
                    "—",
                    nvl(stat.getName()),
                    String.valueOf(stat.getCount()),
                    String.valueOf(stat.getCount())
            });
        }
        if (rows.isEmpty()) {
            rows.add(new String[]{"—", "—", "—", "0", "0"});
        }
        WordTemplateUtils.fillTableRows(table, 1, rows);
    }

    private void fillCompanyTable(XWPFTable table, List<InternshipRecord> records) {
        Map<String, Long> grouped = records.stream()
                .filter(r -> r.getCompanyName() != null && !r.getCompanyName().isBlank())
                .collect(Collectors.groupingBy(
                        r -> r.getCompanyName() + "||" + nvl(r.getMajor()),
                        LinkedHashMap::new,
                        Collectors.counting()));

        List<Map.Entry<String, Long>> sorted = grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(30)
                .toList();

        List<String[]> rows = new ArrayList<>();
        for (Map.Entry<String, Long> entry : sorted) {
            String[] parts = entry.getKey().split("\\|\\|", 2);
            rows.add(new String[]{
                    parts[0],
                    "—",
                    parts.length > 1 ? parts[1] : "—",
                    String.valueOf(entry.getValue())
            });
        }
        if (rows.isEmpty()) {
            rows.add(new String[]{"—", "—", "—", "0"});
        }
        WordTemplateUtils.fillTableRows(table, 1, rows);
    }

    private String nvl(String value) {
        return value == null ? "—" : value;
    }
}
