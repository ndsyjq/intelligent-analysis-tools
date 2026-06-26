package com.edu.aianalysis.module.internship.controller;

import com.edu.aianalysis.common.ApiResponse;
import com.edu.aianalysis.common.PageResult;
import com.edu.aianalysis.module.internship.dto.*;
import com.edu.aianalysis.module.internship.service.InternshipAnalyticsService;
import com.edu.aianalysis.module.internship.service.InternshipExcelService;
import com.edu.aianalysis.module.internship.service.InternshipExportService;
import com.edu.aianalysis.module.internship.service.InternshipWordReportService;
import com.edu.aianalysis.module.internship.service.InternshipImportErrorService;
import com.edu.aianalysis.module.internship.service.InternshipRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/internship")
@RequiredArgsConstructor
public class InternshipController {

    private final InternshipRecordService recordService;
    private final InternshipExcelService excelService;
    private final InternshipAnalyticsService analyticsService;
    private final InternshipExportService exportService;
    private final InternshipImportErrorService importErrorService;
    private final InternshipWordReportService wordReportService;

    @GetMapping("/records")
    public ApiResponse<PageResult<InternshipRecordResponse>> list(InternshipQueryRequest query) {
        return ApiResponse.ok(recordService.listPage(query));
    }

    @GetMapping("/analytics")
    public ApiResponse<InternshipAnalyticsResponse> analytics(InternshipQueryRequest query) {
        return ApiResponse.ok(analyticsService.analyze(query));
    }

    @GetMapping("/filters/{field}")
    public ApiResponse<List<String>> filterOptions(@PathVariable String field) {
        return ApiResponse.ok(analyticsService.filterOptions(field));
    }

    @GetMapping("/import/template")
    public ResponseEntity<byte[]> downloadTemplate() throws IOException {
        byte[] data = excelService.buildTemplate();
        String filename = URLEncoder.encode("实习信息导入模板.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<InternshipImportResult> importRecords(@RequestPart("file") MultipartFile file)
            throws IOException {
        return ApiResponse.ok(excelService.importRecords(file));
    }

    @GetMapping("/import/errors")
    public ApiResponse<PageResult<InternshipImportErrorResponse>> importErrors(ImportErrorQueryRequest query) {
        return ApiResponse.ok(importErrorService.listPage(query));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(InternshipQueryRequest query) throws IOException {
        byte[] data = exportService.exportExcel(query);
        String filename = URLEncoder.encode("实习数据分析.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(InternshipQueryRequest query) throws Exception {
        byte[] data = exportService.exportPdf(query);
        String filename = URLEncoder.encode("实习数据分析报告.pdf", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.APPLICATION_PDF)
                .body(data);
    }

    @GetMapping("/export/word")
    public ResponseEntity<byte[]> exportWord(InternshipQueryRequest query) throws IOException {
        byte[] data = wordReportService.exportWordReport(query);
        String filename = URLEncoder.encode("实习实践质量报告.docx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(data);
    }
}
