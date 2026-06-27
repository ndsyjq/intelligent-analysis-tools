package com.edu.aianalysis.integration.ocr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OcrClient {

    private final WebClient.Builder webClientBuilder;
    private final OcrProperties properties;
    private final ObjectMapper objectMapper;

    /**
     * 调用 FastAPI OCR 服务进行证书识别
     *
     * @param file     证书图片或 PDF 文件
     * @param mockText 保留参数（不再使用 mock 模式）
     * @return OCR 识别结果（含结构化信息）
     */
    public OcrResult recognize(File file, String mockText) {
        long start = System.currentTimeMillis();

        if (!properties.isEnabled()) {
            log.warn("OCR 服务已禁用");
            return buildErrorResult("OCR 服务已禁用", System.currentTimeMillis() - start);
        }

        if (!hasRemoteConfig()) {
            log.warn("OCR 服务未配置（baseUrl 为空）");
            if (properties.isMockWhenUnavailable()) {
                return mockResult(mockText, start);
            }
            return buildErrorResult("OCR 服务未配置", System.currentTimeMillis() - start);
        }

        try {
            return callRemote(file, start);
        } catch (Exception ex) {
            log.warn("OCR 远程调用失败: {}", ex.getMessage());
            if (properties.isMockWhenUnavailable()) {
                return mockResult(mockText, start);
            }
            return buildErrorResult("OCR 服务调用失败: " + ex.getMessage(),
                    System.currentTimeMillis() - start);
        }
    }

    private boolean hasRemoteConfig() {
        return properties.getBaseUrl() != null && !properties.getBaseUrl().isBlank();
    }

    // ── 远程调用 ──────────────────────────────────

    private OcrResult callRemote(File file, long start) {
        // 构建 multipart 请求体
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new FileSystemResource(file));

        // 构建 URL（附带预处理参数）
        String uri = UriComponentsBuilder.fromPath(properties.getPath())
                .queryParam("denoise", properties.isDenoise())
                .queryParam("correct_skew", properties.isCorrectSkew())
                .queryParam("remove_shadow", properties.isRemoveShadow())
                .queryParam("remove_stamp", properties.isRemoveStamp())
                .queryParam("remove_watermark", properties.isRemoveWatermark())
                .queryParam("enhance", properties.isEnhance())
                .queryParam("binarize", properties.isBinarize())
                .queryParam("enable_layout", properties.isEnableLayout())
                .queryParam("enable_extract", properties.isEnableExtract())
                .queryParam("enable_rules", properties.isEnableRules())
                .queryParam("cloud_first", properties.isCloudFirst())
                .queryParam("cloud_only", properties.isCloudOnly())
                .build()
                .toUriString();

        WebClient client = webClientBuilder
                .baseUrl(properties.getBaseUrl())
                .build();

        WebClient.RequestHeadersSpec<?> spec = client.post()
                .uri(uri)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(builder.build()));

        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            spec = spec.header("Authorization", "Bearer " + properties.getApiKey());
        }

        String body = spec.retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(properties.getTimeoutSeconds()));

        log.debug("OCR 服务响应: {}...", body != null ? body.substring(0, Math.min(200, body.length())) : "null");
        return parseResponse(body, System.currentTimeMillis() - start);
    }

    // ── 响应解析 ──────────────────────────────────

    private OcrResult parseResponse(String body, long elapsed) {
        try {
            JsonNode root = objectMapper.readTree(body);

            boolean success = root.path("success").asBoolean(true);
            String errorMessage = root.has("error_message") && !root.path("error_message").isNull()
                    ? root.path("error_message").asText() : null;
            String rawText = root.path("raw_text").asText(null);
            double processingTime = root.path("processing_time").asDouble(elapsed / 1000.0);
            int pageCount = root.path("page_count").asInt(1);

            // 图片尺寸
            List<Integer> imageSize = null;
            JsonNode sizeNode = root.path("image_size");
            if (sizeNode.isArray() && sizeNode.size() >= 2) {
                imageSize = List.of(sizeNode.get(0).asInt(), sizeNode.get(1).asInt());
            }

            // 文本块 → textBlocks + lines（向后兼容）
            List<OcrResult.OcrTextBlock> textBlocks = new ArrayList<>();
            List<OcrResult.OcrLine> lines = new ArrayList<>();
            JsonNode blocksNode = root.path("text_blocks");
            if (blocksNode.isArray()) {
                for (JsonNode block : blocksNode) {
                    String text = block.path("text").asText();
                    double conf = block.path("confidence").asDouble(0.0);

                    // 边界框
                    List<Double> bbox = List.of(0.0, 0.0, 0.0, 0.0);
                    JsonNode bboxNode = block.path("bbox");
                    if (bboxNode.isArray() && bboxNode.size() >= 4) {
                        bbox = List.of(
                                bboxNode.get(0).asDouble(), bboxNode.get(1).asDouble(),
                                bboxNode.get(2).asDouble(), bboxNode.get(3).asDouble());
                    }

                    String regionType = block.has("region_type") && !block.path("region_type").isNull()
                            ? block.path("region_type").asText() : null;

                    textBlocks.add(OcrResult.OcrTextBlock.builder()
                            .text(text)
                            .bbox(bbox)
                            .confidence(conf)
                            .regionType(regionType)
                            .build());
                    lines.add(OcrResult.OcrLine.builder()
                            .text(text)
                            .confidence(conf)
                            .build());
                }
            }

            // 结构化证书信息 → 直接反序列化为强类型 DTO
            CertificateInfoDto structuredInfo = null;
            JsonNode infoNode = root.path("structured_info");
            if (!infoNode.isNull() && !infoNode.isMissingNode() && infoNode.isObject() && infoNode.size() > 0) {
                try {
                    structuredInfo = objectMapper.treeToValue(infoNode, CertificateInfoDto.class);
                } catch (Exception e) {
                    log.warn("structured_info 反序列化失败，尝试提取关键字段: {}", e.getMessage());
                    structuredInfo = extractMinimalInfo(infoNode);
                }
            }

            // 计算平均置信度
            double avgConf = lines.isEmpty() ? 0.0
                    : lines.stream().mapToDouble(OcrResult.OcrLine::getConfidence).average().orElse(0.0);

            return OcrResult.builder()
                    .success(success)
                    .errorMessage(errorMessage)
                    .fullText(rawText)
                    .textBlocks(textBlocks)
                    .lines(lines)
                    .confidence(avgConf)
                    .provider("fastapi-ocr")
                    .processTimeMs((long) (processingTime * 1000))
                    .pageCount(pageCount)
                    .imageSize(imageSize)
                    .structuredInfo(structuredInfo)
                    .mock(false)
                    .build();

        } catch (Exception ex) {
            log.error("OCR 响应解析失败: {}", ex.getMessage());
            return buildErrorResult("OCR 响应解析失败: " + ex.getMessage(), elapsed);
        }
    }

    /**
     * 反序列化失败时，手动提取最少关键字段
     */
    private CertificateInfoDto extractMinimalInfo(JsonNode info) {
        CertificateInfoDto dto = new CertificateInfoDto();
        dto.setCompetitionName(textOrNull(info, "竞赛名称", "competition_name"));
        dto.setStudentName(textOrNull(info, "姓名", "student_name"));
        dto.setAwardLevel(textOrNull(info, "获奖等级", "award_level"));
        dto.setCompetitionLevel(textOrNull(info, "竞赛级别", "competition_level"));
        dto.setCompetitionYear(textOrNull(info, "年度", "competition_year"));
        dto.setAwardWork(textOrNull(info, "获奖作品", "award_work"));
        dto.setAwardDate(textOrNull(info, "获奖时间", "award_date"));
        return dto;
    }

    private String textOrNull(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.path(field);
            if (!value.isMissingNode() && !value.isNull() && !value.asText().isBlank()) {
                return value.asText().trim();
            }
        }
        return null;
    }

    // ── Mock / 错误结果 ───────────────────────────

    private OcrResult buildErrorResult(String message, long elapsed) {
        return OcrResult.builder()
                .success(false)
                .errorMessage(message)
                .fullText(null)
                .lines(List.of())
                .confidence(0)
                .provider("fastapi-ocr")
                .processTimeMs(elapsed)
                .mock(false)
                .build();
    }

    /**
     * Mock 结果（当 mockWhenUnavailable=true 且服务不可用时）
     * @deprecated 迁移到 FastAPI OCR 后不再推荐使用 mock 模式
     */
    @Deprecated
    private OcrResult mockResult(String mockText, long start) {
        String text = mockText != null && !mockText.isBlank() ? mockText : "";
        return OcrResult.builder()
                .fullText(text)
                .lines(text.isBlank()
                        ? List.of()
                        : List.of(OcrResult.OcrLine.builder().text(text).confidence(0.92).build()))
                .confidence(0.92)
                .provider("mock-ocr")
                .processTimeMs(System.currentTimeMillis() - start)
                .mock(true)
                .build();
    }
}
