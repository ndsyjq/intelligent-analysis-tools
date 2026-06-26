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

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OcrClient {

    private final WebClient.Builder webClientBuilder;
    private final OcrProperties properties;
    private final ObjectMapper objectMapper;

    public OcrResult recognize(File file, String mockText) {
        long start = System.currentTimeMillis();
        if (properties.isEnabled() && hasRemoteConfig()) {
            try {
                return callRemote(file, start);
            } catch (Exception ex) {
                log.warn("OCR 远程调用失败: {}", ex.getMessage());
                if (!properties.isMockWhenUnavailable()) {
                    throw ex;
                }
            }
        }
        return mockResult(mockText, start);
    }

    private boolean hasRemoteConfig() {
        return properties.getBaseUrl() != null && !properties.getBaseUrl().isBlank();
    }

    private OcrResult callRemote(File file, long start) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new FileSystemResource(file));

        WebClient client = webClientBuilder
                .baseUrl(properties.getBaseUrl())
                .build();

        WebClient.RequestHeadersSpec<?> spec = client.post()
                .uri(properties.getPath())
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(builder.build()));

        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            spec = spec.header("Authorization", "Bearer " + properties.getApiKey());
        }

        String body = spec.retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(properties.getTimeoutSeconds()));

        return parseRemote(body, System.currentTimeMillis() - start);
    }

    private OcrResult parseRemote(String body, long elapsed) {
        try {
            JsonNode root = objectMapper.readTree(body);
        String fullText = text(root, "fullText", "text", "content");
        double confidence = root.path("confidence").asDouble(0.9);
        String provider = text(root, "provider");
        if (provider == null) {
            provider = "remote-ocr";
        }

        List<OcrResult.OcrLine> lines = new ArrayList<>();
        JsonNode linesNode = root.path("lines");
        if (linesNode.isArray()) {
            for (JsonNode line : linesNode) {
                lines.add(OcrResult.OcrLine.builder()
                        .text(line.path("text").asText())
                        .confidence(line.path("confidence").asDouble(confidence))
                        .build());
            }
        }

        return OcrResult.builder()
                .fullText(fullText)
                .lines(lines)
                .confidence(confidence)
                .provider(provider)
                .processTimeMs(elapsed)
                .mock(false)
                .build();
        } catch (Exception ex) {
            throw new RuntimeException("OCR 响应解析失败", ex);
        }
    }

    private OcrResult mockResult(String mockText, long start) {
        return OcrResult.builder()
                .fullText(mockText)
                .lines(List.of(OcrResult.OcrLine.builder().text(mockText).confidence(0.92).build()))
                .confidence(0.92)
                .provider("mock-ocr")
                .processTimeMs(System.currentTimeMillis() - start)
                .mock(true)
                .build();
    }

    private String text(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.path(field);
            if (!value.isMissingNode() && !value.isNull() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        return null;
    }
}
