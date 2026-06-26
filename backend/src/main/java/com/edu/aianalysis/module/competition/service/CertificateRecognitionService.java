package com.edu.aianalysis.module.competition.service;

import com.edu.aianalysis.common.BusinessException;
import com.edu.aianalysis.config.AppProperties;
import com.edu.aianalysis.integration.llm.CertificateExtractResult;
import com.edu.aianalysis.integration.llm.KimiVisionClient;
import com.edu.aianalysis.integration.llm.LlmClient;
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
    private final KimiVisionClient kimiVisionClient;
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

        CertificateExtractResult extracted;
        OcrResult ocrResult;

        if (kimiVisionClient.isAvailable()) {
            try {
                extracted = kimiVisionClient.extractFromFile(certificateFile, fileName);
                ocrResult = buildOcrResult(extracted);
            } catch (Exception ex) {
                log.warn("Kimi 视觉识别失败: {}", ex.getMessage());
                if (isRateLimitMessage(ex.getMessage())) {
                    throw new BusinessException("Kimi 服务繁忙或请求过于频繁，请等待 1~2 分钟后再试，或减少批量识别数量");
                }
                OcrExtractBundle bundle = recognizeWithOcrBundle(certificateFile);
                extracted = bundle.extracted();
                ocrResult = bundle.ocrResult();
            }
        } else {
            OcrExtractBundle bundle = recognizeWithOcrBundle(certificateFile);
            extracted = bundle.extracted();
            ocrResult = bundle.ocrResult();
        }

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
        if (ocrResult.isMock() || ocrResult.getFullText() == null || ocrResult.getFullText().isBlank()) {
            throw new BusinessException("OCR 服务不可用，请配置 Kimi API 或 OCR 服务");
        }
        CertificateExtractResult extracted = llmClient.extractFromOcrText(ocrResult.getFullText());
        extracted.setRawText(ocrResult.getFullText());
        return new OcrExtractBundle(ocrResult, extracted);
    }

    private OcrResult buildOcrResult(CertificateExtractResult extracted) {
        String fullText = extracted.getRawText() != null && !extracted.getRawText().isBlank()
                ? extracted.getRawText()
                : buildVisionOcrText(extracted);
        return OcrResult.builder()
                .fullText(fullText)
                .lines(List.of())
                .confidence(extracted.getConfidence())
                .provider(extracted.getSource())
                .processTimeMs(extracted.getProcessTimeMs())
                .mock(false)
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

    private boolean isRateLimitMessage(String message) {
        if (message == null) {
            return false;
        }
        return message.contains("429") || message.toLowerCase().contains("too many requests")
                || message.contains("请求过于频繁") || message.toLowerCase().contains("overloaded");
    }

    private String buildVisionOcrText(CertificateExtractResult extracted) {
        return String.join("\n",
                nullToEmpty(extracted.getCompetitionName()),
                nullToEmpty(extracted.getParticipantName()),
                nullToEmpty(extracted.getStudentId()),
                nullToEmpty(extracted.getAwardLevel()),
                nullToEmpty(extracted.getWorkName()),
                nullToEmpty(extracted.getCompetitionGroup()),
                nullToEmpty(extracted.getTeamName()),
                nullToEmpty(extracted.getSupervisor()),
                nullToEmpty(extracted.getAwardDate()));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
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
            entity.setParticipantName(extracted.getParticipantName());
            entity.setStudentId(extracted.getStudentId());
            entity.setCompetitionName(extracted.getCompetitionName());
            entity.setCompetitionLevel(extracted.getCompetitionLevel());
            entity.setWorkName(extracted.getWorkName());
            entity.setAwardLevel(extracted.getAwardLevel());
            entity.setAwardYear(extracted.getAwardYear());
            entity.setAwardDate(extracted.getAwardDate());
            entity.setSupervisor(extracted.getSupervisor());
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
            throw new BusinessException("保存识别结果失败: " + ex.getMessage());
        }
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
