package com.edu.aianalysis.module.competition.controller;

import com.edu.aianalysis.common.ApiResponse;
import com.edu.aianalysis.common.PageResult;
import com.edu.aianalysis.module.competition.dto.*;
import com.edu.aianalysis.module.competition.service.AwardExcelService;
import com.edu.aianalysis.module.competition.service.CompetitionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/competition")
@RequiredArgsConstructor
public class CompetitionController {

    private final CompetitionService competitionService;
    private final AwardExcelService awardExcelService;

    @GetMapping("/awards")
    public ApiResponse<PageResult<AwardResponse>> list(AwardQueryRequest query) {
        return ApiResponse.ok(competitionService.list(query));
    }

    @GetMapping("/awards/{id}")
    public ApiResponse<AwardResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(competitionService.getById(id));
    }

    @PostMapping("/awards")
    public ApiResponse<AwardResponse> create(@RequestBody @Valid AwardCreateRequest request) {
        return ApiResponse.ok(competitionService.create(request));
    }

    @GetMapping("/awards/import/template")
    public ResponseEntity<byte[]> downloadImportTemplate() throws IOException {
        byte[] data = awardExcelService.buildTemplate();
        String filename = URLEncoder.encode("获奖信息导入模板.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    @PostMapping(value = "/awards/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AwardImportResult> importAwards(@RequestPart("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(awardExcelService.importAwards(file));
    }

    @GetMapping("/stats")
    public ApiResponse<AuditStatsResponse> stats() {
        return ApiResponse.ok(competitionService.stats());
    }

    @GetMapping("/awards/{id}/verify")
    public ApiResponse<VerifyResponse> verify(@PathVariable Long id) {
        return ApiResponse.ok(competitionService.getVerify(id));
    }

    @PostMapping(value = "/awards/{id}/certificate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AwardResponse> uploadCertificate(@PathVariable Long id,
                                                        @RequestPart("file") MultipartFile file)
            throws Exception {
        return ApiResponse.ok(competitionService.uploadCertificate(id, file));
    }

    @GetMapping("/awards/{id}/certificate")
    public ResponseEntity<Resource> viewCertificate(@PathVariable Long id) {
        return competitionService.viewCertificate(id);
    }

    @PostMapping(value = "/awards/certificates/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CertificateBatchUploadResult> batchUploadCertificates(
            @RequestPart("files") MultipartFile[] files) throws IOException {
        return ApiResponse.ok(competitionService.batchUploadCertificates(files));
    }

    @GetMapping("/awards/recognize/candidates")
    public ApiResponse<BatchRecognizeCandidatesResponse> recognizeCandidates(BatchRecognizeRequest request) {
        return ApiResponse.ok(competitionService.listRecognizeCandidates(request));
    }

    /**
     * 批量并发识别 — 多线程并行调用 FastAPI OCR，默认 5 线程
     */
    @PostMapping("/awards/recognize/batch")
    public ApiResponse<BatchRecognizeResponse> batchRecognize(
            @RequestBody BatchRecognizeRequest request,
            @RequestParam(defaultValue = "5") int threads) {
        var candidates = competitionService.listRecognizeCandidates(
                request != null ? request : new BatchRecognizeRequest());
        if (candidates.getAwardIds().isEmpty()) {
            BatchRecognizeResponse empty = BatchRecognizeResponse.builder()
                    .total(0).successCount(0).failCount(0).build();
            return ApiResponse.ok(empty);
        }
        return ApiResponse.ok(competitionService.batchRecognize(candidates.getAwardIds(), threads));
    }

    @PostMapping(value = "/awards/{id}/recognize", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<VerifyResponse> recognize(@PathVariable Long id,
                                                 @RequestPart(value = "file", required = false) MultipartFile file)
            throws Exception {
        return ApiResponse.ok(competitionService.recognize(id, file));
    }

    @PutMapping("/awards/{id}/material")
    public ApiResponse<AwardResponse> saveMaterial(@PathVariable Long id,
                                                   @RequestBody @Valid MaterialSaveRequest request) {
        return ApiResponse.ok(competitionService.saveMaterial(id, request));
    }

    @PutMapping("/awards/{id}/audit")
    public ApiResponse<AwardResponse> audit(@PathVariable Long id, @RequestBody @Valid AuditRequest request) {
        return ApiResponse.ok(competitionService.audit(id, request));
    }
}
