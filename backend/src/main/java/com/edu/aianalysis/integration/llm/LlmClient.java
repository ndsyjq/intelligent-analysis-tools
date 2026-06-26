package com.edu.aianalysis.integration.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class LlmClient {

    private static final Pattern LEVEL_PATTERN = Pattern.compile("(特等奖|一等奖|二等奖|三等奖|优秀奖|金奖|银奖|铜奖)");
    private static final Pattern DATE_PATTERN = Pattern.compile("(20\\d{2})[-年/](\\d{1,2})[-月/](\\d{1,2})");

    private final WebClient.Builder webClientBuilder;
    private final LlmProperties properties;
    private final ObjectMapper objectMapper;

    /** 从 OCR 文本抽取；缺字段时调大模型，不回填教师填报数据 */
    public CertificateExtractResult extractFromOcrText(String ocrText) {
        CertificateExtractResult ruleResult = CertificateExtractSanitizer.sanitize(ruleExtract(ocrText));
        if (isComplete(ruleResult) || !canCallRemote()) {
            return ruleResult;
        }
        try {
            return CertificateExtractSanitizer.sanitize(callChatExtract(ocrText, ruleResult));
        } catch (Exception ex) {
            log.warn("LLM 调用失败，使用规则抽取结果: {}", ex.getMessage());
            if (!properties.isMockWhenUnavailable()) {
                throw ex;
            }
            return ruleResult;
        }
    }

    private CertificateExtractResult ruleExtract(String ocrText) {
        String text = ocrText == null ? "" : ocrText;
        return CertificateExtractResult.builder()
                .participantName(findParticipantName(text))
                .studentId(findStudentId(text))
                .competitionName(findCompetition(text))
                .competitionLevel(findCompetitionStage(text))
                .workName(findWorkName(text))
                .awardLevel(findLevel(text))
                .awardYear(findYear(text))
                .awardDate(findDate(text))
                .supervisor(findSupervisor(text))
                .teamName(findTeamName(text))
                .competitionGroup(findCompetitionGroup(text))
                .rawText(text)
                .confidence(0.65)
                .visionUsed(false)
                .source("rule")
                .build();
    }

    private CertificateExtractResult callChatExtract(String ocrText, CertificateExtractResult fallback) {
        try {
            String prompt = CertificateExtractionPrompt.STRUCTURE_PROMPT + ocrText;
            String model = resolveModel();
            Map<String, Object> body = KimiChatRequestBuilder.build(
                    model,
                    List.of(Map.of("role", "user", "content", prompt)),
                    properties.isThinkingEnabled());

            WebClient client = webClientBuilder.baseUrl(normalizeBaseUrl(properties.getBaseUrl())).build();
            String response = client.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(properties.getTimeoutSeconds()));

            JsonNode root = objectMapper.readTree(response);
            String content = root.path("choices").path(0).path("message").path("content").asText();
            JsonNode json = objectMapper.readTree(extractJson(content));

            return CertificateExtractResult.builder()
                    .participantName(firstNonBlank(text(json, "participantName"), fallback.getParticipantName()))
                    .studentId(firstNonBlank(text(json, "studentId"), fallback.getStudentId()))
                    .competitionName(firstNonBlank(text(json, "competitionName"), fallback.getCompetitionName()))
                    .competitionLevel(firstNonBlank(text(json, "competitionLevel"), fallback.getCompetitionLevel()))
                    .workName(firstNonBlank(text(json, "workName"), fallback.getWorkName()))
                    .awardLevel(firstNonBlank(text(json, "awardLevel"), fallback.getAwardLevel()))
                    .awardYear(firstNonBlank(text(json, "awardYear"), fallback.getAwardYear()))
                    .awardDate(firstNonBlank(text(json, "awardDate"), fallback.getAwardDate()))
                    .supervisor(firstNonBlank(text(json, "supervisor"), fallback.getSupervisor()))
                    .teamName(firstNonBlank(text(json, "teamName"), fallback.getTeamName()))
                    .competitionGroup(firstNonBlank(text(json, "competitionGroup"), fallback.getCompetitionGroup()))
                    .rawText(ocrText)
                    .confidence(0.88)
                    .visionUsed(false)
                    .source("llm-ocr")
                    .build();
        } catch (Exception ex) {
            throw new RuntimeException("LLM 响应解析失败", ex);
        }
    }

    private boolean canCallRemote() {
        return properties.isEnabled()
                && properties.getApiKey() != null
                && !properties.getApiKey().isBlank();
    }

    private boolean isComplete(CertificateExtractResult result) {
        return result.getParticipantName() != null
                && result.getAwardLevel() != null
                && result.getCompetitionName() != null
                && result.getWorkName() != null;
    }

    private String findLevel(String text) {
        Matcher matcher = LEVEL_PATTERN.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String findYear(String text) {
        Matcher matcher = Pattern.compile("(20\\d{2})").matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String findDate(String text) {
        Matcher matcher = DATE_PATTERN.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        return String.format("%s-%02d-%02d", matcher.group(1),
                Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
    }

    private String findParticipantName(String text) {
        Matcher matcher = Pattern.compile("(?:获奖者|姓名|同学)[:：\\s]*([\\u4e00-\\u9fa5·]{2,8})").matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private String findStudentId(String text) {
        Matcher matcher = Pattern.compile("(\\d{8,14})").matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String findCompetitionStage(String text) {
        if (text.contains("决赛") || text.contains("国赛")) return "决赛";
        if (text.contains("全国复赛")) return "全国复赛";
        if (text.contains("全国初赛")) return "全国初赛";
        if (text.contains("省赛") || text.contains("赛区")) return "省赛";
        if (text.contains("国家级")) return "国家级";
        if (text.contains("省级")) return "省级";
        return null;
    }

    private String findCompetition(String text) {
        Matcher matcher = Pattern.compile("[\\u4e00-\\u9fa5A-Za-z0-9（）()·\\-]{6,80}?(?:大赛|竞赛|挑战赛|杯赛|比赛)").matcher(text);
        return matcher.find() ? matcher.group().trim() : null;
    }

    private String findWorkName(String text) {
        Matcher matcher = Pattern.compile("(?:作品名称|项目名称|作品)[:：\\s]*([^\\n,，；;]{2,80})").matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private String findSupervisor(String text) {
        Matcher matcher = Pattern.compile("指导教师[:：]?\\s*([^\\n,，、;；]+)").matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private String findTeamName(String text) {
        Matcher matcher = Pattern.compile("(?:团队|队伍|组队)名称[:：]?\\s*([^\\n,，、;；]+)").matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private String findCompetitionGroup(String text) {
        Matcher matcher = Pattern.compile("(?:组别|赛道|赛项|分项)[:：\\s]*([^\\n,，；;]{2,40})").matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        matcher = Pattern.compile("([A-Za-z一二三四五六七八九十]+组|个人赛|团体赛|团队赛|创业实践)").matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String extractJson(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return content.substring(start, end + 1);
        }
        return content;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.asText().isBlank() ? null : value.asText();
    }

    private String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private String resolveModel() {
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
}
