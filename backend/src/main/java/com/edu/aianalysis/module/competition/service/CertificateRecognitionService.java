package com.edu.aianalysis.module.competition.service;

import com.edu.aianalysis.common.BusinessException;
import com.edu.aianalysis.config.AppProperties;
import com.edu.aianalysis.integration.llm.CertificateExtractResult;
import com.edu.aianalysis.integration.llm.LlmClient;
import com.edu.aianalysis.integration.ocr.CertificateInfoDto;
import com.edu.aianalysis.integration.ocr.OcrClient;
import com.edu.aianalysis.integration.ocr.OcrResult;
import com.edu.aianalysis.module.competition.dto.VerifyResponse;
import com.edu.aianalysis.module.competition.entity.CertificateExtraction;
import com.edu.aianalysis.module.competition.entity.CompetitionAward;
import com.edu.aianalysis.module.competition.mapper.CertificateExtractionMapper;
import com.edu.aianalysis.module.competition.mapper.CompetitionAwardMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CertificateRecognitionService {

    private final OcrClient ocrClient;
    private final LlmClient llmClient;
    private final CertificateCompareService compareService;
    private final CertificateExtractionMapper extractionMapper;
    private final CompetitionAwardMapper awardMapper;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public String saveCertificate(CompetitionAward award, MultipartFile file) throws IOException {
        Path dir = Path.of(appProperties.getUploadDir());
        Files.createDirectories(dir);
        String filename = UUID.randomUUID() + "_" + file.getOriginalFilename();
        Path target = dir.resolve(filename);
        Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        return target.toString();
    }

    public VerifyResponse recognize(CompetitionAward award, File certificateFile, String fileName) {
        if (certificateFile == null || !certificateFile.exists()) {
            throw new BusinessException("请先上传证明材料");
        }

        // 直接走 FastAPI OCR 一站式识别 + 结构化抽取
        OcrExtractBundle bundle = recognizeWithOcrBundle(certificateFile);
        CertificateExtractResult extracted = bundle.extracted();
        OcrResult ocrResult = bundle.ocrResult();

        if (isEmptyExtraction(extracted)) {
            throw new BusinessException("证书信息提取不完整，请确认图片清晰或重新上传");
        }

        List<VerifyResponse.CompareItem> compareItems = compareService.compare(award, extracted);
        saveExtraction(award.getId(), ocrResult, extracted, compareItems);

        return VerifyResponse.builder()
                .extracted(toExtractedInfo(extracted, ocrResult))
                .compareItems(compareItems)
                .summary(compareService.buildSummary(compareItems))
                .reused(false)
                .build();
    }

    /**
     * 同一证书文件已识别过时，仅做字段比对，不再调用 Kimi。
     */
    public Optional<VerifyResponse> tryReuseSiblingExtraction(CompetitionAward award) {
        if (hasExtraction(award.getId())) {
            return Optional.empty();
        }
        String path = award.getCertificateFilePath();
        if (!hasText(path)) {
            return Optional.empty();
        }

        List<CompetitionAward> siblings = awardMapper.selectList(
                new LambdaQueryWrapper<CompetitionAward>()
                        .eq(CompetitionAward::getCertificateFilePath, path)
                        .ne(CompetitionAward::getId, award.getId())
                        .orderByAsc(CompetitionAward::getId));
        for (CompetitionAward sibling : siblings) {
            CertificateExtraction source = extractionMapper.selectOne(
                    new LambdaQueryWrapper<CertificateExtraction>()
                            .eq(CertificateExtraction::getAwardId, sibling.getId()));
            if (source != null) {
                log.info("复用证书识别结果 awardId={} <- sourceAwardId={}", award.getId(), sibling.getId());
                return Optional.of(recompareFromExtraction(award, source));
            }
        }
        return Optional.empty();
    }

    private VerifyResponse recompareFromExtraction(CompetitionAward award, CertificateExtraction source) {
        CertificateExtractResult extracted = toExtractResult(source);
        OcrResult ocrResult = toOcrResult(source);
        List<VerifyResponse.CompareItem> compareItems = compareService.compare(award, extracted);
        saveExtraction(award.getId(), ocrResult, extracted, compareItems);
        return VerifyResponse.builder()
                .extracted(toExtractedInfo(extracted, ocrResult))
                .compareItems(compareItems)
                .summary(compareService.buildSummary(compareItems))
                .reused(true)
                .build();
    }

    private CertificateExtractResult toExtractResult(CertificateExtraction entity) {
        CertificateExtractResult.CertificateExtractResultBuilder builder = CertificateExtractResult.builder()
                .participantName(entity.getParticipantName())
                .studentId(entity.getStudentId())
                .competitionName(entity.getCompetitionName())
                .competitionLevel(entity.getCompetitionLevel())
                .workName(entity.getWorkName())
                .awardLevel(entity.getAwardLevel())
                .awardYear(entity.getAwardYear())
                .awardDate(entity.getAwardDate())
                .supervisor(entity.getSupervisor())
                .rawText(entity.getOcrFullText())
                .confidence(entity.getOcrConfidence() == null ? 0 : entity.getOcrConfidence().doubleValue())
                .visionUsed(Boolean.TRUE.equals(entity.getVisionUsed()))
                .source(entity.getOcrProvider());
        try {
            if (entity.getExtractedJson() != null && !entity.getExtractedJson().isBlank()) {
                var json = objectMapper.readTree(entity.getExtractedJson());
                builder.teamName(textOrNull(json, "teamName"));
                builder.competitionGroup(textOrNull(json, "competitionGroup"));
            }
        } catch (Exception ex) {
            log.debug("解析 extractedJson 失败: {}", ex.getMessage());
        }
        return builder.build();
    }

    private OcrResult toOcrResult(CertificateExtraction entity) {
        return OcrResult.builder()
                .fullText(entity.getOcrFullText())
                .lines(List.of())
                .confidence(entity.getOcrConfidence() == null ? 0 : entity.getOcrConfidence().doubleValue())
                .provider(entity.getOcrProvider())
                .processTimeMs(entity.getOcrTimeMs() == null ? 0 : entity.getOcrTimeMs())
                .mock(false)
                .build();
    }

    private OcrExtractBundle recognizeWithOcrBundle(File certificateFile) {
        OcrResult ocrResult = ocrClient.recognize(certificateFile, "");

        // 检查 OCR 是否成功
        if (!ocrResult.isSuccess()) {
            String errMsg = ocrResult.getErrorMessage() != null
                    ? ocrResult.getErrorMessage() : "未知错误";
            throw new BusinessException("OCR 服务不可用: " + errMsg);
        }

        CertificateExtractResult extracted;

        // 如果 FastAPI OCR 已返回结构化信息，直接映射（省去 LLM 二次抽取）
        CertificateInfoDto info = ocrResult.getStructuredInfo();
        if (info != null && info.hasAnyKeyField()) {
            log.info("使用 FastAPI OCR 结构化信息，跳过本地 LLM 抽取");
            extracted = mapToExtractResult(info, ocrResult);
        } else if (ocrResult.getFullText() != null && !ocrResult.getFullText().isBlank()) {
            // 回落：OCR 文本 → LLM 抽取
            log.info("FastAPI OCR 未返回结构化信息，回落 LLM 文本抽取");
            extracted = llmClient.extractFromOcrText(ocrResult.getFullText());
        } else {
            throw new BusinessException("OCR 识别结果为空，请确认图片清晰或重新上传");
        }

        extracted.setRawText(ocrResult.getFullText());
        return new OcrExtractBundle(ocrResult, extracted);
    }

    /**
     * 将 FastAPI CertificateInfoDto 映射为 CertificateExtractResult
     */
    private CertificateExtractResult mapToExtractResult(CertificateInfoDto info, OcrResult ocrResult) {
        return CertificateExtractResult.builder()
                .participantName(truncate(info.getStudentName(), 64))
                .studentId(null) // FastAPI OCR 不提取学号
                .competitionName(truncate(info.getCompetitionName(), 200))
                .competitionLevel(truncate(info.getCompetitionLevel(), 32))
                .workName(truncate(info.getAwardWork(), 200))
                .awardLevel(truncate(info.getAwardLevel(), 32))
                .awardYear(truncate(info.getCompetitionYear(), 50))
                .awardDate(truncate(info.getAwardDate(), 32))
                .supervisor(truncate(info.getTeachersAsString(), 64))
                .teamName(info.getTeamName())
                .competitionGroup(info.getCompetitionGroup())
                .rawText(ocrResult.getFullText())
                .confidence(ocrResult.getConfidence())
                .processTimeMs(ocrResult.getProcessTimeMs())
                .visionUsed(false)
                .source(ocrResult.getProvider())
                .build();
    }

    private boolean isEmptyExtraction(CertificateExtractResult extracted) {
        int filled = 0;
        if (hasText(extracted.getParticipantName())) filled++;
        if (hasText(extracted.getCompetitionName())) filled++;
        if (hasText(extracted.getAwardLevel())) filled++;
        if (hasText(extracted.getWorkName())) filled++;
        if (hasText(extracted.getSupervisor())) filled++;
        if (hasText(extracted.getAwardDate())) filled++;
        return filled < 2;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record OcrExtractBundle(OcrResult ocrResult, CertificateExtractResult extracted) {
    }

    public boolean hasExtraction(Long awardId) {
        Long count = extractionMapper.selectCount(
                new LambdaQueryWrapper<CertificateExtraction>().eq(CertificateExtraction::getAwardId, awardId));
        return count != null && count > 0;
    }

    public VerifyResponse getVerifyResult(Long awardId) {
        CertificateExtraction extraction = extractionMapper.selectOne(
                new LambdaQueryWrapper<CertificateExtraction>().eq(CertificateExtraction::getAwardId, awardId));
        if (extraction == null) {
            throw new BusinessException("暂无识别结果，请先上传证书并识别");
        }
        try {
            List<VerifyResponse.CompareItem> compareItems = objectMapper.readValue(
                    extraction.getCompareJson(),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, VerifyResponse.CompareItem.class));
            var extractedJson = objectMapper.readTree(extraction.getExtractedJson());
            VerifyResponse.ExtractedInfo extracted = VerifyResponse.ExtractedInfo.builder()
                    .participantName(extraction.getParticipantName())
                    .studentId(extraction.getStudentId())
                    .competitionName(extraction.getCompetitionName())
                    .competitionLevel(extraction.getCompetitionLevel())
                    .workName(extraction.getWorkName())
                    .awardLevel(extraction.getAwardLevel())
                    .awardYear(extraction.getAwardYear())
                    .awardDate(extraction.getAwardDate())
                    .supervisor(extraction.getSupervisor())
                    .teamName(textOrNull(extractedJson, "teamName"))
                    .competitionGroup(textOrNull(extractedJson, "competitionGroup"))
                    .rawText(extraction.getOcrFullText())
                    .ocrConfidence(extraction.getOcrConfidence() == null ? null : extraction.getOcrConfidence().doubleValue())
                    .processTimeMs(extraction.getOcrTimeMs())
                    .ocrProvider(extraction.getOcrProvider())
                    .visionUsed(extraction.getVisionUsed())
                    .build();
            return VerifyResponse.builder()
                    .extracted(extracted)
                    .compareItems(compareItems)
                    .summary(compareService.buildSummary(compareItems))
                    .build();
        } catch (Exception ex) {
            throw new BusinessException("识别结果解析失败");
        }
    }

    private void saveExtraction(Long awardId, OcrResult ocrResult, CertificateExtractResult extracted,
                                List<VerifyResponse.CompareItem> compareItems) {
        try {
            CertificateExtraction entity = extractionMapper.selectOne(
                    new LambdaQueryWrapper<CertificateExtraction>().eq(CertificateExtraction::getAwardId, awardId));
            if (entity == null) {
                entity = new CertificateExtraction();
                entity.setAwardId(awardId);
            }
            entity.setParticipantName(truncate(extracted.getParticipantName(), 64));
            entity.setStudentId(truncate(extracted.getStudentId(), 32));
            entity.setCompetitionName(truncate(extracted.getCompetitionName(), 200));
            entity.setCompetitionLevel(truncate(extracted.getCompetitionLevel(), 32));
            entity.setWorkName(truncate(extracted.getWorkName(), 200));
            entity.setAwardLevel(truncate(extracted.getAwardLevel(), 32));
            entity.setAwardYear(truncate(extracted.getAwardYear(), 50));
            entity.setAwardDate(truncate(extracted.getAwardDate(), 32));
            entity.setSupervisor(truncate(extracted.getSupervisor(), 64));
            entity.setOcrFullText(ocrResult.getFullText());
            entity.setOcrConfidence(BigDecimal.valueOf(Math.max(ocrResult.getConfidence(), extracted.getConfidence())));
            entity.setOcrProvider(ocrResult.getProvider());
            entity.setOcrTimeMs(Math.max(ocrResult.getProcessTimeMs(), extracted.getProcessTimeMs()));
            entity.setVisionUsed(extracted.isVisionUsed());
            entity.setExtractedJson(objectMapper.writeValueAsString(toExtractedInfo(extracted, ocrResult)));
            entity.setCompareJson(objectMapper.writeValueAsString(compareItems));

            if (entity.getId() == null) {
                extractionMapper.insert(entity);
            } else {
                extractionMapper.updateById(entity);
            }
        } catch (Exception ex) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("Data too long")) {
                msg = "证书识别结果中部分字段过长，已自动截断，请重试";
            }
            throw new BusinessException("保存识别结果失败: " + msg);
        }
    }

    /** 安全截断字符串到指定长度，null 原样返回 */
    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) return value;
        return value.substring(0, maxLen);
    }

    private VerifyResponse.ExtractedInfo toExtractedInfo(CertificateExtractResult extracted, OcrResult ocrResult) {
        return VerifyResponse.ExtractedInfo.builder()
                .participantName(extracted.getParticipantName())
                .studentId(extracted.getStudentId())
                .competitionName(extracted.getCompetitionName())
                .competitionLevel(extracted.getCompetitionLevel())
                .workName(extracted.getWorkName())
                .awardLevel(extracted.getAwardLevel())
                .awardYear(extracted.getAwardYear())
                .awardDate(extracted.getAwardDate())
                .supervisor(extracted.getSupervisor())
                .teamName(extracted.getTeamName())
                .competitionGroup(extracted.getCompetitionGroup())
                .rawText(ocrResult.getFullText())
                .ocrConfidence(Math.max(ocrResult.getConfidence(), extracted.getConfidence()))
                .processTimeMs(Math.max(ocrResult.getProcessTimeMs(), extracted.getProcessTimeMs()))
                .ocrProvider(ocrResult.getProvider())
                .visionUsed(extracted.isVisionUsed())
                .build();
    }

    private String textOrNull(com.fasterxml.jackson.databind.JsonNode node, String field) {
        if (node == null || node.isMissingNode()) {
            return null;
        }
        com.fasterxml.jackson.databind.JsonNode value = node.path(field);
        return value.isMissingNode() || value.asText().isBlank() ? null : value.asText();
    }
}
