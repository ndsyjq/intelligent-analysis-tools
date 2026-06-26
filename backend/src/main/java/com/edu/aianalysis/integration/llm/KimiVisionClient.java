package com.edu.aianalysis.integration.llm;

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
import org.springframework.web.reactive.function.client.WebClientResponseException;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class KimiVisionClient {

    private static final int MAX_IMAGE_SIDE = 2400;
    private static final long MAX_IMAGE_BYTES = 4 * 1024 * 1024;
    private static final Object RATE_LOCK = new Object();
    private static volatile long lastRequestAt = 0L;

    private final WebClient.Builder webClientBuilder;
    private final LlmProperties properties;
    private final ObjectMapper objectMapper;

    public boolean isAvailable() {
        return properties.isEnabled()
                && properties.getApiKey() != null
                && !properties.getApiKey().isBlank()
                && visionModel() != null;
    }

    public CertificateExtractResult extractFromFile(File file, String fileName) {
        if (!isAvailable()) {
            throw new IllegalStateException("Kimi 视觉识别未配置");
        }
        String name = fileName == null ? file.getName() : fileName;
        String lower = name.toLowerCase();
        if (lower.endsWith(".pdf")) {
            return extractFromPdf(file);
        }
        if (isImage(lower)) {
            return extractFromImage(file);
        }
        throw new IllegalArgumentException("仅支持 JPG/PNG/PDF 证书文件");
    }

    private CertificateExtractResult extractFromImage(File file) {
        long start = System.currentTimeMillis();
        try {
            byte[] imageBytes = prepareImageBytes(file);
            String mime = file.getName().toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
            String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(imageBytes);

            // 优先单次视觉结构化（1 次 API），显著降低 429 / engine_overloaded 概率
            List<Map<String, Object>> directContent = List.of(
                    Map.of("type", "image_url", "image_url", Map.of("url", dataUrl)),
                    Map.of("type", "text", "text", CertificateExtractionPrompt.VISION_STRUCTURE_PROMPT)
            );
            String directResponse = chatCompletion(visionModel(), List.of(
                    Map.of("role", "user", "content", directContent)
            ));
            CertificateExtractResult structured = parseResponse(directResponse, "kimi-vision-direct", null);
            String rawText = buildFallbackRawText(structured);

            // 仅当单次识别字段明显不足时，才追加转录+结构化（额外 2 次 API）
            if (isWeakExtraction(structured)) {
                log.info("单次视觉识别字段不足，尝试转录+结构化补充");
                List<Map<String, Object>> transcribeContent = List.of(
                        Map.of("type", "image_url", "image_url", Map.of("url", dataUrl)),
                        Map.of("type", "text", "text", CertificateExtractionPrompt.TRANSCRIBE_PROMPT)
                );
                String transcription = chatCompletion(visionModel(), List.of(
                        Map.of("role", "user", "content", transcribeContent)
                ));
                log.info("Kimi 证书转录完成，长度={}", transcription == null ? 0 : transcription.length());
                if (transcription != null && transcription.trim().length() > 20) {
                    structured = structureFromText(transcription, "kimi-vision-2pass");
                    rawText = transcription;
                }
            }

            structured.setRawText(rawText);
            structured.setProcessTimeMs(System.currentTimeMillis() - start);
            return CertificateExtractSanitizer.sanitize(structured);
        } catch (Exception ex) {
            throw new RuntimeException("Kimi 图片识别失败: " + ex.getMessage(), ex);
        }
    }

    private boolean isWeakExtraction(CertificateExtractResult result) {
        if (result == null) {
            return true;
        }
        int filled = 0;
        if (hasText(result.getParticipantName())) filled++;
        if (hasText(result.getCompetitionName())) filled++;
        if (hasText(result.getAwardLevel())) filled++;
        if (hasText(result.getWorkName())) filled++;
        if (hasText(result.getSupervisor())) filled++;
        if (hasText(result.getAwardDate())) filled++;
        return filled < 3;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String buildFallbackRawText(CertificateExtractResult result) {
        if (result == null) {
            return "";
        }
        return String.join("\n",
                nullToEmpty(result.getCompetitionName()),
                nullToEmpty(result.getParticipantName()),
                nullToEmpty(result.getStudentId()),
                nullToEmpty(result.getAwardLevel()),
                nullToEmpty(result.getWorkName()),
                nullToEmpty(result.getSupervisor()),
                nullToEmpty(result.getAwardDate()));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private CertificateExtractResult extractFromPdf(File file) {
        long start = System.currentTimeMillis();
        String fileId = null;
        try {
            fileId = uploadFile(file, "file-extract");
            String extractedText = fetchFileContent(fileId);
            if (extractedText == null || extractedText.isBlank()) {
                throw new RuntimeException("PDF 未能提取到文本内容");
            }
            CertificateExtractResult result = structureFromText(extractedText, "kimi-pdf");
            result.setRawText(extractedText);
            result.setProcessTimeMs(System.currentTimeMillis() - start);
            return CertificateExtractSanitizer.sanitize(result);
        } catch (Exception ex) {
            throw new RuntimeException("Kimi PDF 识别失败: " + ex.getMessage(), ex);
        } finally {
            if (fileId != null) {
                deleteFileQuietly(fileId);
            }
        }
    }

    private CertificateExtractResult structureFromText(String certificateText, String source) {
        String prompt = CertificateExtractionPrompt.STRUCTURE_PROMPT + certificateText;
        String response = chatCompletion(textModel(), List.of(Map.of("role", "user", "content", prompt)));
        return parseResponse(response, source, certificateText);
    }

    private byte[] prepareImageBytes(File file) throws IOException {
        byte[] original = Files.readAllBytes(file.toPath());
        if (original.length <= MAX_IMAGE_BYTES) {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(original));
            if (image == null) {
                return original;
            }
            int maxSide = Math.max(image.getWidth(), image.getHeight());
            if (maxSide <= MAX_IMAGE_SIDE) {
                return original;
            }
        }
        BufferedImage image = ImageIO.read(file);
        if (image == null) {
            return original;
        }
        int width = image.getWidth();
        int height = image.getHeight();
        int maxSide = Math.max(width, height);
        if (maxSide > MAX_IMAGE_SIDE) {
            double scale = (double) MAX_IMAGE_SIDE / maxSide;
            width = (int) (width * scale);
            height = (int) (height * scale);
        }
        BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = resized.createGraphics();
        g.drawImage(image.getScaledInstance(width, height, Image.SCALE_SMOOTH), 0, 0, null);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(resized, file.getName().toLowerCase().endsWith(".png") ? "png" : "jpg", out);
        return out.toByteArray();
    }

    private String uploadFile(File file, String purpose) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new FileSystemResource(file));
        builder.part("purpose", purpose);

        String body = client().post()
                .uri("/files")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(builder.build()))
                .retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(properties.getTimeoutSeconds()));

        try {
            JsonNode root = objectMapper.readTree(body);
            String id = root.path("id").asText(null);
            if (id == null || id.isBlank()) {
                throw new RuntimeException("文件上传响应缺少 id: " + body);
            }
            return id;
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RuntimeException("文件上传响应解析失败", ex);
        }
    }

    private String fetchFileContent(String fileId) {
        return client().get()
                .uri("/files/{fileId}/content", fileId)
                .retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(properties.getTimeoutSeconds()));
    }

    private void deleteFileQuietly(String fileId) {
        try {
            client().delete()
                    .uri("/files/{fileId}", fileId)
                    .retrieve()
                    .bodyToMono(Void.class)
                    .block(Duration.ofSeconds(15));
        } catch (Exception ex) {
            log.warn("删除 Kimi 临时文件失败: {}", ex.getMessage());
        }
    }

    private String chatCompletion(String model, List<Map<String, Object>> messages) {
        int maxAttempts = Math.max(1, properties.getMaxRetries());
        long delayMs = Math.max(1000, properties.getRetryInitialDelayMs());
        RuntimeException lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return doChatCompletion(model, messages);
            } catch (RuntimeException ex) {
                lastError = ex;
                if (attempt < maxAttempts && isRateLimited(ex)) {
                    log.warn("Kimi API 限流(429)，{}ms 后重试 ({}/{})", delayMs, attempt, maxAttempts);
                    sleepQuietly(delayMs);
                    delayMs = Math.min(delayMs * 2, 60000);
                    continue;
                }
                throw ex;
            }
        }
        throw lastError != null ? lastError : new RuntimeException("Kimi API 调用失败");
    }

    private String doChatCompletion(String model, List<Map<String, Object>> messages) {
        throttleBeforeRequest();
        Map<String, Object> body = KimiChatRequestBuilder.build(
                model, messages, properties.isThinkingEnabled());

        String response;
        try {
            response = client().post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(properties.getTimeoutSeconds()));
        } catch (WebClientResponseException.TooManyRequests ex) {
            throw new RuntimeException("429 Too Many Requests: " + ex.getResponseBodyAsString(), ex);
        } catch (WebClientResponseException ex) {
            throw new RuntimeException("Kimi HTTP " + ex.getStatusCode().value() + ": " + ex.getResponseBodyAsString(), ex);
        }

        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode error = root.path("error");
            if (!error.isMissingNode()) {
                String message = error.path("message").asText(error.toString());
                if (message.contains("429") || message.toLowerCase().contains("rate limit")
                        || message.toLowerCase().contains("overloaded")) {
                    throw new RuntimeException("429 Too Many Requests: " + message);
                }
                throw new RuntimeException("Kimi API 错误: " + message);
            }
            return root.path("choices").path(0).path("message").path("content").asText();
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RuntimeException("Kimi 响应解析失败: " + response, ex);
        }
    }

    private boolean isRateLimited(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof WebClientResponseException.TooManyRequests) {
                return true;
            }
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase();
                if (message.contains("429") || lower.contains("too many requests")
                        || lower.contains("overloaded") || lower.contains("engine_overloaded")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private void sleepQuietly(long delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Kimi 重试被中断", ex);
        }
    }

    private void throttleBeforeRequest() {
        long interval = properties.getRequestIntervalMs();
        if (interval <= 0) {
            return;
        }
        synchronized (RATE_LOCK) {
            long elapsed = System.currentTimeMillis() - lastRequestAt;
            if (elapsed < interval) {
                sleepQuietly(interval - elapsed);
            }
            lastRequestAt = System.currentTimeMillis();
        }
    }

    private CertificateExtractResult parseResponse(String response, String source, String rawText) {
        try {
            JsonNode json = objectMapper.readTree(extractJson(response));
            double confidence = estimateConfidence(json);
            return CertificateExtractResult.builder()
                    .participantName(textOrNull(json, "participantName"))
                    .studentId(textOrNull(json, "studentId"))
                    .competitionName(textOrNull(json, "competitionName"))
                    .competitionLevel(textOrNull(json, "competitionLevel"))
                    .workName(textOrNull(json, "workName"))
                    .awardLevel(textOrNull(json, "awardLevel"))
                    .awardYear(textOrNull(json, "awardYear"))
                    .awardDate(textOrNull(json, "awardDate"))
                    .supervisor(textOrNull(json, "supervisor"))
                    .teamName(textOrNull(json, "teamName"))
                    .competitionGroup(textOrNull(json, "competitionGroup"))
                    .rawText(rawText)
                    .confidence(confidence)
                    .visionUsed(true)
                    .source(source)
                    .build();
        } catch (Exception ex) {
            throw new RuntimeException("Kimi 结构化结果解析失败: " + response, ex);
        }
    }

    private double estimateConfidence(JsonNode json) {
        int total = 11;
        int filled = 0;
        for (String field : List.of("participantName", "competitionName", "awardLevel", "competitionLevel",
                "workName", "awardYear", "awardDate", "supervisor", "competitionGroup", "teamName", "studentId")) {
            if (textOrNull(json, field) != null) {
                filled++;
            }
        }
        return Math.min(0.98, 0.55 + filled * 0.04);
    }

    private WebClient client() {
        return webClientBuilder
                .baseUrl(normalizeBaseUrl(properties.getBaseUrl()))
                .defaultHeader("Authorization", "Bearer " + properties.getApiKey())
                .build();
    }

    private String visionModel() {
        if (properties.getVisionModel() != null && !properties.getVisionModel().isBlank()) {
            return properties.getVisionModel();
        }
        if (properties.getModel() != null && !properties.getModel().isBlank()) {
            return properties.getModel();
        }
        return null;
    }

    private String textModel() {
        if (properties.getModel() != null && !properties.getModel().isBlank()) {
            return properties.getModel();
        }
        if (properties.getVisionModel() != null && !properties.getVisionModel().isBlank()) {
            return properties.getVisionModel();
        }
        return "kimi-k2.6";
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "https://api.moonshot.cn/v1";
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private boolean isImage(String lowerName) {
        return lowerName.endsWith(".jpg")
                || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png")
                || lowerName.endsWith(".webp");
    }

    private String extractJson(String content) {
        if (content == null) {
            return "{}";
        }
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return content.substring(start, end + 1);
        }
        return content;
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText().trim();
        return text.isEmpty() || "null".equalsIgnoreCase(text) ? null : text;
    }
}
